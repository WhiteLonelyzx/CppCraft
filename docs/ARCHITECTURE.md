# C++ 工坊 · 架构与实现方式

## 1. 总览

```
┌──────────────────────────────────────────────────────────────────────┐
│                          MainActivity (Compose)                     │
│   ProjectsScreen   WorkspaceScreen   BuildOptions   Settings/About   │
└───────────────────────────────┬──────────────────────────────────────┘
                                │ 状态 / 事件
┌───────────────────────────────▼──────────────────────────────────────┐
│                         IdeViewModel (AndroidViewModel)              │
│  工程状态 · 标签页缓冲区 · 构建编排 · 控制台 · 补全 · 搜索 · 符号     │
└───────┬───────────────┬───────────────────┬──────────────────────────┘
        │               │                   │
┌───────▼──────┐ ┌──────▼────────┐ ┌────────▼──────────┐ ┌─────────────┐
│ ProjectStore │ │  BuildEngine  │ │  ProgramRunner    │ │ Toolchain   │
│ 工程 JSON    │ │ 编译/链接/诊断 │ │  stdin/stdout 管道 │ │ Manager     │
└───────┬──────┘ └──────┬────────┘ └────────┬──────────┘ └──────┬──────┘
        │               │                   │                   │
        │        ┌──────▼───────────────────▼───────┐   ┌───────▼──────┐
        │        │  CompilerInvocation(参数装配)     │   │ DebExtractor │
        │        └──────┬───────────────────────────┘   │ XZ + tar     │
        │               │                               └───────┬──────┘
        │               ▼                                       ▼
        │   /files/toolchain/usr/bin/{clang++,ld.lld,llvm-ar}   .deb → prefix
        │               │
        └───────────────┴──────────► 用户工程 build/obj + build/bin
```

**设计原则**

1. 全部计算在设备本地完成,不依赖电脑、adb 或 root。
2. UI 只读状态、只发用户意图;所有耗时操作在 ViewModel 协程 + IO 线程池。
3. 编译器/链接器/程序都是普通子进程,通过环境变量与显式参数完成“重定位”。
4. 任何网络与磁盘写入都有校验(哈希、空间、失败回滚)。

## 2. 目录与模块

```
app/src/main/java/com/cppcraft/studio/
├── MainActivity.kt            单 Activity,edge-to-edge,Compose 入口
├── IdeViewModel.kt            全部界面状态与业务编排(单一可信源)
├── data/
│   ├── Models.kt              Project / CompilerOptions(含构建目标)
│   ├── ProjectStore.kt        工程扫描、创建、JSON 持久化、文件操作
│   ├── EditorSettings.kt      SharedPreferences 设置
│   └── ProjectSearch.kt       工程级搜索/替换
├── editor/
│   ├── Highlighter.kt         C/C++ 词法高亮(纯函数,便于缓存)
│   ├── CodeEditor.kt          Compose 编辑器:行号画布 + BasicTextField
│   ├── CompletionEngine.kt    补全候选生成(词表 + 工程词 + 成员)
│   └── ProjectSymbols.kt      跨文件类/函数符号索引
├── engine/
│   ├── ToolchainManifest.kt   固定版本与 SHA-256 的 15 个 Termux 包
│   ├── ToolchainManager.kt    下载/校验/安装/精简/环境变量/版本验证
│   ├── DebExtractor.kt        ar + XZ + tar 解包,前缀重写,权限/链接还原
│   ├── BuildEngine.kt         编译、链接、打包、语法检查、诊断解析
│   └── ProcessRunner.kt       交互式程序进程(stdin/stdout/退出)
├── templates/Templates.kt     5 个工程模板
└── ui/                        Compose 屏幕与组件
```

## 3. 数据模型

```kotlin
data class CompilerOptions(
    val standard: String,        // c++17
    val cStandard: String,       // c17
    val optimization: String,    // -O0 .. -Oz
    val warnings: String,        // -Wall -Wextra …
    val defines / includeDirs / libDirs / libs / extraCompileFlags / extraLinkFlags: String,
    val targetName: String,
    val targetType: String,      // exe | static | shared
)

data class Project(dir: File, name: String, options: CompilerOptions) {
    val objDir / binDir / binary   // 按 targetType 计算输出名
    fun sources(): List<File>      // 递归收集翻译单元
}
```

