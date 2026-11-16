package com.cppcraft.studio.engine

import com.cppcraft.studio.data.Project
import java.io.File

/**
 * Detects and repairs "Chinese-format" source text: full-width punctuation and
 * digits/letters, ideographic spaces, BOM / zero-width characters and CJK letters
 * that slipped into code (outside strings and comments).
 *
 * A tiny C/C++ lexer decides whether a character sits in code context, so Chinese
 * text inside string literals and comments is left untouched.
 */
object SourceChecker {

    data class Issue(
        val file: File,
        val relative: String,
        val line: Int,
        val column: Int,
        val char: Char,
        val replacement: String?,
        val message: String,
        val error: Boolean,
    )

    private val map: Map<Char, String> = buildMap {
        put('，', ","); put('。', "."); put('、', ","); put('；', ";"); put('：', ":")
        put('？', "?"); put('！', "!"); put('（', "("); put('）', ")"); put('｛', "{")
        put('｝', "}"); put('［', "["); put('］', "]"); put('《', "<"); put('》', ">")
        put('“', "\""); put('”', "\""); put('‘', "'"); put('’', "'"); put('～', "~")
        put('＠', "@"); put('＃', "#"); put('＄', "$"); put('％', "%"); put('＾', "^")
        put('＆', "&"); put('＊', "*"); put('－', "-"); put('＋', "+"); put('＝', "=")
        put('｜', "|"); put('＼', "\\"); put('／', "/"); put('＜', "<"); put('＞', ">")
        put('　', " ")
        for (c in '０'..'９') put(c, ('0' + (c - '０')).toString())
        for (c in 'Ａ'..'Ｚ') put(c, ('A' + (c - 'Ａ')).toString())
        for (c in 'ａ'..'ｚ') put(c, ('a' + (c - 'ａ')).toString())
    }

    private val zeroWidth = setOf('\uFEFF', '\u200B', '\u200C', '\u200D', '\u00A0')

    fun replacementOf(c: Char): String? = map[c]

    private enum class State { CODE, LINE_COMMENT, BLOCK_COMMENT, STRING, CHAR }

    /** True when [offset] is in normal code (not inside a string/char literal/comment). */
    fun inCodeContext(text: String, offset: Int): Boolean {
        var state = State.CODE
        var i = 0
        val end = offset.coerceIn(0, text.length)
        while (i < end) {
            val c = text[i]
            when (state) {
                State.CODE -> when {
                    c == '/' && i + 1 < text.length && text[i + 1] == '/' -> { state = State.LINE_COMMENT; i++ }
                    c == '/' && i + 1 < text.length && text[i + 1] == '*' -> { state = State.BLOCK_COMMENT; i++ }
                    c == '"' -> state = State.STRING
                    c == '\'' -> state = State.CHAR
                }
                State.LINE_COMMENT -> if (c == '\n') state = State.CODE
                State.BLOCK_COMMENT -> if (c == '*' && i + 1 < text.length && text[i + 1] == '/') { state = State.CODE; i++ }
                State.STRING -> when {
                    c == '\\' -> i++
                    c == '"' -> state = State.CODE
                }
                State.CHAR -> when {
                    c == '\\' -> i++
                    c == '\'' -> state = State.CODE
                }
            }
            i++
        }
        return state == State.CODE
    }

    fun scan(file: File, relative: String, text: String): List<Issue> {
        val issues = ArrayList<Issue>()
        var state = State.CODE
        var line = 1
        var col = 1
        var i = 0
        while (i < text.length) {
            val c = text[i]
            // Zero-width / BOM / non-breaking space: never valid in source.
            if (c in zeroWidth) {
                issues += Issue(file, relative, line, col, c, "", "不可见字符(U+%04X),会导致编译失败或怪异的符号错误".format(c.code), true)
            } else if (state == State.CODE) {
                val rep = map[c]
                if (rep != null) {
                    issues += Issue(file, relative, line, col, c, rep, "全角字符「" + c + "」应为「" + rep + "」", true)
                } else if (isCjk(c)) {
                    issues += Issue(file, relative, line, col, c, null, "代码中出现中文字符「" + c + "」,若不在注释/字符串中请改为标识符", false)
                }
            }
            when (state) {
                State.CODE -> when {
                    c == '/' && i + 1 < text.length && text[i + 1] == '/' -> { state = State.LINE_COMMENT; i++ }
                    c == '/' && i + 1 < text.length && text[i + 1] == '*' -> { state = State.BLOCK_COMMENT; i++ }
                    c == '"' -> state = State.STRING
                    c == '\'' -> state = State.CHAR
                }
                State.LINE_COMMENT -> if (c == '\n') state = State.CODE
                State.BLOCK_COMMENT -> if (c == '*' && i + 1 < text.length && text[i + 1] == '/') { state = State.CODE; i++ }
                State.STRING -> when { c == '\\' -> i++; c == '"' -> state = State.CODE }
                State.CHAR -> when { c == '\\' -> i++; c == '\'' -> state = State.CODE }
            }
            if (c == '\n') { line++; col = 1 } else col++
            i++
        }
        return issues
    }

    fun scanProject(project: Project): List<Issue> {
        val out = ArrayList<Issue>()
        for (file in project.sources()) {
            try {
                out += scan(file, project.relativePath(file), file.readText())
            } catch (ignored: Exception) {
            }
        }
        return out
    }

    /** Replaces full-width characters in code context; returns number of replacements. */
    fun sanitize(text: String): Pair<String, Int> {
        val sb = StringBuilder(text.length)
        var state = State.CODE
        var changed = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c in zeroWidth) { changed++; i++; continue }
            if (state == State.CODE) {
                val rep = map[c]
                if (rep != null) { sb.append(rep); changed++ } else sb.append(c)
            } else {
                sb.append(c)
            }
            when (state) {
                State.CODE -> when {
                    c == '/' && i + 1 < text.length && text[i + 1] == '/' -> { state = State.LINE_COMMENT; sb.append(text[i + 1]); i++ }
                    c == '/' && i + 1 < text.length && text[i + 1] == '*' -> { state = State.BLOCK_COMMENT; sb.append(text[i + 1]); i++ }
                    c == '"' -> state = State.STRING
                    c == '\'' -> state = State.CHAR
                }
                State.LINE_COMMENT -> if (c == '\n') state = State.CODE
                State.BLOCK_COMMENT -> if (c == '*' && i + 1 < text.length && text[i + 1] == '/') { state = State.CODE; sb.append('/'); i++ }
                State.STRING -> when {
                    c == '\\' && i + 1 < text.length -> { sb.append(text[i + 1]); i++ }
                    c == '"' -> state = State.CODE
                }
                State.CHAR -> when {
                    c == '\\' && i + 1 < text.length -> { sb.append(text[i + 1]); i++ }
                    c == '\'' -> state = State.CODE
                }
            }
            i++
        }
        return sb.toString() to changed
    }

    fun fixFile(file: File): Int {
        val original = file.readText()
        val (fixed, count) = sanitize(original)
        if (count > 0 && fixed != original) file.writeText(fixed)
        return count
    }

    /** Auto-corrects a single typed full-width character when it is in code context. */
    fun correctTyped(old: String, new: String): String? {
        if (new.length != old.length + 1) return null
        var i = 0
        while (i < old.length && old[i] == new[i]) i++
        if (i >= new.length) return null
        val ch = new[i]
        val rep = map[ch] ?: return null
        if (!inCodeContext(new, i)) return null
        return new.substring(0, i) + rep + new.substring(i + 1)
    }

    private fun isCjk(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF) || (code in 0xF900..0xFAFF)
    }
}
