package com.cppcraft.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.Screen
import com.cppcraft.studio.data.AiConfig
import com.cppcraft.studio.i18n.T

@Composable
fun AiScreen(vm: IdeViewModel) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.IconButton(
                onClick = { vm.go(if (vm.project != null) Screen.Workspace else Screen.Projects) },
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = T("返回"), tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    T("AI 助手"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    if (vm.aiConfig.apiKey.isBlank()) T("尚未配置 API Key") else vm.aiConfig.model,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (vm.aiCanUndo) {
                TextButton(onClick = { vm.undoAiChanges() }) { Text(T("撤销 AI 修改"), style = MaterialTheme.typography.labelSmall) }
            }
            TextButton(onClick = { vm.openAiSettings() }) { Text(T("设置"), style = MaterialTheme.typography.bodySmall) }
            TextButton(onClick = { vm.clearAiChat() }) { Text(T("清空"), style = MaterialTheme.typography.bodySmall) }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(vm.aiItems.size, vm.aiSending) {
            if (vm.aiItems.isNotEmpty()) listState.animateScrollToItem(vm.aiItems.size)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.aiItems.isEmpty()) {
                item { AiWelcome(vm) }
            }
            items(vm.aiItems) { item -> AiBubble(item) }
            if (vm.aiSending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(T("AI 正在思考…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (vm.aiError.isNotBlank()) {
            Text(
                vm.aiError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = vm.aiInput,
                onValueChange = vm::updateAiInput,
                placeholder = { Text(T("描述你想让 AI 做什么，例如：修复所有编译错误")) },
                modifier = Modifier.weight(1f),
                maxLines = 4,
            )
            Spacer(Modifier.width(8.dp))
            if (vm.aiSending) {
                TextButton(onClick = { vm.stopAi() }) { Text(T("停止")) }
            } else {
                TextButton(onClick = { vm.aiSend() }) { Text(T("发送")) }
            }
        }
    }
    if (vm.aiSettingsOpen) AiSettingsDialog(vm)
}

@Composable
private fun AiWelcome(vm: IdeViewModel) {
    Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(T("AI 可以读写你的工程、运行构建，甚至新建项目并写代码。"), style = MaterialTheme.typography.bodyMedium)
        Text(
            T("示例：读一下 src/main.cpp，指出问题并修复；或者创建一个贪吃蛇项目并编译通过。"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(T("快捷指令"), style = MaterialTheme.typography.labelMedium)
        listOf(
            "解释当前文件并给出改进建议",
            "修复所有编译错误",
            "新建一个猜数字游戏项目并编译",
            "给工程加一个计算斐波那契的函数",
        ).map { T(it) }.forEach { prompt ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { vm.aiSend(prompt) }) {
                    Text(prompt, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (vm.aiConfig.apiKey.isBlank()) {
            Text(
                T("还没有填写 API Key：点右上角「设置」，填入 OpenAI / DeepSeek / Kimi 等兼容接口的密钥。"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

@Composable
private fun AiBubble(item: IdeViewModel.AiChatItem) {
    val isUser = item.role == "user"
    val isTool = item.role == "tool" || item.role == "toolresult"
    val isError = item.role == "error"
    val bg = when {
        isUser -> MaterialTheme.colorScheme.primaryContainer
        isError -> MaterialTheme.colorScheme.errorContainer
        isTool -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = bg,
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f),
        ) {
            Column(Modifier.padding(10.dp)) {
                if (item.toolName != null) {
                    Text(
                        "⚙ " + item.toolName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Text(
                    item.text,
                    style = if (isTool) {
                        androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                )
            }
        }
    }
}

@Composable
private fun AiSettingsDialog(vm: IdeViewModel) {
    var key by remember { mutableStateOf(vm.aiConfig.apiKey) }
    var baseUrl by remember { mutableStateOf(vm.aiConfig.baseUrl) }
    var model by remember { mutableStateOf(vm.aiConfig.model) }
    var autoApply by remember { mutableStateOf(vm.aiConfig.autoApply) }
    AlertDialog(
        onDismissRequest = { vm.closeAiSettings() },
        title = { Text(T("AI 设置")) },
        text = {
            Column(Modifier.fillMaxHeight(0.7f).verticalScroll(rememberScrollState())) {
                Text(T("兼容 OpenAI 协议的服务都可以"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(T("常用服务"), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
                        Triple("Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
                        Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
                    ).forEach { (name, url, m) ->
                        TextButton(onClick = { baseUrl = url; model = m }) {
                            Text(name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text(T("本地模型(Ollama)填 http://<电脑IP>:11434/v1"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(T("自动应用 AI 的修改"), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoApply, onCheckedChange = { autoApply = it })
                }
                Text(
                    T("API Key 保存在本机应用私有目录；请勿在共享设备上保存密钥。"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.updateAiConfig(AiConfig(key.trim(), baseUrl.trim(), model.trim(), autoApply))
                vm.closeAiSettings()
            }) { Text(T("保存")) }
        },
        dismissButton = { TextButton(onClick = { vm.closeAiSettings() }) { Text(T("取消")) } },
    )
}
