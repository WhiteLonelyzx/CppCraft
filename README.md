## 下载

两个下载源，任选其一：

- **GitHub**：https://github.com/WhiteLonelyzx/CppCraft/releases
- **备用（自建）**：https://lonixbox.xyz/mods/root/cppcraft/

> 两处内容一致；GitHub 打不开时走备用。

# C++ 工坊 (CppCraft)

一个**完整运行在 Android 设备上**的 C++ 集成开发环境。第一次启动时自动下载并安装
LLVM/Clang 21.1.8 工具链（含 libc++、LLD 链接器与 Android NDK 24 头文件），
之后即可**离线**编写、编译、链接、运行 C++ 程序。

> 相当于把 Dev-C++ 的核心工作流搬到了手机上：工程管理 + 语法高亮编辑器 +
> 编译器诊断 + 交互式运行控制台 + 完整编译选项。


## 界面

| 工具链安装 | 工程列表 |
| --- | --- |
| ![工具链](docs/screenshots/01-toolchain-setup.png) | ![工程](docs/screenshots/02-projects.png) |

| 编辑器（语法高亮 / 行号 / 错误标记） | 编译日志 |
| --- | --- |
| ![编辑器](docs/screenshots/03-editor-highlight.png) | ![编译日志](docs/screenshots/04-build-log.png) |

| 诊断列表（点击跳转） | 交互式控制台 |
| --- | --- |
| ![诊断](docs/screenshots/05-diagnostics.png) | ![控制台](docs/screenshots/06-console-run.png) |

| 设置 | 编译选项 |
| --- | --- |
| ![设置](docs/screenshots/07-settings.png) | ![编译选项](docs/screenshots/08-build-options.png) |

| 工程文件抽屉（含函数大纲） |
| --- |
| ![文件抽屉](docs/screenshots/10-file-drawer.png) |

---

## 文档

- [插件与自我增强](docs/PLUGINS.md)
- [UI 验证工具 tools/uicapture.ps1](tools/uicapture.ps1)

- [功能清单](docs/FEATURES.md):逐项功能、状态与实现方式(对标 Dev-C++)
- [架构与实现](docs/ARCHITECTURE.md):模块划分、工具链重定位、构建/运行流水线、设计决策与扩展点

## 功能

### 工程管理
- 多文件工程（递归收集 .cpp/.cc/.cxx/.c），工程配置保存在 `.cppcraft/project.json`
- 5 个内置模板：Hello World、表达式计算器、猜数字、多文件工程（继承/多态）、错误演示
- 新建 / 重命名 / 删除工程；新建、重命名、删除、导入源文件
- 构建产物隔离在 `build/`，支持增量构建（源文件时间戳 + 编译参数指纹）

### 编辑器
- C/C++ 语法高亮（关键字、类型、字符串、字符、注释、预处理指令、数字、函数调用）
- 行号栏 + 错误/警告标记点
- 自动缩进、括号自动补全、撤销/重做（每个文件独立栈）
- 查找/替换（下一个、全部替换）、转到指定行
- 12 个常用代码片段快速插入
- 代码补全(工程词表 + STL/关键字/成员名)、工程级搜索替换、项目符号浏览器
- 可调字号、行号开关、深色/浅色主题

### 编译与诊断
- 一键编译、编译并运行、重新构建、清理构建、当前文件语法检查
- 编译选项：C++ 标准（98→23）、C 标准、优化等级（O0/O1/O2/O3/Os/Oz）、
  警告等级、宏定义、头文件目录、库目录、链接库、输出文件名、额外编译/链接参数
- 逐文件编译 + LLD 链接；错误列表可点击跳转到对应行，日志面板实时滚动

### 运行
- 交互式控制台：stdout/stderr 实时回显、标准输入发送、清空、停止程序、退出码显示
- 运行环境自动设置 `LD_LIBRARY_PATH`（libc++_shared.so），工作目录为工程目录

