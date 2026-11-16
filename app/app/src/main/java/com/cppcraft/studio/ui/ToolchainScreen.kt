package com.cppcraft.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.Screen
import com.cppcraft.studio.engine.ToolchainManifest
import com.cppcraft.studio.i18n.T

private val mirrorNames = listOf("清华", "中科大", "北外", "官方")

@Composable
fun ToolchainScreen(vm: IdeViewModel) {
    val installed = vm.toolchain.isInstalled()
    val supported = vm.toolchain.isSupported
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        BoxedIcon()
        Spacer(Modifier.height(16.dp))
        Text(
            if (installed) "工具链已就绪" else "准备 C++ 编译器",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (installed) "本机 Clang " + ToolchainManifest.CLANG_VERSION + " / " + vm.toolchain.abi
            else "首次使用需要下载 LLVM/Clang 编译器、C++ 标准库和 Android 头文件（约 " +
                (vm.toolchain.downloadBytes() / 1024 / 1024) + " MB）。安装完成后即可离线编译。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )

        Spacer(Modifier.height(20.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                KeyValueRow(T("设备 ABI"), vm.toolchain.abi)
                KeyValueRow(T("目标平台"), vm.toolchain.targetTriple())
                KeyValueRow(T("可用存储"), vm.toolchain.freeSpaceMb().toString() + " MB")
                if (vm.toolchainVersion != null) KeyValueRow(T("已安装"), vm.toolchainVersion ?: "")
                if (installed) KeyValueRow(T("安装位置"), "应用私有目录 /toolchain/usr")
                if (!supported) {
                    Text(
                        "当前 ABI（${vm.toolchain.abi}）暂无可用的预编译工具链，仅支持 arm64-v8a / x86_64 设备。",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!installed) {
            Text(T("下载镜像"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                mirrorNames.forEachIndexed { index, label ->
                    FilterChip(
                        selected = vm.settings.mirrorIndex == index,
                        onClick = { vm.updateSettings(vm.settings.copy(mirrorIndex = index)) },
                        label = { Text(label) },
                        enabled = !vm.installing,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (vm.installing) {
            LinearProgressIndicator(
                progress = { vm.installProgress },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(vm.installMessage, style = MaterialTheme.typography.bodySmall)
            }
        }

        vm.installError?.let { err ->
            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "安装失败：${err}\n\n可以切换镜像后重试；若网络受限，请使用可访问的 Wi-Fi 或热点。",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        if (!installed) {
            Button(
                onClick = { vm.installToolchain() },
                enabled = !vm.installing && supported,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(if (vm.installing) "正在安装…" else "开始安装工具链")
            }
        } else {
            Button(
                onClick = { vm.go(Screen.Projects) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(T("开始写代码")) }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { vm.go(Screen.Settings) }) { Text(T("工具链与设置")) }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "工具链来自 Termux 社区维护的 LLVM/Clang ${ToolchainManifest.CLANG_VERSION} 构建（Apache-2.0 WITH LLVM-exception、MIT 等开源许可）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun BoxedIcon() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Icon(
            Icons.Filled.Build,
            contentDescription = null,
            modifier = Modifier.padding(18.dp).size(36.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}
