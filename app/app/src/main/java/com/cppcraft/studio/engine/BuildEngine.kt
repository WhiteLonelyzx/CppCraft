package com.cppcraft.studio.engine

import com.cppcraft.studio.data.Project
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Facts about the compiler front end that every build shares. */
class CompilerInvocation(private val tm: ToolchainManager) {

    fun baseArgs(): List<String> = listOf(
        "--target=" + tm.targetTriple(),
        "--sysroot=" + tm.prefix.absolutePath,
        "-resource-dir=" + tm.resourceDir.absolutePath,
        "-isystem", File(tm.prefix, "include/c++/v1").absolutePath,
        "-isystem", File(tm.prefix, "include/" + tm.targetTriple().removeSuffix(ToolchainManifest.TARGET_API.toString())).absolutePath,
        "-B" + tm.binDir.absolutePath,
    )

    /** Linker selection belongs to link lines only; passing it while compiling triggers a warning. */
    fun linkBaseArgs(): List<String> = listOf("-fuse-ld=lld") + baseArgs()

    fun linkArgs(): List<String> = listOf(
        "-nostdlib++",
        "-lc++_shared",
        "-L" + tm.libDir.absolutePath,
    )

    fun compileCommand(
        source: File,
        objectFile: File,
        project: Project,
        sanitize: Boolean = false,
        extraIncludes: List<File> = emptyList(),
        debugInfo: Boolean = false,
        profile: String = "debug",
    ): List<String> {
        val o = project.options
        val release = profile.equals("release", ignoreCase = true)
        val isC = source.extension.equals("c", ignoreCase = true)
        val cmd = mutableListOf(if (isC) tm.clang.absolutePath else tm.clangxx.absolutePath)
        cmd += "-std=" + (if (isC) o.cStandard else o.standard)
        if (o.optimization.isNotBlank()) cmd += o.optimization
        else cmd += if (release) "-O2" else "-O0"
        if (release) cmd += "-DNDEBUG"
        if (o.warnings.isNotBlank()) cmd += o.warnings.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (o.defines.isNotBlank()) {
            for (d in o.defines.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-D" + d
        }
        if (o.includeDirs.isNotBlank()) {
            for (d in o.includeDirs.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-I" + resolveProjectPath(project, d)
        }
        val projectInclude = File(project.dir, "include")
        if (projectInclude.isDirectory) cmd += listOf("-I", projectInclude.absolutePath)
        for (dir in extraIncludes) cmd += listOf("-I", dir.absolutePath)
        cmd += baseArgs()
        if (sanitize) cmd += listOf("-fsanitize=address,undefined", "-fno-omit-frame-pointer", "-g")
        if (debugInfo) {
            cmd += "-g"
            cmd += "-fno-omit-frame-pointer"
        }
        if (!release && !sanitize && !debugInfo) cmd += "-g"
        if (o.extraCompileFlags.isNotBlank()) cmd += o.extraCompileFlags.split(Regex("\\s+")).filter { it.isNotBlank() }
        // Emit a make-style depfile so header edits rebuild the right objects.
        cmd += "-MMD"
        cmd += "-MF"
        cmd += objectFile.absolutePath + ".d"
        cmd += "-c"
        cmd += source.absolutePath
        cmd += "-o"
        cmd += objectFile.absolutePath
        return cmd
    }

    fun linkCommand(
        objects: List<File>,
        output: File,
        project: Project,
        sanitize: Boolean = false,
        extraLibDirs: List<File> = emptyList(),
        extraLibs: List<String> = emptyList(),
    ): List<String> {
        val o = project.options
        val cmd = mutableListOf(tm.clangxx.absolutePath)
        cmd += objects.map { it.absolutePath }
        cmd += "-o"
        cmd += output.absolutePath
        cmd += linkBaseArgs()
        if (o.targetType == "shared") {
            cmd += "-shared"
            cmd += "-Wl,-soname," + output.name
        }
        if (sanitize) cmd += listOf("-fsanitize=address,undefined")
        if (o.libDirs.isNotBlank()) {
            for (d in o.libDirs.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-L" + resolveProjectPath(project, d)
        }
        cmd += linkArgs()
        for (dir in extraLibDirs) cmd += "-L" + dir.absolutePath
        for (lib in extraLibs) cmd += "-l" + lib
        // Third-party libraries dropped into <project>/libs are linked automatically.
        val projectLibs = File(project.dir, "libs")
        if (projectLibs.isDirectory) {
            cmd += listOf("-L", projectLibs.absolutePath)
            val libFiles = projectLibs.listFiles()?.sortedBy { it.name } ?: emptyList()
            for (f in libFiles) {
                val n = f.name
                when {
                    n.endsWith(".a") && n.startsWith("lib") -> cmd += "-l" + n.substring(3, n.length - 2)
                    n.endsWith(".so") && n.startsWith("lib") -> cmd += "-l" + n.substring(3, n.length - 3)
                    n.endsWith(".so") -> cmd += f.absolutePath
                }
            }
        }
        if (o.libs.isNotBlank()) {
            for (l in o.libs.split(Regex("[,\\s]+"))) if (l.isNotBlank()) cmd += if (l.startsWith("-l")) l else "-l" + l
        }
        if (o.extraLinkFlags.isNotBlank()) cmd += o.extraLinkFlags.split(Regex("\\s+")).filter { it.isNotBlank() }
        return cmd
    }

    fun archiveCommand(objects: List<File>, output: File): List<String> {
        val cmd = mutableListOf(File(tm.binDir, "llvm-ar").absolutePath, "rcs", output.absolutePath)
        cmd += objects.map { it.absolutePath }
        return cmd
    }

    fun syntaxCheckCommand(source: File, project: Project): List<String> {
        val o = project.options
        val isC = source.extension.equals("c", ignoreCase = true)
        val cmd = mutableListOf(if (isC) tm.clang.absolutePath else tm.clangxx.absolutePath)
        cmd += "-std=" + (if (isC) o.cStandard else o.standard)
        if (o.warnings.isNotBlank()) cmd += o.warnings.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (o.defines.isNotBlank()) {
            for (d in o.defines.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-D" + d
        }
        if (o.includeDirs.isNotBlank()) {
            for (d in o.includeDirs.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-I" + resolveProjectPath(project, d)
        }
        val projectInclude = File(project.dir, "include")
        if (projectInclude.isDirectory) cmd += listOf("-I", projectInclude.absolutePath)
        cmd += baseArgs()
        cmd += "-fsyntax-only"
        cmd += source.absolutePath
        return cmd
    }

    fun codeCompletionCommand(
        source: File,
        line: Int,
        column: Int,
        project: Project,
        extraIncludes: List<File> = emptyList(),
    ): List<String> {
        val o = project.options
        val cmd = mutableListOf(tm.clangxx.absolutePath)
        cmd += "-std=" + o.standard
        if (o.defines.isNotBlank()) {
            for (d in o.defines.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-D" + d
        }
        if (o.includeDirs.isNotBlank()) {
            for (d in o.includeDirs.split(Regex("[,\\s]+"))) if (d.isNotBlank()) cmd += "-I" + resolveProjectPath(project, d)
        }
        val projectInclude = File(project.dir, "include")
        if (projectInclude.isDirectory) cmd += listOf("-I", projectInclude.absolutePath)
        for (dir in extraIncludes) cmd += listOf("-I", dir.absolutePath)
        cmd += baseArgs()
        cmd += "-fsyntax-only"
        cmd += "-Xclang"
        cmd += "-code-completion-at=" + source.absolutePath + ":" + line + ":" + column
        cmd += source.absolutePath
        return cmd
    }

    fun resolveProjectPath(project: Project, p: String): String =
        if (p.startsWith("/")) p else File(project.dir, p).absolutePath
}

class BuildEngine(private val tm: ToolchainManager, private val invocation: CompilerInvocation) {

    data class Diagnostic(
        val file: File?,
        val relativeFile: String,
        val line: Int,
        val column: Int,
        val severity: String,
        val message: String,
    )

    data class Result(
        val success: Boolean,
        val binary: File?,
        val log: String,
        val diagnostics: List<Diagnostic>,
        val elapsedMs: Long,
        val cancelled: Boolean = false,
    )

    @Volatile
    private var current: Process? = null

    fun cancel() {
        try {
            current?.destroy()
        } catch (ignored: Exception) {
        }
    }

    suspend fun build(
        project: Project,
        onLog: (String) -> Unit = {},
        onStep: (String) -> Unit = {},
        sanitize: Boolean = false,
        dependencies: List<Project> = emptyList(),
        debugInfo: Boolean = false,
        profile: String = "debug",
    ): Result = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val log = StringBuilder()
        val diagnostics = mutableListOf<Diagnostic>()
        fun emit(line: String) {
            log.append(line).append('\n')
            onLog(line)
        }
        try {
            val allSources = project.sources()
            val sources = allSources.filterNot { isExcluded(project, it) }
            val skipped = allSources.size - sources.size
            if (skipped > 0) emit("— 已排除 " + skipped + " 个文件(构建排除列表)")
            if (sources.isEmpty()) {
                emit("错误: 项目中没有找到任何 .cpp / .c 源文件")
                return@withContext Result(false, null, log.toString(), emptyList(), System.currentTimeMillis() - started)
            }
            project.objDir.mkdirs()
            project.binDir.mkdirs()

            // Include/link paths contributed by dependency projects.
            val depIncludes = ArrayList<File>()
            val depLibDirs = ArrayList<File>()
            val depLibs = ArrayList<String>()
            for (dep in dependencies) {
                if (File(dep.dir, "include").isDirectory) depIncludes += File(dep.dir, "include")
                depIncludes += dep.dir
                for (dir in dep.options.includeDirs.split(Regex("[,\\s]+")).filter { it.isNotBlank() }) {
                    depIncludes += File(dep.dir, dir)
                }
                depLibDirs += dep.binDir
                depLibs += dep.options.targetName.ifBlank { dep.dir.name }
            }
            if (dependencies.isNotEmpty()) {
                emit("— 依赖工程: " + dependencies.joinToString(", ") { it.dir.name })
            }

            val signature = invocation.baseArgs().joinToString(" ") + "|" + project.options.toString() + "|" + tm.abi + "|san=" + sanitize + "|dbg=" + debugInfo + "|prof=" + profile +
                "|deps=" + dependencies.joinToString(",") { it.dir.name + ":" + it.options.targetName }
            val stamp = File(project.objDir, ".flags")
            val flagsChanged = !stamp.exists() || stamp.readText() != signature
            stamp.writeText(signature)

            val pre = project.options.preBuild.trim()
            if (pre.isNotEmpty()) {
                onStep("执行预构建命令 …")
                emit("==> 预构建: " + pre)
                val preCode = execShell(pre, project, ::emit, diagnostics)
                if (preCode != 0) {
                    emit("预构建命令失败，退出码 " + preCode)
                    return@withContext Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
                }
            }

            val objects = mutableListOf<File>()
            var compiled = 0
            for (source in sources) {
                val rel = project.relativePath(source)
                val objName = rel.replace(File.separatorChar, '_').replace(' ', '_') + ".o"
                val obj = File(project.objDir, objName)
                objects += obj
                val deps = headerDependencies(obj, project)
                val depsFresh = obj.exists() && deps.all { it.lastModified() <= obj.lastModified() }
                val sourceFresh = obj.exists() && obj.lastModified() >= source.lastModified()
                val upToDate = !flagsChanged && depsFresh && sourceFresh && obj.length() > 0
                if (upToDate) {
                    emit("— 已是最新: " + rel + " (依赖 " + deps.size + " 个头文件)")
                    continue
                }
                val reason = when {
                    flagsChanged -> "编译参数变化"
                    !depsFresh -> "头文件更新"
                    !sourceFresh -> "源文件更新"
                    else -> "目标缺失"
                }
                emit("— 需要重编: " + rel + " (" + reason + ", 依赖 " + deps.size + ")")
                compiled++
                onStep("正在编译 " + rel + " …")
                emit("==> 编译 " + rel)
                val cmd = invocation.compileCommand(source, obj, project, sanitize, depIncludes, debugInfo, profile)
                emit("    " + cmd.joinToString(" ") { shellQuote(it) })
                val code = exec(cmd, project, ::emit, diagnostics)
                if (code != 0) {
                    emit("编译失败，退出码 " + code)
                    return@withContext Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
                }
            }
            if (compiled == 0) emit("全部 " + objects.size + " 个源文件已是最新，跳过编译")

            val output = project.binary
            val archive = project.options.targetType == "static"
            onStep(if (archive) "正在打包静态库 …" else "正在链接 …")
            emit(if (archive) "==> 打包 " + output.name else "==> 链接 " + output.name)
            val linkCmd = if (archive) invocation.archiveCommand(objects, output)
            else invocation.linkCommand(objects, output, project, sanitize, depLibDirs, depLibs)
            emit("    " + linkCmd.joinToString(" ") { shellQuote(it) })
            val linkCode = exec(linkCmd, project, ::emit, diagnostics)
            if (linkCode != 0 || !output.exists()) {
                emit((if (archive) "打包失败，退出码 " else "链接失败，退出码 ") + linkCode)
                return@withContext Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
            }
            if (project.options.targetType == "exe") output.setExecutable(true, false)

            val post = project.options.postBuild.trim()
            if (post.isNotEmpty()) {
                onStep("执行构建后命令 …")
                emit("==> 构建后: " + post)
                val postCode = execShell(post, project, ::emit, diagnostics)
                if (postCode != 0) {
                    emit("构建后命令失败，退出码 " + postCode)
                    return@withContext Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
                }
            }

            val elapsed = System.currentTimeMillis() - started
            emit("构建成功: " + output.absolutePath + "  (" + elapsed + " ms)")
            Result(true, output, log.toString(), diagnostics.toList(), elapsed)
        } catch (e: Exception) {
            emit("构建异常: " + (e.message ?: e.javaClass.simpleName))
            Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started, cancelled = true)
        }
    }

    suspend fun syntaxCheck(
        project: Project,
        source: File,
        onLog: (String) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val log = StringBuilder()
        val diagnostics = mutableListOf<Diagnostic>()
        fun emit(line: String) {
            log.append(line).append('\n')
            onLog(line)
        }
        try {
            emit("==> 语法检查 " + project.relativePath(source))
            val cmd = invocation.syntaxCheckCommand(source, project)
            emit("    " + cmd.joinToString(" ") { shellQuote(it) })
            val code = exec(cmd, project, ::emit, diagnostics)
            if (code == 0) emit("语法检查通过：没有错误")
            else emit("语法检查发现问题")
            Result(code == 0, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
        } catch (e: Exception) {
            emit("语法检查异常: " + (e.message ?: e.javaClass.simpleName))
            Result(false, null, log.toString(), diagnostics.toList(), System.currentTimeMillis() - started)
        }
    }

    /** True when the file matches one of the project's exclude globs. */
    fun isExcluded(project: Project, file: File): Boolean {
        val patterns = project.options.excludeFiles
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (patterns.isEmpty()) return false
        val rel = project.relativePath(file).replace('\\', '/')
        return patterns.any { globToRegex(it).matches(rel) }
    }

    private fun globToRegex(glob: String): Regex {
        val sb = StringBuilder("^")
        for (ch in glob.replace('\\', '/')) {
            when (ch) {
                '*' -> sb.append(".*")
                '?' -> sb.append(".")
                '.', '(', ')', '+', '|', '^', '$', '@', '%', '[', ']', '{', '}' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        sb.append('$')
        return Regex(sb.toString())
    }

    /** Reads the compiler-generated .d file and returns existing header dependencies. */
    private fun headerDependencies(objectFile: File, project: Project): List<File> {
        val depFile = File(objectFile.absolutePath + ".d")
        if (!depFile.exists()) return emptyList()
        return try {
            val text = depFile.readText().replace("\\\n", " ").replace("\n", " ")
            val colon = text.indexOf(':')
            if (colon < 0) return emptyList()
            text.substring(colon + 1)
                .split(Regex("\\s+"))
                .map { it.replace("\\ ", " ").trim() }
                .filter { it.isNotEmpty() }
                .map { raw -> if (raw.startsWith("/")) File(raw) else File(project.dir, raw) }
                .filter { it.exists() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Runs a shell snippet (pre/post build steps) in the project directory. */
    private fun execShell(
        command: String,
        project: Project,
        emit: (String) -> Unit,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val pb = ProcessBuilder("/system/bin/sh", "-c", command)
        pb.directory(project.dir)
        pb.redirectErrorStream(true)
        val env = pb.environment()
        env.clear()
        env.putAll(tm.processEnv(project.dir))
        val proc = pb.start()
        current = proc
        try {
            BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    emit(line)
                    parseDiagnostic(line, project, diagnostics)
                }
            }
            return proc.waitFor()
        } finally {
            current = null
        }
    }

    data class CodeCompletion(val label: String, val detail: String)

    /** Asks clang for parser-based completions at a source position. */
    suspend fun codeCompletion(
        project: Project,
        source: File,
        line: Int,
        column: Int,
        dependencies: List<Project> = emptyList(),
    ): List<CodeCompletion> = withContext(Dispatchers.IO) {
        try {
            val includes = ArrayList<File>()
            for (dep in dependencies) {
                if (File(dep.dir, "include").isDirectory) includes += File(dep.dir, "include")
                includes += dep.dir
            }
            val cmd = invocation.codeCompletionCommand(source, line, column, project, includes)
            val pb = ProcessBuilder(cmd)
            pb.directory(project.dir)
            pb.redirectErrorStream(false)
            val env = pb.environment()
            env.clear()
            env.putAll(tm.processEnv(project.dir))
            val proc = pb.start()
            val output = proc.inputStream.bufferedReader().readText()
            proc.errorStream.bufferedReader().readText()
            proc.waitFor()
            val seen = HashSet<String>()
            val items = ArrayList<CodeCompletion>()
            for (raw in output.lineSequence()) {
                if (!raw.startsWith("COMPLETION: ")) continue
                var rest = raw.removePrefix("COMPLETION: ").trim()
                if (rest.startsWith("Pattern: ")) rest = rest.removePrefix("Pattern: ")
                val idx = rest.indexOf(" : ")
                val label = (if (idx > 0) rest.substring(0, idx) else rest).trim()
                val detail = if (idx > 0) rest.substring(idx + 3).trim() else ""
                if (label.isEmpty()) continue
                if (!seen.add(label)) continue
                items += CodeCompletion(label, detail)
                if (items.size >= 300) break
            }
            items
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Generates a clang-compatible compile_commands.json for the project. */
    fun compileCommandsJson(project: Project, dependencies: List<Project> = emptyList()): String {
        val depIncludes = ArrayList<File>()
        for (dep in dependencies) {
            if (File(dep.dir, "include").isDirectory) depIncludes += File(dep.dir, "include")
            depIncludes += dep.dir
            for (dir in dep.options.includeDirs.split(Regex("[,\\s]+")).filter { it.isNotBlank() }) {
                depIncludes += File(dep.dir, dir)
            }
        }
        val arr = org.json.JSONArray()
        for (source in project.sources()) {
            val obj = File(project.objDir, source.name + ".o")
            val cmd = invocation.compileCommand(source, obj, project, false, depIncludes, false)
            val joined = cmd.joinToString(" ") { arg ->
                if (arg.contains(' ') || arg.contains('"')) "\"" + arg.replace("\"", "\\\"") + "\"" else arg
            }
            arr.put(
                org.json.JSONObject()
                    .put("directory", project.dir.absolutePath)
                    .put("file", source.absolutePath)
                    .put("command", joined),
            )
        }
        return arr.toString(2)
    }

    /** Runs clang-format in place; returns true on success. */
    suspend fun formatFile(project: Project, file: File, style: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val clangFormat = File(tm.binDir, "clang-format")
            if (!clangFormat.exists()) return@withContext false
            val pb = ProcessBuilder(clangFormat.absolutePath, "-i", "-style=" + style, file.absolutePath)
            pb.directory(project.dir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env.clear()
            env.putAll(tm.processEnv(project.dir))
            val proc = pb.start()
            val output = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (code != 0) {
                android.util.Log.w("CppCraft", "clang-format failed: " + output)
            }
            code == 0
        } catch (e: Exception) {
            android.util.Log.e("CppCraft", "format failed", e)
            false
        }
    }

    private fun parseDiagnostic(line: String, project: Project, out: MutableList<Diagnostic>) {
        val withCol = Regex("^(.+?):(\\d+):(\\d+): (fatal error|error|warning|note): (.*)$").find(line)
        if (withCol != null) {
            val parts = withCol.destructured
            out += diagnostic(project, parts.component1(), parts.component2().toIntOrNull() ?: 0,
                parts.component3().toIntOrNull() ?: 0, parts.component4(), parts.component5())
            return
        }
        val noCol = Regex("^(.+?):(\\d+): (fatal error|error|warning|note): (.*)$").find(line)
        if (noCol != null) {
            val parts = noCol.destructured
            out += diagnostic(project, parts.component1(), parts.component2().toIntOrNull() ?: 0, 0,
                parts.component3(), parts.component4())
            return
        }
        val plain = Regex("^(clang|ld\\.lld|ld)(\\+\\+)?: (error|warning): (.*)$").find(line)
        if (plain != null) {
            out += Diagnostic(null, "", 0, 0, plain.groupValues[3], plain.groupValues[4])
        }
    }

    private fun diagnostic(project: Project, file: String, line: Int, col: Int, sev: String, msg: String): Diagnostic {
        val f = if (file.startsWith("/")) File(file) else File(project.dir, file)
        return Diagnostic(
            file = if (f.exists()) f else null,
            relativeFile = if (f.absolutePath.startsWith(project.dir.absolutePath)) project.relativePath(f) else file,
            line = line, column = col, severity = sev.trim(), message = msg.trim(),
        )
    }

    private fun exec(
        cmd: List<String>,
        project: Project,
        emit: (String) -> Unit,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val pb = ProcessBuilder(cmd)
        pb.directory(project.dir)
        pb.redirectErrorStream(true)
        val env = pb.environment()
        env.clear()
        env.putAll(tm.processEnv(project.dir))
        val proc = pb.start()
        current = proc
        try {
            BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    emit(line)
                    parseDiagnostic(line, project, diagnostics)
                }
            }
            return proc.waitFor()
        } finally {
            current = null
        }
    }

    private fun shellQuote(s: String): String = if (s.any { it.isWhitespace() }) "'" + s + "'" else s
}