工程配置写在 `<project>/.cppcraft/project.json`;打开旧目录(无配置)时自动识别源文件并补建配置,
因此任何“普通文件夹”都能直接作为工程打开。

## 4. 工具链安装流水线

```
install(preferredMirror)
 ├─ 空间检查(≥780MB)
 ├─ for pkg in manifest:            # 15 个固定版本 .deb
 │    ├─ 缓存命中 + SHA-256 匹配 → 跳过
 │    └─ 依次尝试镜像: 下载 → (边写边计数) → 校验
 ├─ for pkg: DebExtractor.extract(deb → files/toolchain/usr)
 │    ├─ 解析 ar 容器,取 data.tar.xz
 │    ├─ XZInputStream 解压(纯 Java,256MB 字典上限)
 │    └─ tar 解析:普通文件/目录/符号链接/硬链接/GNU 长名/PAX
 │         · 路径重写:/data/data/com.termux/files/usr → 应用私有目录
 │         · 权限位还原(chmod +x)
 ├─ preparePrefix():  创建 clang/clang++/cc/c++/cpp 入口符号链接
 ├─ trimUnused():     删除 clangd/clang-tidy/静态库/文档,约 470MB
 ├─ verifyVersion():  实际执行 clang --version,失败则安装失败
 └─ 写入 install.json(版本、ABI、时间戳)
```

**为什么需要重定位**:Termux 二进制在编译期把 `$PREFIX`
(/data/data/com.termux/files/usr)写进了资源目录、脚本与 guile 初始化路径。
我们无法在非 root 设备上创建该路径,因此:

- Clang: 运行时通过 `--sysroot`、`-resource-dir`、`-isystem`、`-B`、`-fuse-ld` 完全显式指定;
- 符号链接: 解包后按目标真实位置重建;
- Guile/Python 依赖类工具(如 gdb): 因改不了 libguile 的编译期路径,列为实验项。

## 5. 构建流水线

```
build(project, sanitize=false)
 ├─ 收集 sources → 计算参数指纹(含 sanitize 标记)
 ├─ 若指纹变化 → 全量重编;否则按 mtime 增量
 ├─ 预构建命令(preBuild)→ /system/bin/sh -c,失败即中止
 ├─ for src: clang[++] -std=… -O… -Wall -D… -I… --target=… --sysroot=…
 │            -resource-dir=… -isystem c++/v1 -isystem <arch> -B <bin>
 │            [-fsanitize=address,undefined -g] -MMD -MF <obj>.d -c src -o <obj>.o
 │    ├─ 增量判定:参数指纹 + 源文件 mtime + .d 中所有头文件 mtime
 │    └─ 逐行输出 → 正则解析诊断(文件:行:列: 级别: 消息)
 ├─ 链接/打包:
 │    · exe    : clang++ objs -o build/bin/<name> -fuse-ld=lld … -nostdlib++ -lc++_shared
 │    · static : llvm-ar rcs build/bin/lib<name>.a objs
 │    · shared : clang++ objs -o build/bin/lib<name>.so -shared -Wl,-soname,…
 ├─ 构建后命令(postBuild)
 └─ 成功 → 返回可执行文件/库路径 + 诊断 + 耗时
```

诊断解析兼容:`file:line:col: error: msg`、`file:line: error: msg`、`clang/ld.lld: error: msg`。

## 6. 运行流水线

```
runProgram()
 ├─ 校验 targetType == exe
 ├─ ProcessBuilder(binary).directory(project.dir).redirectErrorStream(true)
 ├─ 环境: PATH=<prefix>/bin, LD_LIBRARY_PATH=<prefix>/lib, HOME/TMPDIR
 ├─ stdout 读取线程:按行/512B 刷新 → 控制台(80ms 节流 + 尾部补发)
 ├─ stdin: BufferedWriter,支持 send("text\n")
 ├─ 退出线程:waitFor → join(reader) → 追加「[程序退出，返回码 N]」
 └─ 停止:destroy() → 400ms 后 destroyForcibly()
```

