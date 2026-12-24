package com.novelarrow.reader.ui.common.code

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.CodeTextStyle
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.ltr
import com.novelarrow.reader.util.AppLogger
import kotlinx.coroutines.launch

private const val TAG = "CodeToolbar"

@Composable
internal fun CodeIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(
            icon,
            contentDescription = label,
            tint = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
                active -> colors.onSurface
                else -> colors.onSurfaceVariant
            },
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun CodeHeader(
    title: String,
    state: CodeEditorState,
    onRename: (() -> Unit)?,
    onSave: (() -> Unit)?,
    canSave: Boolean,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.language.lowercase(),
                    style = CodeTextStyle,
                    color = LocalAppTokens.current.codeText,
                    modifier = Modifier
                        .background(LocalAppTokens.current.codeBackground, MaterialTheme.shapes.small)
                        .padding(horizontal = 6.dp)
                )
                Text(
                    when {
                        state.readOnly -> stringResource(R.string.code_read_only)
                        state.isDirty -> stringResource(R.string.code_unsaved)
                        else -> stringResource(R.string.code_saved)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        if (onRename != null) CodeIconButton(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.code_rename), onRename, !state.isBusy)
        if (!state.readOnly) {
            TextButton(
                onClick = { if (state.isEditing) state.stopEditing() else state.startEditing() },
                enabled = !state.isBusy,
                shape = MaterialTheme.shapes.small
            ) { Text(if (state.isEditing) stringResource(R.string.code_view) else stringResource(R.string.common_edit)) }
        }
        if (onSave != null) CodeIconButton(Icons.Outlined.Save, stringResource(R.string.code_save), onSave, canSave && !state.isBusy, active = true)
        CodeIconButton(Icons.Outlined.Close, stringResource(R.string.common_close), onClose)
    }
}

@Composable
internal fun CodeToolbar(state: CodeEditorState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ready = !state.isBusy
    fun toast(@StringRes message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.isEditing) {
            CodeIconButton(Icons.Outlined.SelectAll, stringResource(R.string.code_select_all), { state.selectAll() }, ready)
            CodeIconButton(Icons.Outlined.ContentCut, stringResource(R.string.code_cut), {
                val selected = state.selectedText()
                when {
                    selected.isEmpty() -> toast(R.string.code_cut_nothing)
                    // The text only leaves the editor once the clipboard has it.
                    copyToClipboard(context, selected) -> state.deleteSelection()
                    else -> toast(R.string.code_too_long)
                }
            }, ready)
        }
        CodeIconButton(Icons.Outlined.ContentCopy, if (state.isEditing) stringResource(R.string.common_copy) else stringResource(R.string.code_copy_all), {
            val selected = if (state.isEditing) state.selectedText() else ""
            val copied = copyToClipboard(context, selected.ifEmpty { state.text })
            toast(
                when {
                    !copied -> R.string.code_too_long
                    selected.isEmpty() -> R.string.code_copied_all
                    else -> R.string.code_copied
                }
            )
        }, ready)
        if (state.isEditing) {
            CodeIconButton(Icons.Outlined.ContentPaste, stringResource(R.string.code_paste), {
                val pasted = readClipboard(context)
                if (pasted.isEmpty()) toast(R.string.code_paste_nothing) else state.insert(pasted)
            }, ready)
        }
        if (!state.readOnly) {
            CodeIconButton(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.code_undo), { state.undo() }, ready && state.canUndo)
        }
        CodeIconButton(Icons.Outlined.Search, stringResource(R.string.common_search), {
            if (state.isSearchOpen) state.closeSearch() else state.isSearchOpen = true
        }, ready, active = state.isSearchOpen)
        if (!state.readOnly) {
            CodeIconButton(Icons.Outlined.FindReplace, stringResource(R.string.code_search_replace), {
                state.isReplaceOpen = !state.isReplaceOpen
                state.isSearchOpen = true
            }, ready, active = state.isReplaceOpen)
            if (CodeFormatter.canFormat(state.language)) {
                CodeIconButton(Icons.Outlined.AutoFixHigh, stringResource(R.string.code_format), {
                    scope.launch { toast(if (state.format()) R.string.code_formatted else R.string.code_format_nothing) }
                }, ready)
            }
        }
        CodeIconButton(Icons.AutoMirrored.Outlined.WrapText, stringResource(R.string.code_wrap), {
            state.isWrapping = !state.isWrapping
        }, active = state.isWrapping)
    }
}

/** False when the text is over the size Android can pass between apps. */
private fun copyToClipboard(context: Context, text: String): Boolean = try {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Code", text))
    true
} catch (e: RuntimeException) {
    AppLogger.w(TAG, "Clipboard refused ${text.length} characters: ${e.message}", e)
    false
}

private fun readClipboard(context: Context): String = try {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
} catch (e: RuntimeException) {
    AppLogger.w(TAG, "Could not read the clipboard: ${e.message}", e)
    ""
}

@Composable
internal fun RenameDialog(currentName: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.dialogHairline(),
        title = { Text(stringResource(R.string.code_rename), style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                textStyle = LocalTextStyle.current.ltr(),
                label = { Text(stringResource(R.string.code_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button({ onRename(name.trim()) }, enabled = name.isNotBlank(), shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.common_rename)) }
        },
        dismissButton = { TextButton(onDismiss, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
internal fun DiscardDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        modifier = Modifier.dialogHairline(),
        title = { Text(stringResource(R.string.code_discard_question), style = MaterialTheme.typography.titleMedium) },
        text = { Text(stringResource(R.string.code_discard_note)) },
        confirmButton = { Button(onKeep, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.code_keep_editing)) } },
        dismissButton = { TextButton(onDiscard, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.code_discard)) } }
    )
}
