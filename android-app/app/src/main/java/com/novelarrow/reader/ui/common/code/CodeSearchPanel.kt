package com.novelarrow.reader.ui.common.code

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.CodeTextStyle
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.hairlineBorder

/** Phone keyboards must not correct or capitalise code. */
internal val CodeKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false
)

@Composable
internal fun CodeSearchPanel(state: CodeEditorState) {
    val hasQuery = state.query.isNotEmpty()
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelField(state.query, { state.query = it }, stringResource(R.string.common_search), onDone = { state.nextMatch() })
            Text(
                "${state.currentMatch + 1}/${state.matches.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            val matchCaseLabel = stringResource(if (state.matchCase) R.string.code_match_case_on else R.string.code_match_case_off)
            TextButton(
                onClick = { state.matchCase = !state.matchCase },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .background(
                        if (state.matchCase) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        MaterialTheme.shapes.small
                    )
                    .semantics { contentDescription = matchCaseLabel }
            ) { Text("Aa") }
            CodeIconButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.code_match_previous), { state.previousMatch() }, hasQuery)
            CodeIconButton(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.code_match_next), { state.nextMatch() }, hasQuery)
            CodeIconButton(Icons.Outlined.Close, stringResource(R.string.code_close_search), { state.closeSearch() })
        }
        if (state.isReplaceOpen && !state.readOnly) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PanelField(state.replacement, { state.replacement = it }, stringResource(R.string.code_replace_with), onDone = { state.replaceCurrent() })
                val enabled = hasQuery && !state.isBusy
                TextButton({ state.replaceCurrent() }, enabled = enabled, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.code_replace)) }
                TextButton({ state.replaceAll() }, enabled = enabled, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.code_replace_all)) }
            }
        }
    }
}

@Composable
private fun RowScope.PanelField(value: String, onValueChange: (String) -> Unit, hint: String, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = CodeTextStyle.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.onSurface),
        keyboardOptions = CodeKeyboard.copy(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
        modifier = Modifier.weight(1f).semantics { contentDescription = hint },
        decorationBox = { field ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .height(40.dp)
                    .background(LocalAppTokens.current.codeBackground, MaterialTheme.shapes.small)
                    .border(hairlineBorder(), MaterialTheme.shapes.small)
                    .padding(horizontal = 12.dp)
            ) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                field()
            }
        }
    )
}
