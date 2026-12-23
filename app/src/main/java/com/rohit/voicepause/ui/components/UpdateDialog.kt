package com.rohit.voicepause.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rohit.voicepause.ui.theme.CardBackground
import com.rohit.voicepause.ui.theme.DividerColor
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.TextDisabled
import com.rohit.voicepause.ui.theme.TextSecondary
import com.rohit.voicepause.updater.UpdateInfo
import java.util.Locale

@Composable
fun UpdateDialog(
    info: UpdateInfo,
    downloadProgress: Float?,
    downloadError: String?,
    downloadedReady: Boolean,
    onUpdateOrInstall: () -> Unit,
    onDownloadManual: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeLabel = if (info.assetSizeBytes > 0L) {
        String.format(Locale.US, "%.1f MB", info.assetSizeBytes / (1024.0 * 1024.0))
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = { if (downloadProgress == null) onDismiss() },
        containerColor = CardBackground,
        titleContentColor = Color.White,
        textContentColor = TextSecondary,
        title = {
            Column {
                Text("Update Available", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                val meta = buildString {
                    append("v${info.currentVersion} → v${info.latestVersion}")
                    if (sizeLabel != null) append("  ·  $sizeLabel")
                }
                Text(meta, color = PausifyRed, fontSize = 12.sp)
            }
        },
        text = {
            Column {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                }

                if (downloadProgress != null) {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = PausifyRed,
                        trackColor = DividerColor
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloading… ${(downloadProgress * 100f).toInt()}%",
                        color = TextDisabled,
                        fontSize = 11.sp
                    )
                }

                if (downloadError != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(downloadError, color = PausifyRed, fontSize = 12.sp)
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onDownloadManual,
                        enabled = downloadProgress == null
                    ) {
                        Text("MANUAL", color = TextDisabled, fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = onSkip,
                        enabled = downloadProgress == null
                    ) {
                        Text("SKIP", color = TextDisabled, fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onUpdateOrInstall,
                enabled = downloadProgress == null && (downloadedReady || info.downloadUrl != null)
            ) {
                Text(
                    if (downloadedReady) "INSTALL" else "UPDATE NOW",
                    color = PausifyRed,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = downloadProgress == null
            ) {
                Text("LATER", color = TextSecondary)
            }
        }
    )
}