## 6.5 编辑期辅助

- **实时语法检查**:编辑停顿 1.2s → 自动保存 → `clang -fsyntax-only`(后台协程,串行取消) →
  诊断写入 `liveDiagnostics`,与构建诊断共用行号标记和问题面板。
- **格式化**:工具栏调用 `clang-format -i -style=<style>`,完成后重新载入缓冲区并清空实时诊断。
- **排除/依赖**:排除列表在构建前过滤源文件;头文件依赖由 .d 文件驱动,保证增量正确。

## 6.6 多工程、调试与语义补全

- **多工程依赖**:`dependsOn` 指向其它工程目录名;构建前按拓扑序构建静态/共享库工程,
  对依赖注入 include 目录(`<dep>/include`、`<dep>`)与链接参数(`-L<dep>/build/bin -l<name>`);
  循环依赖在解析阶段报错。
- **调试器**:工具链内置 Termux `lldb 21.1.8` + `lldb-dap`;`engine/DebugSession` 实现
  DAP(Content-Length + JSON-RPC):initialize → launch → initialized → setBreakpoints →
  configurationDone → stopped → stackTrace/scopes/variables;步进命令 next/stepIn/stepOut/continue;
  所有回调经主线程 Handler 派发,避免 Compose 跨线程测量崩溃。
- **语义补全**:`clang++ -fsyntax-only -Xclang -code-completion-at=<file>:<line>:<col>`,
  输出 `COMPLETION: label : detail`;在 1.4s 防抖后替换启发式候选(橙色)。
- **第三方库**:`<project>/libs` 下 `.a/.so` 自动加入链接;SAF 导入;运行环境补齐
  `LD_LIBRARY_PATH`。

## 6.7 界面层(v1.4.0)

- **主题**:`EditorSettings.themeMode`(dark/light/system)→ `App.kt` 计算 `dark`,
  `CppCraftTheme` 选 `darkColorScheme`/`lightColorScheme`,`DarkEditor`/`LightEditor` 选编辑器调色板。
- **底部面板**:`IdeViewModel.panelHeight` + `dragPanelHeight(delta)`(`coerceIn(140,520)`);
  `BottomPanel` 用 `detectVerticalDragGestures` 拖动条;调试启动时抬到 340dp。
- **工程列表**:搜索/排序在 Compose 侧 `remember(projects, query, sortMode)` 计算;
  类型徽标由 `options.targetType` 映射。
- **ZIP**:`ProjectStore.importZip`(ZipInputStream + 规范化路径校验 + 单层目录展平);
  导出用 `ZipOutputStream` 遍历工程并跳过 `build/`;UI 经 SAF(`CreateDocument`/`OpenDocument`)。
- **监视表达式**:`DebugSession.evaluate` 发 DAP `evaluate`(`frameId` 取栈顶),
  结果以 `watch` 分组写入 `debugVariables`。

## 6.8 多设备输入与中文标点(v1.5.0)

- **键盘检测**:`data/HardwareKeyboardWatcher` 用 `InputManager.getInputDeviceIds()` 找
  `keyboardType == QWERTY/12KEY`、含 `SOURCE_KEYBOARD`、不含 `SOURCE_TOUCHSCREEN` 的设备,
  避免把触摸屏误判为键盘;注册 `InputDeviceListener` 响应热插拔。
- **输入法抑制**:`CodeEditor` 在 `suppressIme` 时:焦点回调 + `WindowInsets.isImeVisible` 监听重试
  `hide()`,`App` 侧把窗口设为 `SOFT_INPUT_STATE_ALWAYS_HIDDEN`;硬件按键由 Compose 文本输入
  管线直接处理,不依赖 IME。
- **中文标点**:`engine/SourceChecker` 用 `State {CODE, LINE_COMMENT, BLOCK_COMMENT, STRING, CHAR}`
  的词法扫描:检查(`scan`)、修复(`sanitize/fixFile`)、输入纠正(`correctTyped`)、上下文判定
  (`inCodeContext`)。`IdeViewModel.prepareSources` 在构建前调用,保证"全角源码也能编译"。

## 6.9 桌面化输入(v1.6.0)

