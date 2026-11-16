package com.cppcraft.studio.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle

data class EditorPalette(
    val background: Color,
    val text: Color,
    val keyword: Color,
    val type: Color,
    val string: Color,
    val comment: Color,
    val preprocessor: Color,
    val number: Color,
    val function: Color,
    val gutterText: Color,
    val gutterBackground: Color,
    val selection: Color,
    val cursor: Color,
    val errorLine: Color,
    val warningLine: Color,
)

private val keywords = setOf(
    "alignas", "alignof", "and", "and_eq", "asm", "auto", "bitand", "bitor", "break", "case", "catch",
    "class", "compl", "concept", "const", "consteval", "constexpr", "constinit", "const_cast", "continue",
    "co_await", "co_return", "co_yield", "decltype", "default", "delete", "do", "dynamic_cast", "else",
    "enum", "explicit", "export", "extern", "false", "for", "friend", "goto", "if", "inline", "mutable",
    "namespace", "new", "noexcept", "not", "not_eq", "nullptr", "operator", "or", "or_eq", "private",
    "protected", "public", "register", "reinterpret_cast", "requires", "return", "sizeof", "static",
    "static_assert", "static_cast", "struct", "switch", "template", "this", "thread_local", "throw", "true",
    "try", "typedef", "typeid", "typename", "union", "using", "virtual", "volatile", "while", "xor", "xor_eq",
    "override", "final", "import", "module",
)

private val types = setOf(
    "bool", "char", "char8_t", "char16_t", "char32_t", "double", "float", "int", "long", "short", "signed",
    "unsigned", "void", "wchar_t", "size_t", "ssize_t", "int8_t", "int16_t", "int32_t", "int64_t",
    "uint8_t", "uint16_t", "uint32_t", "uint64_t", "intptr_t", "uintptr_t", "ptrdiff_t", "string", "vector",
    "map", "set", "unordered_map", "unordered_set", "pair", "tuple", "array", "deque", "list", "queue",
    "stack", "shared_ptr", "unique_ptr", "weak_ptr", "optional", "variant", "function", "thread", "mutex",
    "istream", "ostream", "ifstream", "ofstream", "stringstream", "fstream", "FILE", "std",
)

object CppHighlighter {

