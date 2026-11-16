package com.cppcraft.studio.editor

import com.cppcraft.studio.data.Project
import java.io.File

data class SymbolEntry(
    val name: String,
    val kind: String,
    val file: File,
    val relative: String,
    val line: Int,
)

/** Heuristic symbol index for the "项目符号" browser (classes, structs, functions). */
object ProjectSymbols {

    private val classRe = Regex("""^[\t ]*(class|struct)[\t ]+([A-Za-z_]\w*)""")
    private val functionRe = Regex(
        """^[\t ]*(?:[A-Za-z_][\w:<>,*&\[\]\t ]*[\t ]+)?([A-Za-z_]\w*)[\t ]*\([^;{}]*\)[\t ]*(?:const[\t ]*)?(?:\{|$)"""
    )
    private val keywordBlacklist = setOf(
        "if", "for", "while", "switch", "catch", "return", "else", "do", "sizeof", "static_assert"
    )

    fun parse(project: Project): List<SymbolEntry> {
        val result = ArrayList<SymbolEntry>()
        for (file in project.sources().sortedBy { it.name }) {
            val rel = project.relativePath(file)
            val lines = try { file.readLines() } catch (e: Exception) { continue }
            lines.forEachIndexed { index, raw ->
                val line = raw.trimEnd()
                val trimmed = line.trimStart()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                val cls = classRe.find(line)
                if (cls != null) {
                    result += SymbolEntry(cls.groupValues[2], cls.groupValues[1], file, rel, index + 1)
                    return@forEachIndexed
                }
                val fn = functionRe.find(line) ?: return@forEachIndexed
                val name = fn.groupValues[1]
                if (name in keywordBlacklist || name.length < 2) return@forEachIndexed
                result += SymbolEntry(name, "fn", file, rel, index + 1)
            }
        }
        return result
    }
}