- **指针检测**:`data/PointerWatcher` 监听 `InputDeviceListener`,匹配 SOURCE_MOUSE/TOUCHPAD/TRACKBALL;
  `IdeViewModel.pointerConnected` + `settings.desktopMode` 计算 `desktopUi`。
- **桌面布局**:`WorkspaceScreen` 在桌面模式下把编辑器区域包成 `Row`:`FileSidePanel(210dp)` + 编辑器;
  侧栏复用 `project.sources()` 与 `vm.openFile`。
- **悬停/右键**:`ui/PointerUi.kt` 的 `Modifier.hoverBackground` 统一 hover 色调;
  `Modifier.onSecondaryClick` 在 `PointerEventPass.Initial` 捕获 `event.buttons.isSecondaryPressed`,
  与长按菜单并存。
- **键盘**:工作区根节点 `onPreviewKeyEvent` 处理全局快捷键(子节点获得焦点时也会先经过父级预览);
  `Esc` 收起面板;`Ctrl+W` 关闭工程。
- **滚轮缩放**:`CodeEditor` 通过 `awaitPointerEvent(PointerEventPass.Initial)` 捕获
  `PointerEventType.Scroll` + `keyboardModifiers.isCtrlPressed`,回调 `onZoom` 调整字号。

## 6.10 生产力功能(v1.7.0)

- **导航**:`engine/SymbolSearch` 用词边界正则扫描声明行/引用行;`IdeViewModel.gotoDefinition/findReferences`
  把结果放进 `navResults`,单条直接跳转、多条弹列表(`NavResultsDialog`)。
- **快速打开**:`quickOpenMatches()` 按相对路径子串过滤,`Ctrl+P` 打开 `QuickOpenDialog`。
- **行编辑**:`toggleComment/duplicateLine/moveLine` 基于行边界计算新文本与光标位置,统一压入撤销栈。
- **终端**:`ProcessBuilder("/system/bin/sh","-c",cmd)` + 工具链环境,输出逐行汇入
  `terminalLines`;UI 为 `TerminalView`(输出滚动 + 命令输入 + 运行/清空)。
- **条件断点**:`breakpointConditions`(文件→行→表达式)持久化;DAP `setBreakpoints` 的每个
  断点带 `condition`;长按断点 chip 弹条件对话框。
- **编译数据库**:`BuildEngine.compileCommandsJson` 复用 `compileCommand` 生成 entries。

## 6.11 clangd / Git / PTY(v1.8.0)

- **clangd**:`ToolchainManager` 保留 `bin/clangd`;`IdeViewModel.ensureLsp` 生成 compile_commands.json,
  启动 `clangd --compile-commands-dir --background-index=0 --pch-storage=memory`;
  `LspClient` 实现 JSON-RPC 分帧、文档同步、definition/references 与 diagnostics;
  服务端请求(workspace/configuration 等)统一应答,避免索引挂起。
- **Git**:`GitManager` 封装 git CLI(`status --porcelain`、`add -A`、`commit`、`diff`),
  env 注入 HOME/身份/LC_ALL;UI 为 `PanelTab.Git`。
- **PTY**:`PtyTerminal.ensureHelper` 用内置 clang 编译 C 助手(openpty+fork+select),
  app 通过 stdin/stdout 管道驱动;输出剥离 ANSI 后进入终端面板。
- **括号匹配**:`codeMask` 词法掩码 + 双向深度扫描,结果以 `SpanStyle(background)` 叠加到高亮字符串。

## 6.12 布局与补全(v1.9.0)

- **布局门槛**:`WorkspaceScreen` 用 `BoxWithConstraints` 包住编辑区,侧栏显示条件为
  `desktopUi && maxWidth >= 840.dp && maxWidth > maxHeight`;手机竖屏因此只保留单栏。
- **IME 与面板**:`panelVisible` 在 IME 可见时对 `Console`(运行中)与 `Terminal` 保持展开。
- **clangd 补全**:`LspClient.completion` 解析 `CompletionItem[]`/`CompletionList`,VM 在
  `scheduleSemanticCompletion` 中优先使用,失败回退 clang 命令行补全。
