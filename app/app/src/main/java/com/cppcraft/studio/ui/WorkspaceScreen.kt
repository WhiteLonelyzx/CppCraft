package com.cppcraft.studio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.engine.DiagnosticHelp
import com.cppcraft.studio.OpenTab
import com.cppcraft.studio.PanelTab
import com.cppcraft.studio.Screen
import com.cppcraft.studio.editor.CodeEditor
import com.cppcraft.studio.editor.EditorPalette
import com.cppcraft.studio.engine.BuildEngine
import com.cppcraft.studio.editor.CompletionKind
import com.cppcraft.studio.editor.SymbolEntry
import kotlinx.coroutines.launch
import java.io.File
import com.cppcraft.studio.i18n.T

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(vm: IdeViewModel, palette: EditorPalette) {
    val project = vm.project ?: return
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var newFile by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    var showSnippets by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showSymbols by remember { mutableStateOf(false) }
    var deleteTabTarget by remember { mutableStateOf<File?>(null) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(
                    (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.86f)
                        .coerceAtMost(330f).coerceAtLeast(240f).dp,
                ),
            ) {
                ProjectFileDrawer(
                    vm = vm,
                    onNewFile = { newFile = true },
                    onNavigate = {
                        scope.launch { drawerState.close() }
                    },
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(project.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                vm.activeFile?.relative ?: T("未打开任何文件"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            scope.launch { if (drawerState.isClosed) drawerState.open() else drawerState.close() }
                        }) {
                            Icon(Icons.Filled.Menu, contentDescription = T("文件列表"))
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.buildAndRun(runAfter = false) }) {
                            Icon(Icons.Filled.Check, contentDescription = T("编译"))
                        }
                        if (vm.building || vm.running || vm.debugging) {
                            IconButton(onClick = {
                                when {
                                    vm.building -> vm.cancelBuild()
                                    vm.debugging -> vm.debugStop()
                                    else -> vm.stopProgram()
                                }
                            }) { Icon(Icons.Filled.Close, contentDescription = T("停止")) }
                        } else {
                            IconButton(onClick = { vm.buildAndRun(runAfter = true) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = T("编译并运行"))
                            }
                        }
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = T("更多"))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(T("命令面板… (Ctrl+Shift+P)")) }, onClick = { menuOpen = false; vm.openPalette() })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(T("保存")) }, onClick = { menuOpen = false; vm.saveActive() })
                            DropdownMenuItem(text = { Text(T("保存全部")) }, onClick = { menuOpen = false; vm.saveAll() })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(T("运行")) }, onClick = { menuOpen = false; vm.runProgram() })
                            DropdownMenuItem(text = { Text(T("调试运行 (LLDB)")) }, onClick = { menuOpen = false; vm.startDebugging() })
                            DropdownMenuItem(text = { Text(T("内存检查运行 (ASan/UBSan)")) }, onClick = { menuOpen = false; vm.buildAndRunSanitized() })
                            DropdownMenuItem(text = { Text(T("格式化当前文件")) }, onClick = { menuOpen = false; vm.formatCurrentFile() })
                            DropdownMenuItem(text = { Text(T("工程搜索…")) }, onClick = { menuOpen = false; showSearch = true })
                            DropdownMenuItem(text = { Text(T("项目符号…")) }, onClick = { menuOpen = false; showSymbols = true })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(T("重新构建")) }, onClick = { menuOpen = false; vm.rebuild() })
                            DropdownMenuItem(text = { Text(T("清理构建")) }, onClick = { menuOpen = false; vm.cleanBuild() })
                            DropdownMenuItem(text = { Text(T("语法检查当前文件")) }, onClick = { menuOpen = false; vm.syntaxCheckCurrent() })
                            DropdownMenuItem(text = { Text(T("AI 助手")) }, onClick = { menuOpen = false; vm.openAi() })
                            DropdownMenuItem(text = { Text(T("快速打开文件… (Ctrl+P)")) }, onClick = { menuOpen = false; vm.openQuickOpen() })
                            DropdownMenuItem(text = { Text(T("跳转到定义 (F12)")) }, onClick = { menuOpen = false; vm.gotoDefinition() })
                            DropdownMenuItem(text = { Text(T("查找引用 (Shift+F12)")) }, onClick = { menuOpen = false; vm.findReferences() })
                            DropdownMenuItem(text = { Text(T("符号信息 (悬停)")) }, onClick = { menuOpen = false; vm.hoverAtCaret() })
                            DropdownMenuItem(text = { Text(T("重命名符号 (F2)")) }, onClick = { menuOpen = false; vm.beginRename() })
                            DropdownMenuItem(text = { Text(T("构建配置：Debug/Release")) }, onClick = { menuOpen = false; vm.toggleBuildProfile() })
                            DropdownMenuItem(text = { Text(T("打开终端 (Ctrl+T)")) }, onClick = { menuOpen = false; vm.openTerminal() })
                            DropdownMenuItem(text = { Text(T("Git 面板")) }, onClick = { menuOpen = false; vm.selectPanel(PanelTab.Git); vm.expandPanel() })
                            DropdownMenuItem(text = { Text(T("导出 compile_commands.json")) }, onClick = { menuOpen = false; vm.exportCompileCommands() })
                            DropdownMenuItem(text = { Text(T("检查中文标点")) }, onClick = { menuOpen = false; vm.checkChinesePunctuation() })
                            DropdownMenuItem(text = { Text(T("修复中文标点")) }, onClick = { menuOpen = false; vm.fixChinesePunctuation() })
                            DropdownMenuItem(text = { Text(T("查找 / 替换")) }, onClick = { menuOpen = false; showFind = true })
                            DropdownMenuItem(text = { Text(T("增大字号")) }, onClick = {
                                menuOpen = false
                                vm.updateSettings(vm.settings.copy(fontSize = (vm.settings.fontSize + 1f).coerceAtMost(26f)))
                            })
                            DropdownMenuItem(text = { Text(T("减小字号")) }, onClick = {
                                menuOpen = false
                                vm.updateSettings(vm.settings.copy(fontSize = (vm.settings.fontSize - 1f).coerceAtLeast(10f)))
                            })
                            DropdownMenuItem(text = { Text(T("转到行…")) }, onClick = { menuOpen = false; showGoto = true })
                            DropdownMenuItem(text = { Text(T("插入代码片段…")) }, onClick = { menuOpen = false; showSnippets = true })
                            DropdownMenuItem(text = { Text(T("编译选项…")) }, onClick = { menuOpen = false; vm.go(Screen.BuildOptions) })
                            DropdownMenuItem(text = { Text(T("新建文件…")) }, onClick = { menuOpen = false; newFile = true })
                            DropdownMenuItem(text = { Text(T("专注模式 (Zen)")) }, onClick = { menuOpen = false; vm.toggleZen() })
                            DropdownMenuItem(text = { Text(T("设置")) }, onClick = { menuOpen = false; vm.go(Screen.Settings) })
                            DropdownMenuItem(text = { Text(T("关闭项目")) }, onClick = { menuOpen = false; vm.closeProject() })
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                )
            },
        ) { padding ->
            val hwKeyboard = vm.hardwareKeyboard
            val imeVisible = WindowInsets.isImeVisible
            val panelVisible = vm.panelExpanded &&
                (!imeVisible || (vm.panelTab == PanelTab.Console && vm.running) || vm.panelTab == PanelTab.Terminal)
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when {
                            event.isCtrlPressed && event.key == Key.S -> { vm.saveAll(); true }
                            event.isCtrlPressed && event.key == Key.B -> { vm.buildAndRun(false); true }
                            event.isCtrlPressed && event.key == Key.R -> { vm.buildAndRun(true); true }
                            event.isCtrlPressed && event.key == Key.D -> { vm.startDebugging(); true }
                            event.isCtrlPressed && event.key == Key.F -> { showFind = true; true }
                            event.isCtrlPressed && event.key == Key.W -> { vm.closeProject(); true }
                            event.isCtrlPressed && event.isShiftPressed && event.key == Key.P -> { vm.openPalette(); true }
                            event.isCtrlPressed && event.key == Key.P -> { vm.openQuickOpen(); true }
                            event.isCtrlPressed && event.isShiftPressed && event.key == Key.Z -> { vm.toggleZen(); true }
                            event.isCtrlPressed && event.key == Key.T -> { vm.openTerminal(); true }
                            event.key == Key.F12 -> {
                                if (event.isShiftPressed) vm.findReferences() else vm.gotoDefinition()
                                true
                            }
                            event.key == Key.F5 -> { vm.buildAndRun(true); true }
                            event.key == Key.F7 -> { vm.buildAndRun(false); true }
                            event.key == Key.F9 -> { vm.startDebugging(); true }
                            event.key == Key.Escape -> {
                                if (vm.panelExpanded) { vm.togglePanel(); true } else false
                            }
                            else -> false
                        }
                    },
            ) {
                if (!vm.zenMode) {
                    TabStrip(vm) { deleteTabTarget = it }
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                if (!(imeVisible && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520)) {
                    EditorToolbar(
                        vm = vm,
                        onFind = { showFind = true },
                        onGoto = { showGoto = true },
                        onSnippets = { showSnippets = true },
                    )
                }
                CompletionBar(vm, palette)
                }
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val wideEnough = maxWidth >= 840.dp
                    val landscape = maxWidth > maxHeight
                    val showSidePanel = vm.desktopUi && wideEnough && landscape
                    Row(Modifier.fillMaxSize()) {
                    if (showSidePanel) {
                        FileSidePanel(
                            vm,
                            Modifier.width(210.dp).fillMaxHeight(),
                            onNewFile = { newFile = true },
                        )
                        Divider(
                            Modifier.fillMaxHeight().width(1.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                    val tab = vm.activeFile
                    if (tab == null) {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(T("未打开任何文件"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                T("从左上角文件列表打开，或新建一个文件"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { newFile = true }) { Text(T("新建文件")) }
                        }
                    } else {
                        val problems = remember(tab.relative, vm.diagnostics, vm.liveDiagnostics) {
                            val source = if (vm.diagnostics.isNotEmpty()) vm.diagnostics else vm.liveDiagnostics
                            source
                                .filter { it.relativeFile == tab.relative }
                                .associate { it.line to if (it.severity.contains("error")) "error" else "warning" }
                        }
                        CodeEditor(
                            value = tab.value,
                            onValueChange = vm::onEditorValueChange,
                            palette = palette,
                            fontSize = vm.settings.fontSize,
                            showLineNumbers = vm.settings.showLineNumbers,
                            scrollRequest = vm.jumpRequest,
                            scrollLine = vm.jumpLine,
                            problemLines = problems,
                            breakpoints = (vm.breakpoints[tab.relative] ?: emptyList()).toSet(),
                            onGutterClick = { line -> vm.toggleBreakpoint(line) },
                            onZoom = { delta ->
                                val step = if (delta < 0f) 1f else -1f
                                vm.updateSettings(
                                    vm.settings.copy(
                                        fontSize = (vm.settings.fontSize + step).coerceIn(10f, 30f),
                                    ),
                                )
                            },
                            suppressIme = vm.effectiveHideSoftKeyboard,
                            forceSoftIme = vm.settings.keyboardMode == "soft",
                            imeRequest = vm.imeRequest,
                            onShortcut = { action ->
                                when (action) {
                                    "save" -> vm.saveActive()
                                    "build" -> vm.buildAndRun(false)
                                    "run" -> vm.buildAndRun(true)
                                    "debug" -> vm.startDebugging()
                                    "find" -> showFind = true
                                    "undo" -> vm.undo()
                                    "redo" -> vm.redo()
                                    "comment" -> vm.toggleComment()
                                    "duplicate" -> vm.duplicateLine()
                                    "moveUp" -> vm.moveLine(true)
                                    "moveDown" -> vm.moveLine(false)
                                    "rename" -> vm.beginRename()
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            wordWrap = vm.settings.wordWrap,
                        )
                    }
                    }
                    }
                }
                StatusBar(vm)
                if (!vm.zenMode) BottomPanel(vm, palette, panelVisible)
            }
        }
    }

    if (vm.showQuickOpen) {
        QuickOpenDialog(vm) { vm.closeQuickOpen() }
    }
    if (vm.showNavResults) {
        NavResultsDialog(vm) { vm.closeNavResults() }
    }

    deleteTabTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTabTarget = null },
            title = { Text(T("删除文件")) },
            text = { Text(T("确定从磁盘删除 ") + vm.project?.relativePath(target) + T(" ?")) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteFile(target)
                    deleteTabTarget = null
                }) { Text(T("删除")) }
            },
            dismissButton = { TextButton(onClick = { deleteTabTarget = null }) { Text(T("取消")) } },
        )
    }
    if (showFind) {
        FindReplaceDialog(vm) { showFind = false }
    }
    if (newFile) {
        NewFileDialog(
            onDismiss = { newFile = false },
            onCreate = { name ->
                newFile = false
                vm.createNewFile(name)
            },
        )
    }
    if (showGoto) {
        GotoLineDialog(onDismiss = { showGoto = false }) { line ->
            showGoto = false
            vm.gotoLine(line)
        }
    }
    if (showSnippets) {
        SnippetDialog(onDismiss = { showSnippets = false }) { code ->
            showSnippets = false
            vm.insertSnippet(code)
        }
    }
    if (showSearch) {
        ProjectSearchDialog(vm) { showSearch = false }
    }
    if (showSymbols) {
        ProjectSymbolsDialog(vm) { showSymbols = false }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabStrip(vm: IdeViewModel, onDeleteFile: (File) -> Unit) {
    var menuFor by remember { mutableStateOf(-1) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp, max = 48.dp)
            .horizontalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        vm.tabs.forEachIndexed { index, tab ->
            val selected = index == vm.activeTab
            Box(Modifier.onSecondaryClick { menuFor = index }) {
                Row(
                    Modifier
                        .fillMaxHeight()
                        .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                        .hoverBackground(RectangleShape)
                        .combinedClickable(
                            onClick = { vm.selectTab(index) },
                            onLongClick = { menuFor = index },
                        )
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (if (tab.dirty) "● " else "") + tab.file.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = { vm.closeTab(index) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = T("关闭"), modifier = Modifier.size(14.dp))
                    }
                }
                DropdownMenu(expanded = menuFor == index, onDismissRequest = { menuFor = -1 }) {
                    DropdownMenuItem(text = { Text(T("保存全部")) }, onClick = { menuFor = -1; vm.saveAll() })
                    DropdownMenuItem(text = { Text(T("关闭标签")) }, onClick = { menuFor = -1; vm.closeTab(index) })
                    DropdownMenuItem(text = { Text(T("关闭其它标签")) }, onClick = { menuFor = -1; vm.closeOtherTabs(index) })
                    DropdownMenuItem(text = { Text(T("删除文件…")) }, onClick = {
                        menuFor = -1
                        onDeleteFile(tab.file)
                    })
                }
            }
            Divider(Modifier.fillMaxHeight().width(1.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
    }
}

@Composable
private fun StatusBar(vm: IdeViewModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tab = vm.activeFile
        val pos = remember(tab?.value?.selection, tab?.value?.text) {
            if (tab == null) "" else {
                val caret = tab.value.selection.start.coerceIn(0, tab.value.text.length)
                val line = tab.value.text.take(caret).count { it == '\n' } + 1
                val col = caret - tab.value.text.lastIndexOf('\n', caret - 1)
                T("行 ") + line + ", " + T("列 ") + col
            }
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(pos, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val keyboardChip = when {
                vm.effectiveHideSoftKeyboard -> T("⌨ 物理键盘")
                vm.hardwareKeyboard || vm.settings.keyboardMode != "auto" -> T("⌨ 软键盘")
                else -> null
            }
            if (keyboardChip != null) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier.clickable {
                        if (vm.effectiveHideSoftKeyboard) vm.toggleKeyboardMode() else vm.requestSoftKeyboard()
                    },
                ) {
                    Text(
                        keyboardChip,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            if (vm.lspState.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    T(vm.lspState),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    modifier = Modifier.clickable { vm.restartLsp() },
                )
            }
            if (vm.gitRepo && vm.gitBranch.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "⑂ " + vm.gitBranch,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.clickable { vm.selectPanel(PanelTab.Git); vm.expandPanel() },
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            when {
                vm.building -> T("编译中…")
                vm.running -> T("运行中")
                vm.lastBuildSuccess == true -> T("构建成功")
                vm.lastBuildSuccess == false -> T("构建失败")
                else -> T("就绪")
            },
            style = MaterialTheme.typography.bodySmall,
            color = when (vm.lastBuildSuccess) {
                false -> MaterialTheme.colorScheme.error
                true -> Color(0xFF7FDBCA)
                null -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.clickable { vm.selectPanel(PanelTab.Build); vm.expandPanel() },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            vm.project?.options?.standard ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        if (vm.zenMode) {
            Spacer(Modifier.width(6.dp))
            Text(
                T("退出专注"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { vm.toggleZen() },
            )
        }
        Text(
            if (vm.settings.buildProfile == "release") "Release" else "Debug",
            style = MaterialTheme.typography.labelSmall,
            color = if (vm.settings.buildProfile == "release") Color(0xFF7CC6FF) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { vm.toggleBuildProfile() },
        )
    }
}

@Composable
private fun BottomPanel(vm: IdeViewModel, palette: EditorPalette, expanded: Boolean) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp, max = 44.dp).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelTab.entries.forEach { tab ->
                val selected = vm.panelTab == tab
                val label = when (tab) {
                    PanelTab.Build -> T("编译输出")
                    PanelTab.Problems -> {
                        val count = if (vm.diagnostics.isNotEmpty()) vm.diagnostics.size else vm.liveDiagnostics.size
                        T("问题") + if (count > 0) " (" + count + ")" else ""
                    }
                    PanelTab.Console -> T("控制台")
                    PanelTab.Terminal -> T("终端")
                    PanelTab.Git -> "Git"
                    PanelTab.Debug -> T("调试") + when {
                        vm.debugging && vm.debugStopped -> T(" (暂停)")
                        vm.debugging -> T(" (运行)")
                        else -> ""
                    }
                }
                Row(
                    Modifier
                        .fillMaxHeight()
                        .clickable { vm.selectPanel(tab) }
                        .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                        .hoverBackground(RectangleShape)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)),
                        maxLines = 1,
                        softWrap = false,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (vm.panelTab == PanelTab.Problems) {
                TextButton(onClick = { vm.clearDiagnostics() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(T("清空"), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (vm.building) {
                Text(vm.buildStep, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
            }
            IconButton(onClick = { vm.togglePanel() }, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (expanded) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = if (vm.panelExpanded) "收起" else "展开",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (expanded) {
            val density = LocalDensity.current
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            vm.dragPanelHeight(dragAmount / density.density)
                        }
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(46.dp)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(2.dp)),
                )
            }
            Box(Modifier.fillMaxWidth().height(vm.panelHeight.dp)) {
                when (vm.panelTab) {
                    PanelTab.Build -> LogView(vm.buildLog, palette, Modifier.fillMaxSize())
                    PanelTab.Problems -> ProblemList(vm)
                    PanelTab.Console -> ConsoleView(vm, palette)
                    PanelTab.Debug -> DebugView(vm, palette)
                    PanelTab.Terminal -> TerminalView(vm, palette)
                    PanelTab.Git -> GitPanel(vm)
                }
            }
        }
    }
}

@Composable
private fun LogView(text: String, palette: EditorPalette, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(text) {
        scroll.animateScrollTo(scroll.maxValue)
    }
    Box(modifier.background(palette.background)) {
        Text(
            text = text.ifBlank { T("点击右上角的 ✓ 编译，或点击 ▶ 编译并运行。") },
            modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(8.dp),
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = palette.text,
            ),
        )
    }
}

@Composable
private fun ProblemList(vm: IdeViewModel) {
    val diags = if (vm.diagnostics.isNotEmpty()) vm.diagnostics else vm.liveDiagnostics
    if (diags.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (vm.lastBuildSuccess == true) "没有错误或警告 🎉" else "编译或实时检查后，错误与警告会显示在这里。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(diags) { d ->
            val info = remember(d.message, d.line, d.column) {
                DiagnosticHelp.analyze(d.message, d.line, d.column)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.jumpTo(d) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    if (d.severity.contains("error")) Icons.Filled.Close else Icons.Filled.Info,
                    contentDescription = null,
                    tint = if (d.severity.contains("error")) MaterialTheme.colorScheme.error else Color(0xFFFFCB6B),
                    modifier = Modifier.size(15.dp).padding(top = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(info.summary, style = MaterialTheme.typography.bodySmall)
                    if (info.hint.isNotBlank()) {
                        Text(
                            info.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        (if (d.relativeFile.isNotBlank()) d.relativeFile else "链接") + ":" + d.line + ":" + d.column,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (info.fix != null) {
                    TextButton(onClick = { vm.quickFix(d) }) {
                        Text(T("修复"), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleView(vm: IdeViewModel, palette: EditorPalette) {
    val scroll = rememberScrollState()
    LaunchedEffect(vm.console) { scroll.animateScrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Text(
            vm.console.ifBlank { "运行程序后，输出与交互会显示在这里。" },
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(8.dp),
            style = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = palette.text,
            ),
        )
        Row(
            Modifier.fillMaxWidth().padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = vm.consoleInput,
                onValueChange = vm::onConsoleInputChange,
                modifier = Modifier.weight(1f).height(46.dp),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                placeholder = { Text(T("向程序输入…"), style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, keyboardType = KeyboardType.Text),
                keyboardActions = KeyboardActions(onSend = {
                    vm.sendConsoleInput(vm.consoleInput)
                    vm.onConsoleInputChange("")
                }),
            )
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = {
                    vm.sendConsoleInput(vm.consoleInput)
                    vm.onConsoleInputChange("")
                },
                enabled = vm.running,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(T("发送")) }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { vm.clearConsole() }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = T("清空"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ProjectFileDrawer(vm: IdeViewModel, onNewFile: () -> Unit, onNavigate: () -> Unit) {
    val project = vm.project ?: return
    val context = LocalContext.current
    var menuPath by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.cpp"
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (e: Exception) {
                vm.toast("读取文件失败: " + (e.message ?: ""))
                ""
            }
            if (text.isNotEmpty()) vm.importFile(name, text)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(16.dp)) {
            Text(T("项目文件"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(project.dir.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onNewFile, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(T("新建"), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = { vm.go(Screen.BuildOptions) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(T("选项"), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = {
                    launcher.launch(arrayOf("text/*", "application/octet-stream"))
                }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(T("导入"), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = { vm.buildAndRun(false); onNavigate() }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(T("构建"), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        LazyColumn(Modifier.weight(1f)) {
            items(vm.projectTree(), key = { it.absolutePath }) { f ->
                val selected = vm.activeFile?.file?.absolutePath == f.absolutePath
                Box {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.openFile(f)
                                onNavigate()
                            }
                            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FileIcon(f)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            project.relativePath(f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { menuPath = f.absolutePath }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.MoreVert, contentDescription = T("文件操作"), modifier = Modifier.size(16.dp))
                        }
                    }
                    DropdownMenu(
                        expanded = menuPath == f.absolutePath,
                        onDismissRequest = { menuPath = null },
                    ) {
                        DropdownMenuItem(text = {
                            Text(if (vm.isBuildExcluded(f)) "加入构建" else "从构建排除")
                        }, onClick = {
                            menuPath = null
                            vm.toggleBuildExclusion(f)
                        })
                        DropdownMenuItem(text = { Text(T("重命名")) }, onClick = {
                            menuPath = null
                            renameTarget = f
                        })
                        DropdownMenuItem(text = { Text(T("删除")) }, onClick = {
                            menuPath = null
                            deleteTarget = f
                        })
                    }
                }
            }
        }
        vm.activeFile?.let { tab ->
            val outline = remember(tab.relative, tab.value.text) { outlineOf(tab.value.text) }
            if (outline.isNotEmpty()) {
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Text(
                    "函数大纲 · " + outline.size,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
                )
                LazyColumn(Modifier.heightIn(max = 160.dp)) {
                    items(outline, key = { it.second.toString() + it.first }) { entry ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openFile(tab.file)
                                    vm.gotoLine(entry.second)
                                    onNavigate()
                                }
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                entry.first,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(entry.second.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        Column(Modifier.padding(12.dp)) {
            Text(
                "构建产物: build/bin/" + project.options.targetName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                vm.toolchainVersion ?: "工具链未安装",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    renameTarget?.let { target ->
        var name by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(T("重命名文件")) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(T("文件名")) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) vm.renameFile(target, name)
                    renameTarget = null
                }) { Text(T("确定")) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text(T("取消")) } },
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(T("删除文件")) },
            text = { Text("确定删除「${project.relativePath(target)}」吗？") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteFile(target)
                    deleteTarget = null
                }) { Text(T("删除"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(T("取消")) } },
        )
    }
}

@Composable
private fun FileIcon(file: File) {
    val ext = file.extension.lowercase()
    val color = when (ext) {
        "h", "hpp", "hxx" -> Color(0xFF7FDBCA)
        "c" -> Color(0xFFFFCB6B)
        else -> Color(0xFF7CC6FF)
    }
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(5.dp)) {
        Text(
            ext.uppercase().take(3),
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
            color = color,
        )
    }
}

@Composable
private fun NewFileDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("新建文件")) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(T("文件名")) },
                placeholder = { Text(T("例如 util.cpp")) },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onCreate(name) }) { Text(T("创建")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(T("取消")) } },
    )
}

@Composable
private fun FindReplaceDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("查找 / 替换")) },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(T("查找")) }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = replacement, onValueChange = { replacement = it }, label = { Text(T("替换为")) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (query.isNotEmpty()) vm.findNext(query)
            }) { Text(T("下一个")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { if (query.isNotEmpty()) vm.replaceAll(query, replacement) }) { Text(T("全部替换")) }
                TextButton(onClick = onDismiss) { Text(T("关闭")) }
            }
        },
    )
}

@Composable
private fun GotoLineDialog(onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("转到行")) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { v -> value = v.filter { it.isDigit() } },
                label = { Text(T("行号")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = { value.toIntOrNull()?.let(onGo) ?: onDismiss() }) { Text(T("跳转")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(T("取消")) } },
    )
}

private data class SnippetItem(val title: String, val code: String)

private val snippetItems = listOf(
    SnippetItem("for 循环", "for (int i = 0; i < n; ++i) {\n    \n}"),
    SnippetItem("范围 for 循环", "for (const auto &item : items) {\n    std::cout << item << std::endl;\n}"),
    SnippetItem("while 循环", "while (condition) {\n    \n}"),
    SnippetItem("if / else", "if (condition) {\n    \n} else {\n    \n}"),
    SnippetItem("switch 分支", "switch (value) {\ncase 0:\n    break;\ndefault:\n    break;\n}"),
    SnippetItem("函数定义", "int function_name(int arg) {\n    return arg;\n}"),
    SnippetItem("类定义", "class MyClass {\npublic:\n    MyClass() = default;\nprivate:\n    int value_ = 0;\n};"),
    SnippetItem("主函数", "int main() {\n    std::cout << \"Hello\" << std::endl;\n    return 0;\n}"),
    SnippetItem("输出一行", "std::cout <<  << std::endl;"),
    SnippetItem("读取输入", "std::cin >> value;"),
    SnippetItem("vector 定义", "std::vector<int> values = {1, 2, 3};"),
    SnippetItem("文件读写", "std::ifstream in(\"input.txt\");\nstd::string line;\nwhile (std::getline(in, line)) {\n    std::cout << line << std::endl;\n}"),
)

@Composable
private fun SnippetDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("插入代码片段")) },
        text = {
            LazyColumn(Modifier.height(360.dp)) {
                items(snippetItems) { item ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(item.code) }
                            .padding(vertical = 10.dp),
                    ) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            item.code.lineSequence().first(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

/** Very small heuristic outline: top-level looking function/method definitions. */
private fun outlineOf(text: String): List<Pair<String, Int>> {
    val result = mutableListOf<Pair<String, Int>>()
    val keywordBlacklist = setOf("if", "for", "while", "switch", "catch", "return", "else", "do")
    val re = Regex("""^[\t ]*(?:[A-Za-z_][\w:<>,*&\[\]\t ]*[\t ]+)?([A-Za-z_]\w*)[\t ]*\([^;{}]*\)[\t ]*(?:const[\t ]*)?(?:\{|$)""")
    text.lineSequence().forEachIndexed { index, raw ->
        val line = raw.trimEnd()
        val trimmed = line.trimStart()
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
        val m = re.find(line) ?: return@forEachIndexed
        val name = m.groupValues[1]
        if (name in keywordBlacklist) return@forEachIndexed
        result += name to (index + 1)
    }
    return result.distinctBy { it.first to it.second }
}

@Composable
private fun CompactTextButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        modifier = Modifier.heightIn(min = 30.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1, softWrap = false)
    }
}

@Composable
private fun EditorToolbar(
    vm: IdeViewModel,
    onFind: () -> Unit,
    onGoto: () -> Unit,
    onSnippets: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp, max = 48.dp)
            .horizontalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactTextButton(T("撤销")) { vm.undo() }
        CompactTextButton(T("重做")) { vm.redo() }
        CompactTextButton(T("查找")) { onFind() }
        CompactTextButton(T("跳转")) { onGoto() }
        CompactTextButton(T("格式")) { vm.formatCurrentFile() }
        if (vm.project?.isExecutable == true) {
            CompactTextButton(T(if (vm.debugging) "调试中" else "调试")) {
                if (vm.debugging) vm.selectPanel(PanelTab.Debug) else vm.startDebugging()
            }
        }
    }
}

@Composable
private fun CompletionBar(vm: IdeViewModel, palette: EditorPalette) {
    if (vm.completionItems.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        vm.completionItems.forEach { item ->
            val color = when (item.kind) {
                CompletionKind.Member -> Color(0xFF7FDBCA)
                CompletionKind.Std -> Color(0xFF7CC6FF)
                CompletionKind.Type -> Color(0xFFFFCB6B)
                CompletionKind.Project -> Color(0xFFA8D08D)
                CompletionKind.Semantic -> Color(0xFFFFB86C)
                else -> Color(0xFFC792EA)
            }
            Surface(
                color = color.copy(alpha = 0.14f),
                shape = RoundedCornerShape(7.dp),
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .hoverBackground(RoundedCornerShape(7.dp))
                    .clickable { vm.applyCompletion(item) },
            ) {
                Text(
                    item.label,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = color,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    maxLines = 1,
                )
            }
        }
        IconButton(onClick = { vm.dismissCompletions() }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Filled.Close, contentDescription = T("关闭补全"), modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun ProjectSearchDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(vm.searchQuery) }
    var replacement by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(vm.searchCaseSensitive) }
    var regex by remember { mutableStateOf(vm.searchRegex) }

    LaunchedEffect(query, caseSensitive, regex) {
        if (query.isNotEmpty()) {
            kotlinx.coroutines.delay(250)
            vm.runProjectSearch(query, caseSensitive, regex)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("工程搜索")) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(T("搜索内容")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                    Text(T("区分大小写"), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp))
                    Checkbox(checked = regex, onCheckedChange = { regex = it })
                    Text(T("正则表达式"), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    label = { Text(T("替换为")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (vm.searchRunning) "搜索中…" else vm.searchHits.size.toString() + " 处匹配",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        if (query.isNotEmpty()) vm.replaceAllInProject(query, replacement, caseSensitive, regex)
                    }) { Text(T("全部替换")) }
                }
                if (vm.searchRunning) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                LazyColumn(Modifier.height(280.dp)) {
                    items(vm.searchHits, key = { it.relative + ":" + it.line + ":" + it.column }) { hit ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openSearchHit(hit)
                                    onDismiss()
                                }
                                .padding(vertical = 6.dp),
                        ) {
                            Column {
                                Text(
                                    hit.relative + ":" + hit.line + ":" + hit.column,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    hit.text,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

@Composable
private fun ProjectSymbolsDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    val symbols = remember(vm.project) { vm.projectSymbols() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("项目符号 · " + symbols.size) },
        text = {
            if (symbols.isEmpty()) {
                Text(T("没有找到类或函数定义"), style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.fillMaxHeight(0.6f)) {
                    items(symbols, key = { it.relative + ":" + it.line + ":" + it.name }) { entry: SymbolEntry ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.openFile(entry.file)
                                    vm.gotoLine(entry.line)
                                    onDismiss()
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (entry.kind == "fn") "ƒ" else "C",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (entry.kind == "fn") Color(0xFF7CC6FF) else Color(0xFFFFCB6B),
                                modifier = Modifier.width(18.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    entry.relative + ":" + entry.line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebugView(vm: IdeViewModel, palette: EditorPalette) {
    var watchExpr by remember { mutableStateOf("") }
    var condTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                vm.debugStatus.ifBlank { T("点击行号栏设置断点,然后点工具栏「调试」") },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CompactTextButton(T("继续")) { vm.debugContinue() }
            CompactTextButton(T("跳过")) { vm.debugStepOver() }
            CompactTextButton(T("进入")) { vm.debugStepInto() }
            CompactTextButton(T("跳出")) { vm.debugStepOut() }
            CompactTextButton(T("停止")) { vm.debugStop() }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = watchExpr,
                onValueChange = { watchExpr = it },
                placeholder = { Text(T("监视表达式，例如 total 或 argv[0]"), style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                if (watchExpr.isNotBlank()) vm.debugEvaluate(watchExpr.trim())
            }) { Text(T("求值"), style = MaterialTheme.typography.bodySmall) }
        }
        if (vm.breakpoints.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(T("断点"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                vm.breakpoints.forEach { (rel, lines) ->
                    lines.forEach { line ->
                        val condition = vm.conditionFor(rel, line)
                        Surface(
                            color = Color(0x33FF5370),
                            shape = RoundedCornerShape(5.dp),
                            modifier = Modifier.combinedClickable(
                                onClick = { vm.removeBreakpoint(rel, line) },
                                onLongClick = { condTarget = rel to line },
                            ),
                        ) {
                            Text(
                                rel.substringAfterLast('/') + ":" + line +
                                    (if (condition.isBlank()) "" else " ⚡") + "  ✕",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFFFF8A9B),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.weight(0.42f).fillMaxHeight()) {
                Text(T("调用栈"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(6.dp))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    vm.debugFrames.forEach { frame ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.jumpToFrame(frame) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Column {
                                Text(frame.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (frame.file.substringAfterLast('/')) + ":" + frame.line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)))
            Column(Modifier.weight(0.58f).fillMaxHeight()) {
                Text(T("变量"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(6.dp))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    vm.debugVariables.forEach { (scope, vars) ->
                        Text(
                            if (scope == "watch") "监视" else scope,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        vars.forEach { v ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
                                Text(v.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(
                                    v.value,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFFFFCB6B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            val outputScroll = rememberScrollState()
            LaunchedEffect(vm.debugOutput) { outputScroll.animateScrollTo(outputScroll.maxValue) }
            Text(
                vm.debugOutput.takeLast(2000).ifBlank { T("调试输出会显示在这里") },
                modifier = Modifier.fillMaxSize().verticalScroll(outputScroll).padding(6.dp),
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = palette.text,
                ),
            )
        }
    }
    condTarget?.let { (rel, line) ->
        var condition by remember(rel, line) { mutableStateOf(vm.conditionFor(rel, line)) }
        AlertDialog(
            onDismissRequest = { condTarget = null },
            title = { Text("断点条件 " + rel.substringAfterLast('/') + ":" + line) },
            text = {
                Column {
                    OutlinedTextField(
                        value = condition,
                        onValueChange = { condition = it },
                        placeholder = { Text(T("例如 total > 10 或 argc == 3")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        T("留空表示无条件；条件由 lldb 在命中点求值。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setBreakpointCondition(rel, line, condition.trim())
                    condTarget = null
                }) { Text(T("保存")) }
            },
            dismissButton = { TextButton(onClick = { condTarget = null }) { Text(T("取消")) } },
        )
    }
}



@Composable
private fun TerminalView(vm: IdeViewModel, palette: EditorPalette) {
    val scroll = rememberScrollState()
    LaunchedEffect(vm.terminalLines.size) { scroll.animateScrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                T("终端 · 工程目录"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (vm.terminalRunning) {
                TextButton(onClick = { vm.stopTerminal() }) { Text(T("停止"), style = MaterialTheme.typography.bodySmall) }
            }
            TextButton(onClick = { vm.clearTerminal() }) { Text(T("清空"), style = MaterialTheme.typography.bodySmall) }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(horizontal = 10.dp),
        ) {
            Text(
                vm.terminalLines.joinToString("").ifBlank { "PTY 会话：输入命令后按回车执行（支持 cd、环境变量与交互式提示）" },
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = palette.text,
                ),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = vm.terminalInput,
                onValueChange = vm::updateTerminalInput,
                placeholder = { Text(T("命令…"), style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.weight(1f).onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.Enter -> { vm.runTerminalCommand(); true }
                            Key.DirectionUp -> { vm.terminalHistoryPrev(); true }
                            Key.DirectionDown -> { vm.terminalHistoryNext(); true }
                            else -> false
                        }
                    } else false
                },
            )
            TextButton(onClick = { vm.runTerminalCommand() }, enabled = !vm.terminalRunning) {
                Text(if (vm.terminalRunning) "运行中" else "运行", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun QuickOpenDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    val matches = remember(vm.quickOpenQuery, vm.project) { vm.quickOpenMatches() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("快速打开文件")) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).imePadding()) {
                OutlinedTextField(
                    value = vm.quickOpenQuery,
                    onValueChange = vm::updateQuickOpenQuery,
                    placeholder = { Text(T("输入文件名片段…")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(matches, key = { it.absolutePath }) { file ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .hoverBackground(RoundedCornerShape(4.dp))
                                .clickable { vm.openFile(file); onDismiss() }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                vm.project?.relativePath(file) ?: file.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

@Composable
private fun NavResultsDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(vm.navTitle) },
        text = {
            LazyColumn(Modifier.fillMaxHeight(0.6f)) {
                items(vm.navResults) { hit ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .hoverBackground(RoundedCornerShape(4.dp))
                            .clickable { vm.openNavHit(hit) }
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                    ) {
                        Column {
                            Text(
                                hit.relative + ":" + hit.line,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                hit.preview,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

@Composable
private fun GitPanel(vm: IdeViewModel) {
    var commitOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    !vm.gitAvailable -> "未安装 git(重装工具链后会包含)"
                    !vm.gitRepo -> "尚未初始化 Git 仓库"
                    else -> "分支 " + vm.gitBranch.ifBlank { "(空)" } + " · " + vm.gitEntries.size + " 个变更"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { vm.gitRefresh() }) { Text(T("刷新"), style = MaterialTheme.typography.bodySmall) }
            if (!vm.gitRepo) {
                TextButton(onClick = { vm.gitInit() }, enabled = vm.gitAvailable) {
                    Text(T("初始化"), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                TextButton(onClick = { vm.gitStageAll() }) { Text(T("暂存全部"), style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { vm.gitShowLog() }) { Text(T("历史"), style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { commitOpen = true }) { Text(T("提交"), style = MaterialTheme.typography.bodySmall) }
            }
        }
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        if (!vm.gitRepo) {
            Text(
                T("在工程目录运行 git init 后，这里会显示改动文件、暂存与提交。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        } else if (vm.gitEntries.isEmpty()) {
            Text(
                T("工作区干净"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(vm.gitEntries, key = { it.path }) { entry ->
                    val color = when {
                        entry.status.startsWith("A") -> Color(0xFFA8D08D)
                        entry.status == "??" -> Color(0xFFFFCB6B)
                        entry.status.startsWith("D") -> Color(0xFFFF8A9B)
                        else -> Color(0xFF7CC6FF)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .hoverBackground(RectangleShape)
                            .clickable { vm.gitShowDiff(entry.path) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.status.padEnd(2),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = color,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            entry.path,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (commitOpen) {
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { commitOpen = false },
            title = { Text(T("提交更改")) },
            text = {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    placeholder = { Text(T("提交说明")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.gitCommit(message.trim())
                    commitOpen = false
                }, enabled = message.isNotBlank()) { Text(T("提交")) }
            },
            dismissButton = { TextButton(onClick = { commitOpen = false }) { Text(T("取消")) } },
        )
    }

    if (vm.showGitLog) {
        AlertDialog(
            onDismissRequest = { vm.closeGitLog() },
            title = { Text(T("提交历史")) },
            text = {
                Box(Modifier.height(360.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(
                        vm.gitLogText,
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        ),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.closeGitLog() }) { Text(T("关闭")) } },
        )
    }

    if (vm.showGitDiff) {
        AlertDialog(
            onDismissRequest = { vm.closeGitDiff() },
            title = { Text(T("差异")) },
            text = {
                Box(Modifier.height(380.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(
                        vm.gitDiffText,
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                        ),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.closeGitDiff() }) { Text(T("关闭")) } },
        )
    }
}

@Composable
private fun TasksDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("任务列表 (" + vm.taskItems.size + ")") },
        text = {
            if (vm.taskItems.isEmpty()) {
                Text(T("没有 TODO / FIXME / HACK / XXX 标记"), style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.height(380.dp)) {
                    items(vm.taskItems) { task ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .hoverBackground(RoundedCornerShape(4.dp))
                                .clickable {
                                    val project = vm.project
                                    if (project != null) {
                                        vm.openNavHit(
                                            com.cppcraft.studio.engine.SymbolSearch.Hit(
                                                File(project.dir, task.relative),
                                                task.relative,
                                                task.line,
                                                0,
                                                task.text,
                                            ),
                                        )
                                    }
                                    onDismiss()
                                }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                task.kind,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (task.kind) {
                                    "FIXME" -> Color(0xFFFF8A9B)
                                    "HACK", "XXX" -> Color(0xFFFFCB6B)
                                    else -> Color(0xFF7CC6FF)
                                },
                                modifier = Modifier.width(52.dp),
                            )
                            Column {
                                Text(
                                    task.relative + ":" + task.line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    task.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}

@Composable
private fun PaletteDialog(vm: IdeViewModel, onDismiss: () -> Unit) {
    val actions = remember(vm.paletteQuery) { vm.filteredPaletteActions() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T("命令面板")) },
        text = {
            Column(Modifier.height(420.dp)) {
                OutlinedTextField(
                    value = vm.paletteQuery,
                    onValueChange = vm::updatePaletteQuery,
                    placeholder = { Text(T("输入命令，如 编译 / git / 终端")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                actions.firstOrNull()?.let { vm.runPaletteAction(it) }
                                true
                            } else false
                        },
                )
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(actions) { action ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .hoverBackground(RoundedCornerShape(4.dp))
                                .clickable { vm.runPaletteAction(action) }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(action.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (action.shortcut.isNotBlank()) {
                                Text(
                                    action.shortcut,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(T("关闭")) } },
    )
}
