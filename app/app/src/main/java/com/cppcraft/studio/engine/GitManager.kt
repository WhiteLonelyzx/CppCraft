package com.cppcraft.studio.engine

import com.cppcraft.studio.data.Project
import java.io.File

/** Thin wrapper around the bundled git CLI (local operations only). */
class GitManager(private val toolchain: ToolchainManager, private val filesDir: File) {

    data class Entry(val status: String, val path: String)
    data class ExecResult(val code: Int, val output: String)

    val binary: File get() = File(toolchain.binDir, "git")
    fun available(): Boolean = binary.exists()

    private fun env(project: Project): Map<String, String> {
        val home = File(filesDir, "home").apply { mkdirs() }
        return toolchain.processEnv(project.dir) + mapOf(
            "HOME" to home.absolutePath,
            "GIT_TERMINAL_PROMPT" to "0",
            "LC_ALL" to "C",
            "GIT_AUTHOR_NAME" to "C++ Craft",
            "GIT_AUTHOR_EMAIL" to "craft@local",
            "GIT_COMMITTER_NAME" to "C++ Craft",
            "GIT_COMMITTER_EMAIL" to "craft@local",
        )
    }

    fun exec(project: Project, vararg args: String): ExecResult {
        if (!available()) return ExecResult(127, "git 不可用")
        return try {
            val pb = ProcessBuilder(listOf(binary.absolutePath) + args)
            pb.directory(project.dir)
            pb.redirectErrorStream(true)
            val e = pb.environment()
            e.clear()
            e.putAll(env(project))
            val proc = pb.start()
            val text = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            ExecResult(code, text)
        } catch (ex: Exception) {
            ExecResult(-1, ex.message ?: "git 执行失败")
        }
    }

    fun isRepo(project: Project): Boolean = File(project.dir, ".git").exists()

    fun init(project: Project): ExecResult {
        val result = exec(project, "init")
        if (result.code == 0) {
            val ignore = File(project.dir, ".gitignore")
            if (!ignore.exists()) {
                ignore.writeText("build/\n.cppcraft/\n*.o\n*.a\n*.so\n")
            }
        }
        return result
    }

    fun status(project: Project): List<Entry> {
        if (!isRepo(project)) return emptyList()
        val result = exec(project, "status", "--porcelain=v1")
        if (result.code != 0) return emptyList()
        return result.output.lineSequence()
            .filter { it.length >= 3 }
            .map { line ->
                val status = line.substring(0, 2).trim().ifEmpty { "?" }
                var path = line.substring(3).trim()
                val arrow = path.indexOf(" -> ")
                if (arrow >= 0) path = path.substring(arrow + 4)
                Entry(status, path)
            }
            .toList()
    }

    fun branch(project: Project): String {
        if (!isRepo(project)) return ""
        val r = exec(project, "rev-parse", "--abbrev-ref", "HEAD")
        return if (r.code == 0) r.output.trim() else ""
    }

    fun stageAll(project: Project): ExecResult = exec(project, "add", "-A")

    fun commit(project: Project, message: String): ExecResult {
        val name = exec(project, "config", "--get", "user.name")
        if (name.code != 0 || name.output.isBlank()) {
            exec(project, "config", "user.name", "C++ Craft")
            exec(project, "config", "user.email", "craft@local")
        }
        return exec(project, "commit", "-m", message)
    }

    fun diff(project: Project, path: String): ExecResult =
        exec(project, "diff", "--no-color", "-U3", "--", path)

    fun log(project: Project, count: Int = 15): ExecResult =
        exec(project, "log", "--oneline", "--decorate", "-n", count.toString())
}