    fun highlight(text: String, palette: EditorPalette): AnnotatedString = buildAnnotatedString {
        append(text)
        var i = 0
        val n = text.length
        var lineStart = true
        while (i < n) {
            val c = text[i]
            when {
                c == '\n' -> { lineStart = true; i++ }
                c == '/' && i + 1 < n && text[i + 1] == '/' -> {
                    val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                    i = end
                    lineStart = false
                }
                c == '/' && i + 1 < n && text[i + 1] == '*' -> {
                    val close = text.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), i, end)
                    i = end
                    lineStart = false
                }
                c == '#' && isLineIndentBefore(text, i) -> {
                    var end = text.indexOf('\n', i).let { if (it < 0) n else it }
                    // continue across backslash-joined preprocessor lines
                    while (end > 0 && end < n && text[end - 1] == '\\') {
                        val next = text.indexOf('\n', end + 1)
                        end = if (next < 0) n else next
                    }
                    addStyle(SpanStyle(color = palette.preprocessor), i, end)
                    i = end
                    lineStart = false
                }
                c == '"' || c == '\'' -> {
                    var j = i + 1
                    while (j < n) {
                        if (text[j] == '\\') { j += 2; continue }
                        if (text[j] == c || text[j] == '\n') { j++; break }
                        j++
                    }
                    addStyle(SpanStyle(color = palette.string), i, minOf(j, n))
                    i = minOf(j, n)
                    lineStart = false
                }
                c.isDigit() -> {
                    var j = i
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '\'')) j++
                    addStyle(SpanStyle(color = palette.number), i, j)
                    i = j
                    lineStart = false
                }
                c.isLetter() || c == '_' -> {
                    var j = i
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                    val word = text.substring(i, j)
                    val style = when {
                        keywords.contains(word) -> SpanStyle(color = palette.keyword)
                        types.contains(word) -> SpanStyle(color = palette.type)
                        else -> {
                            var k = j
                            while (k < n && text[k].isWhitespace()) k++
                            if (k < n && text[k] == '(') SpanStyle(color = palette.function) else null
                        }
                    }
                    if (style != null) addStyle(style, i, j)
                    i = j
                    lineStart = false
                }
                else -> {
                    if (!c.isWhitespace()) lineStart = false
                    i++
                }
            }
        }
    }

    private fun isLineIndentBefore(text: String, index: Int): Boolean {
        var k = index - 1
        while (k >= 0) {
            val ch = text[k]
            if (ch == '\n') return true
            if (ch != ' ' && ch != '\t') return false
            k--
        }
        return true
    }
    /** Adds current-line and matching-bracket highlights when [caret] is valid. */
    fun highlight(text: String, palette: EditorPalette, caret: Int): AnnotatedString {
        val base = highlight(text, palette)
        if (caret < 0 || caret > text.length) return base
        val extra = ArrayList<AnnotatedString.Range<SpanStyle>>()
        val lineStart = text.lastIndexOf('\n', (caret - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
        if (lineEnd > lineStart) {
            extra += AnnotatedString.Range(SpanStyle(background = palette.selection.copy(alpha = 0.12f)), lineStart, lineEnd)
        }
        val pairs = mapOf('(' to ')', '[' to ']', '{' to '}', ')' to '(', ']' to '[', '}' to '{')
        val openers = "([{"
        var idx = -1
        if (caret < text.length && pairs.containsKey(text[caret])) idx = caret
        else if (caret > 0 && pairs.containsKey(text[caret - 1])) idx = caret - 1
        if (idx >= 0) {
            val ch = text[idx]
            val target = pairs[ch] ?: ch
            val forward = ch in openers
            val mask = codeMask(text)
            var depth = 0
            var j = idx
            var match = -1
            while (true) {
                j += if (forward) 1 else -1
                if (j < 0 || j >= text.length) break
                if (!mask[j]) continue
                val c = text[j]
                if (c == ch) depth++
                else if (c == target) {
                    if (depth == 0) { match = j; break }
                    depth--
                }
            }
            if (match >= 0) {
                val style = SpanStyle(background = palette.cursor.copy(alpha = 0.22f))
                extra += AnnotatedString.Range(style, idx, idx + 1)
                extra += AnnotatedString.Range(style, match, match + 1)
            }
        }
        return AnnotatedString(text, base.spanStyles + extra, base.paragraphStyles)
    }


}


/** True for characters that are inside code (not string literal / comment). */
private fun codeMask(text: String): BooleanArray {
    val mask = BooleanArray(text.length) { true }
    var i = 0
    val n = text.length
    var state = 0 // 0 code, 1 line comment, 2 block comment, 3 string, 4 char
    while (i < n) {
        val c = text[i]
        when (state) {
            0 -> when {
                c == '/' && i + 1 < n && text[i + 1] == '/' -> { state = 1; mask[i] = false; mask[i + 1] = false; i++ }
                c == '/' && i + 1 < n && text[i + 1] == '*' -> { state = 2; mask[i] = false; mask[i + 1] = false; i++ }
                c == '"' -> { state = 3; mask[i] = false }
                c == '\'' -> { state = 4; mask[i] = false }
            }
            1 -> { mask[i] = false; if (c == '\n') state = 0 }
            2 -> { mask[i] = false; if (c == '*' && i + 1 < n && text[i + 1] == '/') { mask[i + 1] = false; state = 0; i++ } }
            3 -> { mask[i] = false; when { c == '\\' -> { if (i + 1 < n) mask[i + 1] = false; i++ }; c == '"' -> state = 0 } }
            4 -> { mask[i] = false; when { c == '\\' -> { if (i + 1 < n) mask[i + 1] = false; i++ }; c == '\'' -> state = 0 } }
        }
        i++
    }
    return mask
}
