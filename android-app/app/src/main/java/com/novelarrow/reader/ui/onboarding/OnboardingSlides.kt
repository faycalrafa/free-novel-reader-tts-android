package com.novelarrow.reader.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.novelarrow.reader.R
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novelarrow.reader.theme.LocalAppTokens
import com.novelarrow.reader.theme.hairlineBorder

@Composable
internal fun SlideWelcome() {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_app_icon_round),
            contentDescription = "BookReader Icon",
            modifier = Modifier.size(96.dp)
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Welcome to BookReader",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "High-performance offline & web novel reader with natural Text-to-Speech audiobooks.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        FeatureHighlightCard(
            title = "Dynamic Folder Playlists",
            description = "Point to any folder on your device. Every subfolder is automatically indexed as an ordered audiobook playlist."
        )
        Spacer(Modifier.height(10.dp))
        FeatureHighlightCard(
            title = "Background Audio & TTS",
            description = "Listen hands-free with lockscreen controls, speech rate tuning, voice selection, and paragraph highlighting."
        )
        Spacer(Modifier.height(10.dp))
        FeatureHighlightCard(
            title = "Safe Progress Sync",
            description = "Your reading progress and preferences are safely preserved so you never lose your place."
        )
    }
}

@Composable
internal fun SlideNotifications(
    isGranted: Boolean,
    onRequestPermission: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (isGranted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(96.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = if (isGranted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Background Controls & Updates",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "Notification access lets you control playback from your notification bar and lock screen, and notifies you when novel downloads finish.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        // Live Permission Status Badge
        PermissionStatusBadge(
            isGranted = isGranted,
            grantedText = "Notification Permission Granted",
            grantedDetail = "Media controls and chapter notifications are fully active.",
            notGrantedText = "Notification Permission Needed",
            notGrantedDetail = "Enable notifications to control audiobooks while your screen is locked."
        )

        Spacer(Modifier.height(20.dp))

        if (!isGranted) {
            Button(
                onClick = onRequestPermission,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Allow Notifications")
            }
        } else {
            OutlinedButton(
                onClick = {},
                enabled = false,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LocalAppTokens.current.successMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Notifications Active", color = LocalAppTokens.current.successMuted)
            }
        }
    }
}

@Composable
internal fun SlideStorage(
    isGranted: Boolean,
    onRequestPermission: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (isGranted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.size(96.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = if (isGranted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Storage & Reinstall Backup",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "Storage access allows BookReader to load your novel chapters from Downloads/NovelReader and save hidden configuration files (.novelreader_preferences.json and .progress.json) so your reading progress survives app updates and reinstalls.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        // Live Permission Status Badge
        PermissionStatusBadge(
            isGranted = isGranted,
            grantedText = "Storage Access Granted",
            grantedDetail = "Novel folders and persistent progress backups are accessible.",
            notGrantedText = "Storage Access Required",
            notGrantedDetail = "Grant storage access to load your chapters and protect your reading progress across reinstalls."
        )

        Spacer(Modifier.height(20.dp))

        if (!isGranted) {
            Button(
                onClick = onRequestPermission,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Allow Storage Access")
            }
        } else {
            OutlinedButton(
                onClick = {},
                enabled = false,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LocalAppTokens.current.successMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Storage Access Ready", color = LocalAppTokens.current.successMuted)
            }
        }
    }
}

@Composable
private fun PermissionStatusBadge(
    isGranted: Boolean,
    grantedText: String,
    grantedDetail: String,
    notGrantedText: String,
    notGrantedDetail: String
) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainer
    val contentColor = if (isGranted) LocalAppTokens.current.successMuted else LocalAppTokens.current.warning
    val icon = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning

    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = if (isGranted) grantedText else notGrantedText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isGranted) grantedDetail else notGrantedDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun FeatureHighlightCard(title: String, description: String) {
    Card(
        border = hairlineBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}
