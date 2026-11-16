package com.cppcraft.studio.data

import java.io.File

data class SearchHit(
    val file: File,
    val relative: String,
    val line: Int,
    val column: Int,
    val text: String,
)

object ProjectSearch {

    private const val MAX_HITS = 800
    private const val MAX_FILE_BYTES = 2_000_000L

    fun search(project: Project, query: String, caseSensitive: Boolean, useRegex: Boolean): List<SearchHit> {
        if (query.isEmpty()) return emptyList()
        val pattern = try {
            if (useRegex) Regex(query, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
            else null
        } catch (e: Exception) {
            return emptyList()
        }
        val hits = ArrayList<SearchHit>()
        for (file in textFiles(project)) {
            if (file.length() > MAX_FILE_BYTES) continue
            val lines = try { file.readLines() } catch (e: Exception) { continue }
            val relative = project.relativePath(file)
            for ((index, line) in lines.withIndex()) {
                val found = if (pattern != null) pattern.find(line)?.range?.first
                else if (caseSensitive) line.indexOf(query)
                else line.indexOf(query, ignoreCase = true)
                if (found != null && found >= 0) {
                    hits += SearchHit(file, relative, index + 1, found + 1, line.trim())
                    if (hits.size >= MAX_HITS) return hits
                }
            }
        }
        return hits
    }

    fun replaceAll(project: Project, query: String, replacement: String, caseSensitive: Boolean, useRegex: Boolean): Int {
        if (query.isEmpty()) return 0
        var count = 0
        for (file in textFiles(project)) {
            if (file.length() > MAX_FILE_BYTES) continue
            val text = try { file.readText() } catch (e: Exception) { continue }
            val replaced = if (useRegex) {
                val pattern = try {
                    Regex(query, if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
                } catch (e: Exception) {
                    return count
                }
                val matches = pattern.findAll(text).count()
                if (matches == 0) continue
                count += matches
                pattern.replace(text, replacement)
            } else {
                val matches = countOccurrences(text, query, caseSensitive)
                if (matches == 0) continue
                count += matches
                replaceOccurrences(text, query, replacement, caseSensitive)
            }
            try {
                file.writeText(replaced)
            } catch (e: Exception) {
                // ignore unreadable files
            }
        }
        return count
    }

    fun textFiles(project: Project): List<File> = project.dir.walkTopDown()
        .onEnter { it.name != "build" && it.name != ".cppcraft" && !it.name.startsWith(".") }
        .filter { it.isFile }
        .filter {
            it.extension.lowercase() in setOf(
                "cpp", "cc", "cxx", "c", "h", "hpp", "hxx", "inl", "txt", "md", "json", "cmake", "pro"
            )
        }
        .toList()

    private fun countOccurrences(text: String, query: String, caseSensitive: Boolean): Int {
        var index = 0
        var count = 0
        while (true) {
            val found = if (caseSensitive) text.indexOf(query, index) else text.indexOf(query, index, ignoreCase = true)
            if (found < 0) return count
            count++
            index = found + query.length
        }
    }

    private fun replaceOccurrences(text: String, query: String, replacement: String, caseSensitive: Boolean): String {
        val sb = StringBuilder()
        var index = 0
        while (true) {
            val found = if (caseSensitive) text.indexOf(query, index) else text.indexOf(query, index, ignoreCase = true)
            if (found < 0) {
                sb.append(text, index, text.length)
                return sb.toString()
            }
            sb.append(text, index, found).append(replacement)
            index = found + query.length
        }
    }
}