- **Git 历史 / 终端历史**:`git log` 文本弹窗;终端保存历史并用 ↑/↓ 替换输入。

## 6.13 解决方案与 root(v2.0.0)

- **解决方案打包**：`ProjectStore.exportSolution` 写 `solution.json` + `projects/<dir>/...`；
  `importSolution` 解包到临时目录、逐个移动到工程根目录（重名加后缀）并 `save/load`。
  `IdeViewModel.importProjectZip` 先落盘临时文件，用 `ZipFile` 检测 `solution.json` 决定导入方式。
- **构建全部**：`buildAll` 遍历工程、解析依赖后依次 `buildEngine.build`，汇总诊断。
- **任务列表**：`data/TaskScanner` 正则扫描源码注释标记。
- **root 终端**：`su -c id` 检测；`PtyTerminal(useRoot=true)` 用 `su -c <helper>` 启动 PTY，
  未授权时回退普通 shell。

## 6.14 命令面板与智能修复(v2.1.0)

- **命令面板**：`IdeViewModel.paletteActions()` 返回 `PaletteAction(title, shortcut, action)`，
  UI 用 `PaletteDialog` 过滤并执行；动作全部复用既有 VM 方法，避免重复逻辑。
- **智能诊断**：`engine/DiagnosticHelp` 用正则把 clang 消息映射为中文标题/建议/可执行修复；
  `quickFix` 直接改文件并在内存中同步打开的标签页。
- **补全排序**：`data/CompletionStats`(SharedPreferences) 记录采纳次数，`refreshCompletions`
  按次数稳定排序。
- **状态栏**：各状态文本绑定 clickable，重启 clangd / 打开 Git / 切到编译输出。

## 6.15 图标与 i18n(v2.2.0)

- **图标**:Pillow 脚本(`_research/make_icon.py`)以 2048px 超采样生成渐变底 + 字形,
  输出各密度 PNG;自适应图标用渐变背景层 + 透明前景层。
- **i18n**:`i18n/I18n.kt` 维护 `en: Map<中文, English>`,`lang` 为 Compose `mutableStateOf`,
  `T(中文)` 包装 UI 文案;设置里切换后即重组。应用名由 `values-en/strings.xml` 提供英文。

## 6.16 审查修复与新能力(v2.3.0)

- **构建配置**:`EditorSettings.buildProfile`;`CompilerInvocation.compileCommand(profile)` 决定
  `-O2 -DNDEBUG` 或 `-O0 -g`;profile 参与增量签名。
- **Hover/Rename**:`LspClient.hover` 解析 MarkupContent;`rename` 应用 `WorkspaceEdit.changes`
  (降序偏移替换);UI 为对话框。
- **自动换行**:`CodeEditor(wordWrap)` 在开启时去掉 `horizontalScroll` 并用 `fillMaxWidth`。
- **兼容性**:`ProcessRunner` 用 `isAliveCompat/destroyForciblyCompat` 兼容 API 24。

## 6.17 AI 助手(v2.4.0)

- **AiClient**:`HttpURLConnection` POST `{base}/chat/completions`,解析 `choices[0].message`
  与 `tool_calls`;`endpoint()` 兼容 base 带/不带 `/v1`。
- **代理循环**:`IdeViewModel.aiSend` 在 IO 协程里维护 wire messages,工具结果以
  `{role:"tool", tool_call_id}` 回传,最多 8 轮;UI 状态通过 `onMain` 更新。
- **工具执行**:路径经 canonical 校验限制在工程目录;写文件前记录旧内容用于撤销;
  `create_project` 调用 `ProjectStore.create` 并 `openProject(navigate=false)`。
- **入口**:`Screen.Ai`;Projects 顶栏「AI」、工作区菜单、命令面板;
  另有 `ai_prompt` intent extra 便于自动化。

## 7. 补全 / 搜索 / 符号

