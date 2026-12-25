package com.rohit.voicepause.ui.screen

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.rohit.voicepause.MediaSessionListenerService
import com.rohit.voicepause.Settings
import com.rohit.voicepause.audio.AudioProfile
import com.rohit.voicepause.ui.components.Model3DViewer
import com.rohit.voicepause.ui.components.ScrambledText
import com.rohit.voicepause.ui.components.VisualizerStyle
import com.rohit.voicepause.ui.components.VolumetricSphere
import com.rohit.voicepause.ui.components.gradientRippleBackground
import com.rohit.voicepause.ui.theme.BackgroundDark
import com.rohit.voicepause.ui.theme.CardBackground
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.TextDisabled
import com.rohit.voicepause.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    isRunning: Boolean,
    onToggleService: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val settingsVersion by Settings.settingsVersion.collectAsState()
    val selectedProfile = remember(settingsVersion) { Settings.getSelectedProfile(context) }
    val visualizerStyle = remember(settingsVersion) {
        VisualizerStyle.fromId(Settings.getVisualizerStyle(context))
    }
    val activeMedia by MediaSessionListenerService.activeMediaFlow.collectAsState()

    var isMusicPlaying by remember { mutableStateOf(false) }
    var spinTrigger by remember { mutableIntStateOf(0) }
    var spinDirection by remember { mutableIntStateOf(1) }
    var awaitingSpinDir by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        MediaSessionListenerService.refreshSnapshot(context)
    }

    // Poll music playback lightly only while monitoring is active.
    LaunchedEffect(isRunning) {
        if (awaitingSpinDir == 1 && isRunning) {
            spinDirection = 1
            spinTrigger++
            awaitingSpinDir = 0
        } else if (awaitingSpinDir == -1 && !isRunning) {
            spinDirection = -1
            spinTrigger++
            awaitingSpinDir = 0
        }
        if (!isRunning) {
            isMusicPlaying = false
            return@LaunchedEffect
        }
        while (true) {
            isMusicPlaying = audioManager.isMusicActive
            delay(750L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScrambledText(
                    text = if (isRunning) "ACTIVE" else "INACTIVE",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontSize = 48.sp,
                    durationMillis = 600
                )
                Text(
                    text = ".",
                    style = MaterialTheme.typography.headlineLarge,
                    color = PausifyRed,
                    fontSize = 48.sp
                )
            }

            Spacer(Modifier.height(10.dp))

            Box(modifier = Modifier.height(56.dp)) {
                Text(
                    text = if (isRunning) "Engaged." else "Engine standby.\nTap to engage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    lineHeight = 24.sp,
                    fontSize = 18.sp
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Keep the single Filament Scene permanently mounted (never dispose/recreate on toggle!)
                // to eliminate native SceneView crashes when switching STUDIO / RETRO / SPHERE.
                val activeGlb = when (visualizerStyle) {
                    VisualizerStyle.HEADPHONES -> "headphones.glb"
                    VisualizerStyle.CASSETTE -> "cassette_headphones.glb"
                    VisualizerStyle.SPHERE -> null
                }
                if (visualizerStyle == VisualizerStyle.SPHERE) {
                    VolumetricSphere(
                        isActive = isRunning,
                        isMusicPlaying = isMusicPlaying
                    )
                }
                Model3DViewer(
                    activeGlbFileName = activeGlb,
                    isActive = isRunning,
                    isMusicPlaying = isMusicPlaying,
                    albumArt = activeMedia?.albumArt,
                    spinTrigger = spinTrigger,
                    spinDirection = spinDirection
                )
            }

            Column {
                Text(
                    "SOUND ENVIRONMENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextDisabled,
                    letterSpacing = 1.5.sp,
                    fontSize = 14.sp
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    AudioProfile.entries.filter { !it.isCustom }.forEach { profile ->
                        val isSelected = selectedProfile == profile
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.RadioButton
                                ) {
                                    Settings.setSelectedProfile(context, profile)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                profile.displayName,
                                color = if (isSelected) Color.White else TextDisabled,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            Box(
                                Modifier
                                    .padding(top = 4.dp)
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (isSelected) PausifyRed else Color.Transparent)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Compact Listening Card positioned tightly above the bottom navbar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .align(Alignment.TopCenter)
                        .zIndex(1f)
                        .semantics {
                            contentDescription = "Toggle voice monitoring"
                            stateDescription = if (isRunning) "Active" else "Stopped"
                        }
                        .gradientRippleBackground(
                            targetState = isRunning,
                            activeColor = PausifyRed,
                            inactiveColor = CardBackground,
                            interactionSource = interactionSource,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Switch,
                            onClick = {
                                awaitingSpinDir = if (!isRunning) 1 else -1
                                onToggleService()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "LISTENING",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isRunning) Color.White else TextSecondary,
                                letterSpacing = 1.sp,
                                fontSize = 20.sp
                            )
                            Text(
                                "SIGNALS ALERT",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRunning) Color.White.copy(alpha = 0.8f) else TextDisabled,
                                fontSize = 12.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "STATUS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isRunning) Color.White.copy(alpha = 0.8f) else TextDisabled,
                                    fontSize = 12.sp
                                )
                                ScrambledText(
                                    text = if (isRunning) "ACTIVE" else "STOPPED",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isRunning) Color.White else TextSecondary,
                                    fontSize = 16.sp,
                                    durationMillis = 600
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        if (isRunning) Color.White.copy(alpha = 0.2f) else BackgroundDark,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.FiberManualRecord,
                                    contentDescription = null,
                                    tint = if (isRunning) Color.White else TextDisabled,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
