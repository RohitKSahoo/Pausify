package com.rohit.voicepause.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rohit.voicepause.Settings
import com.rohit.voicepause.ui.theme.BackgroundDark
import com.rohit.voicepause.ui.theme.CardBackground
import com.rohit.voicepause.ui.theme.DividerColor
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.PausifyShapes
import com.rohit.voicepause.ui.theme.TextDisabled
import com.rohit.voicepause.ui.theme.TextSecondary

@Composable
fun ControlsScreen(onOpenActivity: () -> Unit) {
    val context = LocalContext.current
    val settingsVersion by Settings.settingsVersion.collectAsState()

    val activeProfile = remember(settingsVersion) { Settings.getSelectedProfile(context) }
    val persistedSensitivity = remember(settingsVersion) { Settings.getCustomVoiceSensitivity(context) }
    var sensitivity by remember { mutableFloatStateOf(persistedSensitivity) }
    LaunchedEffect(persistedSensitivity) {
        sensitivity = persistedSensitivity
    }
    val baseMinSpeechMs = activeProfile.resolveMinSpeechMs(Settings.getCustomMinSpeechMs(context))
    val estimatedTriggerMs = (baseMinSpeechMs / sensitivity.coerceAtLeast(Settings.MIN_SENSITIVITY))
        .toLong()
        .coerceIn(Settings.MIN_SPEECH_MS, Settings.MAX_SPEECH_MS)

    val isDuckVolumeEnabled = remember(settingsVersion) { Settings.isDuckVolumeEnabled(context) }
    val persistedDuckLevel = remember(settingsVersion) { Settings.getDuckLevelPercent(context) }
    var duckLevelPercent by remember { mutableIntStateOf(persistedDuckLevel) }
    LaunchedEffect(persistedDuckLevel) {
        duckLevelPercent = persistedDuckLevel
    }
    val isAutoResumeEnabled = remember(settingsVersion) { Settings.isAutoResumeEnabled(context) }
    val selectedMode = remember(settingsVersion) { Settings.getEngineMode(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .verticalScroll(rememberScrollState())
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Text(
                "CONTROLS",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                lineHeight = 42.sp,
                maxLines = 1
            )

            Spacer(Modifier.height(32.dp))

            ControlCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button
                        ) { onOpenActivity() },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(PausifyRed.copy(alpha = 0.1f), PausifyShapes.small),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = "Live monitor", tint = PausifyRed)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("LIVE MONITOR", color = Color.White, fontSize = 16.sp)
                            Text("VIEW ACTIVE SIGNALS", color = TextDisabled, fontSize = 11.sp)
                        }
                    }
                    Text("OPEN —", color = PausifyRed, fontSize = 12.sp, letterSpacing = 1.sp)
                }
            }

            Spacer(Modifier.height(20.dp))

            ControlCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SENSITIVITY", color = TextSecondary, fontSize = 14.sp)
                        Text("SPEECH TRIGGER RESPONSE SPEED", color = TextDisabled, fontSize = 11.sp)
                    }
                    Text("${(sensitivity * 100).toInt()}", color = PausifyRed, fontSize = 28.sp)
                }

                Spacer(Modifier.height(16.dp))

                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    // Persist once on release instead of every drag frame
                    onValueChangeFinished = {
                        Settings.setCustomVoiceSensitivity(context, sensitivity)
                    },
                    valueRange = Settings.MIN_SENSITIVITY..Settings.MAX_SENSITIVITY,
                    colors = SliderDefaults.colors(
                        thumbColor = PausifyRed,
                        activeTrackColor = PausifyRed,
                        inactiveTrackColor = DividerColor
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("FEWER TRIGGERS", color = TextDisabled, fontSize = 10.sp, letterSpacing = 0.5.sp)
                    Text("FASTER RESPONSE", color = TextDisabled, fontSize = 10.sp, letterSpacing = 0.5.sp)
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    "${activeProfile.displayName} profile · Reacts after ~${estimatedTriggerMs} ms of speech. Higher values pause/duck sooner.",
                    color = TextSecondary.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            Spacer(Modifier.height(20.dp))

            ControlCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("DUCK VOLUME", color = TextSecondary, fontSize = 14.sp)
                        Text("LOWER INSTEAD OF FULL PAUSE", color = TextDisabled, fontSize = 11.sp)
                    }
                    Switch(
                        checked = isDuckVolumeEnabled,
                        onCheckedChange = { Settings.setDuckVolumeEnabled(context, it) },
                        modifier = Modifier.scale(1.1f),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PausifyRed,
                            checkedTrackColor = PausifyRed.copy(alpha = 0.3f),
                            uncheckedThumbColor = TextDisabled,
                            uncheckedTrackColor = DividerColor
                        )
                    )
                }

                AnimatedVisibility(visible = isDuckVolumeEnabled) {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("DUCK LEVEL", color = TextSecondary, fontSize = 13.sp)
                                Text("TARGET % OF CURRENT VOLUME", color = TextDisabled, fontSize = 11.sp)
                            }
                            Text("$duckLevelPercent%", color = PausifyRed, fontSize = 24.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Slider(
                            value = duckLevelPercent.toFloat(),
                            onValueChange = { duckLevelPercent = it.roundToInt() },
                            onValueChangeFinished = {
                                Settings.setDuckLevelPercent(context, duckLevelPercent)
                            },
                            valueRange = Settings.MIN_DUCK_PERCENT.toFloat()..Settings.MAX_DUCK_PERCENT.toFloat(),
                            steps = 7,
                            colors = SliderDefaults.colors(
                                thumbColor = PausifyRed,
                                activeTrackColor = PausifyRed,
                                inactiveTrackColor = DividerColor
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            ControlCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            if (isDuckVolumeEnabled) "AUTO RESTORE VOLUME" else "AUTO RESUME",
                            color = TextSecondary,
                            fontSize = 14.sp
                        )
                        Text(
                            if (isDuckVolumeEnabled) "RESTORE LEVEL AFTER SPEECH" else "PLAYBACK STATE RECOVERY",
                            color = TextDisabled,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isAutoResumeEnabled,
                        onCheckedChange = { Settings.setAutoResumeEnabled(context, it) },
                        modifier = Modifier.scale(1.1f),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PausifyRed,
                            checkedTrackColor = PausifyRed.copy(alpha = 0.3f),
                            uncheckedThumbColor = TextDisabled,
                            uncheckedTrackColor = DividerColor
                        )
                    )
                }
            }

            Spacer(Modifier.height(40.dp))

            Text("ENGINE MODES", color = TextDisabled, fontSize = 12.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(20.dp))

            ModeItem(
                number = "01",
                title = "ADAPTIVE FOCUS",
                subtitle = "BALANCED REAL-TIME DETECTION",
                active = selectedMode == Settings.MODE_ADAPTIVE_FOCUS,
                onClick = { Settings.setEngineMode(context, Settings.MODE_ADAPTIVE_FOCUS) }
            )
            ModeItem(
                number = "02",
                title = "STRICT SILENCE",
                subtitle = "AGGRESSIVE NOISE REJECTION",
                active = selectedMode == Settings.MODE_STRICT_SILENCE,
                onClick = { Settings.setEngineMode(context, Settings.MODE_STRICT_SILENCE) }
            )

            Spacer(Modifier.height(100.dp))
        }
    }
}

@Composable
fun ControlCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = PausifyShapes.medium
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            content = content
        )
    }
}

@Composable
fun ModeItem(number: String, title: String, subtitle: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                number,
                color = if (active) PausifyRed else TextDisabled,
                fontSize = 16.sp,
                modifier = Modifier.width(40.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = if (active) Color.White else TextSecondary,
                    fontSize = 16.sp
                )
                Text(
                    subtitle,
                    color = TextDisabled,
                    fontSize = 11.sp
                )
            }
            if (active) {
                Box(Modifier.size(6.dp).background(PausifyRed))
            }
        }
    }
}
