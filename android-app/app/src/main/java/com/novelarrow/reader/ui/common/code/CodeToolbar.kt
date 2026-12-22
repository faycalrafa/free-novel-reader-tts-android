package com.novelarrow.reader.ui.common.code

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.theme.CodeTextStyle
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.dialogHairline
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
                        state.readOnly -> "Read only"
                        state.isDirty -> "Unsaved changes"
                        else -> "Saved"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        if (onRename != null) CodeIconButton(Icons.Outlined.DriveFileRenameOutline, "Rename script", onRename, !state.isBusy)
        if (!state.readOnly) {
            TextButton(
                onClick = { if (state.isEditing) state.stopEditing() else state.startEditing() },
                enabled = !state.isBusy,
                shape = MaterialTheme.shapes.small
            ) { Text(if (state.isEditing) "View" else "Edit") }
        }
        if (onSave != null) CodeIconButton(Icons.Outlined.Save, "Save changes", onSave, canSave && !state.isBusy, active = true)
        CodeIconButton(Icons.Outlined.Close, "Close", onClose)
    }
}

@Composable
internal fun CodeToolbar(state: CodeEditorState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ready = !state.isBusy
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.isEditing) {
            CodeIconButton(Icons.Outlined.SelectAll, "Select all", { state.selectAll() }, ready)
            CodeIconButton(Icons.Outlined.ContentCut, "Cut selection", {
                val selected = state.selectedText()
                when {
                    selected.isEmpty() -> toast("Select the text to cut first")
                    // The text only leaves the editor once the clipboard has it.
                    copyToClipboard(context, selected) -> state.deleteSelection()
                    else -> toast("Too much text for the clipboard")
                }
            }, ready)
        }
        CodeIconButton(Icons.Outlined.ContentCopy, if (state.isEditing) "Copy" else "Copy all", {
            val selected = if (state.isEditing) state.selectedText() else ""
            val copied = copyToClipboard(context, selected.ifEmpty { state.text })
            toast(
                when {
                    !copied -> "Too much text for the clipboard"
                    selected.isEmpty() -> "Copied everything"
                    else -> "Copied selection"
                }
            )
        }, ready)
        if (state.isEditing) {
            CodeIconButton(Icons.Outlined.ContentPaste, "Paste", {
                val pasted = readClipboard(context)
                if (pasted.isEmpty()) toast("Clipboard is empty") else state.insert(pasted)
            }, ready)
        }
        if (!state.readOnly) {
            CodeIconButton(Icons.AutoMirrored.Outlined.Undo, "Undo", { state.undo() }, ready && state.canUndo)
        }
        CodeIconButton(Icons.Outlined.Search, "Search", {
            if (state.isSearchOpen) state.closeSearch() else state.isSearchOpen = true
        }, ready, active = state.isSearchOpen)
        if (!state.readOnly) {
            CodeIconButton(Icons.Outlined.FindReplace, "Search and replace", {
                state.isReplaceOpen = !state.isReplaceOpen
                state.isSearchOpen = true
            }, ready, active = state.isReplaceOpen)
            if (CodeFormatter.canFormat(state.language)) {
                CodeIconButton(Icons.Outlined.AutoFixHigh, "Format", {
                    scope.launch { toast(if (state.format()) "Formatted" else "Nothing to format") }
                }, ready)
            }
        }
        CodeIconButton(Icons.AutoMirrored.Outlined.WrapText, "Wrap long lines", {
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
        title = { Text("Rename script", style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button({ onRename(name.trim()) }, enabled = name.isNotBlank(), shape = MaterialTheme.shapes.small) { Text("Rename") }
        },
        dismissButton = { TextButton(onDismiss, shape = MaterialTheme.shapes.small) { Text("Cancel") } }
    )
}

@Composable
internal fun DiscardDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        modifier = Modifier.dialogHairline(),
        title = { Text("Discard changes?", style = MaterialTheme.typography.titleMedium) },
        text = { Text("Your changes are not saved.") },
        confirmButton = { Button(onKeep, shape = MaterialTheme.shapes.small) { Text("Keep editing") } },
        dismissButton = { TextButton(onDiscard, shape = MaterialTheme.shapes.small) { Text("Discard") } }
    )
}
