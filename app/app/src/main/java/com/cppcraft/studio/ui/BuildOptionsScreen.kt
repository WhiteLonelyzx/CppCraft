package com.cppcraft.studio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.Screen
import com.cppcraft.studio.data.Project
import com.cppcraft.studio.i18n.T

private val standards = listOf("c++98", "c++03", "c++11", "c++14", "c++17", "c++20", "c++23", "gnu++17", "gnu++20")
private val cStandards = listOf("c89", "c99", "c11", "c17", "c23")
private val optimizations = listOf("-O0", "-O1", "-O2", "-O3", "-Os", "-Oz")
private val warningLevels = listOf("", "-Wall", "-Wall -Wextra", "-Wall -Wextra -Wpedantic")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildOptionsScreen(vm: IdeViewModel) {
    val project = vm.project ?: return
    var options by remember(project.dir) { mutableStateOf(project.options) }
    var showDeps by remember { mutableStateOf(false) }
    var libsRefresh by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val libLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "library.a"
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) vm.importLibrary(name, bytes)
        }
        libsRefresh++
    }
    val headerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "header.h"
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text != null) vm.importHeader(name, text)
        }
        libsRefresh++
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(T("编译选项")) },
                navigationIcon = {
                    IconButton(onClick = { vm.go(Screen.Workspace) }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = T("返回"))
                    }
                },
                actions = {
                    TextButton(onClick = {
                        options = com.cppcraft.studio.data.CompilerOptions(targetName = project.options.targetName)
                    }) { Text(T("重置")) }
                    TextButton(onClick = {
                        vm.updateOptions(options)
                        vm.toast("编译选项已保存")
                        vm.go(Screen.Workspace)
                    }) { Text(T("保存")) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(T("构建配置"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                FilterChip(
                    selected = options.profile == "debug",
                    onClick = {
                        options = options.copy(profile = "debug", optimization = "-O0", defines = options.defines.replace("NDEBUG", "").trim())
                    },
                    label = { Text(T("Debug")) },
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = options.profile == "release",
                    onClick = {
                        options = options.copy(
                            profile = "release",
                            optimization = "-O2",
                            defines = (options.defines.split(Regex("[,\\s]+")).filter { it.isNotBlank() && it != "NDEBUG" } + "NDEBUG").joinToString(" "),
                        )
                    },
                    label = { Text(T("Release")) },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "如 " + options.profile + " · " + options.optimization,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(T("构建目标"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            DropdownField(
                "目标类型",
                listOf("可执行文件 (exe)", "静态库 (.a)", "共享库 (.so)"),
                when (options.targetType) {
                    "static" -> "静态库 (.a)"
                    "shared" -> "共享库 (.so)"
                    else -> "可执行文件 (exe)"
                },
            ) {
                options = options.copy(
                    targetType = when (it) {
                        "静态库 (.a)" -> "static"
                        "共享库 (.so)" -> "shared"
                        else -> "exe"
                    },
                )
            }

            Text(T("语言标准"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            DropdownField("C++ 标准", standards, options.standard) { options = options.copy(standard = it) }
            DropdownField("C 标准", cStandards, options.cStandard) { options = options.copy(cStandard = it) }

            Text(T("优化与警告"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            DropdownField("优化等级", optimizations, options.optimization) { options = options.copy(optimization = it) }
            DropdownField("警告等级", warningLevels.map { if (it.isBlank()) "（默认，无警告）" else it }, options.warnings.ifBlank { "（默认，无警告）" }) {
                options = options.copy(warnings = if (it.startsWith("（")) "" else it)
            }

            Text(T("预处理"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = options.defines,
                onValueChange = { options = options.copy(defines = it) },
                label = { Text(T("宏定义（空格分隔）")) },
                placeholder = { Text(T("DEBUG=1 VERSION=2")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.includeDirs,
                onValueChange = { options = options.copy(includeDirs = it) },
                label = { Text(T("头文件搜索目录")) },
                placeholder = { Text(T("include ./libs")) },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(T("链接"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = options.libDirs,
                onValueChange = { options = options.copy(libDirs = it) },
                label = { Text(T("库搜索目录 (-L)")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.libs,
                onValueChange = { options = options.copy(libs = it) },
                label = { Text(T("链接库 (-l)")) },
                placeholder = { Text(T("m log android")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.targetName,
                onValueChange = { options = options.copy(targetName = it) },
                label = { Text(T("输出文件名")) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Text(T("第三方库"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val libs = remember(libsRefresh) { vm.projectLibFiles() }
            if (libs.isEmpty()) {
                Text(
                    T("把 .a / .so 放进工程 libs/ 目录会自动参与链接;头文件放进 include/ 会被自动搜索。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    libs.forEach { f ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                f.name + "  (" + (f.length() / 1024) + " KB)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                vm.deleteProjectLib(f)
                                libsRefresh++
                            }) { Text(T("删除"), style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            Row {
                TextButton(onClick = { libLauncher.launch(arrayOf("*/*")) }) { Text(T("导入库文件 (.a/.so)")) }
                TextButton(onClick = { headerLauncher.launch(arrayOf("*/*")) }) { Text(T("导入头文件")) }
            }

            Text(T("高级"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = options.extraCompileFlags,
                onValueChange = { options = options.copy(extraCompileFlags = it) },
                label = { Text(T("额外编译参数")) },
                placeholder = { Text(T("-fno-exceptions")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.extraLinkFlags,
                onValueChange = { options = options.copy(extraLinkFlags = it) },
                label = { Text(T("额外链接参数")) },
                placeholder = { Text(T("-static-libstdc++")) },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(T("工程依赖"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    vm.dependencyNames(project).ifEmpty { listOf("(无)") }.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showDeps = true }) { Text(T("选择依赖工程")) }
            }

            Text(T("构建命令与文件"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = options.preBuild,
                onValueChange = { options = options.copy(preBuild = it) },
                label = { Text(T("构建前命令（shell）")) },
                placeholder = { Text(T("例如：gen_version.sh")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.postBuild,
                onValueChange = { options = options.copy(postBuild = it) },
                label = { Text(T("构建后命令（shell）")) },
                placeholder = { Text(T("例如：strip build/bin/app")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.excludeFiles,
                onValueChange = { options = options.copy(excludeFiles = it) },
                label = { Text(T("从构建排除（逗号分隔，支持 test/*）")) },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(T("运行配置"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value = options.runArgs,
                onValueChange = { options = options.copy(runArgs = it) },
                label = { Text(T("程序参数")) },
                placeholder = { Text(T("--input data.txt")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.runWorkDir,
                onValueChange = { options = options.copy(runWorkDir = it) },
                label = { Text(T("工作目录（相对工程根）")) },
                placeholder = { Text(T("留空 = 工程根目录")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = options.runEnv,
                onValueChange = { options = options.copy(runEnv = it) },
                label = { Text(T("环境变量（KEY=VALUE;…）")) },
                placeholder = { Text(T("DEBUG=1; PATH=/system/bin")) },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "说明：工程会按 C++ 标准与优化等级分别编译每个源文件，再链接（可执行文件 .so）或用 llvm-ar 打包（.a），" +
                    "输出到 build/bin/ 目录。链接 libc++ 时自动使用设备上的 libc++_shared.so。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDeps) {
        DependencyPickerDialog(vm, project, onDismiss = { showDeps = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(label: String, values: List<String>, current: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = current,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { v ->
                DropdownMenuItem(text = { Text(v) }, onClick = {
                    onSelect(v)
                    expanded = false
                })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DependencyPickerDialog(vm: IdeViewModel, project: Project, onDismiss: () -> Unit) {
    val candidates = remember { vm.candidateDependencyProjects() }
    var selected by remember { mutableStateOf(vm.dependencyNames(project).toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("选择依赖工程")) },
        text = {
            if (candidates.isEmpty()) {
                Text(T("没有其它工程。先创建一个静态库工程作为依赖。"), style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.fillMaxHeight(0.6f)) {
                    items(candidates, key = { it.dir.absolutePath }) { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (selected.contains(p.dir.name)) selected - p.dir.name else selected + p.dir.name
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = selected.contains(p.dir.name),
                                onCheckedChange = {
                                    selected = if (it) selected + p.dir.name else selected - p.dir.name
                                },
                            )
                            Column {
                                Text(p.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    p.dir.name + " · " + when (p.options.targetType) {
                                        "static" -> "静态库"
                                        "shared" -> "共享库"
                                        else -> "可执行文件(不能作为依赖)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.setDependencies(project, selected.toList())
                onDismiss()
            }) { Text(T("确定")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(T("取消")) } },
    )
}
