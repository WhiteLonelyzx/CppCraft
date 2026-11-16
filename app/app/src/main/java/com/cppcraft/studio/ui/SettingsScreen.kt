package com.cppcraft.studio.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.i18n.T
import com.cppcraft.studio.Screen
import com.cppcraft.studio.engine.ToolchainManifest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: IdeViewModel) {
    var showUninstall by remember { mutableStateOf(false) }
    val s = vm.settings

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(T("设置")) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (vm.project != null) vm.go(Screen.Workspace) else vm.go(Screen.Projects)
                    }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = T("返回"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(T("编辑器"))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(T("语言"), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("system" to "跟随系统", "zh" to "中文", "en" to "English").forEach { (mode, label) ->
                        FilterChip(
                            selected = s.language == mode,
                            onClick = { vm.updateSettings(s.copy(language = mode)) },
                            label = { Text(T(label), style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
            }
            SettingSwitch(T("保存时格式化"), s.formatOnSave) {
                vm.updateSettings(s.copy(formatOnSave = it))
            }
            SettingSwitch(T("编辑后自动保存"), s.autoSave) {
                vm.updateSettings(s.copy(autoSave = it))
            }
            SettingSwitch(T("自动换行"), s.wordWrap) {
                vm.updateSettings(s.copy(wordWrap = it))
            }
            SettingSwitch(T("显示行号"), s.showLineNumbers) { vm.updateSettings(s.copy(showLineNumbers = it)) }
            SettingSwitch(T("自动缩进"), s.autoIndent) { vm.updateSettings(s.copy(autoIndent = it)) }
            SettingSwitch(T("自动补全括号"), s.autoCloseBrackets) { vm.updateSettings(s.copy(autoCloseBrackets = it)) }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(T("界面主题"), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("dark" to T("深色"), "light" to T("浅色"), "system" to T("跟随系统")).forEach { (mode, label) ->
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = {
                                vm.updateSettings(s.copy(themeMode = mode, darkTheme = mode != "light"))
                            },
                            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
            }
            SettingSwitch(T("自动修正中文标点(输入时与编译前)"), s.autoFixPunctuation) {
                vm.updateSettings(s.copy(autoFixPunctuation = it))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(T("键盘模式"), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "auto" to T("自动"),
                        "soft" to T("软键盘"),
                        "hardware" to T("物理键盘"),
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = s.keyboardMode == mode,
                            onClick = { vm.updateSettings(s.copy(keyboardMode = mode)) },
                            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
                Text(
                    T("自动：有物理键盘时隐藏软键盘；软键盘模式始终允许弹出。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingSwitch(T("连接物理键盘时隐藏软键盘"), s.hideSoftKeyboardWithHardware) {
                vm.updateSettings(s.copy(hideSoftKeyboardWithHardware = it))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(T("桌面模式(鼠标/触控板优化)"), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("auto" to T("自动"), "on" to T("始终"), "off" to T("关闭")).forEach { (mode, label) ->
                        FilterChip(
                            selected = s.desktopMode == mode,
                            onClick = { vm.updateSettings(s.copy(desktopMode = mode)) },
                            label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
                Text(
                    T("自动：检测到鼠标或触控板时显示文件侧栏，并启用悬停与右键菜单。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingSwitch(T("终端以 root 运行(需要 su 授权)"), s.terminalRoot) {
                vm.setTerminalRoot(it)
            }
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        !vm.rootChecked -> "root 状态:未检测"
                        vm.rootAvailable -> "root 状态:可用(uid=0)"
                        else -> "root 状态:不可用"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.detectRoot() }) { Text(T("检测 root")) }
            }
            SettingSwitch(T("实时语法检查(编辑后自动保存并检查)"), s.liveSyntaxCheck) {
                vm.updateSettings(s.copy(liveSyntaxCheck = it))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(T("clang-format 风格"), style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("LLVM", "Google", "Chromium", "Mozilla", "WebKit").forEach { style ->
                        FilterChip(
                            selected = s.formatStyle == style,
                            onClick = { vm.updateSettings(s.copy(formatStyle = style)) },
                            label = { Text(style, style = MaterialTheme.typography.bodySmall) },
                        )
                    }
                }
            }

            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(T("字号"), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Text("${s.fontSize.toInt()} sp", style = MaterialTheme.typography.bodyMedium)
                }
                Slider(
                    value = s.fontSize,
                    onValueChange = { vm.updateSettings(s.copy(fontSize = it)) },
                    valueRange = 10f..26f,
                    steps = 15,
                )
            }

            SectionHeader(T("AI 助手"))
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(
                    if (vm.aiConfig.apiKey.isBlank()) T("尚未配置 API Key") else T("已配置") + " · " + vm.aiConfig.model,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.openAi(); vm.openAiSettings() }) { Text(T("配置 AI")) }
                    TextButton(onClick = { vm.openAi() }) { Text(T("打开 AI 助手")) }
                }
            }
            SectionHeader(T("工具链"))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    KeyValueRow(T("编译器"), vm.toolchainVersion ?: "未安装")
                    KeyValueRow(T("版本"), ToolchainManifest.CLANG_VERSION)
                    KeyValueRow(T("ABI"), vm.toolchain.abi)
                    KeyValueRow(T("C++ 标准库"), "libc++ (shared)")
                    KeyValueRow(T("磁盘占用"), "约 700 MB")
                }
            }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                TextButton(onClick = { vm.go(Screen.Toolchain) }) { Text(T("重新安装 / 检查")) }
                TextButton(onClick = { showUninstall = true }) {
                    Text(T("卸载工具链"), color = MaterialTheme.colorScheme.error)
                }
            }

            SectionHeader(T("关于"))
            Column(Modifier.padding(horizontal = 16.dp)) {
                TextButton(onClick = { vm.go(Screen.About) }) { Text(T("开源许可与致谢")) }
                Text(
                    T("C++ 工坊 2.5.1 · 面向 Android 的 C++ 集成开发环境"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showUninstall) {
        AlertDialog(
            onDismissRequest = { showUninstall = false },
            title = { Text(T("卸载工具链")) },
            text = { Text(T("将删除约 700MB 的编译器和标准库。项目文件不受影响，但需要重新下载后才能编译。")) },
            confirmButton = {
                TextButton(onClick = {
                    showUninstall = false
                    vm.removeToolchain()
                    vm.go(Screen.Toolchain)
                }) { Text(T("卸载"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showUninstall = false }) { Text(T("取消")) } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
