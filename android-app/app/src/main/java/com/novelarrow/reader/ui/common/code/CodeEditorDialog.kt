package com.novelarrow.reader.ui.common.code

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.CodeTextStyle
import com.novelarrow.reader.theme.LocalAppTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

private val EditorTextStyle = CodeTextStyle.copy(fontSize = 13.sp, lineHeight = 19.sp)
private const val MAX_COLOURED_FIELD_LENGTH = 200_000

/** Android's text layout slows down with the square of the number of colours, so a field colours this much around the screen. */
private const val COLOURED_MARGIN = 10_000

/**
 * Full-screen code viewer, and editor when [onSave] is given. The caller closes it after a
 * successful save; until then the text stays here, so a failed save loses nothing.
 */
@Composable
fun CodeEditorDialog(
    title: String,
    initialContent: String,
    language: String,
    onDismiss: () -> Unit,
    onSave: ((String) -> Unit)? = null
) {
    // Retained, not saved: rotation keeps the edits, and a page source is too big for saved state.
    val state = retain(initialContent, language) { CodeEditorState(initialContent, language, readOnly = onSave == null) }
    var shownTitle by retain(title) { mutableStateOf(title) }
    var isRenaming by remember { mutableStateOf(false) }
    var isConfirmingClose by remember { mutableStateOf(false) }
    var saveCount by remember { mutableStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        state.prepare()
        // Reads the text only while it is shown, so typing does not rebuild the view behind it.
        snapshotFlow { if (state.isEditing) null else state.text }.collectLatest { text ->
            if (text != null) state.refreshDocument(text)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.text, state.query, state.matchCase) }.collectLatest { (text, query, matchCase) ->
            delay(120)
            state.refreshMatches(text, query, matchCase)
        }
    }
    // A second tap would store a new script twice. The button returns in case the save failed.
    LaunchedEffect(saveCount) {
        delay(1_500)
        isSaving = false
    }

    val close = { if (state.isDirty) isConfirmingClose = true else onDismiss() }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        MatchSystemBarIcons()
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                CodeHeader(
                    title = shownTitle,
                    state = state,
                    onRename = if (onSave != null && language.equals("javascript", ignoreCase = true)) {
                        { isRenaming = true }
                    } else null,
                    onSave = onSave?.let { save ->
                        {
                            isSaving = true
                            saveCount++
                            save(state.text)
                        }
                    },
                    canSave = !isSaving,
                    onClose = close
                )
                CodeToolbar(state)
                if (state.isSearchOpen) CodeSearchPanel(state)
                HorizontalDivider(color = LocalAppTokens.current.hairline)
                if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Surface(modifier = Modifier.fillMaxWidth().weight(1f), color = MaterialTheme.colorScheme.background) {
                    // Code starts on the left in every language.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { CodeContent(state) }
                }
            }
        }
        if (isRenaming) {
            RenameDialog(shownTitle, onDismiss = { isRenaming = false }) { name ->
                state.rename(name)
                shownTitle = name
                isRenaming = false
            }
        }
        if (isConfirmingClose) {
            DiscardDialog(onKeep = { isConfirmingClose = false }, onDiscard = onDismiss)
        }
    }
}

@Composable
internal fun CodeContent(state: CodeEditorState) {
    val tokens = LocalAppTokens.current
    val scheme = MaterialTheme.colorScheme
    val colors = remember(tokens, scheme) {
        CodeColors(
            tag = tokens.codeText,
            attribute = tokens.codeText.copy(alpha = 0.75f),
            string = tokens.successMuted,
            comment = scheme.onSurfaceVariant,
            number = tokens.codeText
        )
    }
    val document = state.document
    when {
        state.isEditing -> CodeField(state, colors)
        document == null || state.isBusy -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val label = stringResource(R.string.code_preparing)
            CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = label })
        }
        else -> CodeLines(state, document, colors)
    }
}

