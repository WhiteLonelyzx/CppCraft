package com.cppcraft.studio.engine

import java.io.BufferedInputStream
import java.io.File
import java.io.OutputStream
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * Minimal LSP client for clangd: initialize, document sync, definition,
 * references and publishDiagnostics.
 */
class LspClient(
    private val clangd: File,
    private val processEnv: Map<String, String>,
    private val workDir: File,
    private val compileCommandsDir: File,
) {
    data class Diag(val line: Int, val column: Int, val severity: Int, val message: String)
    data class Location(val file: File, val line: Int, val column: Int)

    interface Listener {
        fun onReady()
        fun onDiagnostics(file: File, diags: List<Diag>)
        fun onError(message: String)
    }

    var listener: Listener? = null
    @Volatile var ready = false
        private set

    private var process: Process? = null
    private var output: OutputStream? = null
    private var seq = 1
    private val pending = HashMap<Int, (JSONObject) -> Unit>()
    private val versions = HashMap<String, Int>()

    fun start(): Boolean {
        return try {
            val pb = ProcessBuilder(
                clangd.absolutePath,
                "--compile-commands-dir=" + compileCommandsDir.absolutePath,
                "--background-index=0",
                "--pch-storage=memory",
                "--header-insertion=never",
                "--log=error",
            )
            pb.directory(workDir)
            pb.redirectErrorStream(false)
            val env = pb.environment()
            env.clear()
            env.putAll(processEnv)
            val proc = pb.start()
            process = proc
            output = proc.outputStream
            thread(isDaemon = true, name = "clangd-reader") { readLoop(proc) }
            thread(isDaemon = true, name = "clangd-err") {
                try {
                    proc.errorStream.bufferedReader().forEachLine { line ->
                        if (line.isNotBlank() && !line.contains("ignoring")) listener?.onError(line)
                    }
                } catch (ignored: Exception) {
                }
            }
            request("initialize", JSONObject()
                .put("processId", android.os.Process.myPid())
                .put("rootUri", uriOf(workDir.absolutePath))
                .put("capabilities", JSONObject()
                    .put("textDocument", JSONObject()
                        .put("definition", JSONObject().put("linkSupport", false))
                        .put("references", JSONObject())
                        .put("hover", JSONObject().put("contentFormat", JSONArray().put("markdown").put("plaintext")))
                        .put("rename", JSONObject())
                        .put("publishDiagnostics", JSONObject())
                        .put("synchronization", JSONObject()
                            .put("dynamicRegistration", false)
                            .put("didSave", true)
                        )
                    )
                )
                .put("workspaceFolders", JSONArray().put(JSONObject()
                    .put("uri", uriOf(workDir.absolutePath))
                    .put("name", workDir.name)
                ))
            ) { _ ->
                notify("initialized", JSONObject())
                ready = true
                listener?.onReady()
            }
            true
        } catch (e: Exception) {
            listener?.onError("clangd 启动失败: " + (e.message ?: ""))
            false
        }
    }

    fun open(file: File, text: String) {
        if (!ready) return
        val uri = uriOf(file.absolutePath)
        versions[uri] = 1
        notify("textDocument/didOpen", JSONObject().put("textDocument", JSONObject()
            .put("uri", uri)
            .put("languageId", "cpp")
            .put("version", 1)
            .put("text", text)
        ))
    }

    fun change(file: File, text: String) {
        if (!ready) return
        val uri = uriOf(file.absolutePath)
        val version = (versions[uri] ?: 0) + 1
        versions[uri] = version
        notify("textDocument/didChange", JSONObject()
            .put("textDocument", JSONObject().put("uri", uri).put("version", version))
            .put("contentChanges", JSONArray().put(JSONObject().put("text", text)))
        )
    }

    fun close(file: File) {
        if (!ready) return
        val uri = uriOf(file.absolutePath)
        versions.remove(uri)
        notify("textDocument/didClose", JSONObject().put("textDocument", JSONObject().put("uri", uri)))
    }

    fun completion(file: File, line: Int, column: Int, handler: (List<Pair<String, String>>) -> Unit) {
        if (!ready) { handler(emptyList()); return }
        request("textDocument/completion", JSONObject()
            .put("textDocument", JSONObject().put("uri", uriOf(file.absolutePath)))
            .put("position", position(line, column))
            .put("context", JSONObject().put("triggerKind", 1))
        ) { response ->
            val result = response.opt("result")
            val items = when (result) {
                is JSONArray -> result
                is JSONObject -> result.optJSONArray("items")
                else -> null
            }
            val list = ArrayList<Pair<String, String>>()
            for (i in 0 until (items?.length() ?: 0)) {
                val item = items?.optJSONObject(i) ?: continue
                val label = item.optString("label")
                if (label.isBlank()) continue
                val detail = item.optString("detail")
                list += label to detail
            }
            handler(list)
        }
    }

    fun hover(file: File, line: Int, column: Int, handler: (String) -> Unit) {
        if (!ready) { handler(""); return }
        request("textDocument/hover", JSONObject()
            .put("textDocument", JSONObject().put("uri", uriOf(file.absolutePath)))
            .put("position", position(line, column))
        ) { response ->
            val result = response.opt("result")
            val text = when {
                result is JSONObject -> {
                    when (val contents = result.opt("contents")) {
                        is JSONObject -> contents.optString("value")
                        is String -> contents
                        is JSONArray -> buildString {
                            for (i in 0 until contents.length()) {
                                val item = contents.opt(i)
                                if (i > 0) append("\n")
                                append(if (item is JSONObject) item.optString("value") else item.toString())
                            }
                        }
                        else -> ""
                    }
                }
                result is String -> result
                else -> ""
            }
            handler(text)
        }
    }

    /** Applies a clangd WorkspaceEdit locally; returns the number of edits applied. */
    fun rename(file: File, line: Int, column: Int, newName: String, handler: (Int) -> Unit) {
        if (!ready) { handler(-1); return }
        request("textDocument/rename", JSONObject()
            .put("textDocument", JSONObject().put("uri", uriOf(file.absolutePath)))
            .put("position", position(line, column))
            .put("newName", newName)
        ) { response ->
            val result = response.optJSONObject("result")
            var applied = 0
            val changes = result?.optJSONObject("changes")
            if (changes != null) {
                val keys = changes.keys()
                while (keys.hasNext()) {
                    val uri = keys.next()
                    val edits = changes.optJSONArray(uri) ?: continue
                    val target = fileFromUri(uri) ?: continue
                    applied += applyEdits(target, edits)
                }
            } else {
                val docChanges = result?.optJSONArray("documentChanges")
                for (i in 0 until (docChanges?.length() ?: 0)) {
                    val change = docChanges?.optJSONObject(i) ?: continue
                    val uri = change.optJSONObject("textDocument")?.optString("uri") ?: continue
                    val edits = change.optJSONArray("edits") ?: continue
                    val target = fileFromUri(uri) ?: continue
                    applied += applyEdits(target, edits)
                }
            }
            handler(applied)
        }
    }

    private fun applyEdits(target: File, edits: JSONArray): Int {
        if (!target.exists() || !target.canWrite()) return 0
        val text = target.readText()
        val offsets = ArrayList<Triple<Int, Int, String>>()
        for (i in 0 until edits.length()) {
            val edit = edits.optJSONObject(i) ?: continue
            val range = edit.optJSONObject("range") ?: continue
            val start = range.optJSONObject("start") ?: continue
            val end = range.optJSONObject("end") ?: continue
            val startOffset = offsetOf(text, start.optInt("line", 0), start.optInt("character", 0))
            val endOffset = offsetOf(text, end.optInt("line", 0), end.optInt("character", 0))
            if (startOffset in 0..text.length && endOffset in startOffset..text.length) {
                offsets += Triple(startOffset, endOffset, edit.optString("newText"))
            }
        }
        if (offsets.isEmpty()) return 0
        offsets.sortByDescending { it.first }
        var out = text
        for ((start, end, newText) in offsets) {
            out = out.substring(0, start) + newText + out.substring(end)
        }
        target.writeText(out)
        return offsets.size
    }

    private fun offsetOf(text: String, line: Int, character: Int): Int {
        var pos = 0
        var currentLine = 0
        while (currentLine < line && pos < text.length) {
            val nl = text.indexOf('\n', pos)
            if (nl < 0) return text.length
            pos = nl + 1
            currentLine++
        }
        return (pos + character).coerceAtMost(text.length)
    }

    fun definition(file: File, line: Int, column: Int, handler: (List<Location>) -> Unit) {
        positions("textDocument/definition", file, line, column, handler)
    }

    fun references(file: File, line: Int, column: Int, handler: (List<Location>) -> Unit) {
        request("textDocument/references", JSONObject()
            .put("textDocument", JSONObject().put("uri", uriOf(file.absolutePath)))
            .put("position", position(line, column))
            .put("context", JSONObject().put("includeDeclaration", true))
        ) { response ->
            handler(parseLocations(response.opt("result")))
        }
    }

    private fun positions(method: String, file: File, line: Int, column: Int, handler: (List<Location>) -> Unit) {
        if (!ready) {
            handler(emptyList())
            return
        }
        request(method, JSONObject()
            .put("textDocument", JSONObject().put("uri", uriOf(file.absolutePath)))
            .put("position", position(line, column))
        ) { response ->
            handler(parseLocations(response.opt("result")))
        }
    }

    private fun parseLocations(result: Any?): List<Location> {
        val out = ArrayList<Location>()
        fun add(obj: JSONObject) {
            val target = obj.optJSONObject("targetUri")?.let { obj } ?: obj
            val uri = target.optString("targetUri", target.optString("uri", ""))
            val range = target.optJSONObject("targetRange") ?: target.optJSONObject("range") ?: return
            val start = range.optJSONObject("start") ?: return
            val path = fileFromUri(uri) ?: return
            out += Location(path, start.optInt("line", 0) + 1, start.optInt("character", 0) + 1)
        }
        when (result) {
            is JSONObject -> add(result)
            is JSONArray -> for (i in 0 until result.length()) {
                (result.opt(i) as? JSONObject)?.let { add(it) }
            }
        }
        return out
    }

    private fun position(line: Int, column: Int): JSONObject =
        JSONObject().put("line", (line - 1).coerceAtLeast(0)).put("character", (column - 1).coerceAtLeast(0))

    fun shutdown() {
        try { request("shutdown", JSONObject()) { } } catch (ignored: Exception) {}
        try { notify("exit", JSONObject()) } catch (ignored: Exception) {}
        try { output?.close() } catch (ignored: Exception) {}
        output = null
        val proc = process
        process = null
        ready = false
        try { proc?.destroy() } catch (ignored: Exception) {}
    }

    // ------------------------------------------------------------------ transport

    private fun notify(method: String, params: JSONObject) {
        write(JSONObject().put("jsonrpc", "2.0").put("method", method).put("params", params))
    }

    private fun request(method: String, params: JSONObject, handler: (JSONObject) -> Unit) {
        val id = seq++
        pending[id] = handler
        write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("method", method).put("params", params))
    }

    private fun respond(id: Any, result: Any?) {
        write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result ?: JSONObject.NULL))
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
                var length = -1
                while (true) {
                    val line = readLine(input) ?: return
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0 && line.substring(0, colon).equals("Content-Length", true)) {
                        length = line.substring(colon + 1).trim().toIntOrNull() ?: -1
                    }
                }
                if (length <= 0) continue
                val body = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(body, read, length - read)
                    if (n < 0) return
                    read += n
                }
                handle(JSONObject(String(body, Charsets.UTF_8)))
            }
        } catch (e: Exception) {
            if (process != null) listener?.onError("clangd 连接结束: " + (e.message ?: ""))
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
        if (msg.has("id") && msg.has("method")) {
            // Server -> client request: answer generically.
            val method = msg.optString("method")
            val id = msg.opt("id")
            when (method) {
                "workspace/configuration" -> {
                    val items = msg.optJSONObject("params")?.optJSONArray("items")
                    val arr = JSONArray()
                    for (i in 0 until (items?.length() ?: 0)) arr.put(JSONObject.NULL)
                    respond(id, arr)
                }
                else -> respond(id, null)
            }
            return
        }
        if (msg.has("id")) {
            val id = msg.optInt("id", -1)
            pending.remove(id)?.invoke(msg)
            return
        }
        when (msg.optString("method")) {
            "textDocument/publishDiagnostics" -> {
                val params = msg.optJSONObject("params") ?: return
                val file = fileFromUri(params.optString("uri")) ?: return
                val arr = params.optJSONArray("diagnostics") ?: JSONArray()
                val list = ArrayList<Diag>()
                for (i in 0 until arr.length()) {
                    val d = arr.optJSONObject(i) ?: continue
                    val start = d.optJSONObject("range")?.optJSONObject("start") ?: continue
                    list += Diag(
                        line = start.optInt("line", 0) + 1,
                        column = start.optInt("character", 0) + 1,
                        severity = d.optInt("severity", 3),
                        message = d.optString("message"),
                    )
                }
                listener?.onDiagnostics(file, list)
            }
        }
    }

    companion object {
        fun uriOf(path: String): String = android.net.Uri.fromFile(File(path)).toString()

        fun fileFromUri(uri: String): File? {
            if (uri.isBlank()) return null
            return try {
                val parsed = android.net.Uri.parse(uri)
                val path = parsed.path
                if (parsed.scheme == "file" && !path.isNullOrBlank()) File(path) else null
            } catch (e: Exception) {
                null
            }
        }
    }
}
