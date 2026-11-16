package com.cppcraft.studio.engine

import java.io.BufferedInputStream
import java.io.File
import java.io.OutputStream
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

data class DebugFrame(val id: Int, val name: String, val file: String, val line: Int)
data class DebugVariable(val name: String, val value: String, val type: String)

/**
 * Minimal Debug Adapter Protocol client for lldb-dap.
 *
 * The protocol is Content-Length framed JSON-RPC over the adapter's stdin/stdout,
 * which makes it a good fit for a mobile UI: no terminal parsing required.
 */
class DebugSession(
    private val adapter: File,
    private val processEnv: Map<String, String>,
    private val workDir: File,
) {
    interface Listener {
        fun onAdapterReady()
        fun onLaunched()
        fun onStopped(reason: String, threadId: Int)
        fun onResumed()
        fun onOutput(text: String)
        fun onFrames(frames: List<DebugFrame>)
        fun onVariables(scope: String, variables: List<DebugVariable>)
        fun onExited(code: Int)
        fun onError(message: String)
    }

    var listener: Listener? = null
    private var process: Process? = null
    private var output: OutputStream? = null
    private var seq = 1
    private val pending = HashMap<Int, (JSONObject) -> Unit>()
    private var threadId = 0
    private var topFrameId = 0
    private var initialized = false
    private var launchDone = false
    private var configurationDone = false
    private var bpPending = 0
    private val breakpointLines = LinkedHashMap<String, List<Int>>()
    private val breakpointConditions = LinkedHashMap<String, Map<Int, String>>()
    @Volatile var isRunning = false
        private set

    fun start(
        program: File,
        args: List<String>,
        breakpoints: Map<String, List<Int>>,
        conditions: Map<String, Map<Int, String>> = emptyMap(),
    ): Boolean {
        breakpointLines.clear()
        breakpointLines.putAll(breakpoints)
        breakpointConditions.clear()
        breakpointConditions.putAll(conditions)
        return try {
            val pb = ProcessBuilder(adapter.absolutePath)
            pb.directory(workDir)
            pb.redirectErrorStream(false)
            val env = pb.environment()
            env.clear()
            env.putAll(processEnv)
            val proc = pb.start()
            process = proc
            output = proc.outputStream
            thread(isDaemon = true, name = "lldb-dap-reader") { readLoop(proc) }
            thread(isDaemon = true, name = "lldb-dap-err") {
                try {
                    proc.errorStream.bufferedReader().forEachLine { line ->
                        if (line.isNotBlank()) listener?.onOutput("[lldb] " + line + "\n")
                    }
                } catch (ignored: Exception) {
                }
            }
            request("initialize", JSONObject()
                .put("clientID", "cppcraft")
                .put("adapterID", "lldb")
                .put("linesStartAt1", true)
                .put("columnsStartAt1", true)
                .put("pathFormat", "path")
                .put("supportsRunInTerminalRequest", false)
            ) {
                listener?.onAdapterReady()
                launch(program, args)
            }
            true
        } catch (e: Exception) {
            listener?.onError("无法启动 LLDB: " + (e.message ?: e.javaClass.simpleName))
            false
        }
    }

    private fun launch(program: File, args: List<String>) {
        val a = JSONObject()
            .put("program", program.absolutePath)
            .put("cwd", workDir.absolutePath)
            .put("stopOnEntry", false)
            .put("terminal", "console")
            .put("console", "internalConsole")
        val arr = JSONArray()
        args.forEach { arr.put(it) }
        a.put("args", arr)
        request("launch", a) {
            listener?.onLaunched()
            launchDone = true
            maybeConfigure()
        }
    }

    private fun maybeConfigure() {
        if (!initialized || !launchDone || configurationDone) return
        configurationDone = true
        bpPending = breakpointLines.size
        if (bpPending == 0) {
            finishConfiguration()
            return
        }
        for ((path, lines) in breakpointLines) {
            val bps = JSONArray()
            lines.forEach { line ->
                val bp = JSONObject().put("line", line)
                val cond = breakpointConditions[path]?.get(line)
                if (!cond.isNullOrBlank()) bp.put("condition", cond)
                bps.put(bp)
            }
            request("setBreakpoints", JSONObject()
                .put("source", JSONObject().put("path", path))
                .put("breakpoints", bps)
            ) { response ->
                if (!response.optBoolean("success", true)) {
                    listener?.onError("断点设置失败: " + response.optString("message"))
                }
                bpPending--
                if (bpPending <= 0) finishConfiguration()
            }
        }
    }

    private fun finishConfiguration() {
        request("configurationDone", JSONObject()) {
            isRunning = true
        }
    }

    fun continueExecution() {
        if (threadId == 0) return
        request("continue", JSONObject().put("threadId", threadId)) { isRunning = true }
    }

    fun stepOver() = step("next")
    fun stepInto() = step("stepIn")
    fun stepOut() = step("stepOut")
    fun pause() {
        if (threadId == 0) return
        request("pause", JSONObject().put("threadId", threadId))
    }

    private fun step(command: String) {
        if (threadId == 0) return
        request(command, JSONObject().put("threadId", threadId)) { isRunning = true }
    }

    fun evaluate(expression: String) {
        if (topFrameId == 0) {
            listener?.onVariables("watch", listOf(DebugVariable(expression, "没有暂停的栈帧", "")))
            return
        }
        request("evaluate", JSONObject()
            .put("expression", expression)
            .put("frameId", topFrameId)
            .put("context", "watch")
        ) { response ->
            val body = response.optJSONObject("body")
            val value = body?.optString("result") ?: response.optString("message", "?")
            listener?.onVariables("watch", listOf(DebugVariable(expression, value, body?.optString("type") ?: "")))
        }
    }

    fun stop() {
        try {
            request("disconnect", JSONObject().put("terminateDebuggee", true))
        } catch (ignored: Exception) {
        }
        close()
    }

    fun close() {
        try {
            output?.close()
        } catch (ignored: Exception) {
        }
        output = null
        val p = process
        process = null
        try {
            p?.destroy()
        } catch (ignored: Exception) {
        }
        isRunning = false
    }

    // ------------------------------------------------------------------ transport

    private fun request(command: String, args: JSONObject?, handler: ((JSONObject) -> Unit)? = null) {
        val s = seq++
        val msg = JSONObject().put("seq", s).put("type", "request").put("command", command)
        if (args != null) msg.put("arguments", args)
        if (handler != null) pending[s] = handler
        write(msg)
    }

    private fun write(obj: JSONObject) {
        val o = output ?: return
        val data = obj.toString().toByteArray(Charsets.UTF_8)
        val header = "Content-Length: " + data.size + "\r\n\r\n"
        synchronized(this) {
            o.write(header.toByteArray(Charsets.US_ASCII))
            o.write(data)
            o.flush()
        }
    }

    private fun readLoop(proc: Process) {
        try {
            val input = BufferedInputStream(proc.inputStream)
            while (true) {
                var contentLength = -1
                while (true) {
                    val line = readLine(input) ?: return
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0 && line.substring(0, colon).equals("Content-Length", ignoreCase = true)) {
                        contentLength = line.substring(colon + 1).trim().toIntOrNull() ?: -1
                    }
                }
                if (contentLength <= 0) continue
                val body = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(body, read, contentLength - read)
                    if (n < 0) return
                    read += n
                }
                handle(JSONObject(String(body, Charsets.UTF_8)))
            }
        } catch (e: Exception) {
            if (process != null) listener?.onOutput("[lldb] 连接结束: " + (e.message ?: "") + "\n")
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString()
            if (b != '\r'.code) sb.append(b.toChar())
        }
    }

    private fun handle(msg: JSONObject) {
        when (msg.optString("type")) {
            "response" -> {
                val reqSeq = msg.optInt("request_seq", -1)
                pending.remove(reqSeq)?.invoke(msg)
                if (!msg.optBoolean("success", true)) {
                    val message = msg.optString("message")
                    if (message.isNotBlank()) listener?.onError(message)
                }
            }
            "event" -> handleEvent(msg.optString("event"), msg.optJSONObject("body") ?: JSONObject())
        }
    }

    private fun handleEvent(event: String, body: JSONObject) {
        when (event) {
            "initialized" -> {
                initialized = true
                maybeConfigure()
            }
            "stopped" -> {
                isRunning = false
                threadId = body.optInt("threadId", threadId)
                val reason = body.optString("reason", "breakpoint")
                listener?.onStopped(reason, threadId)
                refreshStackTrace()
            }
            "continued" -> {
                isRunning = true
                listener?.onResumed()
            }
            "output" -> {
                val text = body.optString("output")
                if (text.isNotEmpty()) listener?.onOutput(text)
            }
            "exited" -> {
                val code = body.optInt("exitCode", 0)
                isRunning = false
                listener?.onExited(code)
            }
            "terminated" -> {
                isRunning = false
                listener?.onExited(0)
            }
            "process" -> {
                val pid = body.optInt("systemProcessId", 0)
                if (pid > 0) listener?.onOutput("[调试] 进程已启动, pid=" + pid + "\n")
            }
        }
    }

    private fun refreshStackTrace() {
        if (threadId == 0) return
        request("stackTrace", JSONObject().put("threadId", threadId).put("startFrame", 0).put("levels", 20)) { response ->
            val framesJson = response.optJSONObject("body")?.optJSONArray("stackFrames") ?: JSONArray()
            val frames = ArrayList<DebugFrame>()
            for (i in 0 until framesJson.length()) {
                val f = framesJson.optJSONObject(i) ?: continue
                frames += DebugFrame(
                    id = f.optInt("id"),
                    name = f.optString("name"),
                    file = f.optJSONObject("source")?.optString("path") ?: "",
                    line = f.optInt("line", 0),
                )
            }
            topFrameId = frames.firstOrNull()?.id ?: 0
            listener?.onFrames(frames)
            if (topFrameId != 0) refreshVariables(topFrameId)
        }
    }

    private fun refreshVariables(frameId: Int) {
        request("scopes", JSONObject().put("frameId", frameId)) { response ->
            val scopes = response.optJSONObject("body")?.optJSONArray("scopes") ?: JSONArray()
            for (i in 0 until scopes.length()) {
                val scope = scopes.optJSONObject(i) ?: continue
                val name = scope.optString("name")
                val ref = scope.optInt("variablesReference", 0)
                if (ref <= 0) continue
                if (!name.equals("Locals", true) && !name.equals("Arguments", true)) continue
                request("variables", JSONObject().put("variablesReference", ref)) { resp ->
                    val vars = resp.optJSONObject("body")?.optJSONArray("variables") ?: JSONArray()
                    val list = ArrayList<DebugVariable>()
                    for (j in 0 until vars.length()) {
                        val v = vars.optJSONObject(j) ?: continue
                        list += DebugVariable(v.optString("name"), v.optString("value"), v.optString("type"))
                    }
                    listener?.onVariables(name, list)
                }
            }
        }
    }
}