private fun matchColor(isCurrent: Boolean, colors: CodeColors): Color = colors.tag.copy(alpha = if (isCurrent) 0.45f else 0.18f)

@Composable
private fun CodeLines(state: CodeEditorState, document: CodeDocument, colors: CodeColors) {
    val rows = document.rows
    val list = rememberLazyListState(initialFirstVisibleItemIndex = rows.rowAt(state.visibleOffset))
    val matches = remember(document, state.matches) { state.matchesIn(document.text) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val charWidth = remember(measurer, density) { measurer.measure("0", EditorTextStyle).size.width }
    val gutterWidth = with(density) { (charWidth * rows.lineCount.toString().length).toDp() } + 8.dp
    val handledJump = remember { intArrayOf(state.jumpCount) }

    LaunchedEffect(list, rows) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { state.visibleOffset = rows.start(it.coerceIn(0, rows.size - 1)) }
    }
    LaunchedEffect(state.jumpCount, matches) {
        val range = state.currentRange()
        if (handledJump[0] == state.jumpCount || matches.isEmpty() || range == null) return@LaunchedEffect
        handledJump[0] = state.jumpCount
        list.scrollToItem(rows.rowAt(range.min), -list.layoutInfo.viewportSize.height / 3)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columnWidth = if (state.isWrapping) maxWidth else {
            val widest = remember(document) { widestRow(document) }
            with(density) { (widest.toLong() * charWidth).coerceAtMost(MAX_ROW_WIDTH_PX).toInt().toDp() + gutterWidth + 48.dp }
                .coerceAtLeast(maxWidth)
        }
        val sideways = rememberScrollState()
        Box(if (state.isWrapping) Modifier else Modifier.horizontalScroll(sideways)) {
            LazyColumn(
                state = list,
                modifier = Modifier.width(columnWidth).fillMaxHeight(),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(rows.size) { row ->
                    val current = state.currentRange()?.min ?: -1
                    val line = remember(document, row, matches, current, colors) {
                        rowText(document, row, colors, matches, state.matchLength, current)
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Text(
                            rows.lineNumber(row)?.toString().orEmpty(),
                            style = EditorTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.width(gutterWidth)
                        )
                        SelectionContainer(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                line,
                                style = EditorTextStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                softWrap = state.isWrapping,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_ROW_WIDTH_PX = 200_000L

/** Widest row in character cells; East Asian characters take two, and a tab a few. */
private fun widestRow(document: CodeDocument): Int = (0 until document.rows.size).maxOf { row ->
    var cells = 0
    for (i in document.rows.start(row) until document.rows.end(row)) {
        val c = document.text[i]
        cells += if (c == '\t') 4 else if (c.code >= 0x1100) 2 else 1
    }
    cells
}

private fun rowText(
    document: CodeDocument,
    row: Int,
    colors: CodeColors,
    matches: IntArray,
    matchLength: Int,
    current: Int
): AnnotatedString {
    val from = document.rows.start(row)
    val to = document.rows.end(row)
    return AnnotatedString.Builder(document.text.substring(from, to)).apply {
        document.spans.forEachIn(from, to) { start, end, token ->
            addStyle(SpanStyle(color = colors.of(token)), start - from, end - from)
        }
        val found = matches.binarySearch(from - matchLength + 1)
        var i = if (found >= 0) found else -found - 1
        while (i < matches.size && matches[i] < to) {
            val start = maxOf(matches[i], from)
            val end = minOf(matches[i] + matchLength, to)
            if (end > start) addStyle(SpanStyle(background = matchColor(matches[i] == current, colors)), start - from, end - from)
            i++
        }
    }.toAnnotatedString()
}

@OptIn(ExperimentalFoundationApi::class)
private class CodeColouring(private val state: CodeEditorState, private val colors: CodeColors) : OutputTransformation {
    private var scannedText = ""
    private var spans = CodeSpans()
    var visible by mutableStateOf(TextRange(state.buffer.selection.min))

    override fun TextFieldBuffer.transformOutput() {
        if (length > MAX_COLOURED_FIELD_LENGTH) return
        val text = asCharSequence().toString()
        if (text != scannedText) {
            spans = CodeHighlighter.scan(text, state.language)
            scannedText = text
        }
        val from = (visible.min - COLOURED_MARGIN).coerceIn(0, length)
        val to = (visible.max + COLOURED_MARGIN).coerceIn(0, length)
        spans.forEachIn(from, to) { start, end, token -> addStyle(SpanStyle(color = colors.of(token)), start, end) }
        val current = state.currentRange()?.min
        state.matchesIn(text).forEach { start ->
            if (start in from..to) {
                addStyle(SpanStyle(background = matchColor(start == current, colors)), start, start + state.matchLength)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CodeField(state: CodeEditorState, colors: CodeColors) {
    val label = stringResource(R.string.code_label)
    val focus = remember { FocusRequester() }
    val vertical = rememberScrollState()
    val sideways = rememberScrollState()
    val colouring = remember(state, colors) { CodeColouring(state, colors) }
    val layout = remember { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    val handledJump = remember { intArrayOf(state.jumpCount) }

    LaunchedEffect(state) {
        focus.requestFocus()
        scrollTo(state.buffer.selection, layout, vertical, null)
    }
    LaunchedEffect(colouring) {
        snapshotFlow { vertical.value to vertical.viewportSize }.collectLatest { (top, height) ->
            delay(50)
            val shown = layout.value?.invoke() ?: return@collectLatest
            val first = shown.getLineStart(shown.getLineForVerticalPosition(top.toFloat()))
            val last = shown.getLineEnd(shown.getLineForVerticalPosition((top + height).toFloat()))
            val margin = COLOURED_MARGIN / 2
            if (first < colouring.visible.min - margin || last > colouring.visible.max + margin) {
                colouring.visible = TextRange(first, last)
            }
        }
    }
    LaunchedEffect(state.jumpCount) {
        val range = state.currentRange()
        if (handledJump[0] == state.jumpCount || range == null) return@LaunchedEffect
        handledJump[0] = state.jumpCount
        state.select(range)
        scrollTo(range, layout, vertical, sideways.takeUnless { state.isWrapping })
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        BasicTextField(
            state = state.buffer,
            readOnly = state.isBusy,
            textStyle = EditorTextStyle.copy(color = MaterialTheme.colorScheme.onBackground),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
            keyboardOptions = CodeKeyboard,
            outputTransformation = colouring,
            onTextLayout = { layout.value = it },
            scrollState = vertical,
            modifier = Modifier
                .then(if (state.isWrapping) Modifier else Modifier.horizontalScroll(sideways))
                .widthIn(min = maxWidth)
                .fillMaxHeight()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focus)
                .semantics { contentDescription = label }
        )
    }
}

/** The field follows its cursor only while it has the focus, which during a search is in the search box. */
private suspend fun scrollTo(
    range: TextRange,
    layout: State<(() -> TextLayoutResult?)?>,
    vertical: ScrollState,
    sideways: ScrollState?
) {
    repeat(2) { withFrameNanos { } } // An edit made just before is laid out by then.
    val result = snapshotFlow { layout.value?.invoke() }.filterNotNull().first()
    val offset = range.min.coerceIn(0, result.layoutInput.text.length)
    vertical.scrollTo((result.getLineTop(result.getLineForOffset(offset)) - vertical.viewportSize / 3).toInt().coerceAtLeast(0))
    sideways?.scrollTo((result.getHorizontalPosition(offset, true) - sideways.viewportSize / 3).toInt().coerceAtLeast(0))
}

/** The dialog has its own window, which does not take the app's status bar icons. */
@Composable
private fun MatchSystemBarIcons() {
    val view = LocalView.current
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = isLight
            isAppearanceLightNavigationBars = isLight
        }
    }
}