### 工具链
- 内置 4 个下载镜像（清华 TUNA / 中科大 USTC / 北外 BFSU / Termux 官方源），失败自动切换
- 每个 .deb 都做 SHA-256 校验；纯 Java 解压 ar + xz + tar，无需 root
- 安装完成后自动精简（移除 clangd、clang-tidy、静态库、文档等）约 470 MB
- 支持卸载/重装，显示 ABI、目标三元组、磁盘占用

---

## 技术架构

```
app/src/main/java/com/cppcraft/studio/
├── MainActivity.kt          # 单 Activity + Compose
├── IdeViewModel.kt          # 界面状态、编译/运行编排
├── data/                    # 工程模型、持久化、编辑器设置
├── editor/                  # C++ 词法高亮、代码编辑器 Composable
├── engine/
│   ├── ToolchainManager.kt  # 下载 / 校验 / 安装 / 环境变量
│   ├── ToolchainManifest.kt # 固定的 15 个 Termux 包（含 SHA-256）
│   ├── DebExtractor.kt      # ar + XZ + tar 解包，符号链接与权限还原
│   ├── BuildEngine.kt       # 编译/链接/语法检查，诊断解析
│   └── ProcessRunner.kt     # 交互式 stdin/stdout 子进程
├── templates/               # 工程模板
└── ui/                      # 各屏幕（工程列表、工作区、设置、编译选项…）
```

### 为什么能用（关键技术点）

1. **可执行文件权限**：应用 `targetSdk = 28`。Android 10 起对 `targetSdk >= 29` 的
   应用禁止执行私有目录中的文件（W^X），而这套工具链正是解压到
   `/data/user/0/<pkg>/files/toolchain/usr` 后直接 exec 的。
2. **路径重定位**：Termux 包按 `/data/data/com.termux/files/usr` 前缀编译，
   解包时把该前缀映射到应用私有目录，并在编译时显式传入
   `--sysroot`、`-resource-dir`、`-isystem include/c++/v1`、
   `-isystem include/<arch>`、`-B <prefix>/bin`、`-fuse-ld=lld`。
3. **标准库链接**：Termux 只提供 `libc++_shared.so`，因此链接参数使用
   `-nostdlib++ -lc++_shared -L<prefix>/lib`，运行时补 `LD_LIBRARY_PATH`。

---

## 构建

要求：JDK 17+、Android SDK（platform 34、build-tools 34.0.0）、Gradle 8.9。

```bash
cd app
gradle :app:assembleDebug
# 产物: app/build/outputs/apk/debug/app-debug.apk
```

首次运行需要在设备上联网安装工具链（约 90 MB 下载 / 约 470 MB 安装后占用）。

---

## 开源许可

- LLVM / Clang / LLD / compiler-rt / libc++：Apache-2.0 WITH LLVM-exception 等
- Android NDK sysroot 头文件：Apache-2.0
- Termux 打包：GPL-3.0（构建脚本），二进制按上游许可分发
- XZ for Java：Public Domain / 0BSD
- Jetpack Compose / AndroidX：Apache-2.0

详见应用内「设置 → 开源许可与致谢」。

---

## 交付物

| 文件 | 说明 |
| --- | --- |
| `dist/CppCraft-2.5.1.apk` | 发布版 APK（约 6.0 MB，调试证书签名，可直接安装） |
| `dist/CppCraft-1.1.0-debug.apk` | 调试版 APK（约 9.0 MB） |
| `docs/screenshots/` | 界面截图 |
| `app/` | 完整 Gradle 工程源码 |

安装：`adb install -r dist/CppCraft-1.1.0.apk`，或直接在手机上打开 APK。首次启动需联网下载工具链（约 90 MB）。

## 已验证场景（Android 14 / x86_64 模拟器）

