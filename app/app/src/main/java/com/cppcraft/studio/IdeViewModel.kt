package com.cppcraft.studio

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cppcraft.studio.data.CompilerOptions
import com.cppcraft.studio.data.EditorSettings
import com.cppcraft.studio.data.Project
import com.cppcraft.studio.data.ProjectStore
import com.cppcraft.studio.engine.BuildEngine
import com.cppcraft.studio.engine.CompilerInvocation
import com.cppcraft.studio.engine.ProgramRunner
import com.cppcraft.studio.engine.DebugSession
import com.cppcraft.studio.engine.DebugFrame
import com.cppcraft.studio.engine.DebugVariable
import com.cppcraft.studio.engine.SourceChecker
import com.cppcraft.studio.engine.SymbolSearch
import com.cppcraft.studio.engine.DiagnosticHelp
import com.cppcraft.studio.i18n.I18n
import com.cppcraft.studio.data.CompletionStats
import com.cppcraft.studio.data.AiConfig
import com.cppcraft.studio.data.AiSettings
import com.cppcraft.studio.engine.AiClient
import com.cppcraft.studio.engine.LspClient
import com.cppcraft.studio.engine.GitManager
import com.cppcraft.studio.engine.PtyTerminal
import com.cppcraft.studio.engine.ToolchainManager
import com.cppcraft.studio.editor.CompletionEngine
import com.cppcraft.studio.editor.CompletionItem
import com.cppcraft.studio.editor.ProjectSymbols
import com.cppcraft.studio.editor.SymbolEntry
import com.cppcraft.studio.data.ProjectSearch
import com.cppcraft.studio.data.TaskScanner
import com.cppcraft.studio.data.SearchHit
import com.cppcraft.studio.templates.ProjectTemplate
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Boot, Toolchain, Projects, Workspace, BuildOptions, Settings, About, Ai }

enum class PanelTab { Build, Problems, Console, Debug, Terminal, Git }

data class OpenTab(
    val file: File,
    val relative: String,
    val value: TextFieldValue,
    val dirty: Boolean = false,
)

class IdeViewModel(app: Application) : AndroidViewModel(app) {

    val toolchain = ToolchainManager(app.applicationContext)
    private val store = ProjectStore(File(app.filesDir, "projects"))
    private val aiSettings = AiSettings(app.applicationContext)
    private val prefs = app.getSharedPreferences("cppcraft", Context.MODE_PRIVATE)
    private val invocation = CompilerInvocation(toolchain)
    private val buildEngine = BuildEngine(toolchain, invocation)
    private val runner = ProgramRunner()

    var settings by mutableStateOf(EditorSettings.load(prefs))
        private set

    var screen by mutableStateOf(Screen.Boot)
        private set

    var projects by mutableStateOf<List<Project>>(emptyList())
        private set

    var project by mutableStateOf<Project?>(null)
        private set

    var tabs by mutableStateOf<List<OpenTab>>(emptyList())
        private set

    var activeTab by mutableStateOf(0)
        private set

    var buildLog by mutableStateOf("")
        private set
    var diagnostics by mutableStateOf<List<BuildEngine.Diagnostic>>(emptyList())
        private set
    var building by mutableStateOf(false)
        private set
    var buildStep by mutableStateOf("")
        private set
    var lastBuildSuccess by mutableStateOf<Boolean?>(null)
        private set
    var lastBuildMillis by mutableStateOf(0L)
        private set

    var console by mutableStateOf("")
        private set
    var running by mutableStateOf(false)
        private set
    var consoleInput by mutableStateOf("")
        private set
    var lastExitCode by mutableStateOf<Int?>(null)
        private set

    // ---- debugger ----
    var debugging by mutableStateOf(false)
        private set
    var debugStopped by mutableStateOf(false)
        private set
    var debugStatus by mutableStateOf("")
        private set
    var debugOutput by mutableStateOf("")
        private set
    var debugFrames by mutableStateOf<List<DebugFrame>>(emptyList())
        private set
    var debugVariables by mutableStateOf<Map<String, List<DebugVariable>>>(emptyMap())
        private set
    var breakpoints by mutableStateOf<Map<String, List<Int>>>(emptyMap())
        private set
    private var debugSession: DebugSession? = null

    var panelHeight by mutableStateOf(210f)
        private set

    fun dragPanelHeight(delta: Float) {
        // delta < 0 moves the handle up (taller panel)
        panelHeight = (panelHeight - delta).coerceIn(140f, 520f)
    }

    var panelTab by mutableStateOf(PanelTab.Build)
        private set
    var panelExpanded by mutableStateOf(true)
        private set

    var jumpLine by mutableStateOf<Int?>(null)
    var jumpRequest by mutableStateOf(0)

    /** Diagnostics produced by the background syntax checker (clang -fsyntax-only). */
    var liveDiagnostics by mutableStateOf<List<BuildEngine.Diagnostic>>(emptyList())
        private set
    var liveChecking by mutableStateOf(false)
        private set
    private var liveJob: Job? = null
    private var liveCheckedText: String? = null

    // ---- code completion ----
    var completionItems by mutableStateOf<List<CompletionItem>>(emptyList())
        private set
    private var completionPrefix: String = ""
    private var completionAfterDot: Boolean = false
    private val completionStats by lazy { CompletionStats(getApplication()) }

    private var semanticJob: Job? = null
    private var wordCacheFor: String? = null
    private var wordCache: Set<String> = emptySet()

    // ---- project search ----
    var searchVisible by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var searchCaseSensitive by mutableStateOf(false)
    var searchRegex by mutableStateOf(false)
    var searchHits by mutableStateOf<List<SearchHit>>(emptyList())
        private set
    var searchRunning by mutableStateOf(false)
        private set

    var installing by mutableStateOf(false)
        private set
    var installProgress by mutableStateOf(0f)
        private set
    var installMessage by mutableStateOf("")
        private set
    var installError by mutableStateOf<String?>(null)
        private set
    var toolchainVersion by mutableStateOf<String?>(null)
        private set

    var message by mutableStateOf<String?>(null)
    var snackbarNonce by mutableStateOf(0)
        private set

    private var buildJob: Job? = null
    private var logBuilder = StringBuilder()
    private var consoleBuilder = StringBuilder()
    private var lastLogPublish = 0L
    private var lastConsolePublish = 0L
    private val undoStacks = HashMap<String, MutableList<TextFieldValue>>()
    private val redoStacks = HashMap<String, MutableList<TextFieldValue>>()

    val activeFile: OpenTab? get() = tabs.getOrNull(activeTab)

    init {
        refreshToolchainState()
        projects = store.list()
        screen = when {
            !toolchain.isSupported -> Screen.Toolchain
            !toolchain.isInstalled() -> Screen.Toolchain
            else -> Screen.Projects
        }
    }

    fun refreshToolchainState() {
        toolchainVersion = toolchain.installedInfo()?.optString("version")?.takeIf { it.isNotBlank() }
        if (toolchainVersion == null && toolchain.isInstalled()) {
            toolchainVersion = "Clang " + com.cppcraft.studio.engine.ToolchainManifest.CLANG_VERSION + " (已安装)"
        }
    }

    // ---------------------------------------------------------------- toolchain

    fun installToolchain(mirrorIndex: Int = settings.mirrorIndex) {
        if (installing) return
        installing = true
        installError = null
        installProgress = 0f
        installMessage = "准备下载…"
        viewModelScope.launch {
            try {
                toolchain.install(mirrorIndex) { p ->
                    installProgress = p.fraction
                    installMessage = p.message
                }
                refreshToolchainState()
                installing = false
                screen = Screen.Projects
                toast("工具链安装成功")
            } catch (e: Exception) {
                android.util.Log.e("CppCraft", "toolchain install failed", e)
                val cause = e.cause
                installError = (e.message ?: e.javaClass.simpleName) +
                    if (cause?.message != null) " (" + cause.javaClass.simpleName + ": " + cause.message + ")" else ""
                installMessage = "安装失败"
                installing = false
            }
        }
    }

    fun removeToolchain() {
        viewModelScope.launch {
            toolchain.uninstall()
            toolchainVersion = null
            refreshToolchainState()
            screen = Screen.Toolchain
        }
    }

    // ---------------------------------------------------------------- projects

    fun refreshProjects() {
        projects = store.list()
    }

    fun openProject(p: Project, navigate: Boolean = true) {
        stopDebugSession()
        stopLsp()
        stopTerminal()
        liveDiagnostics = emptyList()
        completionItems = emptyList()
        semanticJob?.cancel()
        lspState = ""
        project = p
        tabs = emptyList()
        activeTab = 0
        buildLog = ""
        diagnostics = emptyList()
        console = ""
        lastBuildSuccess = null
        lastExitCode = null
        panelTab = PanelTab.Build
        if (navigate) screen = Screen.Workspace
        refreshWordCache(force = true)
        loadBreakpoints(p)
        loadBreakpointConditions(p)
        val first = p.sources().firstOrNull()
            ?: p.dir.listFiles()?.firstOrNull { it.isFile && it.extension.lowercase() in setOf("h", "hpp") }
        if (first != null) openFile(first)
        ensureLsp(p)
        refreshGit(p)
    }

    fun closeProject() {
        saveAll()
        stopDebugSession()
        stopLsp()
        stopTerminal()
        project = null
        tabs = emptyList()
        refreshProjects()
        screen = Screen.Projects
    }

