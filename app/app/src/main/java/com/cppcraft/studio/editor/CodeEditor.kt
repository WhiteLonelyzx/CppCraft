package com.cppcraft.studio.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isCtrlPressed as isPointerCtrlPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextInputService
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/**
 * A lightweight code editor: line-number gutter, C/C++ syntax highlighting,
 * monospace text, horizontal scrolling for long lines and jump-to-line support.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Suppress("DEPRECATION")
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    palette: EditorPalette,
    fontSize: Float,
    showLineNumbers: Boolean,
    modifier: Modifier = Modifier,
    scrollRequest: Int = 0,
    scrollLine: Int? = null,
    problemLines: Map<Int, String> = emptyMap(),
    breakpoints: Set<Int> = emptySet(),
    onGutterClick: ((Int) -> Unit)? = null,
    /** With a hardware keyboard attached the soft IME is dismissed on focus. */
    suppressIme: Boolean = false,
    /** Hardware keyboard shortcuts: save/build/run/debug/find/undo/redo. */
    onShortcut: ((String) -> Unit)? = null,
    /** Soft-wrap long lines instead of horizontal scrolling. */
    wordWrap: Boolean = false,
    /** Soft-keyboard mode: force the IME even when a hardware keyboard is attached. */
    forceSoftIme: Boolean = false,
    /** Incremented when the user explicitly asks for the soft keyboard. */
    imeRequest: Int = 0,
    /** Ctrl + mouse wheel zoom: positive delta = wheel down. */
    onZoom: ((Float) -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = androidx.compose.ui.platform.LocalView.current
    var editorFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val editorInteractions = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.runtime.LaunchedEffect(editorInteractions) {
        editorInteractions.interactions.collect { interaction ->
            if (interaction is androidx.compose.foundation.interaction.PressInteraction.Release && !suppressIme) {
                val imm = view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                    as? android.view.inputmethod.InputMethodManager
                imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
            }
        }
    }
    val imeVisible = WindowInsets.isImeVisible
    androidx.compose.runtime.LaunchedEffect(editorFocused, suppressIme) {
        if (editorFocused && suppressIme) {
            // Hide once per focus; repeatedly hiding fought the user when they asked for the IME.
            keyboardController?.hide()
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                androidx.core.view.WindowCompat.getInsetsController(window, view)
                    .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
            }
        } else if (editorFocused && !suppressIme) {
            // Suppression turned off while focused: bring the IME back.
            keyboardController?.show()
            // Some tablets ignore the implicit request while a hardware keyboard is attached.
            val imm = view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
        }
    }
    androidx.compose.runtime.LaunchedEffect(imeRequest) {
        if (imeRequest > 0 && !suppressIme) {
            keyboardController?.show()
            val imm = view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                as? android.view.inputmethod.InputMethodManager
            imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
        }
    }
    val density = LocalDensity.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val measurer = rememberTextMeasurer()

    val textStyle = remember(fontSize, palette) {
        TextStyle(
            color = palette.text,
            fontFamily = FontFamily.Monospace,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.5f).sp,
        )
    }
    val lineHeightPx = with(density) { (fontSize * 1.5f).sp.toPx() }
    val gutterWidth = remember(fontSize, showLineNumbers) {
        if (!showLineNumbers) 0.dp else (fontSize * 2.6f + 16f).dp
    }
    val caretPos = value.selection.start
    val highlighted = remember(value.text, palette, caretPos) { CppHighlighter.highlight(value.text, palette, caretPos) }
    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }

    val charWidth = remember(textStyle, density) {
        val w = measurer.measure("0000000000", textStyle).size.width / 10f
        if (w > 0f) w else with(density) { 8.4.dp.toPx() }
    }
    val topPad = 4.dp

    LaunchedEffect(scrollRequest) {
        val line = scrollLine ?: return@LaunchedEffect
        val target = ((line - 2).coerceAtLeast(0)) * lineHeightPx
        vScroll.scrollTo(target.toInt())
    }

    LaunchedEffect(value.selection, value.text) {
        if (!value.selection.collapsed) return@LaunchedEffect
        val caret = value.selection.start.coerceIn(0, value.text.length)
        val line = value.text.take(caret).count { it == '\n' }
        val y = line * lineHeightPx
        val viewport = vScroll.maxValue.toFloat()
        if (viewport > 0f) {
            if (y < vScroll.value) vScroll.scrollTo(y.toInt())
            else if (y + lineHeightPx > vScroll.value + viewport) {
                vScroll.scrollTo((y + lineHeightPx - viewport).toInt().coerceAtMost(vScroll.maxValue))
            }
        }
    }

    BoxWithConstraints(modifier.background(palette.background)) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val contentWidthDp = with(density) {
            val longest = value.text.lineSequence().maxOfOrNull { it.length } ?: 24
            // A little slack keeps long lines from soft-wrapping, which would desync the gutter.
            val textPx = longest * charWidth * 1.12f + 40f
            val viewport = viewportWidthPx - gutterWidth.toPx()
            (max(textPx, viewport).coerceAtMost(viewportWidthPx * 10)).toDp()
        }

        Row(Modifier.fillMaxSize()) {
            if (showLineNumbers) {
                val gutterLines = problemLines
                Canvas(
                    Modifier
                        .width(gutterWidth)
                        .fillMaxHeight()
                        .background(palette.gutterBackground)
                        .pointerInput(lineHeightPx, lineCount) {
                            detectTapGestures { offset ->
                                val line = ((offset.y + vScroll.value - topPad.toPx()) / lineHeightPx).toInt() + 1
                                if (line in 1..lineCount) onGutterClick?.invoke(line)
                            }
                        }
                ) {
                    val first = (vScroll.value / lineHeightPx).toInt().coerceAtLeast(0)
                    val visible = (size.height / lineHeightPx).toInt() + 2
                    val last = minOf(lineCount, first + visible)
                    val gutterDensity = density.density
                    breakpoints.forEach { bp ->
                        if (bp < 1) return@forEach
                        val y = (bp - 1) * lineHeightPx - vScroll.value + topPad.toPx()
                        if (y > -lineHeightPx && y < size.height) {
                            drawCircle(
                                color = androidx.compose.ui.graphics.Color(0xFFFF5370),
                                radius = 4.6f * gutterDensity,
                                center = Offset(11f * gutterDensity, y + lineHeightPx / 2f),
                            )
                        }
                    }
                    for (i in first until last) {
                        val y = i * lineHeightPx - vScroll.value + topPad.toPx()
                        val label = (i + 1).toString()
                        val layout = measurer.measure(label, textStyle.copy(color = palette.gutterText, fontSize = (fontSize * 0.82f).sp))
                        val mark = gutterLines[i + 1]
                        if (mark != null) {
                            drawCircle(
                                color = if (mark == "error") androidx.compose.ui.graphics.Color(0xFFFF5370)
                                else androidx.compose.ui.graphics.Color(0xFFFFCB6B),
                                radius = 3.2f * density.density,
                                center = Offset(size.width - 9f * density.density, y + lineHeightPx / 2f),
                            )
                        }
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                size.width - layout.size.width - 10f * density.density,
                                y + (lineHeightPx - layout.size.height) / 2f,
                            ),
                        )
                    }
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (wordWrap) Modifier.verticalScroll(vScroll)
                        else Modifier.verticalScroll(vScroll).horizontalScroll(hScroll)
                    )
            ) {
                Box(
                    (if (wordWrap) Modifier.fillMaxWidth() else Modifier.width(contentWidthDp)).pointerInput(suppressIme) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press && !suppressIme) {
                                    val imm = view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                                        as? android.view.inputmethod.InputMethodManager
                                    imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
                                }
                            }
                        }
                    },
                ) {
                    CompositionLocalProvider(
                        LocalTextInputService provides if (suppressIme) null else LocalTextInputService.current,
                    ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        textStyle = textStyle,
                        cursorBrush = SolidColor(palette.cursor),
                        interactionSource = editorInteractions,
                        visualTransformation = { _ ->
                            androidx.compose.ui.text.input.TransformedText(highlighted, androidx.compose.ui.text.input.OffsetMapping.Identity)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, top = topPad, bottom = 120.dp)
                            .pointerHoverIcon(PointerIcon.Text)
                            .pointerInput(suppressIme) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Press && !suppressIme) {
                                            val imm = view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                                                as? android.view.inputmethod.InputMethodManager
                                            imm?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
                                        }
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.type == PointerEventType.Scroll && onZoom != null &&
                                            event.keyboardModifiers.isPointerCtrlPressed
                                        ) {
                                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                            if (dy != 0f) {
                                                onZoom!!(dy)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                }
                            }
                            .onFocusChanged { state ->
                                editorFocused = state.isFocused
                                if (state.isFocused && suppressIme) keyboardController?.hide()
                            }
                            .onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown || onShortcut == null) {
                                    return@onPreviewKeyEvent false
                                }
                                if (event.isCtrlPressed) {
                                    when (event.key) {
                                        Key.Slash -> { onShortcut("comment"); true }
                                        Key.D -> { if (event.isShiftPressed) { onShortcut("duplicate"); true } else { onShortcut("debug"); true } }
                                        Key.S -> { onShortcut("save"); true }
                                        Key.B -> { onShortcut("build"); true }
                                        Key.R -> { onShortcut("run"); true }
                                        Key.F -> { onShortcut("find"); true }
                                        Key.Z -> { onShortcut("undo"); true }
                                        Key.Y -> { onShortcut("redo"); true }
                                        else -> false
                                    }
                                } else if (event.isAltPressed) {
                                    when (event.key) {
                                        Key.DirectionUp -> { onShortcut("moveUp"); true }
                                        Key.DirectionDown -> { onShortcut("moveDown"); true }
                                        else -> false
                                    }
                                } else {
                                    when (event.key) {
                                        Key.F5 -> { onShortcut("run"); true }
                                        Key.F7 -> { onShortcut("build"); true }
                                        Key.F9 -> { onShortcut("debug"); true }
                    Key.F2 -> { onShortcut("rename"); true }
                                        else -> false
                                    }
                                }
                            },
                    )
                    }
                }
            }
        }
    }
}

/** Small read-only code viewer used by dialogs (e.g. about / licenses). */
@Composable
fun CodePreview(text: String, palette: EditorPalette, fontSize: Float = 12f, modifier: Modifier = Modifier) {
    val highlighted = remember(text, palette) { CppHighlighter.highlight(text, palette) }
    Box(modifier.background(palette.background).padding(10.dp)) {
        Text(
            text = highlighted,
            style = TextStyle(
                color = palette.text,
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize.sp,
                lineHeight = (fontSize * 1.4f).sp,
            ),
        )
    }
}

/** Utility used by find/replace: locate the next occurrence of [query]. */
fun nextOccurrence(text: String, query: String, from: Int): Int {
    if (query.isEmpty()) return -1
    val start = if (from >= text.length) 0 else from
    var idx = text.indexOf(query, start)
    if (idx < 0) idx = text.indexOf(query, 0)
    return idx
}

fun selectionFor(text: String, index: Int, query: String): TextRange =
    TextRange(index, (index + query.length).coerceAtMost(text.length))