| 能力 | 算法 | 复杂度与缓存 |
| --- | --- | --- |
| 补全 | 光标左侧取标识符前缀;工程词表 + STL/关键字词表 + 成员名;按前缀过滤、去重、短优先 | 工程词表按工程缓存(≤20000 词),失效于保存/打开工程 |
| 工程搜索 | 逐文件 readLines + indexOf / Regex | 最多 800 条命中,单文件 ≤2MB |
| 全部替换 | 逐文件字符串/正则替换 | 替换后重载打开文件、清空词表缓存 |
| 符号 | 逐行正则识别 class/struct/函数 | 结果去重,点击跳转 |

## 8. 界面结构

```
WorkspaceScreen
├─ TopAppBar: 工程名 / 文件 · 编译 ✓ · 运行 ▶ · 停止 ■ · 溢出菜单
├─ TabStrip: 打开的文件页签(未保存显示 ●)
├─ EditorToolbar: 撤销 重做 查找 跳转 片段 A- A+
├─ CompletionBar: 候选词条(按类型着色,点击插入)
├─ CodeEditor
│   ├─ 左:Canvas 行号栏(只画可视行,错误点)
│   └─ 右:BasicTextField + 语法高亮 AnnotatedString + 横/纵滚动
├─ StatusBar: 行/列 · 构建状态 · C++ 标准
└─ BottomPanel: 编译输出 / 问题 / 控制台 + 折叠
```

## 9. 关键设计决策

| 决策 | 原因 | 代价 |
| --- | --- | --- |
| `targetSdk = 28` | Android 10+ 仅允许 targetSdk<29 的应用执行私有目录中的可执行文件 | 无法上架 Play |
| 工具链放私有目录 | 无需存储权限、卸载即清理、避免路径冲突 | 首次安装需下载 |
| 显式传递 sysroot/resource-dir | 规避 Termux 前缀硬编码 | 参数较长,需逐项验证 |
| `-nostdlib++ -lc++_shared` | Termux 只提供共享版 libc++ | 运行需 `LD_LIBRARY_PATH` |
| 增量构建指纹 | 避免改动选项后复用旧对象 | 每次构建写一个 flags 文件 |
| 节流渲染 + 强制补发 | 高频输出下避免每行重组导致卡顿 | 需小心尾部丢失(已修复) |
| 词法级补全 | 零启动成本、离线、稳定 | 无类型推导 |
| Sanitizer 调试 | ptrace 调试器受限于重定位,ASan/UBSan 可靠且信息丰富 | 非断点调试 |

## 10. 调试器路线(为什么暂未内置 GDB)

- Termux `gdb 18.1` 依赖 guile;guile 在启动时按编译期路径加载 Scheme 编译器,
  重定位后即便设置 `GUILE_LOAD_PATH`/`GUILE_LOAD_COMPILED_PATH` 并禁用自动编译,
  仍会在初始化阶段挂起/崩溃(已实测)。
- 可行替代:
  1. **ASan/UBSan**(已实现):编译期插桩,越界/UAF/泄漏/UB 报告直接回显,覆盖大部分“找 bug”需求;
  2. **LLDB + DAP**:Termux 提供 `lldb`/`lldb-dap`,DAP 是 JSON 协议,后续可接入
     断点/单步/变量面板;需要验证 lldb-server 在应用私有目录下的 ptrace 行为;
  3. **远程调试**:编译产物 + 源码导出到 PC,用桌面 GDB/LLDB 调试(导出功能可后续添加)。

## 11. 扩展点

| 扩展 | 接入点 |
| --- | --- |
| clangd LSP(语义补全/诊断) | `editor/CompletionEngine` 后挂 LSP 客户端;需要开启工具链中的 clangd 并生成 compile_commands.json |
| LLDB DAP | 新增 `engine/DebugSession`(JSON-RPC over stdio),UI 增加断点/变量面板 |
| 多模块工程 | `ProjectStore` 增加 workspace 概念,sources() 支持子工程 |
| 主题/语言 | `ui/Theme.kt` 调色板、strings 资源 |

## 12. 构建与发布

```bash
cd app
gradle :app:assembleDebug      # debug APK
gradle :app:assembleRelease    # release APK(当前使用调试证书签名)
```

- compileSdk 34 / minSdk 24 / targetSdk 28
- Kotlin 2.0.21 + Compose BOM 2024.09.03 + AGP 8.6.1
- 无原生库,APK ≈ 6MB;工具链在首次启动时安装
