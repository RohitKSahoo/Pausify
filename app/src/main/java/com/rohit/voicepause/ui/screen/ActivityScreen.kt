package com.rohit.voicepause.ui.screen

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rohit.voicepause.ActiveMediaInfo
import com.rohit.voicepause.MediaSessionListenerService
import com.rohit.voicepause.Settings
import com.rohit.voicepause.VoiceMonitorService
import com.rohit.voicepause.ui.components.PausifyHeader
import com.rohit.voicepause.ui.theme.BackgroundDark
import com.rohit.voicepause.ui.theme.PausifyRed
import com.rohit.voicepause.ui.theme.TextDisabled
import com.rohit.voicepause.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.sin

private const val STREAM_HISTORY_SIZE = 36
private val Hairline = Color(0xFF1F1F1F)
private val MutedSurface = Color(0xFF0E0E0E)

@Composable
fun ActivityScreen(
    onEndSession: () -> Unit,
    onClose: () -> Unit = onEndSession
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isRunning by VoiceMonitorService.isRunningFlow.collectAsState()
    val liveSignal by VoiceMonitorService.liveSignalFlow.collectAsState()
    val activeMedia by MediaSessionListenerService.activeMediaFlow.collectAsState()
    val settingsVersion by Settings.settingsVersion.collectAsState()

    val activeProfile = remember(settingsVersion) { Settings.getSelectedProfile(context) }
    val engineMode = remember(settingsVersion) { Settings.getEngineMode(context) }
    val modeShortLabel = if (engineMode == Settings.MODE_STRICT_SILENCE) "STRICT" else "ADAPTIVE"
    val thresholdRms = remember(settingsVersion, activeProfile) {
        activeProfile.resolveMinVoiceEnergy(Settings.getCustomMinEnergy(context))
    }

    var hasMediaAccess by remember { mutableStateOf(MediaSessionListenerService.isAccessGranted(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMediaAccess = MediaSessionListenerService.isAccessGranted(context)
                MediaSessionListenerService.refreshSnapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        MediaSessionListenerService.refreshSnapshot(context)
    }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isRunning) {
        if (!isRunning) {
            elapsedSeconds = 0L
            return@LaunchedEffect
        }
        val startedAt = System.currentTimeMillis()
        while (true) {
            elapsedSeconds = (System.currentTimeMillis() - startedAt) / 1_000L
            delay(1_000L)
        }
    }

    val timerText = remember(elapsedSeconds) {
        val mins = elapsedSeconds / 60L
        val secs = elapsedSeconds % 60L
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    val micHistory = remember { mutableStateListOf<Float>().apply { repeat(STREAM_HISTORY_SIZE) { add(0f) } } }
    val speechHistory = remember { mutableStateListOf<Boolean>().apply { repeat(STREAM_HISTORY_SIZE) { add(false) } } }
    val outHistory = remember { mutableStateListOf<Float>().apply { repeat(STREAM_HISTORY_SIZE) { add(0f) } } }
    var animTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isRunning) {
        while (true) {
            animTick++
            val normMic = if (isRunning) (liveSignal.micRms / 1800f).coerceIn(0f, 1f) else 0f
            val mediaPresent = liveSignal.mediaActive || activeMedia?.isPlaying == true
            val rawOut = when {
                !isRunning && mediaPresent -> 0.72f
                liveSignal.mediaAction == VoiceMonitorService.MediaActionState.PAUSED -> 0f
                liveSignal.mediaAction == VoiceMonitorService.MediaActionState.DUCKED -> liveSignal.outputGainRatio
                mediaPresent -> 0.88f
                else -> 0f
            }
            val waveMod = if (rawOut > 0f) {
                (0.76f + 0.24f * sin(animTick * 0.5).toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            if (micHistory.size >= STREAM_HISTORY_SIZE) micHistory.removeAt(0)
            micHistory.add(normMic)

            if (speechHistory.size >= STREAM_HISTORY_SIZE) speechHistory.removeAt(0)
            speechHistory.add(isRunning && liveSignal.speechDetected)

            if (outHistory.size >= STREAM_HISTORY_SIZE) outHistory.removeAt(0)
            outHistory.add((rawOut * waveMod).coerceIn(0f, 1f))

            delay(75L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        PausifyHeader(
            title = "MONITOR",
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
            onNavigationClick = onClose
        )

        // Left-aligned status masthead (tight spacing so media strip sits closer)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 0.dp, bottom = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isRunning) PausifyRed else TextDisabled.copy(alpha = 0.5f), CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (isRunning) "LIVE" else "STANDBY",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontSize = 34.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        // Compact flush Now Playing strip
        MediaStrip(
            hasMediaAccess = hasMediaAccess,
            activeMedia = activeMedia,
            isRunning = isRunning,
            mediaAction = liveSignal.mediaAction,
            duckLevelPercent = liveSignal.duckLevelPercent,
            onEnableAccess = {
                context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        // Hero Signal Pipeline occupying the center of the console
        SignalPipelineSection(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            isRunning = isRunning,
            micRms = if (isRunning) liveSignal.micRms else 0,
            thresholdRms = thresholdRms,
            micHistory = micHistory,
            speechHistory = speechHistory,
            outHistory = outHistory,
            mediaAction = liveSignal.mediaAction,
            duckLevelPercent = liveSignal.duckLevelPercent,
            outputGainRatio = liveSignal.outputGainRatio,
            speechActive = isRunning && liveSignal.speechDetected
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        // Tight 3-column centered instrument readout strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetricCell(
                modifier = Modifier.weight(1f),
                label = "PROFILE",
                value = activeProfile.displayName.uppercase(Locale.US)
            )
            VerticalDivider(color = Hairline, modifier = Modifier.fillMaxHeight(0.55f))
            MetricCell(
                modifier = Modifier.weight(1f),
                label = "MODE",
                value = modeShortLabel
            )
            VerticalDivider(color = Hairline, modifier = Modifier.fillMaxHeight(0.55f))
            MetricCell(
                modifier = Modifier.weight(1f),
                label = "SESSION",
                value = timerText
            )
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        // Clean architectural footer action
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Button(
                onClick = if (isRunning) onEndSession else onClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) PausifyRed.copy(alpha = 0.12f) else MutedSurface
                ),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(
                    1.dp,
                    if (isRunning) PausifyRed.copy(alpha = 0.65f) else Hairline
                )
            ) {
                Text(
                    if (isRunning) "END SESSION" else "CLOSE",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isRunning) PausifyRed else Color.White,
                    letterSpacing = 1.5.sp
                )
            }
        }
    }
}

@Composable
private fun MediaStrip(
    hasMediaAccess: Boolean,
    activeMedia: ActiveMediaInfo?,
    isRunning: Boolean,
    mediaAction: VoiceMonitorService.MediaActionState,
    duckLevelPercent: Int,
    onEnableAccess: () -> Unit
) {
    val context = LocalContext.current
    val appIconBitmap = remember(activeMedia?.packageName) {
        activeMedia?.packageName?.let {
            MediaSessionListenerService.loadAppIcon(context, it)?.toBitmap(96, 96)?.asImageBitmap()
        }
    }

    val stateLabel = when {
        !isRunning && activeMedia?.isPlaying == true -> "PLAYING"
        !isRunning -> "IDLE"
        mediaAction == VoiceMonitorService.MediaActionState.PAUSED -> "PAUSED"
        mediaAction == VoiceMonitorService.MediaActionState.DUCKED -> "−${100 - duckLevelPercent}%"
        mediaAction == VoiceMonitorService.MediaActionState.PLAYING -> "PLAYING"
        activeMedia?.isPlaying == true -> "PLAYING"
        else -> "IDLE"
    }
    val stateColor = when (mediaAction) {
        VoiceMonitorService.MediaActionState.PAUSED,
        VoiceMonitorService.MediaActionState.DUCKED -> if (isRunning) PausifyRed else TextDisabled
        else -> if (activeMedia?.isPlaying == true) Color.White else TextDisabled
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!hasMediaAccess) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEnableAccess)
            ) {
                Text(
                    "MEDIA SOURCE DISCONNECTED",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    letterSpacing = 0.8.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Grant Notification Access to show app icon & track",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextDisabled
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "ENABLE",
                style = MaterialTheme.typography.labelMedium,
                color = PausifyRed,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .border(1.dp, PausifyRed.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .clickable(onClick = onEnableAccess)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            return
        }

        if (activeMedia == null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(MutedSurface, RoundedCornerShape(6.dp))
                    .border(1.dp, Hairline, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = TextDisabled, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("No active media", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text("Open Spotify, YouTube, or any player", style = MaterialTheme.typography.bodySmall, color = TextDisabled)
            }
            return
        }

        // Square album art with subtle app icon badge overlaid in the bottom-end corner
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MutedSurface)
                    .border(1.dp, Hairline, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                val art = activeMedia.albumArt
                when {
                    art != null -> Image(
                        bitmap = art.asImageBitmap(),
                        contentDescription = activeMedia.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    appIconBitmap != null -> Image(
                        bitmap = appIconBitmap,
                        contentDescription = activeMedia.appName,
                        modifier = Modifier.size(30.dp)
                    )
                    else -> Icon(Icons.Default.MusicNote, contentDescription = null, tint = PausifyRed)
                }
            }
            if (activeMedia.albumArt != null && appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = activeMedia.appName,
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.BottomEnd)
                        .clip(RoundedCornerShape(4.dp))
                        .background(BackgroundDark)
                        .border(1.dp, BackgroundDark, RoundedCornerShape(4.dp))
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                activeMedia.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subline = listOf(activeMedia.artist, activeMedia.appName)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (subline.isNotBlank()) {
                Text(
                    subline,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextDisabled,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(stateColor, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = stateColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SignalPipelineSection(
    modifier: Modifier,
    isRunning: Boolean,
    micRms: Int,
    thresholdRms: Int,
    micHistory: List<Float>,
    speechHistory: List<Boolean>,
    outHistory: List<Float>,
    mediaAction: VoiceMonitorService.MediaActionState,
    duckLevelPercent: Int,
    outputGainRatio: Float,
    speechActive: Boolean
) {
    val filterEngaged = isRunning && (
        speechActive ||
            mediaAction == VoiceMonitorService.MediaActionState.PAUSED ||
            mediaAction == VoiceMonitorService.MediaActionState.DUCKED
        )

    val gateStatusText = when {
        !isRunning -> "BYPASS"
        mediaAction == VoiceMonitorService.MediaActionState.PAUSED -> "CUT"
        mediaAction == VoiceMonitorService.MediaActionState.DUCKED -> "−${100 - duckLevelPercent}%"
        speechActive -> "TRIG"
        else -> "PASS"
    }

    val outPctText = when {
        !isRunning -> "THRU"
        mediaAction == VoiceMonitorService.MediaActionState.PAUSED -> "000%"
        mediaAction == VoiceMonitorService.MediaActionState.DUCKED ->
            String.format(Locale.US, "%03d%%", (outputGainRatio * 100f).toInt())
        mediaAction == VoiceMonitorService.MediaActionState.PLAYING -> "100%"
        else -> "IDLE"
    }

    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Precision top numeric telemetry row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                String.format(Locale.US, "RMS %04d", micRms.coerceIn(0, 9999)),
                style = MaterialTheme.typography.labelSmall,
                color = if (speechActive) PausifyRed else TextSecondary,
                fontSize = 11.sp
            )
            Text(
                String.format(Locale.US, "THR %04d", thresholdRms.coerceIn(0, 9999)),
                style = MaterialTheme.typography.labelSmall,
                color = TextDisabled,
                fontSize = 11.sp
            )
            Text(
                "OUT $outPctText",
                style = MaterialTheme.typography.labelSmall,
                color = if (filterEngaged) PausifyRed else TextSecondary,
                fontSize = 11.sp
            )
        }

        // Edge-to-edge hero signal canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 20.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val phoneWidth = 68.dp.toPx()
                val phoneHeight = (size.height * 0.56f).coerceIn(112.dp.toPx(), 164.dp.toPx())
                val gateLeft = centerX - phoneWidth / 2f
                val gateRight = centerX + phoneWidth / 2f
                val phoneTop = centerY - phoneHeight / 2f
                val maxBarHalfH = size.height * 0.40f

                // Subtle horizontal instrument scale lines (±25%, ±50%, ±75%, ±100%)
                val ticks = listOf(0.25f, 0.5f, 0.75f, 1.0f)
                for (t in ticks) {
                    val off = t * maxBarHalfH
                    drawLine(
                        color = Hairline.copy(alpha = 0.7f),
                        start = Offset(0f, centerY - off),
                        end = Offset(size.width, centerY - off),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Hairline.copy(alpha = 0.7f),
                        start = Offset(0f, centerY + off),
                        end = Offset(size.width, centerY + off),
                        strokeWidth = 1f
                    )
                }

                // Dashed RMS threshold guide on the MIC IN side
                val thresholdNorm = (thresholdRms / 1800f).coerceIn(0.06f, 0.92f)
                val threshOffset = thresholdNorm * maxBarHalfH
                val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                drawLine(
                    color = if (isRunning) TextDisabled.copy(alpha = 0.55f) else Hairline,
                    start = Offset(0f, centerY - threshOffset),
                    end = Offset(gateLeft - 8.dp.toPx(), centerY - threshOffset),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
                drawLine(
                    color = if (isRunning) TextDisabled.copy(alpha = 0.55f) else Hairline,
                    start = Offset(0f, centerY + threshOffset),
                    end = Offset(gateLeft - 8.dp.toPx(), centerY + threshOffset),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )

                // Crisp 1px zero axis
                drawLine(
                    color = TextDisabled.copy(alpha = 0.28f),
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = 1f
                )

                // Left bars: incoming mic PCM RMS
                val barCount = micHistory.size.coerceAtLeast(1)
                val leftWidth = (gateLeft - 10.dp.toPx()).coerceAtLeast(1f)
                val barStep = leftWidth / barCount
                val barW = (barStep * 0.52f).coerceAtLeast(2f)

                for (i in micHistory.indices) {
                    val amp = micHistory[i].coerceIn(0f, 1f)
                    val halfH = (amp * maxBarHalfH).coerceAtLeast(if (isRunning) 2.dp.toPx() else 1.dp.toPx())
                    val x = i * barStep
                    val barColor = when {
                        !isRunning -> TextDisabled.copy(alpha = 0.25f)
                        speechHistory.getOrElse(i) { false } -> PausifyRed
                        else -> Color.White.copy(alpha = 0.72f)
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, centerY - halfH),
                        size = Size(barW, halfH * 2f),
                        cornerRadius = CornerRadius(1.5f, 1.5f)
                    )
                }

                // Right bars: outgoing media gain after Pausify filter
                val rightStart = gateRight + 10.dp.toPx()
                val rightWidth = (size.width - rightStart).coerceAtLeast(1f)
                val outStep = rightWidth / barCount
                val outBarW = (outStep * 0.52f).coerceAtLeast(2f)

                for (i in outHistory.indices) {
                    val amp = outHistory[outHistory.lastIndex - i].coerceIn(0f, 1f)
                    val halfH = (amp * maxBarHalfH).coerceAtLeast(1.dp.toPx())
                    val x = rightStart + i * outStep
                    val outColor = when {
                        amp <= 0.02f -> TextDisabled.copy(alpha = 0.22f)
                        filterEngaged -> PausifyRed.copy(alpha = 0.85f)
                        !isRunning -> TextSecondary.copy(alpha = 0.45f)
                        else -> Color.White.copy(alpha = 0.88f)
                    }
                    drawRoundRect(
                        color = outColor,
                        topLeft = Offset(x, centerY - halfH),
                        size = Size(outBarW, halfH * 2f),
                        cornerRadius = CornerRadius(1.5f, 1.5f)
                    )
                }

                // Center mobile phone silhouette with Pausify inside
                val phoneStroke = when {
                    filterEngaged -> PausifyRed
                    isRunning -> TextSecondary.copy(alpha = 0.75f)
                    else -> TextDisabled.copy(alpha = 0.45f)
                }
                drawRoundRect(
                    color = if (filterEngaged) PausifyRed.copy(alpha = 0.14f) else BackgroundDark,
                    topLeft = Offset(gateLeft, phoneTop),
                    size = Size(phoneWidth, phoneHeight),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                )
                drawRoundRect(
                    color = phoneStroke,
                    topLeft = Offset(gateLeft, phoneTop),
                    size = Size(phoneWidth, phoneHeight),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                // Subtle top speaker/camera pill
                val notchW = 18.dp.toPx()
                drawRoundRect(
                    color = phoneStroke.copy(alpha = 0.7f),
                    topLeft = Offset(centerX - notchW / 2f, phoneTop + 8.dp.toPx()),
                    size = Size(notchW, 3.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                // Subtle bottom gesture indicator bar
                val homeBarW = 24.dp.toPx()
                drawRoundRect(
                    color = phoneStroke.copy(alpha = 0.7f),
                    topLeft = Offset(centerX - homeBarW / 2f, phoneTop + phoneHeight - 9.dp.toPx()),
                    size = Size(homeBarW, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }

            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "PAUSIFY",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (filterEngaged) PausifyRed else if (isRunning) Color.White else TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    gateStatusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (filterEngaged) PausifyRed else TextDisabled,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Bottom axis legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("MIC IN", style = MaterialTheme.typography.labelSmall, color = TextDisabled, fontSize = 10.sp)
            Text(
                if (isRunning) "PAUSIFY GATE" else "BYPASSED",
                style = MaterialTheme.typography.labelSmall,
                color = if (filterEngaged) PausifyRed else TextDisabled,
                fontSize = 10.sp
            )
            Text("MEDIA OUT", style = MaterialTheme.typography.labelSmall, color = TextDisabled, fontSize = 10.sp)
        }
    }
}

@Composable
private fun MetricCell(
    modifier: Modifier,
    label: String,
    value: String
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = TextDisabled,
            fontSize = 9.sp,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
