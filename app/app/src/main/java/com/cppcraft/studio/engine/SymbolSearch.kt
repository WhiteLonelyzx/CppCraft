package com.cppcraft.studio.engine

import com.cppcraft.studio.data.Project
import java.io.File

/** Lightweight "go to definition / find references" built on a word-boundary scan. */
object SymbolSearch {

    data class Hit(
        val file: File,
        val relative: String,
        val line: Int,
        val column: Int,
        val preview: String,
    )

    fun wordAt(text: String, caret: Int): String? {
        if (text.isEmpty()) return null
        val pos = caret.coerceIn(0, text.length)
        fun isWord(c: Char) = c.isLetterOrDigit() || c == '_'
        var start = pos
        while (start > 0 && isWord(text[start - 1])) start--
        var end = pos
        while (end < text.length && isWord(text[end])) end++
        if (start == end) return null
        // include :: scoped names (Foo::bar)
        while (start >= 2 && text.startsWith("::", start - 2)) {
            var s = start - 2
            while (s > 0 && isWord(text[s - 1])) s--
            if (s == start - 2) break
            start = s
        }
        while (end + 2 <= text.length && text.startsWith("::", end)) {
            var e = end + 2
            while (e < text.length && isWord(text[e])) e++
            if (e == end + 2) break
            end = e
        }
        return text.substring(start, end)
    }

    fun definitions(project: Project, word: String): List<Hit> {
        if (word.isBlank()) return emptyList()
        val simple = word.substringAfterLast("::")
        val hits = ArrayList<Hit>()
        val declare = Regex("""\b(class|struct|union|enum|using|#define)\s+""" + Regex.escape(simple) + """\b""")
        val fn = Regex("""\b""" + Regex.escape(simple) + """\s*\([^;{}]*\)\s*(?:const\s*)?(?:\{|$)""")
        for (file in project.sources()) {
            val lines = try { file.readLines() } catch (e: Exception) { continue }
            val rel = project.relativePath(file)
            var inBlock = false
            lines.forEachIndexed { index, raw ->
                val trimmed = raw.trim()
                if (trimmed.startsWith("/*") && !trimmed.contains("*/")) inBlock = true
                if (inBlock) {
                    if (trimmed.contains("*/")) inBlock = false
                    return@forEachIndexed
                }
                if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                val code = raw.substringBefore("//")
                if (!declare.containsMatchIn(code) && !fn.containsMatchIn(code)) return@forEachIndexed
                if (fn.containsMatchIn(code) && (code.contains(" if ") || code.trimStart().startsWith("if") ||
                        code.contains(" while ") || code.contains(" for ") || code.contains("switch") ||
                        code.contains("return "))) return@forEachIndexed
                val col = code.indexOf(simple)
                hits += Hit(file, rel, index + 1, if (col < 0) 0 else col, raw.trim().take(120))
            }
        }
        return hits
    }

    fun references(project: Project, word: String): List<Hit> {
        if (word.isBlank()) return emptyList()
        val simple = word.substringAfterLast("::")
        val re = Regex("""\b""" + Regex.escape(simple) + """\b""")
        val hits = ArrayList<Hit>()
        for (file in project.sources()) {
            val lines = try { file.readLines() } catch (e: Exception) { continue }
            val rel = project.relativePath(file)
            lines.forEachIndexed { index, raw ->
                val code = raw.substringBefore("//")
                val m = re.find(code) ?: return@forEachIndexed
                hits += Hit(file, rel, index + 1, m.range.first, raw.trim().take(120))
            }
        }
        return hits
    }
}
