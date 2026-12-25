package com.rohit.voicepause.ui.screen

import android.app.StatusBarManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rohit.voicepause.BuildConfig
import com.rohit.voicepause.PausifyTileService
import com.rohit.voicepause.Settings
import com.rohit.voicepause.ui.components.VisualizerStyle
import com.rohit.voicepause.ui.theme.BackgroundDark
import com.rohit.voicepause.ui.theme.CardBackground
import com.rohit.voicepause.ui.theme.DividerColor
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.TextDisabled
import com.rohit.voicepause.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    isRunning: Boolean,
    onToggleService: () -> Unit,
    onBack: () -> Unit,
    onNavigateToEnrollment: () -> Unit,
    isCheckingUpdate: Boolean = false,
    onCheckForUpdates: () -> Unit = {}
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val settingsVersion by Settings.settingsVersion.collectAsState()

    val pauseSec = remember(settingsVersion) {
        (Settings.getCustomPauseDurationMs(context) / 1_000L).toInt()
    }
    val mlEnabled = remember(settingsVersion) { Settings.isMlValidationEnabled(context) }
    val visualizerStyle = remember(settingsVersion) {
        VisualizerStyle.fromId(Settings.getVisualizerStyle(context))
    }

    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .verticalScroll(scrollState)
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                "SETTINGS",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                lineHeight = 42.sp,
                maxLines = 1
            )

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "SPEAKER VERIFICATION",
                subtitle = "Personalized voice lock — coming soon",
                status = "COMING SOON"
            )

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "ML NEURAL FILTER",
                subtitle = "Validate speech using YAMNet",
                hasSwitch = true,
                switchState = mlEnabled,
                onSwitchChange = { Settings.setMlValidationEnabled(context, it) }
            )

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "TIMEOUT",
                subtitle = "Post-activity resume delay",
                value = "$pauseSec.00s",
                hasChevron = true,
                onClick = {
                    val next = when (pauseSec) {
                        3 -> 5
                        5 -> 10
                        10 -> 15
                        else -> 3
                    }
                    Settings.setCustomPauseSeconds(context, next)
                }
            )

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "BACKGROUND PROCESS",
                subtitle = if (isRunning) "Monitoring service active" else "Start persistent monitoring",
                hasSwitch = true,
                switchState = isRunning,
                onSwitchChange = { desired ->
                    if (desired != isRunning) onToggleService()
                }
            )

            if (PausifyTileService.canPromptAddTile()) {
                Spacer(Modifier.height(32.dp))

                SettingItem(
                    title = "QUICK SETTINGS TILE",
                    subtitle = "Toggle Pausify from notification shade",
                    status = "ADD",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            PausifyTileService.promptAddTile(context) { result ->
                                val msg = when (result) {
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                        "Pausify tile added to Quick Settings"
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                        "Pausify tile is already in Quick Settings"
                                    else -> "Tile not added"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            Spacer(Modifier.height(32.dp))

            // 2-way Home Visualizer selector (Sphere / Headphones)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("HOME VISUALIZER", color = TextSecondary, fontSize = 14.sp)
                Text(
                    "Choose the interactive 3D centerpiece",
                    color = TextDisabled,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, DividerColor, RoundedCornerShape(6.dp))
                        .background(Color(0xFF0A0A0A), RoundedCornerShape(6.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    VisualizerStyle.entries.forEach { option ->
                        val selected = visualizerStyle == option
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) PausifyRed.copy(alpha = 0.16f) else Color.Transparent,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.RadioButton
                                ) {
                                    Settings.setVisualizerStyle(context, option.id)
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                option.label,
                                color = if (selected) PausifyRed else TextDisabled,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = DividerColor, thickness = 1.dp)
            }

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "CHECK FOR UPDATES",
                subtitle = if (isCheckingUpdate) "Checking GitHub Releases…" else "Current version v${BuildConfig.VERSION_NAME}",
                status = if (isCheckingUpdate) "..." else "CHECK",
                onClick = if (isCheckingUpdate) null else onCheckForUpdates
            )

            Spacer(Modifier.height(32.dp))

            SettingItem(
                title = "FACTORY RESET",
                subtitle = "Wipe all settings and voice signature",
                hasChevron = true,
                onClick = { showResetConfirm = true }
            )

            Spacer(Modifier.height(64.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("...", color = PausifyRed, fontSize = 32.sp)
                Text(
                    "VERSION ${BuildConfig.VERSION_NAME} // BUILD ${BuildConfig.VERSION_CODE}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextDisabled,
                    letterSpacing = 2.sp,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(100.dp))
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = CardBackground,
            titleContentColor = Color.White,
            textContentColor = TextSecondary,
            title = { Text("Factory Reset") },
            text = { Text("This will clear all preferences and delete your enrolled voice signature.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        if (isRunning) onToggleService()
                        Settings.resetAll(context)
                    }
                ) {
                    Text("Reset", color = PausifyRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = TextDisabled)
                }
            }
        )
    }
}

@Composable
fun SettingItem(
    title: String,
    subtitle: String,
    status: String? = null,
    value: String? = null,
    hasSlider: Boolean = false,
    sliderValue: Float = 0f,
    onSliderChange: (Float) -> Unit = {},
    hasSwitch: Boolean = false,
    switchState: Boolean = false,
    onSwitchChange: (Boolean) -> Unit = {},
    hasChevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = TextSecondary, fontSize = 14.sp)
                    Text(subtitle, color = TextDisabled, fontSize = 11.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (status != null) {
                        Text(status, color = PausifyRed, fontSize = 12.sp, letterSpacing = 1.sp)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (value != null) {
                        Text(value, color = Color.White, fontSize = 20.sp)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (hasSwitch) {
                        Switch(
                            checked = switchState,
                            onCheckedChange = onSwitchChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PausifyRed,
                                checkedTrackColor = PausifyRed.copy(alpha = 0.3f),
                                uncheckedThumbColor = TextDisabled,
                                uncheckedTrackColor = Color.Transparent,
                                uncheckedBorderColor = TextDisabled
                            )
                        )
                    }
                    if (hasChevron) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = TextDisabled,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            if (hasSlider) {
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = onSliderChange,
                    valueRange = Settings.MIN_SENSITIVITY..Settings.MAX_SENSITIVITY,
                    colors = SliderDefaults.colors(
                        thumbColor = PausifyRed,
                        activeTrackColor = PausifyRed,
                        inactiveTrackColor = DividerColor
                    )
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = DividerColor, thickness = 1.dp)
        }
    }
}
