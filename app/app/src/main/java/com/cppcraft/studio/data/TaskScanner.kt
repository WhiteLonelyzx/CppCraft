package com.cppcraft.studio.data

import java.io.File

/** Scans sources for TODO / FIXME / HACK / XXX markers (Visual Studio "Task List" style). */
object TaskScanner {
    data class Task(val relative: String, val line: Int, val kind: String, val text: String)

    private val re = Regex("""\b(TODO|FIXME|HACK|XXX)\b[:\s]*(.*)""")

    fun scan(project: Project): List<Task> {
        val out = ArrayList<Task>()
        for (file in project.sources()) {
            val lines = try { file.readLines() } catch (e: Exception) { continue }
            val rel = project.relativePath(file)
            lines.forEachIndexed { index, raw ->
                val match = re.find(raw) ?: return@forEachIndexed
                out += Task(rel, index + 1, match.groupValues[1], match.groupValues[2].trim())
            }
        }
        return out
    }
}
