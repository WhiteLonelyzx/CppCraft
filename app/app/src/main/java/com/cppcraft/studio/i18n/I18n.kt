package com.cppcraft.studio.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * Lightweight i18n: Chinese source strings are the keys; English translations live
 * in one map so the UI can switch language without a full resource refactor.
 */
object I18n {
    var lang: String by mutableStateOf("zh")

    fun resolve(mode: String): String = when (mode) {
        "zh" -> "zh"
        "en" -> "en"
        else -> if (Locale.getDefault().language.startsWith("zh")) "zh" else "en"
    }

/** Short alias used by composables. */
fun T(zh: String): String = I18n.t(zh)

    fun apply(mode: String) {
        lang = resolve(mode)
    }

    fun t(zh: String): String = if (lang == "en") (en[zh] ?: zh) else zh

    private val en = mapOf(
        "确定" to "OK", "取消" to "Cancel", "关闭" to "Close", "删除" to "Delete",
        "保存" to "Save", "保存全部" to "Save all", "重命名" to "Rename", "刷新" to "Refresh",
        "清空" to "Clear", "停止" to "Stop", "运行" to "Run", "修复" to "Fix",
        "历史" to "History", "提交" to "Commit", "初始化" to "Initialize",
        "导入" to "Import", "打包" to "Package", "新建" to "New", "打开" to "Open",
        "C++ 工坊" to "C++ Craft",
        "内置 Clang 21.1.8 编译器" to "Bundled Clang 21.1.8",
        "搜索工程或文件名" to "Search projects or files",
        "最近" to "Recent", "名称" to "Name", "类型" to "Type",

        "⌨ 物理键盘" to "⌨ Keyboard", "调试中" to "Debugging", "调试输出会显示在这里" to "Debug output appears here",
        "点击行号栏设置断点,然后点工具栏「调试」" to "Tap the gutter to set a breakpoint, then tap Debug.",
        "行 " to "Ln ", "列 " to "Col ",
        "clangd 就绪" to "clangd ready", "clangd 索引中…" to "clangd indexing…", "clangd 未启动" to "clangd off",
        "clangd 启动失败" to "clangd failed",

        "符号信息" to "Symbol info", "符号信息 (悬停)" to "Symbol info (hover)",
        "重命名符号 (F2)" to "Rename symbol (F2)", "重命名符号" to "Rename symbol",
        "clangd 会重命名所有引用处" to "clangd renames every reference",
        "新名称" to "New name", "自动换行" to "Word wrap",
        "构建配置：Debug/Release" to "Build profile: Debug/Release",
        "请输入合法的标识符" to "Enter a valid identifier",
        "请把光标放在标识符上" to "Put the caret on an identifier",
        "clangd 尚未就绪" to "clangd is not ready",
        "已重命名 " to "Renamed ", "重命名失败(没有可应用的修改)" to "Rename failed (no edits)",

        "AI 助手" to "AI assistant", "尚未配置 API Key" to "No API key configured",
        "撤销 AI 修改" to "Undo AI edits", "发送" to "Send", "AI 正在思考…" to "AI is thinking…",
        "AI 设置" to "AI settings", "模型" to "Model", "常用服务" to "Presets",
        "自动应用 AI 的修改" to "Apply AI edits automatically",
        "描述你想让 AI 做什么，例如：修复所有编译错误" to "Ask the AI to do something, e.g. fix all build errors",
        "AI 可以读写你的工程、运行构建，甚至新建项目并写代码。" to "The AI can read and edit your project, run builds, and even create projects and write code.",
        "示例：读一下 src/main.cpp，指出问题并修复；或者创建一个贪吃蛇项目并编译通过。" to "Example: read src/main.cpp, find issues and fix them; or create a Snake project that compiles.",
        "快捷指令" to "Quick prompts",
        "兼容 OpenAI 协议的服务都可以" to "Any OpenAI-compatible service works",
        "本地模型(Ollama)填 http://<电脑IP>:11434/v1" to "Local Ollama: http://<PC-IP>:11434/v1",
        "API Key 保存在本机应用私有目录；请勿在共享设备上保存密钥。" to "The API key is stored in this app's private storage; avoid saving it on shared devices.",
        "还没有填写 API Key：点右上角「设置」，填入 OpenAI / DeepSeek / Kimi 等兼容接口的密钥。" to "No API key yet: open Settings (top right) and paste a key for OpenAI / DeepSeek / Kimi or any compatible endpoint.",
        "解释当前文件并给出改进建议" to "Explain the current file and suggest improvements",
        "修复所有编译错误" to "Fix all build errors",
        "新建一个猜数字游戏项目并编译" to "Create a number-guessing game project and build it",
        "给工程加一个计算斐波那契的函数" to "Add a Fibonacci function to the project",


        "键盘模式" to "Keyboard", "软键盘" to "Soft keyboard", "物理键盘" to "Hardware keyboard",
        "⌨ 软键盘" to "⌨ Soft keyboard", "⌨ 物理键盘" to "⌨ Hardware keyboard",
        "自动：有物理键盘时隐藏软键盘；软键盘模式始终允许弹出。" to "Auto: hide the soft keyboard when a hardware keyboard is attached; Soft keyboard mode always allows it.",
        "已切换到软键盘模式" to "Switched to soft keyboard", "已切换到物理键盘模式" to "Switched to hardware keyboard",


        "专注模式 (Zen)" to "Zen mode", "保存时格式化" to "Format on save",
        "保存时格式化: 开/关" to "Format on save: toggle", "保存时格式化:开" to "Format on save: on", "保存时格式化:关" to "Format on save: off", "编辑后自动保存" to "Auto-save after edits",
        "专注模式:再按一次退出" to "Zen mode: press again to exit", "退出专注" to "Exit zen",
        "删除文件" to "Delete file", "删除文件…" to "Delete file…",
        "确定从磁盘删除 " to "Delete ", " ?" to " from disk?",
        "已配置" to "Configured", "配置 AI" to "Configure AI", "打开 AI 助手" to "Open AI assistant",
        "从左上角文件列表打开，或新建一个文件" to "Open a file from the file list, or create a new one",
        "文件列表" to "Files",
        "修改于 " to "modified ", "导入工程" to "Imported project",
        "个工程" to "projects", "个源文件" to "files", "个文件" to "files", "个" to "", "命中 " to "Matched ",
        "可执行" to "Executable", "静态库" to "Static lib", "共享库" to "Shared lib",
        "打开 →" to "Open →", "个工程" to "projects", "个源文件" to "source files",
        "新建项目" to "New project", "还没有项目" to "No projects yet",
        "新建一个工程，或用「导入」载入别人分享的 .zip 工程。" to "Create a project, or use Import to load a shared .zip.",
        "从 ZIP 导入工程" to "Import from ZIP",
        "打包为解决方案" to "Package as solution",
        "解决方案名称" to "Solution name",
        "选择要打包的工程（单个 .cppsln 文件包含全部工程）：" to "Choose projects (one .cppsln file contains them all):",
        "导出文件" to "Export file", "存到应用目录" to "Save to app folder",
        "重命名项目" to "Rename project", "项目名称" to "Project name",
        "删除项目" to "Delete project",
        "导出 ZIP" to "Export ZIP",
        "撤销" to "Undo", "重做" to "Redo", "查找" to "Find", "跳转" to "Go to",
        "片段" to "Snippets", "格式" to "Format", "调试" to "Debug",
        "物理键盘" to "Hardware keyboard",
        "就绪" to "Ready", "编译中…" to "Building…", "运行中" to "Running",
        "构建成功" to "Build succeeded", "构建失败" to "Build failed",
        "编译输出" to "Output", "问题" to "Problems", "控制台" to "Console",
        "终端" to "Term", "调试（已暂停）" to "Debug (paused)", "调试（运行中）" to "Debug (running)",
        "点击右上角的 ✓ 编译，或点击 ▶ 编译并运行。" to "Tap Build or Run in the top bar to compile or run.",
        "没有错误或警告 🎉" to "No errors or warnings 🎉",
        "编译或实时检查后，错误与警告会显示在这里。" to "Build or live-check to see diagnostics here",
        "运行程序后，输出与交互会显示在这里。" to "Program output and interaction appear here.",
        "调试运行 (LLDB)" to "Debug (LLDB)",
        "内存检查运行 (ASan/UBSan)" to "Run with ASan/UBSan",
        "格式化当前文件" to "Format current file",
        "工程搜索…" to "Search project…", "项目符号…" to "Project symbols…",
        "重新构建" to "Rebuild", "清理构建" to "Clean build",
        "语法检查当前文件" to "Syntax check file",
        "检查中文标点" to "Check full-width punctuation",
        "修复中文标点" to "Fix full-width punctuation",
        "快速打开文件… (Ctrl+P)" to "Quick open… (Ctrl+P)",
        "命令面板… (Ctrl+Shift+P)" to "Command palette… (Ctrl+Shift+P)",
        "跳转到定义 (F12)" to "Go to definition (F12)",
        "查找引用 (Shift+F12)" to "Find references (Shift+F12)",
        "打开终端 (Ctrl+T)" to "Open terminal (Ctrl+T)",
        "Git 面板" to "Git panel",
        "构建全部工程" to "Build all projects",
        "任务列表 (TODO/FIXME)" to "Task list (TODO/FIXME)",
        "导出 compile_commands.json" to "Export compile_commands.json",
        "编译选项…" to "Compiler options…", "设置" to "Settings",
        "新建文件…" to "New file…", "关闭项目" to "Close project",
        "插入代码片段…" to "Insert snippet…",
        "查找 / 替换" to "Find / Replace", "增大字号" to "Increase font",
        "减小字号" to "Decrease font", "转到行…" to "Go to line…",
        "调用栈" to "Call stack", "变量" to "Variables", "断点" to "Breakpoints",
        "求值" to "Evaluate",
        "监视表达式，例如 total 或 argv[0]" to "Watch expression, e.g. total or argv[0]",
        "继续" to "Continue", "跳过" to "Step over", "进入" to "Step into", "跳出" to "Step out",
        "断点条件" to "Breakpoint condition",
        "留空表示无条件；条件由 lldb 在命中点求值。" to "Empty means unconditional; lldb evaluates it when hit.",
        "终端 · 工程目录" to "Terminal · project folder",
        "终端 · ROOT" to "Terminal · ROOT",
        "PTY 会话：输入命令后按回车执行（支持 cd、环境变量与交互式提示）" to "PTY session: type a command and press Enter (cd, env vars, prompts supported)",
        "命令…" to "Command…",
        "尚未初始化 Git 仓库" to "Git repo not initialized",
        "在工程目录运行 git init 后，这里会显示改动文件、暂存与提交。" to "Run git init in the project to see changes, stage and commit.",
        "工作区干净" to "Working tree clean",
        "暂存全部" to "Stage all",
        "提交更改" to "Commit changes", "差异" to "Diff", "提交历史" to "Commit history",
        "快速打开文件" to "Quick open", "输入文件名片段…" to "Type a file name…",
        "没有 TODO / FIXME / HACK / XXX 标记" to "No TODO / FIXME / HACK / XXX markers",
        "转到行" to "Go to line",
        "替换" to "Replace", "全部替换" to "Replace all",
        "编辑器" to "Editor",
        "显示行号" to "Show line numbers", "自动缩进" to "Auto indent",
        "自动补全括号" to "Auto-close brackets",
        "界面主题" to "Theme", "深色" to "Dark", "浅色" to "Light", "跟随系统" to "System",
        "自动修正中文标点(输入时与编译前)" to "Auto-fix full-width punctuation (typing & build)",
        "连接物理键盘时隐藏软键盘" to "Hide soft keyboard with hardware keyboard",
        "桌面模式(鼠标/触控板优化)" to "Desktop mode (mouse/trackpad)",
        "自动" to "Auto", "始终" to "Always",
        "自动：检测到鼠标或触控板时显示文件侧栏，并启用悬停与右键菜单。" to "Auto: show the file sidebar and pointer enhancements when a mouse/trackpad is connected.",
        "实时语法检查(编辑后自动保存并检查)" to "Live syntax check (auto-save & check)",
        "clang-format 风格" to "clang-format style", "字号" to "Font size",
        "语言" to "Language", "中文" to "中文", "English" to "English",
        "终端以 root 运行(需要 su 授权)" to "Run terminal as root (requires su)",
        "检测 root" to "Detect root",
        "root 状态:未检测" to "root: not checked",
        "root 状态:可用(uid=0)" to "root: available (uid=0)",
        "root 状态:不可用" to "root: unavailable",
        "关于 / 开源许可" to "About / Licenses",
        "开源许可与致谢" to "Licenses & credits",
        "工具链从哪里来" to "Where the toolchain comes from",
        "第三方组件" to "Third-party components",
        "构建配置" to "Build configuration", "构建目标" to "Build target",
        "工程依赖" to "Project dependencies", "构建命令与文件" to "Build commands & files",
        "第三方库" to "Third-party libraries", "高级" to "Advanced",
        "选择依赖工程" to "Choose dependencies",
        "保存并编译" to "Save & build", "重置" to "Reset",
        "目标名称" to "Target name", "优化等级" to "Optimization",
        "包含目录" to "Include dirs", "库目录" to "Library dirs", "链接库" to "Link libraries",
        "宏定义" to "Defines", "额外编译参数" to "Extra compile flags",
        "额外链接参数" to "Extra link flags", "排除文件" to "Exclude files",
        "预构建命令" to "Pre-build command", "后构建命令" to "Post-build command",
        "运行参数" to "Run arguments", "运行目录" to "Working directory",
        "环境变量" to "Environment variables",
        "准备 C++ 编译器" to "Set up the C++ compiler",
        "开始安装" to "Install", "重新安装" to "Reinstall",
        "下载镜像" to "Download mirror",
        "正在安装…" to "Installing…", "正在解压工具链…" to "Extracting toolchain…",
        "工具链已就绪" to "Toolchain ready",
        "卸载工具链" to "Uninstall toolchain",
        "正在启动 C++ 工坊…" to "Starting C++ Craft…",
        "未打开任何文件" to "No file open",
        "新建文件" to "New file",
        "已保存" to "Saved", "已复制" to "Copied",
        "已取消构建" to "Build cancelled",
        "没有需要修复的中文标点" to "No full-width punctuation to fix",
        "没有发现中文标点或全角字符" to "No full-width characters found",
    )
}

fun T(zh: String): String = I18n.t(zh)
