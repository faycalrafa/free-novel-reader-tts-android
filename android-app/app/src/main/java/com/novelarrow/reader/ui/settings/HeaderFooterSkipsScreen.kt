package com.novelarrow.reader.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.R
import com.novelarrow.reader.data.model.SkipRule
import com.novelarrow.reader.theme.appSwitchColors
import com.novelarrow.reader.theme.dialogHairline
import com.novelarrow.reader.theme.flatFabElevation

enum class SkipTargetSection {
    HEADER,
    FOOTER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeaderFooterSkipsScreen(
    headerSkipEnabled: Boolean,
    footerSkipEnabled: Boolean,
    headerRules: List<SkipRule>,
    footerRules: List<SkipRule>,
    onToggleHeaderMaster: (Boolean) -> Unit,
    onToggleFooterMaster: (Boolean) -> Unit,
    onAddHeaderRule: (SkipRule) -> Unit,
    onUpdateHeaderRule: (SkipRule) -> Unit,
    onToggleHeaderRule: (String, Boolean) -> Unit,
    onDeleteHeaderRule: (String) -> Unit,
    onAddFooterRule: (SkipRule) -> Unit,
    onUpdateFooterRule: (SkipRule) -> Unit,
    onToggleFooterRule: (String, Boolean) -> Unit,
    onDeleteFooterRule: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(SkipTargetSection.HEADER) }
    var showDialog by remember { mutableStateOf(false) }
    var ruleToEdit by remember { mutableStateOf<SkipRule?>(null) }
    var ruleToDelete by remember { mutableStateOf<Pair<SkipRule, SkipTargetSection>?>(null) }

    val currentRules = if (selectedTab == SkipTargetSection.HEADER) headerRules else footerRules
    val currentMasterEnabled = if (selectedTab == SkipTargetSection.HEADER) headerSkipEnabled else footerSkipEnabled

    val filteredRules = remember(currentRules, searchQuery) {
        if (searchQuery.isBlank()) {
            currentRules
        } else {
            val q = searchQuery.trim().lowercase()
            currentRules.filter { it.text.lowercase().contains(q) }
        }
    }

    BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        searchQuery = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSearchActive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.settings_skips_search_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Clear,
                                        contentDescription = stringResource(R.string.common_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            stringResource(R.string.settings_skips_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isSearchActive) {
                                isSearchActive = false
                                searchQuery = ""
                            } else {
                                onNavigateBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (!isSearchActive) {
                        IconButton(onClick = { isSearchActive = true }) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.settings_skips_search))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                elevation = flatFabElevation(),
                onClick = {
                    ruleToEdit = null
                    showDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.settings_skips_add))
            }
        },
        modifier = modifier
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Tabs: Header Skips vs Footer Skips
            TabRow(
                selectedTabIndex = if (selectedTab == SkipTargetSection.HEADER) 0 else 1,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == SkipTargetSection.HEADER,
                    onClick = { selectedTab = SkipTargetSection.HEADER },
                    text = {
                        Text(
                            stringResource(R.string.settings_skips_header_tab, headerRules.size),
                            fontWeight = if (selectedTab == SkipTargetSection.HEADER) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                )
                Tab(
                    selected = selectedTab == SkipTargetSection.FOOTER,
                    onClick = { selectedTab = SkipTargetSection.FOOTER },
                    text = {
                        Text(
                            stringResource(R.string.settings_skips_footer_tab, footerRules.size),
                            fontWeight = if (selectedTab == SkipTargetSection.FOOTER) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Master Toggle for Active Section
                item(key = "master_toggle_${selectedTab.name}") {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (currentMasterEnabled) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (currentMasterEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedTab == SkipTargetSection.HEADER) stringResource(R.string.settings_skips_header_enable) else stringResource(R.string.settings_skips_footer_enable),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (selectedTab == SkipTargetSection.HEADER) {
                                        stringResource(R.string.settings_skips_header_note)
                                    } else {
                                        stringResource(R.string.settings_skips_footer_note)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                colors = appSwitchColors(),
                                checked = currentMasterEnabled,
                                onCheckedChange = { checked ->
                                    if (selectedTab == SkipTargetSection.HEADER) {
                                        onToggleHeaderMaster(checked)
                                    } else {
                                        onToggleFooterMaster(checked)
                                    }
                                }
                            )
                        }
                    }
                }

                if (filteredRules.isEmpty()) {
                    item(key = "empty_${selectedTab.name}") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = when {
                                        searchQuery.isNotBlank() -> stringResource(R.string.settings_rules_no_match, searchQuery)
                                        selectedTab == SkipTargetSection.HEADER -> stringResource(R.string.settings_skips_header_empty)
                                        else -> stringResource(R.string.settings_skips_footer_empty)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) stringResource(R.string.common_other_search) else stringResource(R.string.settings_skips_empty_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                } else {
                    items(filteredRules, key = { it.id }) { rule ->
                        SkipRuleItemCard(
                            rule = rule,
                            onToggle = { enabled ->
                                if (selectedTab == SkipTargetSection.HEADER) {
                                    onToggleHeaderRule(rule.id, enabled)
                                } else {
                                    onToggleFooterRule(rule.id, enabled)
                                }
                            },
                            onEdit = {
                                ruleToEdit = rule
                                showDialog = true
                            },
                            onDelete = {
                                ruleToDelete = rule to selectedTab
                            }
                        )
                    }
                }
            }
        }
    }

    // Add / Edit Dialog
    if (showDialog) {
        SkipRuleEditDialog(
            initialRule = ruleToEdit,
            section = selectedTab,
            onDismiss = {
                showDialog = false
                ruleToEdit = null
            },
            onSave = { rule ->
                if (selectedTab == SkipTargetSection.HEADER) {
                    if (ruleToEdit == null) onAddHeaderRule(rule) else onUpdateHeaderRule(rule)
                } else {
                    if (ruleToEdit == null) onAddFooterRule(rule) else onUpdateFooterRule(rule)
                }
                showDialog = false
                ruleToEdit = null
            }
        )
    }

    // Delete Confirmation Dialog
    if (ruleToDelete != null) {
        val (rule, targetSection) = ruleToDelete!!
        AlertDialog(
            modifier = Modifier.dialogHairline(),
            onDismissRequest = { ruleToDelete = null },
            title = { Text(stringResource(R.string.settings_skips_delete)) },
            text = { Text(stringResource(R.string.settings_delete_named, rule.text)) },
            confirmButton = {
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        if (targetSection == SkipTargetSection.HEADER) {
                            onDeleteHeaderRule(rule.id)
                        } else {
                            onDeleteFooterRule(rule.id)
                        }
                        ruleToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { ruleToDelete = null }, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
