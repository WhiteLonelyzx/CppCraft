package com.cppcraft.studio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cppcraft.studio.IdeViewModel
import com.cppcraft.studio.Screen
import com.cppcraft.studio.engine.ToolchainManifest
import com.cppcraft.studio.i18n.T

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(vm: IdeViewModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(T("开源许可与致谢")) },
                navigationIcon = {
                    IconButton(onClick = { vm.go(Screen.Settings) }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = T("返回"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(T("C++ 工坊"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(T("版本 2.5.1"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Text(
                "一个完全运行在 Android 设备上的 C++ 集成开发环境：内置 LLVM/Clang " +
                    ToolchainManifest.CLANG_VERSION + " 编译器、libc++ 标准库与 Android NDK 头文件，" +
                    "支持多文件工程、语法高亮、诊断跳转、交互式运行与完整的编译选项配置。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(20.dp))
            Text(T("工具链从哪里来"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            val packages = vm.toolchain.packages
            val downloadMb = packages.sumOf { it.size } / 1048576.0
            Text(
                "设备 ABI：" + vm.toolchain.abi + " · 共 " + packages.size + " 个包 · 下载约 " +
                    String.format(java.util.Locale.US, "%.0f", downloadMb) + " MB · 安装后约 600 MB",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "下载服务器（按顺序自动尝试）：\n" +
                    "· 清华大学 TUNA 镜像 mirrors.tuna.tsinghua.edu.cn/termux\n" +
                    "· 中科大镜像 mirrors.ustc.edu.cn/termux\n" +
                    "· 北外镜像 mirrors.bfsu.edu.cn/termux\n" +
                    "· 官方源 packages.termux.dev/apt/termux-main",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "开源项目：这些二进制由 Termux 社区用 Android NDK 从上游源码构建并发布，" +
                    "不是本项目自行编译的：\n" +
                    "· Termux packages — github.com/termux/termux-packages\n" +
                    "· LLVM / Clang / LLD / clangd / LLDB — llvm.org\n" +
                    "· libc++ / compiler-rt — llvm.org\n" +
                    "· Git — git-scm.com\n" +
                    "· Python（LLDB 依赖）— python.org\n" +
                    "每个包的 SHA-256 与 Termux APT 索引一致，下载后校验再解包。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "如需完全离线安装，可把这套工具链直接打进 APK（体积 +约 112 MB）；" +
                    "当前采用按需下载以控制安装包体积。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "包清单：" + packages.joinToString("、") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Text(T("第三方组件"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            LicenseItem(T("LLVM / Clang ") + ToolchainManifest.CLANG_VERSION, "Apache License 2.0 WITH LLVM-exception")
            LicenseItem(T("LLVM libc++ / libc++abi / compiler-rt"), "Apache License 2.0 WITH LLVM-exception / MIT")
            LicenseItem(T("LLD 链接器"), "Apache License 2.0 WITH LLVM-exception")
            LicenseItem(T("Android NDK sysroot 头文件"), "Apache License 2.0")
            LicenseItem(T("Termux 工具链打包"), "GPL-3.0 构建脚本；二进制按各自上游许可证分发")
            LicenseItem(T("XZ for Java (org.tukaani)"), "Public Domain / 0BSD")
            LicenseItem(T("Jetpack Compose / AndroidX"), "Apache License 2.0")
            Spacer(Modifier.height(20.dp))
            Text(
                "编译器二进制由 Termux 社区构建并公开发布，本项目仅做下载、校验与本地安装。" +
                    "如需完整许可证文本，请访问 https://llvm.org/LICENSE.txt 与各组件主页。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LicenseItem(name: String, license: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