    fun exportProjectZip(project: Project, output: java.io.OutputStream): Boolean {
        return try {
            java.util.zip.ZipOutputStream(output).use { zip ->
                val root = project.dir
                root.walkTopDown()
                    .filter { f -> f.isFile && !f.path.contains("/build/") && !f.path.contains("/.git/") }
                    .forEach { f ->
                        val rel = f.relativeTo(root).invariantSeparatorsPath
                        zip.putNextEntry(java.util.zip.ZipEntry(rel))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
            toast("已导出工程 " + project.name)
            true
        } catch (e: Exception) {
            toast("导出失败: " + (e.message ?: ""))
            false
        }
    }

    fun importProjectZip(input: java.io.InputStream, name: String): Boolean {
        return try {
            val cache = File(getApplication<Application>().cacheDir, "import-" + System.currentTimeMillis() + ".zip")
            input.use { src -> cache.outputStream().use { src.copyTo(it) } }
            val imported = if (store.isSolutionFile(cache)) {
                store.importSolution(cache)
            } else {
                listOf(store.importZip(cache.inputStream(), name))
            }
            cache.delete()
            projects = store.list()
            if (imported.size > 1) {
                toast("已导入解决方案:" + imported.size + " 个工程")
            } else {
                toast("已导入工程 " + (imported.firstOrNull()?.name ?: name))
            }
            true
        } catch (e: Exception) {
            toast("导入失败: " + (e.message ?: ""))
            false
        }
    }

    fun exportSolution(projects: List<Project>, output: java.io.OutputStream, name: String): Boolean {
        return try {
            store.exportSolution(projects, output, name)
            toast("已打包 " + projects.size + " 个工程到解决方案")
            true
        } catch (e: Exception) {
            toast("打包失败: " + (e.message ?: ""))
            false
        }
    }

    /** Test/backup friendly: writes the solution into the app's files/solutions directory. */
    fun exportSolutionToAppDir(projects: List<Project>, name: String): File? {
        return try {
            val dir = File(getApplication<Application>().filesDir, "solutions")
            dir.mkdirs()
            val file = File(dir, name.ifBlank { "solution" } + ".cppsln")
            file.outputStream().use { store.exportSolution(projects, it, name) }
            toast("已写入 " + file.absolutePath)
            file
        } catch (e: Exception) {
            toast("打包失败: " + (e.message ?: ""))
            null
        }
    }

    // ---------------------------------------------------------------- solution build / tasks

    var taskItems by mutableStateOf<List<TaskScanner.Task>>(emptyList())
        private set
    var showTasks by mutableStateOf(false)
        private set

    fun scanTasks() {
        val p = project ?: return
        taskItems = TaskScanner.scan(p)
        showTasks = true
    }

    fun closeTasks() {
        showTasks = false
    }

    fun buildAll() {
        val all = store.list()
        if (all.isEmpty()) {
            toast("没有工程可构建")
            return
        }
        if (building) return
        buildLog = ""
        logBuilder = StringBuilder()
        diagnostics = emptyList()
        lastBuildSuccess = null
        building = true
        buildStep = "构建全部工程…"
        panelTab = PanelTab.Build
        expandPanel()
        buildJob = viewModelScope.launch {
            var ok = 0
            var failed = 0
            for (p in all) {
                appendBuildLine("=== 构建工程: " + p.dir.name + " (" + p.options.targetType + ") ===")
                val deps = try { resolveDependencies(p) } catch (e: Exception) { emptyList() }
                val result = buildEngine.build(
                    p,
                    onLog = { line -> appendBuildLine(line) },
                    onStep = { buildStep = "[" + p.dir.name + "] " + it },
                    dependencies = deps,
                    profile = settings.buildProfile,
                )
                if (result.success) ok++ else {
                    failed++
                    diagnostics = diagnostics + result.diagnostics
                }
            }
            publishLog(force = true)
            building = false
            lastBuildSuccess = failed == 0
            buildStep = if (failed == 0) "全部构建成功(" + ok + " 个工程)" else "构建失败:" + failed + " 个工程"
            toast(buildStep)
        }
    }


    // ---------------------------------------------------------------- AI assistant

    data class AiChatItem(val role: String, val text: String, val toolName: String? = null)

    var aiConfig by mutableStateOf(aiSettings.load())
        private set
    var aiItems by mutableStateOf<List<AiChatItem>>(emptyList())
        private set
    var aiInput by mutableStateOf("")
        private set
    var aiSending by mutableStateOf(false)
        private set
    var aiError by mutableStateOf("")
        private set
    var aiSettingsOpen by mutableStateOf(false)
        private set
    var aiCanUndo by mutableStateOf(false)
        private set

    private val aiWire = ArrayList<JSONObject>()
    private var aiInitialized = false
    private var aiJob: Job? = null
    private val aiUndo = ArrayList<Pair<File, String?>>()

    fun openAi() {
        screen = Screen.Ai
    }

    /** Used by adb automation: open the AI screen and send a prompt. */
    fun openAiWithPrompt(prompt: String) {
        screen = Screen.Ai
        if (prompt.isNotBlank()) aiSend(prompt)
    }

    fun updateAiConfig(config: AiConfig) {
        aiConfig = config
        aiSettings.save(config)
    }

    fun updateAiInput(value: String) {
        aiInput = value
    }

    fun openAiSettings() {
        aiSettingsOpen = true
    }

    fun closeAiSettings() {
        aiSettingsOpen = false
    }

    fun clearAiChat() {
        aiItems = emptyList()
        aiWire.clear()
        aiInitialized = false
        aiError = ""
        aiCanUndo = aiUndo.isNotEmpty()
    }

    fun stopAi() {
        aiJob?.cancel()
        aiSending = false
    }

    fun aiSend(quick: String? = null) {
        val prompt = (quick ?: aiInput).trim()
        if (prompt.isEmpty() || aiSending) return
        if (aiConfig.apiKey.isBlank()) {
            aiError = "请先在 AI 设置里填写 API Key"
            aiSettingsOpen = true
            return
        }
        if (aiConfig.baseUrl.isBlank() || aiConfig.model.isBlank()) {
            aiError = "请先填写 Base URL 与模型名称"
            aiSettingsOpen = true
            return
        }
        aiInput = ""
        aiError = ""
        aiItems = aiItems + AiChatItem("user", prompt)
        aiSending = true
        aiJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!aiInitialized) {
                    aiWire += JSONObject().put("role", "system").put("content", aiSystemPrompt())
                    aiInitialized = true
                } else {
                    aiWire[0] = JSONObject().put("role", "system").put("content", aiSystemPrompt())
                }
                aiWire += JSONObject().put("role", "user").put("content", prompt)
                val client = AiClient(aiConfig.baseUrl, aiConfig.apiKey, aiConfig.model)
                var rounds = 0
                while (rounds < 8) {
                    rounds++
                    val reply = client.chat(aiWire, aiTools())
                    if (reply.toolCalls.isEmpty()) {
                        aiWire += JSONObject().put("role", "assistant").put("content", reply.content)
                        val text = reply.content.ifBlank { "(空回复)" }
                        onMain { aiItems = aiItems + AiChatItem("assistant", text) }
                        break
                    }
                    val assistant = JSONObject().put("role", "assistant").put("content", reply.content)
                    val calls = JSONArray()
                    for (call in reply.toolCalls) {
                        calls.put(
                            JSONObject()
                                .put("id", call.id)
                                .put("type", "function")
                                .put("function", JSONObject().put("name", call.name).put("arguments", call.arguments)),
                        )
                    }
                    assistant.put("tool_calls", calls)
                    aiWire += assistant
                    if (reply.content.isNotBlank()) {
                        onMain { aiItems = aiItems + AiChatItem("assistant", reply.content) }
                    }
                    for (call in reply.toolCalls) {
                        val preview = call.arguments.take(160)
                        onMain { aiItems = aiItems + AiChatItem("tool", preview, call.name) }
                        val result = try {
                            executeAiTool(call.name, call.arguments)
                        } catch (e: Exception) {
                            "工具执行失败: " + (e.message ?: "")
                        }
                        aiWire += JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", call.id)
                            .put("content", result)
                        onMain { aiItems = aiItems + AiChatItem("toolresult", result.take(900)) }
                    }
                }
            } catch (e: Exception) {
                val message = e.message ?: "请求失败"
                onMain {
                    aiError = message
                    aiItems = aiItems + AiChatItem("error", message)
                }
            } finally {
                onMain {
                    aiSending = false
                    aiCanUndo = aiUndo.isNotEmpty()
                }
            }
        }
    }

    private fun aiSystemPrompt(): String {
        val p = project
        val sb = StringBuilder()
        sb.append("你是 C++ 工坊(Android 上的 C++ IDE)内置的编程助手。")
        sb.append("你可以调用工具查看/修改项目文件、创建新项目、构建项目。")
        sb.append("修改文件前先用 read_file 确认内容；写文件用 write_file；创建新项目用 create_project。")
        sb.append("路径一律使用相对项目根目录的路径。保持代码可编译、风格一致，回复用简洁中文。")
        sb.append("\n\n当前环境: ABI=").append(toolchain.abi)
        if (p != null) {
            sb.append("\n项目: ").append(p.name).append(" 目录=").append(p.dir.name)
            sb.append(" 目标=").append(p.options.targetName.ifBlank { p.dir.name }).append(" (").append(p.options.targetType).append(")")
            sb.append(" 标准=").append(p.options.standard).append(" 构建配置=").append(settings.buildProfile)
            val files = p.sources().take(80).map { p.relativePath(it) }
            sb.append("\n源文件: ").append(files.joinToString(", "))
            val active = activeFile
            if (active != null) {
                sb.append("\n当前打开: ").append(active.relative)
                sb.append("\n--- 当前文件内容(截断) ---\n")
                sb.append(active.value.text.take(20_000))
                sb.append("\n--- 文件结束 ---")
            }
            if (diagnostics.isNotEmpty()) {
                sb.append("\n最近构建诊断(前 10 条):\n")
                diagnostics.take(10).forEach { d ->
                    sb.append("- ").append(d.relativeFile).append(":").append(d.line).append(": ").append(d.message).append("\n")
                }
            }
        } else {
            sb.append("\n当前没有打开工程,可以用 create_project 新建。")
        }
        return sb.toString()
    }

    private fun aiTools(): JSONArray {
        fun tool(name: String, description: String, props: JSONObject, required: JSONArray): JSONObject =
            JSONObject()
                .put("type", "function")
                .put("function", JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put("parameters", JSONObject()
                        .put("type", "object")
                        .put("properties", props)
                        .put("required", required)))
        val arr = JSONArray()
        arr.put(tool("list_files", "列出当前工程所有源文件", JSONObject(), JSONArray()))
        arr.put(tool(
            "read_file", "读取工程内某个文件的内容",
            JSONObject().put("path", JSONObject().put("type", "string").put("description", "相对工程根目录的路径,例如 src/main.cpp")),
            JSONArray().put("path"),
        ))
        arr.put(tool(
            "write_file", "写入(覆盖)工程内某个文件;目录不存在会自动创建",
            JSONObject()
                .put("path", JSONObject().put("type", "string").put("description", "相对工程根目录的路径"))
                .put("content", JSONObject().put("type", "string").put("description", "完整文件内容")),
            JSONArray().put("path").put("content"),
        ))
        arr.put(tool(
            "create_project", "新建一个可执行 C++ 工程并打开它",
            JSONObject()
                .put("name", JSONObject().put("type", "string").put("description", "工程名称,如 Snake"))
                .put("main_cpp", JSONObject().put("type", "string").put("description", "src/main.cpp 的完整内容")),
            JSONArray().put("name").put("main_cpp"),
        ))
        arr.put(tool("build", "构建当前工程并返回编译输出", JSONObject(), JSONArray()))
        arr.put(tool("get_diagnostics", "读取当前工程的诊断列表", JSONObject(), JSONArray()))
        return arr
    }

    private fun aiResolve(path: String): File? {
        val p = project ?: return null
        val clean = path.replace('\\', '/').trimStart('/')
        if (clean.isEmpty() || clean.contains("..")) return null
        val file = File(p.dir, clean)
        val base = p.dir.canonicalPath
        val canonical = try { file.canonicalPath } catch (e: Exception) { return null }
        return if (canonical == base || canonical.startsWith(base + File.separator)) file else null
    }

    private suspend fun executeAiTool(name: String, argsJson: String): String {
        val args = try { JSONObject(argsJson.ifBlank { "{}" }) } catch (e: Exception) { JSONObject() }
        return when (name) {
            "list_files" -> {
                val p = project ?: return "没有打开工程"
                val files = p.sources().map { p.relativePath(it) + " (" + it.length() + "B)" }
                files.joinToString("\n").ifBlank { "工程里没有源文件" }
            }
            "read_file" -> {
                val file = aiResolve(args.optString("path")) ?: return "路径不合法或没有工程"
                if (!file.exists() || !file.isFile) return "文件不存在: " + args.optString("path")
                val text = file.readText()
                "文件 " + args.optString("path") + " (" + text.length + " 字节):\n" + text.take(40_000)
            }
            "write_file" -> {
                val file = aiResolve(args.optString("path")) ?: return "路径不合法或没有工程"
                val content = args.optString("content")
                file.parentFile?.mkdirs()
                val old = if (file.exists()) file.readText() else null
                file.writeText(content)
                aiUndo += file to old
                onMain {
                    tabs = tabs.map { tab ->
                        if (tab.file.absolutePath == file.absolutePath) {
                            tab.copy(value = TextFieldValue(content), dirty = false)
                        } else tab
                    }
                    refreshWordCache(force = true)
                }
                "已写入 " + args.optString("path") + " (" + content.length + " 字节)"
            }
            "create_project" -> {
                val projectName = args.optString("name").ifBlank { "AIProject" }
                val main = args.optString("main_cpp").ifBlank {
                    "#include <iostream>\n\nint main() {\n    std::cout << \"Hello\" << std::endl;\n    return 0;\n}\n"
                }
                val created = store.create(projectName, mapOf("src/main.cpp" to main))
                onMain {
                    projects = store.list()
                    openProject(created, navigate = false)
                }
                "已创建工程 " + created.name + " (目录 " + created.dir.name + "), src/main.cpp 已写入"
            }
            "build" -> {
                val p = project ?: return "没有打开工程"
                val deps = try { resolveDependencies(p) } catch (e: Exception) { emptyList() }
                val result = buildEngine.build(p, dependencies = deps, profile = settings.buildProfile)
                onMain {
                    diagnostics = result.diagnostics
                    lastBuildSuccess = result.success
                    buildLog = result.log
                    publishLog(force = true)
                }
                (if (result.success) "构建成功" else "构建失败") + "(" + result.elapsedMs + "ms),日志尾部:\n" +
                    result.log.takeLast(2500)
            }
            "get_diagnostics" -> {
                if (diagnostics.isEmpty()) "没有诊断"
                else diagnostics.take(30).joinToString("\n") { d ->
                    d.relativeFile + ":" + d.line + ":" + d.column + " " + d.severity + ": " + d.message
                }
            }
            else -> "未知工具: " + name
        }
    }

    fun undoAiChanges() {
        if (aiUndo.isEmpty()) return
        for ((file, old) in aiUndo.asReversed()) {
            try {
                if (old == null) file.delete() else file.writeText(old)
            } catch (ignored: Exception) {
            }
        }
        aiUndo.clear()
        aiCanUndo = false
        tabs = tabs.map { tab ->
            if (tab.file.exists()) {
                val text = try { tab.file.readText() } catch (e: Exception) { tab.value.text }
                tab.copy(value = TextFieldValue(text), dirty = false)
            } else tab
        }
        toast("已撤销 AI 对文件的修改")
    }

    // ---------------------------------------------------------------- root terminal

    var rootAvailable by mutableStateOf(false)
        private set
    var rootChecked by mutableStateOf(false)
        private set

    fun detectRoot() {
        viewModelScope.launch(Dispatchers.IO) {
            val available = try {
                val pb = ProcessBuilder("/system/bin/sh", "-c", "su -c id")
                pb.redirectErrorStream(true)
                val proc = pb.start()
                val text = proc.inputStream.bufferedReader().readText()
                val finished = proc.waitFor()
                finished == 0 && text.contains("uid=0")
            } catch (e: Exception) {
                false
            }
            onMain {
                rootAvailable = available
                rootChecked = true
                toast(if (available) "已检测到 root(su 可用)" else "未检测到 root")
            }
        }
    }

    fun setTerminalRoot(enabled: Boolean) {
        updateSettings(settings.copy(terminalRoot = enabled))
        if (enabled && !rootChecked) detectRoot()
        if (enabled && !rootAvailable) toast("已开启 root 终端,但尚未检测到 su;启动时会回退为普通 shell")
        stopTerminal()
    }

    fun createProject(name: String, template: ProjectTemplate) {
        val p = store.create(name.ifBlank { template.name }, template.files)
        projects = store.list()
        openProject(p)
    }

    fun deleteProject(p: Project, alsoDeleteFiles: Boolean = true) {
        if (alsoDeleteFiles && p.dir.exists()) p.dir.deleteRecursively()
        projects = store.list()
    }

    fun renameProject(p: Project, newName: String) {
        store.rename(p, newName)
        projects = store.list()
        if (project?.dir == p.dir) project = p
    }

    fun updateOptions(options: CompilerOptions) {
        val p = project ?: return
        p.options = options
        store.save(p)
        project = p
    }

    // ---------------------------------------------------------------- files

    fun projectTree(): List<File> {
        val p = project ?: return emptyList()
        return p.dir.walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.isFile }
            .filter { it.extension.lowercase() in setOf("cpp", "cc", "cxx", "c", "h", "hpp", "hxx", "txt", "md", "json") }
            .sortedBy { it.absolutePath.lowercase() }
            .toList()
    }

    fun openFile(file: File) {
        // LSP document sync is handled after the tab is created.
        val p = project ?: return
        val existing = tabs.indexOfFirst { it.file.absolutePath == file.absolutePath }
        if (existing >= 0) {
            activeTab = existing
            rememberRecent(file)
            return
        }
        val text = try {
            if (file.length() > 2_500_000) "// 文件过大，暂不支持在编辑器中打开"
            else file.readText()
        } catch (e: Exception) {
            "// 读取失败: " + (e.message ?: "")
        }
        val tab = OpenTab(file = file, relative = p.relativePath(file), value = TextFieldValue(text))
        tabs = tabs + tab
        activeTab = tabs.size - 1
        undoStacks[file.absolutePath] = mutableListOf()
        redoStacks[file.absolutePath] = mutableListOf()
        rememberRecent(file)
        lsp?.open(file, text)
    }

    fun closeOtherTabs(index: Int) {
        val keep = tabs.getOrNull(index) ?: return
        tabs = listOf(keep)
        activeTab = 0
    }

    fun closeTab(index: Int) {
        val t = tabs.getOrNull(index) ?: return
        if (t.dirty) saveTab(t)
        lsp?.close(t.file)
        tabs = tabs.filterIndexed { i, _ -> i != index }
        if (activeTab >= tabs.size) activeTab = (tabs.size - 1).coerceAtLeast(0)
        undoStacks.remove(t.file.absolutePath)
        redoStacks.remove(t.file.absolutePath)
    }

    fun selectTab(index: Int) {
        if (index in tabs.indices) activeTab = index
    }

    fun onEditorValueChange(rawValue: TextFieldValue) {
        val t = activeFile ?: return
        val old = t.value
        var newValue = rawValue
        if (settings.autoFixPunctuation) {
            val corrected = SourceChecker.correctTyped(old.text, newValue.text)
            if (corrected != null) {
                val delta = corrected.length - newValue.text.length
                val start = (newValue.selection.start + delta).coerceIn(0, corrected.length)
                val end = (newValue.selection.end + delta).coerceIn(0, corrected.length)
                newValue = newValue.copy(text = corrected, selection = TextRange(start, end))
            }
        }
        val adjusted = adjustEdit(t, old, newValue)
        val undo = undoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }
        if (adjusted.text != old.text) {
            if (undo.isEmpty() || undo.last().text != old.text) {
                undo.add(old)
                if (undo.size > 200) undo.removeAt(0)
                redoStacks[t.file.absolutePath]?.clear()
            }
        }
        tabs = tabs.mapIndexed { i, tab ->
            if (i == activeTab) tab.copy(value = adjusted, dirty = adjusted.text != tab.value.text || tab.dirty) else tab
        }
        if (settings.autoSave) {
            autoSaveJob?.cancel()
            autoSaveJob = viewModelScope.launch {
                kotlinx.coroutines.delay(1200)
                val current = activeFile ?: return@launch
                if (current.dirty) saveTab(current)
            }
        }
        refreshCompletions(adjusted)
        scheduleLiveCheck()
        scheduleLspChange()
    }

    private fun scheduleLiveCheck() {
        if (!settings.liveSyntaxCheck) return
        if (building) return
        val tab = activeFile ?: return
        val p = project ?: return
        if (!toolchain.isInstalled()) return
        liveJob?.cancel()
        liveJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1200)
            val text = tab.value.text
            if (text == liveCheckedText) return@launch
            val current = tabs.firstOrNull { it.file.absolutePath == tab.file.absolutePath } ?: return@launch
            if (current.dirty) saveTab(current)
            liveChecking = true
            val result = withContext(Dispatchers.IO) { buildEngine.syntaxCheck(p, tab.file) }
            liveCheckedText = text
            if (activeFile?.file?.absolutePath == tab.file.absolutePath) {
                liveDiagnostics = result.diagnostics
            }
            liveChecking = false
        }
    }

    fun formatCurrentFile() {
        val tab = activeFile ?: return
        val p = project ?: return
        if (!toolchain.isInstalled()) {
            toast("请先安装工具链")
            return
        }
        saveTab(tab)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                buildEngine.formatFile(p, tab.file, settings.formatStyle)
            }
            if (ok) {
                val text = runCatching { tab.file.readText() }.getOrDefault(tab.value.text)
                tabs = tabs.map {
                    if (it.file.absolutePath == tab.file.absolutePath) it.copy(value = TextFieldValue(text, TextRange(0)), dirty = false) else it
                }
                liveDiagnostics = emptyList()
                toast("已用 clang-format (" + settings.formatStyle + ") 格式化")
            } else {
                toast("格式化失败(工具链中缺少 clang-format?)")
            }
        }
    }

    fun toggleBuildExclusion(file: File) {
        val p = project ?: return
        val rel = p.relativePath(file)
        val patterns = p.options.excludeFiles.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (patterns.contains(rel)) patterns.remove(rel) else patterns.add(rel)
        p.options = p.options.copy(excludeFiles = patterns.joinToString(","))
        store.save(p)
        project = p
        toast(if (patterns.contains(rel)) "已从构建排除" else "已加入构建")
    }

    fun isBuildExcluded(file: File): Boolean {
        val p = project ?: return false
        return p.options.excludeFiles.split(',', ';').map { it.trim() }.any { it == p.relativePath(file) }
    }

    fun dismissCompletions() {
        completionItems = emptyList()
    }

    private fun refreshCompletions(value: TextFieldValue) {
        if (!value.selection.collapsed) {
            completionItems = emptyList()
            return
        }
        val text = value.text
        val caret = value.selection.start.coerceIn(0, text.length)
        var start = caret
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_' || text[start - 1] == ':')) start--
        val rawPrefix = text.substring(start, caret)
        val prefix = rawPrefix.substringAfterLast("::")
        val before = if (start > 0) text[start - 1] else ' '
        val afterDot = before == '.' || (start > 1 && text[start - 2] == '-' && before == '>')
        if (prefix.isEmpty() && !afterDot) {
            completionItems = emptyList()
            return
        }
        refreshWordCache(false)
        completionPrefix = prefix
        completionAfterDot = afterDot
        completionItems = CompletionEngine.suggest(prefix, afterDot, wordCache)
            .sortedWith(compareByDescending { completionStats.count(it.label) })
        scheduleSemanticCompletion(value, caret)
    }

    /** Parser-based completions from clang, replacing the heuristic list when ready. */
    private fun scheduleSemanticCompletion(value: TextFieldValue, caret: Int) {
        if (!toolchain.isInstalled()) return
        val p = project ?: return
        val tab = activeFile ?: return
        semanticJob?.cancel()
        semanticJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1400)
            if (building) return@launch
            val current = tabs.firstOrNull { it.file.absolutePath == tab.file.absolutePath } ?: return@launch
            if (current.value.selection.start != caret) return@launch
            if (completionItems.isEmpty()) return@launch
            val text = current.value.text
            if (text.length > 300_000) return@launch
            if (current.dirty) saveTab(current)
            val line = text.take(caret).count { it == '\n' } + 1
            val col = caret - text.lastIndexOf('\n', caret - 1)
            val client = lsp
            if (client != null && client.ready) {
                client.completion(tab.file, line, col) { pairs ->
                    onMain {
                        if (pairs.isEmpty()) return@onMain
                        if (activeFile?.file?.absolutePath != tab.file.absolutePath) return@onMain
                        if (completionItems.isEmpty()) return@onMain
                        completionItems = pairs.take(12).map { (label, detail) ->
                            CompletionItem(label, com.cppcraft.studio.editor.CompletionKind.Semantic, detail)
                        }
                    }
                }
                return@launch
            }
            val deps = try { resolveDependencies(p) } catch (e: Exception) { emptyList() }
            val items = buildEngine.codeCompletion(p, tab.file, line, col, deps)
            if (items.isEmpty()) return@launch
            if (activeFile?.file?.absolutePath != tab.file.absolutePath) return@launch
            if (completionItems.isEmpty()) return@launch
            completionItems = items.take(12).map {
                CompletionItem(it.label, com.cppcraft.studio.editor.CompletionKind.Semantic, it.detail)
            }
        }
    }

    fun applyCompletion(item: CompletionItem) {
        completionStats.record(item.label)
        val tab = activeFile ?: return
        val value = tab.value
        val text = value.text
        val caret = value.selection.start.coerceIn(0, text.length)
        var start = caret
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_' || text[start - 1] == ':')) start--
        val newText = text.substring(0, start) + item.label + text.substring(caret)
        val newCaret = start + item.label.length
        undoStacks.getOrPut(tab.file.absolutePath) { mutableListOf() }.add(value)
        tabs = tabs.mapIndexed { i, t -> if (i == activeTab) t.copy(value = TextFieldValue(newText, TextRange(newCaret)), dirty = true) else t }
        completionItems = emptyList()
    }

    private fun refreshWordCache(force: Boolean) {
        val p = project ?: return
        if (!force && wordCacheFor == p.dir.absolutePath) return
        wordCache = try {
            val words = HashSet<String>()
            for (file in ProjectSearch.textFiles(p)) {
                if (file.length() > 400_000) continue
                val text = runCatching { file.readText() }.getOrNull() ?: continue
                for (m in Regex("[A-Za-z_]\\w{2,}").findAll(text)) {
                    words.add(m.value)
                    if (words.size > 20_000) break
                }
            }
            words
        } catch (e: Exception) {
            emptySet()
        }
        wordCacheFor = p.dir.absolutePath
    }

    // ---------------------------------------------------------------- search

    fun runProjectSearch(query: String, caseSensitive: Boolean, regex: Boolean) {
        val p = project ?: return
        saveAll()
        searchQuery = query
        searchCaseSensitive = caseSensitive
        searchRegex = regex
        searchRunning = true
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) { ProjectSearch.search(p, query, caseSensitive, regex) }
            searchHits = hits
            searchRunning = false
        }
    }

    fun replaceAllInProject(query: String, replacement: String, caseSensitive: Boolean, regex: Boolean) {
        val p = project ?: return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                ProjectSearch.replaceAll(p, query, replacement, caseSensitive, regex)
            }
            // Reload open, clean buffers from disk.
            tabs = tabs.map { tab ->
                val text = runCatching { tab.file.readText() }.getOrDefault(tab.value.text)
                tab.copy(value = TextFieldValue(text), dirty = false)
            }
            wordCacheFor = null
            searchHits = withContext(Dispatchers.IO) { ProjectSearch.search(p, query, caseSensitive, regex) }
            toast("已替换 " + count + " 处")
        }
    }

    fun openSearchHit(hit: SearchHit) {
        openFile(hit.file)
        gotoLine(hit.line)
    }

    fun projectSymbols(): List<SymbolEntry> {
        val p = project ?: return emptyList()
        return runCatching { ProjectSymbols.parse(p) }.getOrDefault(emptyList())
    }

    fun buildAndRunSanitized() {
        val p = project ?: return
        if (building) return
        if (p.options.targetType != "exe") {
            toast("内存检查仅适用于可执行文件目标")
            return
        }
        saveAll()
        buildLog = ""
        logBuilder = StringBuilder()
        if (!prepareSources(p)) return
        building = true
        diagnostics = emptyList()
        lastBuildSuccess = null
        buildStep = "内存检查构建…"
        panelTab = PanelTab.Build
        panelExpanded = true
        buildJob = viewModelScope.launch {
            val result = buildEngine.build(
                p,
                onLog = { line -> appendBuildLine(line) },
                onStep = { buildStep = it },
                sanitize = true,
                profile = settings.buildProfile,
            )
            publishLog(force = true)
            building = false
            lastBuildSuccess = result.success
            lastBuildMillis = result.elapsedMs
            diagnostics = result.diagnostics
            buildStep = if (result.success) "内存检查构建成功" else "内存检查构建失败"
            if (result.diagnostics.isNotEmpty()) panelTab = PanelTab.Problems
            if (result.success) runProgram()
        }
    }

    fun undo() {
        val t = activeFile ?: return
        val undo = undoStacks[t.file.absolutePath] ?: return
        if (undo.isEmpty()) return
        val prev = undo.removeAt(undo.size - 1)
        redoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }.add(t.value)
        tabs = tabs.mapIndexed { i, tab -> if (i == activeTab) tab.copy(value = prev, dirty = true) else tab }
    }

    fun redo() {
        val t = activeFile ?: return
        val redo = redoStacks[t.file.absolutePath] ?: return
        if (redo.isEmpty()) return
        val next = redo.removeAt(redo.size - 1)
        undoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }.add(t.value)
        tabs = tabs.mapIndexed { i, tab -> if (i == activeTab) tab.copy(value = next, dirty = true) else tab }
    }

    private fun adjustEdit(tab: OpenTab, old: TextFieldValue, new: TextFieldValue): TextFieldValue {
        if (!settings.autoIndent && !settings.autoCloseBrackets) return new
        if (new.text.length == old.text.length + 1 && new.selection.collapsed && old.selection.collapsed) {
            val insertAt = old.selection.start
            val typed = new.text.substring(insertAt, insertAt + 1)
            if (typed == "\n" && settings.autoIndent) {
                val lineStart = old.text.lastIndexOf('\n', (insertAt - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
                val currentLine = old.text.substring(lineStart, insertAt)
                var indent = currentLine.takeWhile { it == ' ' || it == '\t' }
                if (currentLine.trimEnd().endsWith("{")) indent += " ".repeat(settings.tabWidth)
                val text = new.text.substring(0, insertAt + 1) + indent + new.text.substring(insertAt + 1)
                val caret = insertAt + 1 + indent.length
                return new.copy(text = text, selection = TextRange(caret))
            }
            val pairs = mapOf("{" to "}", "(" to ")", "[" to "]", "\"" to "\"", "'" to "'")
            val close = pairs[typed]
            if (settings.autoCloseBrackets && close != null) {
                val after = if (insertAt + 1 < new.text.length) new.text[insertAt + 1] else '\u0000'
                if (after.toString() != close || typed == "\"" || typed == "'") {
                    val text = new.text.substring(0, insertAt + 1) + close + new.text.substring(insertAt + 1)
                    return new.copy(text = text, selection = TextRange(insertAt + 1))
                }
            }
        }
        return new
    }

    fun saveActive() {
        activeFile?.let { saveTab(it) }
    }

    fun saveAll() {
        for (t in tabs) if (t.dirty) saveTab(t)
    }

    private var formatting = false

    private fun saveTab(tab: OpenTab) {
        try {
            tab.file.writeText(tab.value.text)
            tabs = tabs.map { if (it.file.absolutePath == tab.file.absolutePath) it.copy(dirty = false) else it }
            wordCacheFor = null
            maybeFormatAfterSave(tab)
        } catch (e: Exception) {
            toast("保存失败: " + (e.message ?: ""))
        }
    }

    private fun maybeFormatAfterSave(tab: OpenTab) {
        if (!settings.formatOnSave || formatting) return
        if (!toolchain.isInstalled()) return
        val ext = tab.file.extension.lowercase()
        if (ext !in setOf("cpp", "cc", "cxx", "c", "c++", "h", "hpp", "hh")) return
        val p = project ?: return
        val snapshot = tab.value.text
        formatting = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.IO) { buildEngine.formatFile(p, tab.file, settings.formatStyle) }
                if (ok) {
                    val formatted = runCatching { tab.file.readText() }.getOrDefault(snapshot)
                    if (formatted != snapshot) {
                        tabs = tabs.map {
                            if (it.file.absolutePath == tab.file.absolutePath && it.value.text == snapshot) {
                                it.copy(value = TextFieldValue(formatted, TextRange(0)), dirty = false)
                            } else it
                        }
                        wordCacheFor = null
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("CppCraft", "format on save failed: " + (e.message ?: ""))
            } finally {
                formatting = false
            }
        }
    }

    fun createNewFile(name: String): Boolean {
        val p = project ?: return false
        var rel = name.trim()
        if (rel.isBlank()) return false
        if (!rel.contains('.')) rel += ".cpp"
        if (!store.canUseFileName(p, rel)) {
            toast("文件已存在")
            return false
        }
        val f = store.createFile(p, rel)
        openFile(f)
        return true
    }

    fun deleteFile(file: File) {
        val p = project
        val rel = p?.relativePath(file) ?: file.name
        val abs = file.absolutePath
        if (!file.delete()) {
            toast("删除失败:" + rel)
            return
        }
        lsp?.close(file)
        tabs = tabs.filter { it.file.absolutePath != abs }
        if (activeTab >= tabs.size) activeTab = (tabs.size - 1).coerceAtLeast(0)
        liveDiagnostics = liveDiagnostics.filterNot { it.relativeFile == rel || it.file?.absolutePath == abs }
        diagnostics = diagnostics.filterNot { it.relativeFile == rel || it.file?.absolutePath == abs }
        undoStacks.remove(abs)
        redoStacks.remove(abs)
        refreshWordCache(force = true)
        toast("已删除 " + rel)
    }

    /** Clears the Problems list (e.g. after removing a broken file without rebuilding). */
    fun clearDiagnostics() {
        diagnostics = emptyList()
        liveDiagnostics = emptyList()
    }

    fun renameFile(file: File, newName: String): Boolean {
        val target = File(file.parentFile, newName.trim())
        if (newName.isBlank() || target.exists()) return false
        if (!file.renameTo(target)) return false
        tabs = tabs.map { if (it.file.absolutePath == file.absolutePath) it.copy(file = target, relative = project?.relativePath(target) ?: newName) else it }
        return true
    }

    fun projectLibFiles(): List<java.io.File> {
        val p = project ?: return emptyList()
        return File(p.dir, "libs").listFiles()?.sortedBy { it.name } ?: emptyList()
    }

    fun importLibrary(name: String, bytes: ByteArray): Boolean {
        val p = project ?: return false
        val dir = File(p.dir, "libs")
        dir.mkdirs()
        return try {
            File(dir, name).writeBytes(bytes)
            toast("已导入库 " + name)
            true
        } catch (e: Exception) {
            toast("导入库失败: " + (e.message ?: ""))
            false
        }
    }

    fun importHeader(name: String, text: String): Boolean {
        val p = project ?: return false
        val dir = File(p.dir, "include")
        dir.mkdirs()
        return try {
            File(dir, name).writeText(text)
            wordCacheFor = null
            toast("已导入头文件 " + name)
            true
        } catch (e: Exception) {
            toast("导入头文件失败: " + (e.message ?: ""))
            false
        }
    }

    fun deleteProjectLib(file: File) {
        if (file.delete()) toast("已删除 " + file.name) else toast("删除失败")
    }

    fun importFile(fileName: String, text: String) {
        val p = project ?: return
        val f = File(p.dir, fileName)
        f.writeText(text)
        openFile(f)
    }

    // ---------------------------------------------------------------- build & run

    // ---------------------------------------------------------------- dependencies

    fun candidateDependencyProjects(): List<Project> {
        val current = project ?: return emptyList()
        return store.list().filter { it.dir.absolutePath != current.dir.absolutePath }
    }

    fun dependencyNames(p: Project): List<String> =
        p.options.dependsOn.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

    fun setDependencies(p: Project, names: List<String>) {
        p.options = p.options.copy(dependsOn = names.joinToString(","))
        store.save(p)
        if (project?.dir?.absolutePath == p.dir.absolutePath) project = p
        toast(if (names.isEmpty()) "已清除工程依赖" else "依赖已保存: " + names.joinToString(", "))
    }

    /** Topologically ordered dependency projects (dependencies first, root excluded). */
    private fun resolveDependencies(root: Project): List<Project> {
        val all = store.list().associateBy { it.dir.name }
        val result = ArrayList<Project>()
        val visited = HashSet<String>()
        val stack = HashSet<String>()

        fun visit(p: Project) {
            val key = p.dir.name
            if (stack.contains(key)) throw IllegalStateException("依赖循环: " + key)
            if (!visited.add(key)) return
            stack.add(key)
            for (name in dependencyNames(p)) {
                val dep = all[name] ?: throw IllegalStateException("找不到依赖工程: " + name)
                visit(dep)
            }
            stack.remove(key)
            result += p
        }

        visit(root)
        return result.filter { it.dir.absolutePath != root.dir.absolutePath }
    }

    // ---------------------------------------------------------------- LSP (clangd)

    private var lsp: LspClient? = null
    var lspState by mutableStateOf("")
        private set
    private var lspChangeJob: Job? = null

    private fun ensureLsp(p: Project) {
        if (lsp != null) return
        val clangd = File(toolchain.binDir, "clangd")
        if (!clangd.exists()) {
            lspState = "clangd 未安装"
            return
        }
        lspState = "启动 clangd…"
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val buildDir = p.buildDir
                buildDir.mkdirs()
                val cc = File(buildDir, "compile_commands.json")
                if (!cc.exists()) {
                    val deps = try { resolveDependencies(p) } catch (e: Exception) { emptyList() }
                    cc.writeText(buildEngine.compileCommandsJson(p, deps))
                }
                val home = File(getApplication<Application>().filesDir, "home").apply { mkdirs() }
                val env = HashMap(toolchain.processEnv(p.dir))
                env["HOME"] = home.absolutePath
                val client = LspClient(clangd, env, p.dir, buildDir)
                client.listener = object : LspClient.Listener {
                    override fun onReady() = onMain {
                        lspState = "clangd 就绪"
                        val tab = activeFile
                        if (tab != null) client.open(tab.file, tab.value.text)
                    }
                    override fun onDiagnostics(file: File, diags: List<LspClient.Diag>) = onMain {
                        if (client !== lsp) return@onMain
                        val p = project ?: return@onMain
                        val base = p.dir.canonicalPath
                        val path = try { file.canonicalPath } catch (e: Exception) { return@onMain }
                        if (!path.startsWith(base + File.separator)) return@onMain
                        val rel = p.relativePath(file)
                        val mapped = diags.map {
                            BuildEngine.Diagnostic(
                                file = file,
                                relativeFile = rel,
                                line = it.line,
                                column = it.column,
                                severity = when (it.severity) { 1 -> "error"; 2 -> "warning"; 3 -> "info"; else -> "hint" },
                                message = it.message,
                            )
                        }
                        liveDiagnostics = liveDiagnostics.filter { it.relativeFile != rel } + mapped
                        diagnostics = diagnostics.filter { it.relativeFile != rel } + mapped
                    }
                    override fun onError(message: String) = onMain {
                        lspState = message.take(60)
                    }
                }
                if (client.start()) {
                    lsp = client
                    onMain { lspState = "clangd 索引中…" }
                } else {
                    onMain { lspState = "clangd 启动失败" }
                }
            } catch (e: Exception) {
                onMain { lspState = "clangd 错误: " + (e.message ?: "") }
            }
        }
    }

    private fun stopLsp() {
        lspChangeJob?.cancel()
        lsp?.shutdown()
        lsp = null
        lspState = ""
    }

    private fun scheduleLspChange() {
        val client = lsp ?: return
        val tab = activeFile ?: return
        lspChangeJob?.cancel()
        lspChangeJob = viewModelScope.launch {
            kotlinx.coroutines.delay(400)
            client.change(tab.file, tab.value.text)
        }
    }

    private fun jumpToLocation(loc: LspClient.Location) {
        if (!loc.file.exists()) return
        openFile(loc.file)
        gotoLine(loc.line)
    }

    private fun showLocations(title: String, locations: List<LspClient.Location>) {
        navTitle = title
        navResults = locations.map { loc ->
            SymbolSearch.Hit(loc.file, project?.relativePath(loc.file) ?: loc.file.name, loc.line, loc.column, "")
        }
        showNavResults = true
    }

    // ---------------------------------------------------------------- git

    private val git: GitManager by lazy {
        GitManager(toolchain, getApplication<Application>().filesDir)
    }

    var gitAvailable by mutableStateOf(false)
        private set
    var gitRepo by mutableStateOf(false)
        private set
    var gitBranch by mutableStateOf("")
        private set
    var gitEntries by mutableStateOf<List<GitManager.Entry>>(emptyList())
        private set
    var gitDiffText by mutableStateOf("")
        private set
    var showGitDiff by mutableStateOf(false)
        private set

    private fun refreshGit(p: Project) {
        gitAvailable = git.available()
        if (!gitAvailable) return
        viewModelScope.launch(Dispatchers.IO) {
            val repo = git.isRepo(p)
            val branch = if (repo) git.branch(p) else ""
            val entries = if (repo) git.status(p) else emptyList()
            onMain {
                gitRepo = repo
                gitBranch = branch
                gitEntries = entries
            }
        }
    }

    fun gitRefresh() {
        project?.let { refreshGit(it) }
    }

    fun gitInit() {
        val p = project ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = git.init(p)
            onMain {
                toast(if (result.code == 0) "已初始化 git 仓库" else "初始化失败: " + result.output.take(120))
                refreshGit(p)
            }
        }
    }

    fun gitStageAll() {
        val p = project ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = git.stageAll(p)
            onMain {
                if (result.code != 0) toast("暂存失败: " + result.output.take(120))
                refreshGit(p)
            }
        }
    }

    fun gitCommit(message: String) {
        val p = project ?: return
        if (message.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            git.stageAll(p)
            val result = git.commit(p, message)
            onMain {
                toast(
                    if (result.code == 0) "已提交"
                    else "提交失败: " + result.output.lineSequence().firstOrNull().orEmpty().take(120)
                )
                refreshGit(p)
            }
        }
    }

    fun gitShowDiff(path: String) {
        val p = project ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = git.diff(p, path)
            onMain {
                gitDiffText = result.output.ifBlank { "(没有差异,或该文件尚未被跟踪)" }
                showGitDiff = true
            }
        }
    }

    fun closeGitDiff() {
        showGitDiff = false
    }

    var gitLogText by mutableStateOf("")
        private set
    var showGitLog by mutableStateOf(false)
        private set

    fun gitShowLog() {
        val p = project ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val result = git.log(p)
            onMain {
                gitLogText = if (result.code == 0 && result.output.isNotBlank()) result.output else "(暂无提交记录)"
                showGitLog = true
            }
        }
    }

    fun closeGitLog() {
        showGitLog = false
    }

    // ---------------------------------------------------------------- PTY terminal

    private var pty: PtyTerminal? = null
    private var ptyDir: File? = null
    private val pendingTerminal = ArrayList<String>()

    fun openTerminal() {
        selectPanel(PanelTab.Terminal)
        expandPanel()
        ensurePty()
    }

    private fun ensurePty() {
        val p = project ?: return
        if (pty != null && terminalRunning && ptyDir?.absolutePath == p.dir.absolutePath) return
        pty?.stop()
        pty = null
        val filesDir = getApplication<Application>().filesDir
        viewModelScope.launch(Dispatchers.IO) {
            val helper = PtyTerminal.ensureHelper(toolchain, filesDir)
            if (helper == null) {
                onMain { terminalLines = terminalLines + "[无法编译 PTY 助手,请确认工具链已安装]" }
                return@launch
            }
            val term = PtyTerminal(
                toolchain = toolchain,
                workDir = p.dir,
                helper = helper,
                onOutput = { text -> onMain { terminalLines = (terminalLines + text).takeLast(40_000) } },
                onExit = { onMain { terminalRunning = false; terminalLines = terminalLines + "\n[PTY 会话结束]\n" } },
                useRoot = settings.terminalRoot && rootAvailable,
            )
            if (term.start()) {
                pty = term
                ptyDir = p.dir
                onMain {
                    terminalRunning = true
                    synchronized(pendingTerminal) {
                        for (cmd in pendingTerminal) term.write(cmd + "\n")
                        pendingTerminal.clear()
                    }
                }
            } else {
                onMain { terminalLines = terminalLines + "[PTY 启动失败]" }
            }
        }
    }

    fun stopTerminal() {
        pty?.stop()
        pty = null
        ptyDir = null
        terminalRunning = false
    }

    // ---------------------------------------------------------------- navigation

    var navResults by mutableStateOf<List<SymbolSearch.Hit>>(emptyList())
        private set
    var navTitle by mutableStateOf("")
        private set
    var showNavResults by mutableStateOf(false)
        private set

    var showQuickOpen by mutableStateOf(false)
        private set
    var quickOpenQuery by mutableStateOf("")
        private set

    fun openQuickOpen() {
        quickOpenQuery = ""
        showQuickOpen = true
    }

    fun closeQuickOpen() {
        showQuickOpen = false
    }

    fun updateQuickOpenQuery(query: String) {
        quickOpenQuery = query
    }

    private val recentOpen = ArrayList<String>()

    private fun rememberRecent(file: File) {
        val path = file.absolutePath
        recentOpen.remove(path)
        recentOpen.add(0, path)
        while (recentOpen.size > 20) recentOpen.removeAt(recentOpen.size - 1)
    }

    fun quickOpenMatches(): List<File> {
        val p = project ?: return emptyList()
        val files = p.sources()
        val q = quickOpenQuery.trim().lowercase()
        val order = { f: File -> recentOpen.indexOf(f.absolutePath).let { if (it < 0) Int.MAX_VALUE else it } }
        val matched = if (q.isEmpty()) files else files.filter { p.relativePath(it).lowercase().contains(q) }
        return matched.sortedWith(compareBy<File> { order(it) }.thenBy { p.relativePath(it) })
    }

    private fun wordAtCaret(): String? {
        val tab = activeFile ?: return null
        return SymbolSearch.wordAt(tab.value.text, tab.value.selection.start)?.substringAfterLast("::")
    }

    fun gotoDefinition() {
        val p = project ?: return
        val tab = activeFile ?: return
        val word = wordAtCaret()
        if (word.isNullOrBlank()) {
            toast("请把光标放在标识符上")
            return
        }
        val client = lsp
        if (client != null && client.ready) {
            val caret = tab.value.selection.start
            val line = tab.value.text.take(caret).count { it == '\n' } + 1
            val column = caret - tab.value.text.lastIndexOf('\n', caret - 1)
            viewModelScope.launch(Dispatchers.IO) {
                client.definition(tab.file, line, column) { locations ->
                    onMain {
                        when {
                            locations.isEmpty() -> toast("clangd 没有找到定义,回退到词法查找")
                            locations.size == 1 -> jumpToLocation(locations[0])
                            else -> showLocations("「" + word + "」的定义 (" + locations.size + ")", locations)
                        }
                        if (locations.isEmpty()) {
                            val hits = SymbolSearch.definitions(p, word)
                            if (hits.isNotEmpty()) {
                                navTitle = "「" + word + "」的定义 (" + hits.size + ")"
                                navResults = hits
                                showNavResults = true
                            }
                        }
                    }
                }
            }
            return
        }
        val hits = SymbolSearch.definitions(p, word)
        if (hits.isEmpty()) {
            toast("没有找到「" + word + "」的定义")
            return
        }
        if (hits.size == 1) {
            jumpToHit(hits[0])
        } else {
            navTitle = "「" + word + "」的定义 (" + hits.size + ")"
            navResults = hits
            showNavResults = true
        }
    }

    fun findReferences() {
        val p = project ?: return
        val tab = activeFile ?: return
        val word = wordAtCaret()
        if (word.isNullOrBlank()) {
            toast("请把光标放在标识符上")
            return
        }
        val client = lsp
        if (client != null && client.ready) {
            val caret = tab.value.selection.start
            val line = tab.value.text.take(caret).count { it == '\n' } + 1
            val column = caret - tab.value.text.lastIndexOf('\n', caret - 1)
            viewModelScope.launch(Dispatchers.IO) {
                client.references(tab.file, line, column) { locations ->
                    onMain {
                        if (locations.isEmpty()) {
                            toast("clangd 没有找到引用")
                        } else {
                            showLocations("「" + word + "」的引用 (" + locations.size + ")", locations)
                        }
                    }
                }
            }
            return
        }
        val hits = SymbolSearch.references(p, word)
        if (hits.isEmpty()) {
            toast("没有找到「" + word + "」的引用")
            return
        }
        navTitle = "「" + word + "」的引用 (" + hits.size + ")"
        navResults = hits
        showNavResults = true
    }

    fun closeNavResults() {
        showNavResults = false
    }

    fun openNavHit(hit: SymbolSearch.Hit) {
        jumpToHit(hit)
    }

    private fun jumpToHit(hit: SymbolSearch.Hit) {
        if (!hit.file.exists()) return
        openFile(hit.file)
        gotoLine(hit.line)
        showNavResults = false
    }

    // ---------------------------------------------------------------- line editing

    private fun lineStartAt(text: String, index: Int): Int {
        val i = text.lastIndexOf('\n', (index - 1).coerceAtLeast(0))
        return if (i < 0) 0 else i + 1
    }

    private fun lineEndAt(text: String, index: Int): Int {
        val i = text.indexOf('\n', index)
        return if (i < 0) text.length else i
    }

    fun toggleComment() {
        val tab = activeFile ?: return
        val text = tab.value.text
        val sel = tab.value.selection
        val from = lineStartAt(text, sel.min)
        val to = lineEndAt(text, sel.max)
        val block = text.substring(from, to)
        val lines = block.split("\n")
        val nonEmpty = lines.filter { it.isNotBlank() }
        if (nonEmpty.isEmpty()) return
        val allCommented = nonEmpty.all { it.trimStart().startsWith("//") }
        val newLines = lines.map { line ->
            if (line.isBlank()) return@map line
            if (allCommented) {
                val idx = line.indexOf("//")
                val endIdx = if (idx + 3 <= line.length && line[idx + 2] == ' ') idx + 3 else idx + 2
                line.removeRange(idx, endIdx.coerceAtMost(line.length)).replaceFirst("\\t", "\t")
            } else {
                val indent = line.takeWhile { it == ' ' || it == '\t' }
                indent + "// " + line.substring(indent.length)
            }
        }
        val newBlock = newLines.joinToString("\n")
        val newText = text.substring(0, from) + newBlock + text.substring(to)
        val caret = (from + newBlock.length).coerceIn(0, newText.length)
        tabs = tabs.mapIndexed { i, t ->
            if (i == activeTab) {
                val undo = undoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }
                undo.add(t.value)
                t.copy(value = TextFieldValue(newText, TextRange(caret)), dirty = true)
            } else t
        }
    }

    fun duplicateLine() {
        val tab = activeFile ?: return
        val text = tab.value.text
        val caret = tab.value.selection.start
        val start = lineStartAt(text, caret)
        val end = lineEndAt(text, caret)
        val line = text.substring(start, end)
        val insert = "\n" + line
        val newText = text.substring(0, end) + insert + text.substring(end)
        tabs = tabs.mapIndexed { i, t ->
            if (i == activeTab) t.copy(
                value = TextFieldValue(newText, TextRange(end + insert.length)),
                dirty = true,
            ) else t
        }
    }

    fun moveLine(up: Boolean) {
        val tab = activeFile ?: return
        val text = tab.value.text
        val caret = tab.value.selection.start
        val start = lineStartAt(text, caret)
        val end = lineEndAt(text, caret)
        val line = text.substring(start, end)
        if (up) {
            if (start == 0) return
            val prevStart = lineStartAt(text, start - 1)
            val prev = text.substring(prevStart, start - 1)
            val newText = text.substring(0, prevStart) + line + "\n" + prev + text.substring(end)
            val newCaret = prevStart + line.length + 1 + caret - start
            tabs = tabs.mapIndexed { i, t ->
                if (i == activeTab) t.copy(value = TextFieldValue(newText, TextRange(newCaret.coerceIn(0, newText.length))), dirty = true) else t
            }
        } else {
            if (end >= text.length) return
            val nextEnd = lineEndAt(text, end + 1)
            val next = text.substring(end + 1, nextEnd)
            val newText = text.substring(0, start) + next + "\n" + line + text.substring(nextEnd)
            val newCaret = start + next.length + 1 + caret - start
            tabs = tabs.mapIndexed { i, t ->
                if (i == activeTab) t.copy(value = TextFieldValue(newText, TextRange(newCaret.coerceIn(0, newText.length))), dirty = true) else t
            }
        }
    }

    // ---------------------------------------------------------------- terminal

    var terminalLines by mutableStateOf<List<String>>(emptyList())
        private set
    var terminalInput by mutableStateOf("")
        private set
    var terminalRunning by mutableStateOf(false)
        private set

    fun updateTerminalInput(value: String) {
        terminalInput = value
    }

    fun clearTerminal() {
        terminalLines = emptyList()
    }

    private val terminalHistory = ArrayList<String>()
    private var terminalHistoryIndex = -1

    fun terminalHistoryPrev() {
        if (terminalHistory.isEmpty()) return
        if (terminalHistoryIndex < 0) terminalHistoryIndex = terminalHistory.size
        terminalHistoryIndex = (terminalHistoryIndex - 1).coerceAtLeast(0)
        terminalInput = terminalHistory[terminalHistoryIndex]
    }

    fun terminalHistoryNext() {
        if (terminalHistory.isEmpty() || terminalHistoryIndex < 0) return
        terminalHistoryIndex += 1
        if (terminalHistoryIndex >= terminalHistory.size) {
            terminalHistoryIndex = -1
            terminalInput = ""
        } else {
            terminalInput = terminalHistory[terminalHistoryIndex]
        }
    }

    fun runTerminalCommand() {
        val command = terminalInput.trim()
        if (command.isEmpty()) return
        terminalInput = ""
        if (terminalHistory.lastOrNull() != command) terminalHistory.add(command)
        terminalHistoryIndex = -1
        terminalLines = (terminalLines + ("> " + command)).takeLast(40_000)
        val term = pty
        if (term == null || !terminalRunning) {
            synchronized(pendingTerminal) { pendingTerminal.add(command) }
            if (!terminalRunning) stopTerminal()
            ensurePty()
            return
        }
        term.write(command + "\n")
    }

    // ---------------------------------------------------------------- breakpoint conditions

    var breakpointConditions by mutableStateOf<Map<String, Map<Int, String>>>(emptyMap())
        private set

    private fun conditionsFile(p: Project) = File(p.dir, ".cppcraft/breakpoint-conditions.json")

    private fun loadBreakpointConditions(p: Project) {
        breakpointConditions = try {
            val file = conditionsFile(p)
            if (!file.exists()) emptyMap()
            else {
                val o = org.json.JSONObject(file.readText())
                o.keys().asSequence().associate { key ->
                    val inner = o.getJSONObject(key)
                    key to inner.keys().asSequence().associate { line -> line.toInt() to inner.getString(line) }
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveBreakpointConditions() {
        val p = project ?: return
        try {
            val o = org.json.JSONObject()
            breakpointConditions.forEach { (rel, map) ->
                val inner = org.json.JSONObject()
                map.forEach { (line, cond) -> inner.put(line.toString(), cond) }
                o.put(rel, inner)
            }
            conditionsFile(p).parentFile?.mkdirs()
            conditionsFile(p).writeText(o.toString())
        } catch (ignored: Exception) {
        }
    }

    fun conditionFor(relative: String, line: Int): String =
        breakpointConditions[relative]?.get(line) ?: ""

    fun setBreakpointCondition(relative: String, line: Int, condition: String) {
        val inner = (breakpointConditions[relative] ?: emptyMap()).toMutableMap()
        if (condition.isBlank()) inner.remove(line) else inner[line] = condition
        breakpointConditions = if (inner.isEmpty()) breakpointConditions - relative else breakpointConditions + (relative to inner)
        saveBreakpointConditions()
        toast(if (condition.isBlank()) "已清除断点条件" else "断点条件: " + condition)
    }

    // ---------------------------------------------------------------- compile_commands

    fun exportCompileCommands() {
        val p = project ?: return
        val deps = try { resolveDependencies(p) } catch (e: Exception) { emptyList() }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val json = buildEngine.compileCommandsJson(p, deps)
                val file = File(p.buildDir, "compile_commands.json")
                file.parentFile?.mkdirs()
                file.writeText(json)
                toast("已生成 " + p.relativePath(file))
            } catch (e: Exception) {
                toast("生成失败: " + (e.message ?: ""))
            }
        }
    }

    // ---------------------------------------------------------------- debugger

    private fun breakpointsFile(p: Project) = File(p.dir, ".cppcraft/breakpoints.json")

    private fun loadBreakpoints(p: Project) {
        breakpoints = try {
            val file = breakpointsFile(p)
            if (!file.exists()) emptyMap()
            else {
                val o = org.json.JSONObject(file.readText())
                o.keys().asSequence().associate { key ->
                    val arr = o.getJSONArray(key)
                    key to (0 until arr.length()).map { arr.getInt(it) }.sorted()
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun saveBreakpoints() {
        val p = project ?: return
        try {
            val o = org.json.JSONObject()
            breakpoints.forEach { (rel, lines) ->
                val arr = org.json.JSONArray()
                lines.forEach { arr.put(it) }
                o.put(rel, arr)
            }
            breakpointsFile(p).parentFile?.mkdirs()
            breakpointsFile(p).writeText(o.toString())
        } catch (ignored: Exception) {
        }
    }

    fun toggleBreakpoint(line: Int) {
        val tab = activeFile ?: return
        if (line <= 0) return
        val rel = tab.relative
        val set = (breakpoints[rel] ?: emptyList()).toMutableSet()
        if (!set.add(line)) set.remove(line)
        breakpoints = breakpoints + (rel to set.sorted())
        saveBreakpoints()
        if (debugSession != null && debugging) {
            // Re-apply breakpoints immediately.
            val p = project ?: return
            val abs = breakpoints.mapKeys { (r, _) -> File(p.dir, r).absolutePath }
            debugSession?.let { session ->
                session.stop()
                debugSession = null
                debugging = false
                startDebugging()
            }
        }
    }

    fun removeBreakpoint(relative: String, line: Int) {
        val set = (breakpoints[relative] ?: emptyList()).toMutableSet()
        if (!set.remove(line)) return
        breakpoints = if (set.isEmpty()) breakpoints - relative else breakpoints + (relative to set.sorted())
        saveBreakpoints()
    }

    fun startDebugging() {
        val p = project ?: return
        if (debugging) return
        if (!p.isExecutable) {
            toast("只有可执行文件工程可以调试")
            return
        }
        if (!toolchain.isInstalled()) {
            screen = Screen.Toolchain
            return
        }
        val adapter = File(toolchain.binDir, "lldb-dap")
        if (!adapter.exists()) {
            toast("工具链缺少 LLDB 调试组件,请重新安装工具链")
            return
        }
        saveAll()
        if (!prepareSources(p)) return
        val dependencies = try {
            resolveDependencies(p)
        } catch (e: Exception) {
            toast(e.message ?: "依赖工程解析失败")
            return
        }
        panelTab = PanelTab.Debug
        panelExpanded = true
        if (panelHeight < 340f) panelHeight = 340f
        debugOutput = ""
        debugFrames = emptyList()
        debugVariables = emptyMap()
        debugStopped = false
        debugStatus = "正在构建调试版本…"
        building = true
        viewModelScope.launch {
            for (dep in dependencies) {
                val depDeps = try { resolveDependencies(dep) } catch (e: Exception) { emptyList() }
                appendBuildLine("=== 构建依赖工程: " + dep.dir.name + " ===")
                val depResult = buildEngine.build(dep, onLog = { appendBuildLine(it) }, dependencies = depDeps, profile = settings.buildProfile)
                if (!depResult.success) {
                    publishLog(force = true)
                    building = false
                    debugStatus = "依赖工程 " + dep.dir.name + " 构建失败"
                    return@launch
                }
            }
            val result = buildEngine.build(p, onLog = { appendBuildLine(it) }, dependencies = dependencies, debugInfo = true, profile = settings.buildProfile)
            publishLog(force = true)
            building = false
            if (!result.success) {
                debugStatus = "调试构建失败"
                toast("调试构建失败,请查看编译输出")
                return@launch
            }
            val env = HashMap(toolchain.processEnv(p.dir))
            env["PYTHONHOME"] = toolchain.prefix.absolutePath
            val ld = listOf(File(p.dir, "libs"), p.binDir, toolchain.libDir)
                .filter { it.isDirectory }
                .joinToString(":") { it.absolutePath }
            env["LD_LIBRARY_PATH"] = ld
            val session = DebugSession(adapter, env, p.dir)
            session.listener = debugListener(p)
            val args = p.options.runArgs.split(Regex("\\s+")).filter { it.isNotBlank() }
            val bps = breakpoints.mapKeys { (rel, _) -> File(p.dir, rel).absolutePath }
            debugSession = session
            debugging = true
            debugStatus = "启动 LLDB…"
            val conditions = breakpointConditions.mapKeys { (rel, _) -> File(p.dir, rel).absolutePath }
            if (!session.start(p.binary, args, bps, conditions)) {
                debugging = false
                debugSession = null
                debugStatus = "LLDB 启动失败"
            }
        }
    }

    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /** DAP events arrive on a reader thread; UI state must be touched on the main thread. */
    private fun onMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private fun debugListener(p: Project) = object : DebugSession.Listener {
        override fun onAdapterReady() = onMain {
            debugStatus = "调试器已就绪"
        }

        override fun onLaunched() = onMain {
            debugStatus = "程序已启动"
        }

        override fun onStopped(reason: String, threadId: Int) = onMain {
            debugStopped = true
            val label = when (reason) {
                "breakpoint" -> "断点"
                "step" -> "单步"
                "entry" -> "入口"
                "pause" -> "暂停"
                "signal" -> "信号"
                "exception" -> "异常"
                else -> reason
            }
            debugStatus = "已暂停: " + label
            panelTab = PanelTab.Debug
            panelExpanded = true
        }

        override fun onResumed() = onMain {
            debugStopped = false
            debugVariables = emptyMap()
            debugStatus = "运行中…"
        }

        override fun onOutput(text: String) = onMain {
            debugOutput = (debugOutput + text).takeLast(120_000)
        }

        override fun onFrames(frames: List<DebugFrame>) = onMain {
            debugFrames = frames
            val top = frames.firstOrNull() ?: return@onMain
            if (top.file.isNotBlank() && top.line > 0) {
                val file = File(top.file)
                if (file.exists() && file.absolutePath.startsWith(p.dir.absolutePath)) {
                    openFile(file)
                    gotoLine(top.line)
                }
            }
        }

        override fun onVariables(scope: String, variables: List<DebugVariable>) = onMain {
            debugVariables = debugVariables + (scope to variables)
        }

        override fun onExited(code: Int) = onMain {
            debugging = false
            debugStopped = false
            debugSession = null
            debugStatus = "程序已退出 (返回码 " + code + ")"
        }

        override fun onError(message: String) = onMain {
            debugStatus = message
            toast(message)
        }
    }

    fun debugContinue() {
        debugSession?.continueExecution()
    }

    fun debugStepOver() {
        debugSession?.stepOver()
    }

    fun debugStepInto() {
        debugSession?.stepInto()
    }

    fun debugStepOut() {
        debugSession?.stepOut()
    }

    fun debugStop() {
        debugSession?.stop()
        debugSession = null
        debugging = false
        debugStopped = false
        debugStatus = "已停止调试"
    }

    /** Stops a running LLDB session without touching UI messages. */
    private fun stopDebugSession() {
        debugSession?.stop()
        debugSession = null
        debugging = false
        debugStopped = false
        debugFrames = emptyList()
        debugVariables = emptyMap()
    }

    fun debugEvaluate(expression: String) {
        debugSession?.evaluate(expression)
    }

    fun jumpToFrame(frame: DebugFrame) {
        if (frame.file.isBlank()) return
        val file = File(frame.file)
        if (file.exists()) {
            openFile(file)
            gotoLine(frame.line)
        }
    }

    // ---------------------------------------------------------------- 智能修复 / 命令面板

    fun toggleBuildProfile() {
        val next = if (settings.buildProfile == "release") "debug" else "release"
        updateSettings(settings.copy(buildProfile = next))
        toast(if (next == "release") "构建配置:Release (-O2, NDEBUG)" else "构建配置:Debug (-O0, -g)")
    }

    var hoverText by mutableStateOf("")
        private set
    var showHover by mutableStateOf(false)
        private set
    var showRename by mutableStateOf(false)
        private set
    var renameInput by mutableStateOf("")
        private set

    fun closeHover() {
        showHover = false
    }

    fun hoverAtCaret() {
        val tab = activeFile ?: return
        val p = project ?: return
        val caret = tab.value.selection.start.coerceIn(0, tab.value.text.length)
        val text = tab.value.text
        val line = text.take(caret).count { it == '\n' } + 1
        val col = caret - text.lastIndexOf('\n', caret - 1)
        val client = lsp
        if (client == null || !client.ready) {
            toast("clangd 尚未就绪")
            return
        }
        if (tab.dirty) saveTab(tab)
        client.hover(tab.file, line, col) { contents ->
            onMain {
                hoverText = if (contents.isBlank()) "没有可用的符号信息" else contents
                showHover = true
            }
        }
    }

    fun beginRename() {
        val tab = activeFile ?: return
        val word = SymbolSearch.wordAt(tab.value.text, tab.value.selection.start)
        if (word.isNullOrBlank()) {
            toast("请把光标放在标识符上")
            return
        }
        renameInput = word.substringAfterLast("::")
        showRename = true
    }

    fun updateRenameInput(value: String) {
        renameInput = value
    }

    fun closeRename() {
        showRename = false
    }

    fun applyRename() {
        val tab = activeFile ?: return
        val newName = renameInput.trim()
        if (newName.isEmpty() || !newName.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
            toast("请输入合法的标识符")
            return
        }
        val client = lsp
        if (client == null || !client.ready) {
            toast("clangd 尚未就绪")
            return
        }
        val text = tab.value.text
        val caret = tab.value.selection.start.coerceIn(0, text.length)
        val line = text.take(caret).count { it == '\n' } + 1
        val col = caret - text.lastIndexOf('\n', caret - 1)
        if (tab.dirty) saveTab(tab)
        client.rename(tab.file, line, col, newName) { applied ->
            onMain {
                showRename = false
                if (applied <= 0) {
                    toast("重命名失败(没有可应用的修改)")
                } else {
                    for (t in tabs) {
                        if (t.file.exists() && !t.dirty) {
                            val disk = try { t.file.readText() } catch (e: Exception) { continue }
                            if (disk != t.value.text) {
                                tabs = tabs.map { x -> if (x === t) x.copy(value = TextFieldValue(disk)) else x }
                            }
                        }
                    }
                    toast("已重命名 " + applied + " 处")
                }
            }
        }
    }

    fun restartLsp() {
        stopLsp()
        project?.let { ensureLsp(it) }
    }

    /** Applies a one-click fix for a diagnostic when we know how. */
    fun quickFix(d: BuildEngine.Diagnostic): Boolean {
        val file = d.file
        if (file == null || !file.exists()) {
            toast("无法定位到源文件")
            return false
        }
        val info = DiagnosticHelp.analyze(d.message, d.line, d.column)
        val fix = info.fix
        if (fix == null) {
            toast(info.summary + if (info.hint.isNotBlank()) " · " + info.hint else "")
            return false
        }
        return try {
            val lines = file.readText().split("\n").toMutableList()
            if (lines.isEmpty()) return false
            val idx = (fix.line - 1).coerceIn(0, lines.size - 1)
            val lineText = lines[idx]
            when (fix.kind) {
                DiagnosticHelp.Fix.Kind.INSERT_SEMICOLON -> {
                    val comment = lineText.indexOf("//")
                    val codePart = if (comment >= 0) lineText.substring(0, comment) else lineText
                    val trimmed = codePart.trimEnd()
                    if (trimmed.endsWith(";")) {
                        toast("这一行已经有分号了")
                        return false
                    }
                    if (trimmed.endsWith("{") || trimmed.endsWith(":") || trimmed.endsWith(",")) {
                        toast("这一行缺少的可能不是分号，请手动检查")
                        return false
                    }
                    lines[idx] = if (comment >= 0) {
                        lineText.substring(0, comment).trimEnd() + ";" + lineText.substring(comment)
                    } else {
                        lineText.trimEnd() + ";"
                    }
                }
                DiagnosticHelp.Fix.Kind.REPLACE_TOKEN -> {
                    val col = (fix.column - 1).coerceIn(0, lineText.length)
                    var start = col
                    while (start > 0 && (lineText[start - 1].isLetterOrDigit() || lineText[start - 1] == '_' || lineText[start - 1] == ':')) start--
                    var end = col
                    while (end < lineText.length && (lineText[end].isLetterOrDigit() || lineText[end] == '_' || lineText[end] == ':')) end++
                    lines[idx] = lineText.substring(0, start) + fix.replacement + lineText.substring(end)
                }
            }
            file.writeText(lines.joinToString("\n"))
            tabs = tabs.map { t ->
                if (t.file.absolutePath == file.absolutePath) {
                    t.copy(value = TextFieldValue(file.readText()), dirty = false)
                } else t
            }
            diagnostics = diagnostics.filterNot { it === d }
            liveDiagnostics = liveDiagnostics.filterNot { it === d }
            toast("已应用修复：" + info.summary)
            true
        } catch (e: Exception) {
            toast("修复失败: " + (e.message ?: ""))
            false
        }
    }

    data class PaletteAction(val title: String, val shortcut: String, val run: () -> Unit)

    var showPalette by mutableStateOf(false)
        private set
    var paletteQuery by mutableStateOf("")
        private set

    fun openPalette() {
        paletteQuery = ""
        showPalette = true
    }

    fun closePalette() {
        showPalette = false
    }

    fun updatePaletteQuery(query: String) {
        paletteQuery = query
    }

    fun paletteActions(): List<PaletteAction> = listOf(
        PaletteAction("保存", "Ctrl+S") { saveActive() },
        PaletteAction("保存全部", "Ctrl+Shift+S") { saveAll() },
        PaletteAction("编译", "Ctrl+B") { buildAndRun(false) },
        PaletteAction("编译并运行", "Ctrl+R") { buildAndRun(true) },
        PaletteAction("调试运行", "F9") { startDebugging() },
        PaletteAction("内存检查运行 (ASan/UBSan)", "") { buildAndRunSanitized() },
        PaletteAction("构建全部工程", "") { buildAll() },
        PaletteAction("重新构建", "") { rebuild() },
        PaletteAction("清理构建", "") { cleanBuild() },
        PaletteAction("格式化当前文件", "") { formatCurrentFile() },
        PaletteAction("快速打开文件", "Ctrl+P") { openQuickOpen() },
        PaletteAction("跳转到定义", "F12") { gotoDefinition() },
        PaletteAction("查找引用", "Shift+F12") { findReferences() },
        PaletteAction("任务列表 (TODO/FIXME)", "") { scanTasks() },
        PaletteAction("专注模式 (Zen)", "Ctrl+Shift+Z") { toggleZen() },
        PaletteAction("保存时格式化: 开/关", "") {
            updateSettings(settings.copy(formatOnSave = !settings.formatOnSave))
            toast(if (settings.formatOnSave) "保存时格式化:开" else "保存时格式化:关")
        },
        PaletteAction("AI 助手", "") { openAi() },
        PaletteAction("打开终端", "Ctrl+T") { openTerminal() },
        PaletteAction("Git 面板", "") { selectPanel(PanelTab.Git); expandPanel() },
        PaletteAction("检查中文标点", "") { checkChinesePunctuation() },
        PaletteAction("修复中文标点", "") { fixChinesePunctuation() },
        PaletteAction("导出 compile_commands.json", "") { exportCompileCommands() },
        PaletteAction("编译选项…", "") { go(Screen.BuildOptions) },
        PaletteAction("设置", "") { go(Screen.Settings) },
        PaletteAction("关闭工程", "Ctrl+W") { closeProject() },
    )

    fun filteredPaletteActions(): List<PaletteAction> {
        val q = paletteQuery.trim()
        if (q.isEmpty()) return paletteActions()
        return paletteActions().filter { it.title.contains(q, true) || it.shortcut.contains(q, true) }
    }

    fun runPaletteAction(action: PaletteAction) {
        showPalette = false
        action.run()
    }

    // ---------------------------------------------------------------- 输入设备 / 中文标点

    var hardwareKeyboard by mutableStateOf(false)
        private set

    var pointerConnected by mutableStateOf(false)
        private set

    fun updatePointer(connected: Boolean) {
        pointerConnected = connected
    }

    /** True when the UI should use the pointer/desktop layout. */
    val desktopUi: Boolean
        get() = when (settings.desktopMode) {
            "on" -> true
            "off" -> false
            else -> pointerConnected
        }

    /** True when the soft IME must be suppressed for text fields. */
    val effectiveHideSoftKeyboard: Boolean
        get() = when (settings.keyboardMode) {
            "soft" -> false
            "hardware" -> true
            else -> hardwareKeyboard && settings.hideSoftKeyboardWithHardware
        }

    fun setKeyboardMode(mode: String) {
        updateSettings(settings.copy(keyboardMode = mode))
    }

    var imeRequest by mutableStateOf(0)
        private set

    /** Ask the editor to show the soft IME right now (used by the status-bar keyboard chip). */
    fun requestSoftKeyboard() {
        imeRequest++
    }

    fun toggleKeyboardMode() {
        if (effectiveHideSoftKeyboard) {
            updateSettings(settings.copy(keyboardMode = "soft"))
            imeRequest++
            toast("已切换到软键盘模式")
        } else {
            updateSettings(settings.copy(keyboardMode = "hardware"))
            toast("已切换到物理键盘模式")
        }
    }

    fun updateHardwareKeyboard(connected: Boolean) {
        if (hardwareKeyboard != connected) {
            android.util.Log.i("CppCraft", "hardwareKeyboard=" + connected)
        }
        hardwareKeyboard = connected
    }

    /** Scans every source file and lists full-width / invisible characters. */
    fun checkChinesePunctuation() {
        val p = project ?: return
        val issues = SourceChecker.scanProject(p)
        diagnostics = issues.map {
            BuildEngine.Diagnostic(
                file = it.file,
                relativeFile = it.relative,
                line = it.line,
                column = it.column,
                severity = if (it.error) "error" else "warning",
                message = it.message,
            )
        }
        panelTab = PanelTab.Problems
        panelExpanded = true
        if (issues.isEmpty()) {
            toast("没有发现中文标点或全角字符")
        } else {
            toast("发现 " + issues.size + " 处中文标点/全角字符,可在菜单「修复中文标点」一键改正")
        }
    }

    /** Rewrites source files, converting full-width characters in code to ASCII. */
    fun fixChinesePunctuation() {
        val p = project ?: return
        saveAll()
        var fixed = 0
        var files = 0
        for (file in p.sources()) {
            val count = try { SourceChecker.fixFile(file) } catch (e: Exception) { 0 }
            if (count > 0) {
                fixed += count
                files++
            }
        }
        if (fixed > 0) {
            reloadTabsFromDisk()
            diagnostics = emptyList()
            liveDiagnostics = emptyList()
            toast("已修复 " + fixed + " 处中文标点,涉及 " + files + " 个文件")
        } else {
            toast("没有需要修复的中文标点")
        }
    }

    /** Build preflight: auto-fix or block with diagnostics when full-width chars exist. */
    private fun prepareSources(p: Project): Boolean {
        val issues = SourceChecker.scanProject(p)
        if (issues.isEmpty()) return true
        val fixable = issues.filter { it.replacement != null }
        if (settings.autoFixPunctuation && fixable.isNotEmpty()) {
            var fixed = 0
            for (file in p.sources()) {
                val count = try { SourceChecker.fixFile(file) } catch (e: Exception) { 0 }
                if (count > 0) {
                    fixed += count
                    appendBuildLine("已自动修正 " + count + " 处中文标点: " + p.relativePath(file))
                }
            }
            if (fixed > 0) {
                reloadTabsFromDisk()
                diagnostics = emptyList()
                liveDiagnostics = emptyList()
                appendBuildLine("=== 共修正 " + fixed + " 处全角/中文标点,继续编译 ===")
            }
            return true
        }
        diagnostics = issues.map {
            BuildEngine.Diagnostic(
                file = it.file,
                relativeFile = it.relative,
                line = it.line,
                column = it.column,
                severity = if (it.error) "error" else "warning",
                message = it.message,
            )
        }
        panelTab = PanelTab.Problems
        panelExpanded = true
        toast("源码含中文标点,已定位 " + issues.size + " 处,请修复后再编译")
        return false
    }

    private fun reloadTabsFromDisk() {
        tabs = tabs.map { tab ->
            try {
                tab.copy(value = TextFieldValue(tab.file.readText()), dirty = false)
            } catch (e: Exception) {
                tab
            }
        }
        refreshWordCache(force = true)
    }

    fun buildAndRun(runAfter: Boolean) {
        val p = project ?: return
        if (!toolchain.isInstalled()) {
            screen = Screen.Toolchain
            return
        }
        if (building) return
        saveAll()
        buildLog = ""
        logBuilder = StringBuilder()
        if (!prepareSources(p)) return
        val dependencies = try {
            resolveDependencies(p)
        } catch (e: Exception) {
            toast(e.message ?: "依赖工程解析失败")
            return
        }
        building = true
        diagnostics = emptyList()
        lastBuildSuccess = null
        buildStep = "准备编译…"
        panelTab = PanelTab.Build
        panelExpanded = true
        buildJob = viewModelScope.launch {
            // Build dependency projects first (topological order).
            for (dep in dependencies) {
                if (dep.options.targetType == "exe") {
                    appendBuildLine("错误: 依赖工程 " + dep.dir.name + " 必须是静态库或共享库")
                    publishLog(force = true)
                    building = false
                    lastBuildSuccess = false
                    buildStep = "依赖工程类型错误"
                    return@launch
                }
                appendBuildLine("=== 构建依赖工程: " + dep.dir.name + " ===")
                val depDeps = try { resolveDependencies(dep) } catch (e: Exception) { emptyList() }
                val depResult = buildEngine.build(
                    dep,
                    onLog = { line -> appendBuildLine(line) },
                    onStep = { buildStep = "[" + dep.dir.name + "] " + it },
                    dependencies = depDeps,
                    profile = settings.buildProfile,
                )
                if (!depResult.success) {
                    publishLog(force = true)
                    building = false
                    lastBuildSuccess = false
                    diagnostics = depResult.diagnostics
                    buildStep = "依赖工程 " + dep.dir.name + " 构建失败"
                    if (depResult.diagnostics.isNotEmpty()) panelTab = PanelTab.Problems
                    return@launch
                }
            }
            val result = buildEngine.build(
                p,
                onLog = { line -> appendBuildLine(line) },
                onStep = { buildStep = it },
                dependencies = dependencies,
                profile = settings.buildProfile,
            )
            publishLog(force = true)
            building = false
            lastBuildSuccess = result.success
            lastBuildMillis = result.elapsedMs
            diagnostics = result.diagnostics
            buildStep = if (result.success) "构建成功" else "构建失败"
            if (result.diagnostics.isNotEmpty()) panelTab = PanelTab.Problems
            if (result.success && runAfter) runProgram()
        }
    }

    fun cleanBuild() {
        val p = project ?: return
        p.buildDir.deleteRecursively()
        buildLog = "已清理构建产物\n"
        diagnostics = emptyList()
        lastBuildSuccess = null
        toast("已清理构建目录")
    }

    fun rebuild() {
        val p = project ?: return
        p.buildDir.deleteRecursively()
        buildAndRun(runAfter = false)
    }

    fun syntaxCheckCurrent() {
        val p = project ?: return
        val tab = activeFile ?: return
        if (building) return
        saveAll()
        building = true
        buildLog = ""
        logBuilder = StringBuilder()
        diagnostics = emptyList()
        buildStep = "语法检查中…"
        panelTab = PanelTab.Build
        panelExpanded = true
        viewModelScope.launch {
            val result = buildEngine.syntaxCheck(p, tab.file) { line -> appendBuildLine(line) }
            publishLog(force = true)
            building = false
            diagnostics = result.diagnostics
            buildStep = if (result.success) "语法检查通过" else "语法检查发现问题"
            if (result.diagnostics.isNotEmpty()) panelTab = PanelTab.Problems
        }
    }

    fun gotoLine(line: Int) {
        if (line <= 0) return
        jumpLine = line
        jumpRequest++
    }

    /** Inserts a snippet at the caret, re-indenting the lines to match the current line. */
    fun insertSnippet(snippet: String) {
        val t = activeFile ?: return
        val text = t.value.text
        val caret = t.value.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val indent = text.substring(lineStart, caret).takeWhile { it == ' ' || it == '\t' }
        val body = snippet.trimEnd('\n').lines().joinToString("\n") { line ->
            if (line.isEmpty()) "" else indent + line
        }
        val insert = if (caret > 0 && text[caret - 1] != '\n' && body.isNotEmpty()) "\n" + body else body
        val newText = text.substring(0, caret) + insert + text.substring(caret)
        val newCaret = caret + insert.length
        undoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }.add(t.value)
        tabs = tabs.mapIndexed { i, tab ->
            if (i == activeTab) tab.copy(value = TextFieldValue(newText, TextRange(newCaret)), dirty = true) else tab
        }
    }

    fun cancelBuild() {
        buildEngine.cancel()
        buildJob?.cancel()
        building = false
        buildStep = "已取消"
        toast("已取消构建")
    }

    private fun appendBuildLine(line: String) {
        logBuilder.append(line).append('\n')
        if (logBuilder.length > 400_000) logBuilder.delete(0, logBuilder.length - 300_000)
        publishLog(force = false)
    }

    private var logFlushJob: Job? = null

    private fun publishLog(force: Boolean) {
        val now = System.currentTimeMillis()
        if (force || now - lastLogPublish >= 80) {
            lastLogPublish = now
            buildLog = logBuilder.toString()
        } else if (logFlushJob?.isActive != true) {
            // Guarantee the tail is rendered even if no further output arrives.
            logFlushJob = viewModelScope.launch {
                kotlinx.coroutines.delay(120)
                lastLogPublish = System.currentTimeMillis()
                buildLog = logBuilder.toString()
            }
        }
    }

    fun runProgram() {
        val p = project ?: return
        if (!p.isExecutable) {
            toast("当前目标不是可执行文件，无法运行")
            return
        }
        val binary = p.binary
        if (!binary.exists()) {
            toast("还没有可执行文件，先编译一下吧")
            buildAndRun(runAfter = true)
            return
        }
        if (running) runner.stop()
        console = ""
        consoleBuilder = StringBuilder()
        running = true
        lastExitCode = null
        panelTab = PanelTab.Console
        panelExpanded = true
        val args = p.options.runArgs.split(Regex("\\s+")).filter { it.isNotBlank() }
        val workDir = if (p.options.runWorkDir.isBlank()) p.dir else File(p.dir, p.options.runWorkDir)
        val extraEnv = HashMap<String, String>()
        p.options.runEnv.split(';').map { it.trim() }.filter { it.contains('=') }.forEach {
            val i = it.indexOf('=')
            extraEnv[it.substring(0, i).trim()] = it.substring(i + 1).trim()
        }
        consoleBuilder.append("运行 ").append(binary.name)
        if (args.isNotEmpty()) consoleBuilder.append(" ").append(args.joinToString(" "))
        consoleBuilder.append("  (工作目录: ").append(workDir.name).append(")\n\n")
        publishConsole(true)
        val env = HashMap(toolchain.processEnv(workDir, extraEnv))
        val ldPaths = listOf(File(p.dir, "libs"), p.binDir, toolchain.libDir)
            .filter { it.isDirectory }
            .joinToString(":") { it.absolutePath }
        env["LD_LIBRARY_PATH"] = ldPaths
        runner.start(
            binary = binary,
            workDir = workDir,
            args = args,
            env = env,
            onOutput = { text ->
                consoleBuilder.append(text)
                if (consoleBuilder.length > 400_000) consoleBuilder.delete(0, consoleBuilder.length - 300_000)
                publishConsole(false)
            },
            onExit = { code ->
                consoleBuilder.append("\n\n[程序退出，返回码 ").append(code).append("]\n")
                running = false
                lastExitCode = code
                publishConsole(true)
            },
        )
    }

    fun stopProgram() {
        runner.stop()
        running = false
    }

    private var consoleFlushJob: Job? = null

    private fun publishConsole(force: Boolean) {
        val now = System.currentTimeMillis()
        if (force || now - lastConsolePublish >= 80) {
            lastConsolePublish = now
            console = consoleBuilder.toString()
        } else if (consoleFlushJob?.isActive != true) {
            consoleFlushJob = viewModelScope.launch {
                kotlinx.coroutines.delay(120)
                lastConsolePublish = System.currentTimeMillis()
                console = consoleBuilder.toString()
            }
        }
    }

    fun sendConsoleInput(text: String, appendNewline: Boolean = true) {
        runner.send(text + if (appendNewline) "\n" else "")
        consoleBuilder.append(text).append(if (appendNewline) "\n" else "")
        publishConsole(true)
    }

    fun onConsoleInputChange(v: String) {
        consoleInput = v
    }

    fun clearConsole() {
        consoleBuilder = StringBuilder()
        console = ""
    }

    fun expandPanel() {
        panelExpanded = true
    }

    fun selectPanel(tab: PanelTab) {
        panelTab = tab
        if (tab == PanelTab.Git) gitRefresh()
        if (tab == PanelTab.Terminal) ensurePty()
        panelExpanded = true
    }

    fun togglePanel() {
        panelExpanded = !panelExpanded
    }

    fun jumpTo(diag: BuildEngine.Diagnostic) {
        val file = diag.file
        if (file != null) {
            openFile(file)
            jumpLine = diag.line
            jumpRequest++
        }
    }

    var zenMode by mutableStateOf(false)
        private set

    fun toggleZen() {
        zenMode = !zenMode
        if (zenMode) toast("专注模式:再按一次退出")
    }

    private var autoSaveJob: Job? = null

    fun updateSettings(newSettings: EditorSettings) {
        settings = newSettings
        newSettings.save(prefs)
    }

    // ---------------------------------------------------------------- search

    fun findNext(query: String) {
        val t = activeFile ?: return
        if (query.isEmpty()) return
        val from = if (t.value.selection.end >= t.value.text.length) 0 else t.value.selection.end
        val idx = com.cppcraft.studio.editor.nextOccurrence(t.value.text, query, from)
        if (idx < 0) {
            toast("未找到「" + query + "」")
            return
        }
        val line = t.value.text.take(idx).count { it == '\n' } + 1
        tabs = tabs.mapIndexed { i, tab ->
            if (i == activeTab) tab.copy(value = tab.value.copy(selection = TextRange(idx, (idx + query.length).coerceAtMost(tab.value.text.length)))) else tab
        }
        jumpLine = line
        jumpRequest++
    }

    fun replaceAll(query: String, replacement: String): Int {
        val t = activeFile ?: return 0
        if (query.isEmpty()) return 0
        var count = 0
        val text = t.value.text
        val sb = StringBuilder()
        var cursor = 0
        while (true) {
            val idx = text.indexOf(query, cursor)
            if (idx < 0) { sb.append(text, cursor, text.length); break }
            sb.append(text, cursor, idx).append(replacement)
            cursor = idx + query.length
            count++
        }
        if (count > 0) {
            undoStacks.getOrPut(t.file.absolutePath) { mutableListOf() }.add(t.value)
            tabs = tabs.mapIndexed { i, tab ->
                if (i == activeTab) tab.copy(value = TextFieldValue(sb.toString(), TextRange(0)), dirty = true) else tab
            }
            toast("已替换 " + count + " 处")
        } else {
            toast("未找到匹配内容")
        }
        return count
    }

    fun setSelection(start: Int, end: Int) {
        val t = activeFile ?: return
        tabs = tabs.mapIndexed { i, tab ->
            if (i == activeTab) tab.copy(value = tab.value.copy(selection = TextRange(start, end))) else tab
        }
    }

    fun toast(text: String) {
        message = text
        snackbarNonce++
    }

    fun clearMessage() {
        message = null
    }

    fun go(s: Screen) {
        if (s == Screen.Workspace && project == null) return
        screen = s
    }

    override fun onCleared() {
        super.onCleared()
        runner.stop()
    }
}
