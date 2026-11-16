package com.cppcraft.studio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.Screen
import com.cppcraft.studio.data.Project
import com.cppcraft.studio.templates.ProjectTemplate
import com.cppcraft.studio.templates.templates
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.cppcraft.studio.i18n.T

private fun typeLabel(type: String) = when (type) {
    "static" -> "静态库"
    "shared" -> "共享库"
    else -> "可执行"
}

private fun typeColor(type: String) = when (type) {
    "static" -> Color(0xFFA8D08D)
    "shared" -> Color(0xFFFFCB6B)
    else -> Color(0xFF7CC6FF)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProjectsScreen(vm: IdeViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Project?>(null) }
    var deleteTarget by remember { mutableStateOf<Project?>(null) }
    var exportTarget by remember { mutableStateOf<Project?>(null) }
    var showPack by remember { mutableStateOf(false) }
    var showMoreActions by remember { mutableStateOf(false) }
    val narrowBar = LocalConfiguration.current.screenWidthDp < 400
    var query by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf("recent") }
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val target = exportTarget
        exportTarget = null
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> vm.exportProjectZip(target, out) }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = (uri.lastPathSegment ?: T("导入工程")).substringAfterLast('/').removeSuffix(".zip")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input -> vm.importProjectZip(input, name) }
            }
        }
    }

    val filtered = remember(vm.projects, query, sortMode) {
        vm.projects
            .filter { p ->
                query.isBlank() || p.name.contains(query, true) ||
                    p.dir.name.contains(query, true) ||
                    p.sources().any { it.name.contains(query, true) }
            }
            .sortedWith(
                when (sortMode) {
                    "name" -> compareBy { it.name.lowercase() }
                    "type" -> compareBy({ it.options.targetType }, { it.name.lowercase() })
                    else -> compareByDescending { it.dir.lastModified() }
                }
            )
    }
    val totalFiles = remember(vm.projects) { vm.projects.sumOf { it.sources().size } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(T("C++ 工坊"), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Clang " + com.cppcraft.studio.engine.ToolchainManifest.CLANG_VERSION + " · " + vm.projects.size + " " + T("个工程") + " · " + totalFiles + " " + T("个源文件"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (narrowBar) {
                        IconButton(onClick = { showMoreActions = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = T("更多"))
                        }
                        DropdownMenu(expanded = showMoreActions, onDismissRequest = { showMoreActions = false }) {
                            DropdownMenuItem(text = { Text(T("AI")) }, onClick = { showMoreActions = false; vm.openAi() })
                            DropdownMenuItem(text = { Text(T("打包")) }, onClick = { showMoreActions = false; showPack = true })
                            DropdownMenuItem(text = { Text(T("导入")) }, onClick = {
                                showMoreActions = false
                                importLauncher.launch(arrayOf("*/*"))
                            })
                            DropdownMenuItem(text = { Text(T("设置")) }, onClick = { showMoreActions = false; vm.go(Screen.Settings) })
                        }
                    } else {
                        TextButton(onClick = { vm.openAi() }) {
                            Text(T("AI"), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { showPack = true }) {
                            Text(T("打包"), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                            Text(T("导入"), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(onClick = { vm.go(Screen.Settings) }) {
                        Icon(Icons.Filled.Settings, contentDescription = T("设置"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        floatingActionButton = {
            if (vm.projects.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showCreate = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(T("新建项目")) },
                )
            }
        },
    ) { padding ->
        if (vm.projects.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(20.dp)) {
                    Text(
                        T("C++"),
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(T("还没有项目"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    T("新建一个工程，或用「导入」载入别人分享的 .zip 工程。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = { showCreate = true }) { Text(T("新建项目")) }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text(T("从 ZIP 导入工程")) }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(T("搜索工程或文件名")) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf("recent" to T("最近"), "name" to T("名称"), "type" to T("类型")).forEach { (mode, label) ->
                            FilterChip(
                                selected = sortMode == mode,
                                onClick = { sortMode = mode },
                                label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (query.isBlank()) filtered.size.toString() + " " + T("个") else T("命中 ") + filtered.size,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            "没有匹配「" + query + "」的工程",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                items(filtered, key = { it.dir.absolutePath }) { p ->
                    ProjectCard(
                        project = p,
                        onOpen = { vm.openProject(p) },
                        onRename = { renameTarget = p },
                        onDelete = { deleteTarget = p },
                        onExport = {
                            exportTarget = p
                            exportLauncher.launch(p.dir.name + ".zip")
                        },
                    )
                }
            }
        }
    }

    if (showPack) {
        PackSolutionDialog(vm) { showPack = false }
    }

    if (showCreate) {
        CreateProjectDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, template ->
                showCreate = false
                vm.createProject(name, template)
            },
        )
    }

    renameTarget?.let { target ->
        var name by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(T("重命名项目")) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(T("项目名称")) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) vm.renameProject(target, name.trim())
                    renameTarget = null
                }) { Text(T("确定")) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text(T("取消")) } },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(T("删除项目")) },
            text = { Text("确定删除「" + target.name + "」?工程目录和所有文件都会被移除。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteProject(target)
                    deleteTarget = null
                }) { Text(T("删除")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(T("取消")) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(
    project: Project,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val sources = remember(project.dir.absolutePath, project.createdAt) { project.sources() }
    val accent = typeColor(project.options.targetType)
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.onSecondaryClick { menuOpen = true }) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hoverBackground(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true }),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = accent.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        T(typeLabel(project.options.targetType)),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onExport, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Share, contentDescription = T("导出 ZIP"), modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onRename, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = T("重命名"), modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = T("删除"), modifier = Modifier.size(17.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                sources.size.toString() + " " + T("个文件") + " · " + project.options.standard + " · " + project.options.targetName +
                    " · " + T("修改于 ") + fmt.format(Date(project.dir.lastModified())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sources.take(4).joinToString("  ") { it.name },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(T("打开 →"), style = MaterialTheme.typography.labelMedium, color = accent)
            }
        }
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        DropdownMenuItem(text = { Text(T("打开")) }, onClick = { menuOpen = false; onOpen() })
        DropdownMenuItem(text = { Text(T("重命名")) }, onClick = { menuOpen = false; onRename() })
        DropdownMenuItem(text = { Text(T("导出 ZIP")) }, onClick = { menuOpen = false; onExport() })
        DropdownMenuItem(text = { Text(T("删除")) }, onClick = { menuOpen = false; onDelete() })
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateProjectDialog(onDismiss: () -> Unit, onCreate: (String, ProjectTemplate) -> Unit) {
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(templates.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("新建 C++ 项目")) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(T("项目名称")) },
                    placeholder = { Text(selected.name) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(T("选择模板"), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(templates, key = { it.id }) { t ->
                        Card(
                            onClick = { selected = t },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected.id == t.id) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(t.name, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.width(8.dp))
                                    FilterChip(selected = false, onClick = {}, label = { Text(t.badge, style = MaterialTheme.typography.bodySmall) })
                                }
                                Text(t.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim(), selected) }) { Text(T("创建")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(T("取消")) } },
    )
}

@Composable
private fun PackSolutionDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    val projects = remember { vm.projects }
    var selected by remember { mutableStateOf(projects.map { it.dir.name }.toSet()) }
    var name by remember { mutableStateOf("solution") }
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            val chosen = projects.filter { selected.contains(it.dir.name) }
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    vm.exportSolution(chosen, out, name.ifBlank { "solution" })
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("打包为解决方案")) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(T("解决方案名称")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(T("选择要打包的工程（单个 .cppsln 文件包含全部工程）："), style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(projects, key = { it.dir.absolutePath }) { project ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (selected.contains(project.dir.name)) {
                                        selected - project.dir.name
                                    } else {
                                        selected + project.dir.name
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = selected.contains(project.dir.name),
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + project.dir.name else selected - project.dir.name
                                },
                            )
                            Text(project.name, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                project.dir.name + " · " + project.options.targetType,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { launcher.launch((name.ifBlank { "solution" }) + ".cppsln") },
                enabled = selected.isNotEmpty(),
            ) { Text(T("导出文件")) }
        },
        dismissButton = {
            TextButton(onClick = {
                val chosen = projects.filter { selected.contains(it.dir.name) }
                vm.exportSolutionToAppDir(chosen, name.ifBlank { "solution" })
                onDismiss()
            }, enabled = selected.isNotEmpty()) { Text(T("存到应用目录")) }
        },
    )
}
