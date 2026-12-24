package com.novelarrow.reader.ui.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.panelEdge
import com.novelarrow.reader.ui.common.AppLoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.novelarrow.reader.theme.CodeTextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.novelarrow.reader.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.util.AppLogger
import com.novelarrow.reader.util.LogItem
import com.novelarrow.reader.util.LogLevel
import kotlinx.coroutines.launch

private enum class LogFilterType {
    ALL, ERRORS, WARNINGS, INFO, DEBUG
}

@Composable
fun DevLogsScreen(
    installedVersionName: String,
    onNavigateBack: () -> Unit,
    onOpenDrawer: () -> Unit = onNavigateBack
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allLogs by AppLogger.logsState.collectAsState()

    var filterType by remember { mutableStateOf(LogFilterType.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var isDumpingLogcat by remember { mutableStateOf(false) }

    val filteredLogs = remember(allLogs, filterType, searchQuery) {
        allLogs.filter { item ->
            val matchesLevel = when (filterType) {
                LogFilterType.ALL -> true
                LogFilterType.ERRORS -> item.level == LogLevel.ERROR
                LogFilterType.WARNINGS -> item.level == LogLevel.WARN
                LogFilterType.INFO -> item.level == LogLevel.INFO
                LogFilterType.DEBUG -> item.level == LogLevel.DEBUG
            }
            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                item.tag.contains(searchQuery, ignoreCase = true) ||
                        item.message.contains(searchQuery, ignoreCase = true) ||
                        (item.stackTrace?.contains(searchQuery, ignoreCase = true) == true)
            }
            matchesLevel && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.panelEdge()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.common_library_menu))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reader_dev_logs),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = stringResource(R.string.logs_summary, filteredLogs.size, allLogs.size),
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                fontSize = 11.sp
                            )
                        }

                        // Dump System Logcat Button
                        IconButton(
                            onClick = {
                                scope.launch {
                                    isDumpingLogcat = true
                                    val count = AppLogger.dumpSystemLogcat()
                                    isDumpingLogcat = false
                                    Toast.makeText(context, context.resources.getQuantityString(R.plurals.logs_captured, count, count), Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isDumpingLogcat
                        ) {
                            if (isDumpingLogcat) {
                                AppLoadingIndicator(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.logs_dump))
                            }
                        }

                        // Copy All Logs
                        IconButton(
                            onClick = {
                                val text = AppLogger.formatForExport(installedVersionName)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("App Logs", text))
                                Toast.makeText(context, context.getString(R.string.logs_copied_all), Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.logs_copy_all))
                        }

                        // Share Logs
                        IconButton(
                            onClick = {
                                val text = AppLogger.formatForExport(installedVersionName)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "BookReader Logs")
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.logs_share)))
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.logs_share))
                        }

                        // Clear Logs
                        IconButton(
                            onClick = {
                                AppLogger.clear()
                                Toast.makeText(context, context.getString(R.string.logs_cleared), Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.logs_clear), tint = MaterialTheme.colorScheme.error)
                        }
                    }

                    // Search input
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        placeholder = { Text(stringResource(R.string.logs_search_hint), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_clear_search), modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedContainerColor = MaterialTheme.colorScheme.background
                        )
                    )

                    // Filter chips row
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = filterType == LogFilterType.ALL,
                                onClick = { filterType = LogFilterType.ALL },
                                label = { Text(stringResource(R.string.logs_filter_all, allLogs.size), fontSize = 11.sp) }
                            )
                        }
                        item {
                            val errorCount = allLogs.count { it.level == LogLevel.ERROR }
                            FilterChip(
                                selected = filterType == LogFilterType.ERRORS,
                                onClick = { filterType = LogFilterType.ERRORS },
                                label = { Text(stringResource(R.string.logs_filter_errors, errorCount), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            )
                        }
                        item {
                            val warnCount = allLogs.count { it.level == LogLevel.WARN }
                            FilterChip(
                                selected = filterType == LogFilterType.WARNINGS,
                                onClick = { filterType = LogFilterType.WARNINGS },
                                label = { Text(stringResource(R.string.logs_filter_warnings, warnCount), fontSize = 11.sp) }
                            )
                        }
                        item {
                            val infoCount = allLogs.count { it.level == LogLevel.INFO }
                            FilterChip(
                                selected = filterType == LogFilterType.INFO,
                                onClick = { filterType = LogFilterType.INFO },
                                label = { Text(stringResource(R.string.logs_filter_info, infoCount), fontSize = 11.sp) }
                            )
                        }
                        item {
                            val debugCount = allLogs.count { it.level == LogLevel.DEBUG }
                            FilterChip(
                                selected = filterType == LogFilterType.DEBUG,
                                onClick = { filterType = LogFilterType.DEBUG },
                                label = { Text(stringResource(R.string.logs_filter_debug, debugCount), fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (allLogs.isEmpty()) stringResource(R.string.logs_empty) else stringResource(R.string.logs_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.logs_empty_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filteredLogs, key = { it.id }) { item ->
                    // Log lines are read from left to right in every language.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        LogItemCard(item = item, context = context)
                    }
                }
            }
        }
    }
}

@Composable
private fun LogItemCard(item: LogItem, context: Context) {
    var isExpanded by remember { mutableStateOf(false) }

    val (badgeColor, badgeText) = when (item.level) {
        LogLevel.ERROR -> MaterialTheme.colorScheme.error to "ERR"
        LogLevel.WARN -> LocalAppTokens.current.warning to "WARN"
        LogLevel.INFO -> LocalAppTokens.current.codeText to "INFO"
        LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant to "DBG"
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (item.level == LogLevel.ERROR) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else LocalAppTokens.current.hairline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Header Row: Badge, Time, Tag, Copy Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.15f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = item.timeFormatted,
                    style = CodeTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = item.tag,
                    style = CodeTextStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        val textToCopy = "[${item.timeFormatted}] ${item.level}/[${item.tag}]: ${item.message}" +
                                (item.stackTrace?.let { "\n$it" } ?: "")
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Log Entry", textToCopy))
                        Toast.makeText(context, context.getString(R.string.logs_copied), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.logs_copy),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Message text
            SelectionContainer {
                Text(
                    text = item.message,
                    style = CodeTextStyle,
                    color = if (item.level == LogLevel.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 16.sp
                )
            }

            // Stack trace if available
            if (!item.stackTrace.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { isExpanded = !isExpanded }
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        if (isExpanded) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isExpanded) stringResource(R.string.logs_trace_hide) else stringResource(R.string.logs_trace_show),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                AnimatedVisibility(visible = isExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .background(LocalAppTokens.current.codeBackground, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = item.stackTrace,
                                style = CodeTextStyle,
                                color = LocalAppTokens.current.danger,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