- 首次启动 → 选择镜像 → 下载 + 校验 + 解压 + 精简（约 2~3 分钟）→ 就绪
- 新建 Hello World 工程 → 一键编译并运行 → 输出 Hello, C++ 工坊!，返回码 0
- 多文件工程（main.cpp / shape.h / shape.cpp，继承 + 多态）编译链接成功（约 8 秒）
- 交互式程序（表达式计算器）：标准输入 3*7-1 → 输出 = 20
- 错误工程：构建失败 → 问题列表 2 条错误 → 行号栏红色标记 → 点击跳转到对应行
- 编译选项、设置、文件抽屉、诊断列表、控制台均正常工作
- v1.1.0:补全 `std::co` → 选中 `std::cout`;工程搜索命中并跳转;项目符号列出 `main`;
  静态库输出 `libHelloWorldLib.a`、共享库输出 `libHelloWorldLib.so`;
  内存检查运行 ASan 报告 heap-buffer-overflow、返回码 134
- v1.3.0:多工程依赖(`libmath` 先构建,主工程自动 `-lmath` 并输出 25/27);
  LLDB 断点调试(行号栏断点 → 停在 main.cpp、单步、变量、继续);
  clang 语义补全(`na` → nan/nanf/nanl/nanosleep);
  第三方库自动链接(`libs/libfoo.a` → `-L libs -lfoo`);
  **全新安装**(清空数据 → 下载 104MB 含 LLDB → 解压)后建工程、断点调试一次通过
- v2.5.1:保存时格式化(设置/命令面板开关)
- v2.5.0:专注模式(Zen)、编辑后自动保存
- v2.4.4:多工程诊断串扰修复、删除文件同步清理问题、问题面板清空
- v2.4.3:平板键盘模式(软/物理切换)、虚拟键盘闪现消失修复
- v2.4.2:多分辨率适配(窄屏顶栏/大字体/对话框)、工作区布局回归修复
- v2.4.1:可用性修复(标题/状态栏/菜单分组/IME 遮挡/AI 页头/设置入口)
- v2.4.0:AI 编程助手(OpenAI 兼容、function calling 读写工程/新建项目)、AI 对话界面、撤销 AI 修改
- v2.3.0:审查修复(API24 崩溃、终端截断、PTY 重启等)、构建配置、Hover、重命名(F2)、自动换行
- v2.2.0:全新渐变图标、中文/English 双语界面、中文文案润色
- v2.1.0:命令面板、智能诊断与一键修复、补全排序学习、可交互状态栏
- v2.0.0:多工程解决方案打包(.cppsln,3 工程→9 条目实测)、构建全部、任务列表、root 终端开关
- v1.9.0:手机竖屏不再显示文件侧栏(截图);About 增加工具链来源;clangd 补全/Git 历史/终端历史
- v1.8.0:clangd 显示「就绪」并推送诊断;Git 面板初始化仓库并列出变更;PTY 助手可独立运行
- v1.7.0:内置终端面板(截图)、快速打开/跳转定义/查引用/行编辑/条件断点(编译通过,模拟器卡死未完成界面验证)
- v1.6.0:桌面模式文件侧栏(截图)、指针检测、悬停/上下文菜单/Ctrl+滚轮缩放(真机待验)
- v1.5.0:全角源码(10 处)→ 问题面板定位 → 一键修复;构建前自动纠正后编译成功;
  物理键盘检测 + 软键盘不弹出(mInputShown=false)
- v1.4.0:三档主题(浅色实测)、工程搜索/排序/类型徽标、可拖拽面板、监视表达式(DAP evaluate 实测
  `total = 0`)、断点清单、工程 ZIP 导入/导出(代码路径);自建 `tools/uicapture.ps1`

## 已知限制 / 后续可扩展

- 暂无 GDB 图形调试器（断点/单步/变量监视）
- 暂无代码自动补全与类浏览器（已有函数大纲与代码片段）
- 工具链为 Termux 社区构建的 Clang 21，仅支持 arm64-v8a / x86_64 设备
- 暂不支持 C++20 模块（import std;）与多工程解决方案
- 应用 targetSdk = 28 以允许执行私有目录中的编译器（Android 10+ 的 W^X 限制），因此无法上架 Google Play，适合自建分发/侧载
