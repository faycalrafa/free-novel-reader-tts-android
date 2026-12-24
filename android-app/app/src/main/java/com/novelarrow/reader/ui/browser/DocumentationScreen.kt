package com.novelarrow.reader.ui.browser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novelarrow.reader.R
import com.novelarrow.reader.theme.flatFabElevation
import com.novelarrow.reader.theme.panelEdge
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.isRtl
import io.noties.markwon.Markwon

private const val TAG = "DocumentationScreen"
private val INLINE_CODE = Regex("`[^`]+`")

/** The userscript guide in the language of [context]. */
internal fun readGuide(context: Context): String = try {
    context.resources.openRawResource(R.raw.api_docs).bufferedReader(Charsets.UTF_8).use { it.readText() }
} catch (e: Exception) {
    AppLogger.e(TAG, "Could not read the userscript guide", e)
    context.getString(R.string.about_guide_failed)
}

/** Shows [markdown] with Arabic paragraphs from right to left and code from left to right. */
internal fun TextView.showGuide(markdown: String) {
    // A paragraph may start with a function name, so its first letter does not tell its direction.
    textDirection = View.TEXT_DIRECTION_ANY_RTL
    if (isRtl(markdown)) typeface = resources.getFont(R.font.noto_kufi_arabic_regular)
    Markwon.create(context).setMarkdown(this, isolateInlineCode(markdown))
}

/** Puts direction marks around inline code, so that its signs keep their place in Arabic text. */
internal fun isolateInlineCode(markdown: String): String {
    var isBlock = false
    return markdown.lines().joinToString("\n") { line ->
        val isFence = line.trimStart().startsWith("```")
        if (isFence) isBlock = !isBlock
        if (isFence || isBlock) line else INLINE_CODE.replace(line) { "\u2066${it.value}\u2069" }
    }
}

@Composable
fun DocumentationDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val rawMarkdownString = remember { readGuide(context) }

    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Toolbar
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.panelEdge()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    stringResource(R.string.scripts_docs_api),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                                Text(
                                    stringResource(R.string.scripts_docs_markwon),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("API Docs", rawMarkdownString)
                                        clipboard.setPrimaryClip(clip)
                                        Toast.makeText(context, context.getString(R.string.scripts_docs_copied), Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.scripts_docs_copy), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.scripts_docs_copy), fontSize = 12.sp)
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // ScrollView with TextView rendered using Markwon
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        factory = { ctx ->
                            val scrollView = ScrollView(ctx).apply {
                                isFillViewport = true
                                clipToPadding = false
                            }
                            val textView = TextView(ctx).apply {
                                setTextColor(textColor)
                                textSize = 15f
                                setLineSpacing(8f, 1.15f)
                            }
                            scrollView.addView(textView)

                            textView.showGuide(rawMarkdownString)
                            scrollView
                        }
                    )
                }

                // Floating Action Button at bottom right
                ExtendedFloatingActionButton(
                    elevation = flatFabElevation(),
                    text = { Text(stringResource(R.string.scripts_docs_copy), fontWeight = FontWeight.SemiBold) },
                    icon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("API Docs", rawMarkdownString)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.scripts_docs_copied), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
