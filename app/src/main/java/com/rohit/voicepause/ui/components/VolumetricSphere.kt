package com.rohit.voicepause.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.rohit.voicepause.ui.theme.PausifyRed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class VisualizerStyle(val id: String, val label: String) {
    SPHERE("sphere", "SPHERE"),
    HEADPHONES("headphones", "STUDIO"),
    CASSETTE("cassette", "RETRO");

    companion object {
        fun fromId(id: String?): VisualizerStyle = when (id) {
            HEADPHONES.id -> HEADPHONES
            CASSETTE.id -> CASSETTE
            else -> SPHERE
        }
    }
}

private const val SHELL_DURATION_MS = 1_050L
private const val POINT_COUNT = 220
private const val INITIAL_PITCH = 0.16f
private const val IDLE_RETURN_DELAY_MS = 2_000L

@Composable
fun VolumetricSphere(
    isActive: Boolean,
    isMusicPlaying: Boolean
) {
    val view = LocalView.current
    val infiniteTransition = rememberInfiniteTransition(label = "sphere")

    val targetActivity = if (isActive && isMusicPlaying) 1f else 0f
    val activityLevel by animateFloatAsState(
        targetValue = targetActivity,
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "activityLevel"
    )

    val bounce by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bounce"
    )

    val autoPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "autoPhase"
    )

    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(INITIAL_PITCH) }
    var velYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }

    val shellStarts = remember { mutableStateListOf<Long>() }
    var frameNowMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                frameNowMs = nanos / 1_000_000L

                if (!isDragging) {
                    yaw += velYaw * dt
                    pitch += velPitch * dt
                    val damping = 0.92f
                    velYaw *= damping
                    velPitch *= damping
                    if (abs(velYaw) < 0.08f) {
                        yaw += (0.36f * dt)
                    }
                    if (lastInteractionMs > 0L && frameNowMs - lastInteractionMs >= IDLE_RETURN_DELAY_MS) {
                        pitch = lerp(pitch, INITIAL_PITCH, (dt * 3.0f).coerceIn(0f, 1f))
                        if (abs(pitch - INITIAL_PITCH) < 0.002f) {
                            pitch = INITIAL_PITCH
                            lastInteractionMs = 0L
                        }
                    }
                }

                if (shellStarts.isNotEmpty()) {
                    shellStarts.removeAll { frameNowMs - it > SHELL_DURATION_MS }
                }
            }
        }
    }

    val cosYaw = cos(yaw)
    val sinYaw = sin(yaw)
    val cosPitch = cos(pitch)
    val sinPitch = sin(pitch)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    lastInteractionMs = frameNowMs
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    if (shellStarts.size >= 4) shellStarts.removeAt(0)
                    shellStarts.add(frameNowMs)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        lastInteractionMs = frameNowMs
                        velYaw = 0f
                        velPitch = 0f
                    },
                    onDragEnd = {
                        isDragging = false
                        lastInteractionMs = frameNowMs
                    },
                    onDragCancel = {
                        isDragging = false
                        lastInteractionMs = frameNowMs
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        lastInteractionMs = frameNowMs
                        val sensitivity = 0.0085f
                        val dYaw = dragAmount.x * sensitivity
                        val dPitch = -dragAmount.y * sensitivity
                        yaw += dYaw
                        pitch = (pitch + dPitch).coerceIn(-1.45f, 1.45f)
                        velYaw = (dYaw * 60f).coerceIn(-8f, 8f)
                        velPitch = (dPitch * 60f).coerceIn(-6f, 6f)
                    }
                )
            }
    ) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val baseRadius = min(size.width, size.height) * 0.42f

        val activeShells = shellStarts.map { start ->
            ((frameNowMs - start).toFloat() / SHELL_DURATION_MS).coerceIn(0f, 1f)
        }

        for (p in activeShells) {
            val eased = 1f - (1f - p) * (1f - p)
            drawCircle(
                color = PausifyRed.copy(alpha = (1f - eased) * 0.45f),
                radius = baseRadius * (0.28f + eased * 0.92f),
                center = Offset(centerX, centerY),
                style = Stroke(width = (1.8f * (1f - eased) + 0.6f).dp.toPx())
            )
        }

        val phi = PI * (3.0 - sqrt(5.0))

        for (i in 0 until POINT_COUNT) {
            val y0 = 1f - (i / (POINT_COUNT - 1f)) * 2f
            val ringR = sqrt((1f - y0 * y0).coerceAtLeast(0f))
            val theta = phi * i

            val x0 = cos(theta).toFloat() * ringR
            val z0 = sin(theta).toFloat() * ringR

            val x1 = x0 * cosYaw + z0 * sinYaw
            val z1 = -x0 * sinYaw + z0 * cosYaw
            val y2 = y0 * cosPitch - z1 * sinPitch
            val z2 = y0 * sinPitch + z1 * cosPitch

            val depthScale = ((z2 + 2.0f) / 3.0f).coerceIn(0.24f, 1.05f)

            val activeWave = sin(i * 0.25 + autoPhase * 2.0).toFloat() * 0.16f
            val idleWave = sin(i * 0.12 + bounce * 4.5).toFloat() * 0.04f
            var radialBoost = lerp(idleWave, activeWave, activityLevel)

            var shellEnergy = 0f
            for (p in activeShells) {
                val eased = 1f - (1f - p) * (1f - p)
                val shellY = -1f + eased * 2f
                val dist = abs(y2 - shellY)
                if (dist < 0.34f) {
                    val band = (1f - dist / 0.34f) * (1f - eased)
                    radialBoost += band * 0.28f
                    shellEnergy = maxOf(shellEnergy, band)
                }
            }

            val finalRadius = baseRadius * (1f + radialBoost)
            val drawX = centerX + x1 * finalRadius * depthScale
            val drawY = centerY + y2 * finalRadius * depthScale

            val baseColor = if (i % 3 == 0) PausifyRed else Color.White
            val dotColor = if (shellEnergy > 0.02f) {
                lerp(baseColor, PausifyRed, shellEnergy.coerceIn(0f, 1f))
            } else {
                baseColor
            }
            val dotRadius = (2.1f + shellEnergy * 1.9f).dp.toPx() * depthScale
            val dotAlpha = (0.30f + depthScale * 0.65f + shellEnergy * 0.25f).coerceIn(0f, 1f)

            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(drawX, drawY),
                alpha = dotAlpha
            )
        }
    }
}
