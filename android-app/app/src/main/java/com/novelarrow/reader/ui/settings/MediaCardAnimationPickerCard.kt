package com.novelarrow.reader.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.novelarrow.reader.data.model.MediaCardAnimationTheme
import com.novelarrow.reader.theme.hairlineBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaCardAnimationPickerCard(
    selectedTheme: MediaCardAnimationTheme,
    onSelectTheme: (MediaCardAnimationTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Media Card Animation",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Ambient animation on mobile & Android Auto reading cards while playing",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MediaCardAnimationTheme.entries.forEach { theme ->
                    val isSelected = selectedTheme == theme
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectTheme(theme) },
                        label = {
                            Text(
                                text = theme.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(theme.icon(), contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        border = if (isSelected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            hairlineBorder()
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "${theme.label} media card animation"
                        }
                    )
                }
            }
        }
    }
}

private fun MediaCardAnimationTheme.icon(): ImageVector = when (this) {
    MediaCardAnimationTheme.RAIN_THUNDER -> Icons.Outlined.Thunderstorm
    MediaCardAnimationTheme.SNOWFALL -> Icons.Outlined.AcUnit
    MediaCardAnimationTheme.FIREFLIES -> Icons.Outlined.AutoAwesome
    MediaCardAnimationTheme.STARLIGHT -> Icons.Outlined.NightsStay
    MediaCardAnimationTheme.EMBERS -> Icons.Outlined.LocalFireDepartment
    MediaCardAnimationTheme.NONE -> Icons.Outlined.Block
}
