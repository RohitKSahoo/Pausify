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
    HEADPHONES("headphones", "AUDIO"),
    PRISM("prism", "PRISM");

    companion object {
        fun fromId(id: String?): VisualizerStyle =
            entries.firstOrNull { it.id == id } ?: SPHERE
    }
}

private data class Point3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val baseColor: Color,
    val sizeScale: Float = 1f,
    val beamProgress: Float = -1f, // >= 0 for animated photon pulses in the prism
    val waveCol: Int = -1          // >= 0 for animated dotted waveform between headphones
)

private const val SHELL_DURATION_MS = 1_050L
private const val INITIAL_PITCH = 0.16f
private const val IDLE_RETURN_DELAY_MS = 2_000L

@Composable
fun VolumetricSphere(
    isActive: Boolean,
    isMusicPlaying: Boolean,
    style: VisualizerStyle = VisualizerStyle.SPHERE
) {
    val view = LocalView.current
    val infiniteTransition = rememberInfiniteTransition(label = "visualizer")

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

    val beamPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beamPhase"
    )

    val points = remember(style) {
        when (style) {
            VisualizerStyle.SPHERE -> buildSpherePoints()
            VisualizerStyle.HEADPHONES -> buildHeadphonesPoints()
            VisualizerStyle.PRISM -> buildPrismPoints()
        }
    }

    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(INITIAL_PITCH) }
    var velYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }

    val shellStarts = remember { mutableStateListOf<Long>() }
    var frameNowMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(style) {
        velYaw = 0f
        velPitch = 0f
        lastInteractionMs = frameNowMs
    }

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
                    // After 2 seconds of idleness, smoothly return tilt back to resting angle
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
        val baseRadius = min(size.width, size.height) * 0.44f

        val activeShells = shellStarts.map { start ->
            ((frameNowMs - start).toFloat() / SHELL_DURATION_MS).coerceIn(0f, 1f)
        }

        // Expanding halo rings on tap
        for (p in activeShells) {
            val eased = 1f - (1f - p) * (1f - p)
            drawCircle(
                color = PausifyRed.copy(alpha = (1f - eased) * 0.45f),
                radius = baseRadius * (0.28f + eased * 0.92f),
                center = Offset(centerX, centerY),
                style = Stroke(width = (1.8f * (1f - eased) + 0.6f).dp.toPx())
            )
        }

        for (i in points.indices) {
            val pt = points[i]

            // Animate vertical dotted waveform between the headphones earcups
            val animY = if (pt.waveCol >= 0) {
                val env = sin((pt.waveCol / 10f) * PI).toFloat() // Taper near earcups, tallest in center
                val amp = lerp(0.11f, 0.34f, activityLevel) * (0.45f + 0.55f * env)
                val carrier = sin(autoPhase * 2.4f + pt.waveCol * 0.72f).toFloat() *
                    (0.70f + 0.30f * cos(autoPhase * 1.3f - pt.waveCol * 0.45f).toFloat())
                pt.y * (0.22f + abs(carrier) * amp * 2.6f) + 0.30f
            } else {
                pt.y
            }

            // Rotate around Y (yaw) then X (pitch) for true 3D finger tracking
            val x1 = pt.x * cosYaw + pt.z * sinYaw
            val z1 = -pt.x * sinYaw + pt.z * cosYaw
            val y2 = animY * cosPitch - z1 * sinPitch
            val z2 = animY * sinPitch + z1 * cosPitch

            val depthScale = ((z2 + 2.0f) / 3.0f).coerceIn(0.24f, 1.08f)

            val waveBoost = when (style) {
                VisualizerStyle.SPHERE -> {
                    val activeWave = sin(i * 0.25 + autoPhase * 2.0).toFloat() * 0.16f
                    val idleWave = sin(i * 0.12 + bounce * 4.5).toFloat() * 0.04f
                    lerp(idleWave, activeWave, activityLevel)
                }
                VisualizerStyle.HEADPHONES -> {
                    if (pt.waveCol >= 0) 0f
                    else sin(autoPhase * 2.2f).toFloat() * 0.045f * activityLevel + (bounce - 0.5f) * 0.02f
                }
                VisualizerStyle.PRISM -> (bounce - 0.5f) * 0.02f
            }

            var shellEnergy = 0f
            for (p in activeShells) {
                val eased = 1f - (1f - p) * (1f - p)
                val shellY = -1f + eased * 2f
                val dist = abs(y2 - shellY)
                if (dist < 0.34f) {
                    val band = (1f - dist / 0.34f) * (1f - eased)
                    shellEnergy = maxOf(shellEnergy, band)
                }
            }

            // Bright traveling photon pulses along the prism beam
            val beamGlow = if (pt.beamProgress >= 0f) {
                val p1 = abs(((beamPhase * 1.3f) % 1.0f) - pt.beamProgress)
                val p2 = abs((((beamPhase + 0.5f) * 1.3f) % 1.0f) - pt.beamProgress)
                val pulse = maxOf(
                    1f - (p1 / 0.16f).coerceIn(0f, 1f),
                    1f - (p2 / 0.16f).coerceIn(0f, 1f)
                )
                pulse * (0.60f + 0.40f * activityLevel)
            } else {
                0f
            }

            val scale = 1f + waveBoost + shellEnergy * 0.22f
            val drawX = centerX + x1 * baseRadius * scale * depthScale
            val drawY = centerY + y2 * baseRadius * scale * depthScale

            val color = when {
                shellEnergy > 0.02f -> lerp(pt.baseColor, PausifyRed, shellEnergy.coerceIn(0f, 1f))
                beamGlow > 0.05f -> lerp(pt.baseColor, Color.White, beamGlow * 0.78f)
                else -> pt.baseColor
            }
            val dotRadius = (2.05f * pt.sizeScale + shellEnergy * 1.85f + beamGlow * 1.55f).dp.toPx() * depthScale
            val alpha = (0.30f + depthScale * 0.65f + shellEnergy * 0.22f + beamGlow * 0.30f).coerceIn(0f, 1f)

            drawCircle(
                color = color,
                radius = dotRadius,
                center = Offset(drawX, drawY),
                alpha = alpha
            )
        }
    }
}

private fun buildSpherePoints(): List<Point3D> {
    val count = 220
    val phi = PI * (3.0 - sqrt(5.0))
    return List(count) { i ->
        val y = 1f - (i / (count - 1f)) * 2f
        val r = sqrt((1f - y * y).coerceAtLeast(0f))
        val theta = phi * i
        Point3D(
            x = cos(theta).toFloat() * r,
            y = y,
            z = sin(theta).toFloat() * r,
            baseColor = if (i % 3 == 0) PausifyRed else Color.White
        )
    }
}

private fun buildHeadphonesPoints(): List<Point3D> {
    val pts = mutableListOf<Point3D>()

    // 1. Sculpted arched headband with crown cushion thickness (double-layer arch)
    val bandSteps = 40
    for (i in 0..bandSteps) {
        val t = i.toFloat() / bandSteps
        val angle = PI * (1.0 - t) // PI (left) -> 0 (right)
        val archX = cos(angle).toFloat() * 0.80f
        val archY = -sin(angle).toFloat() * 0.86f + 0.02f
        val isCrown = abs(t - 0.5f) < 0.26f
        val zSpan = if (isCrown) listOf(-0.18f, -0.06f, 0.06f, 0.18f) else listOf(-0.11f, 0f, 0.11f)
        for (zOff in zSpan) {
            pts += Point3D(archX, archY, zOff, Color.White, sizeScale = if (abs(zOff) < 0.08f) 1.0f else 0.84f)
        }
        if (i % 2 == 0) {
            // Subtle inner red cushion arch along crown
            val ix = cos(angle).toFloat() * 0.71f
            val iy = -sin(angle).toFloat() * 0.77f + 0.02f
            pts += Point3D(ix, iy, 0f, PausifyRed.copy(alpha = 0.85f), sizeScale = 0.78f)
        }
    }

    // 2. Tapered stems / yokes connecting headband smoothly into earcups
    for (side in listOf(-1f, 1f)) {
        for (k in 0..7) {
            val t = k / 7f
            val x = side * (0.80f + t * 0.04f)
            val y = 0.02f + t * 0.22f
            pts += Point3D(x, y, -0.07f, Color.White, sizeScale = 0.90f)
            pts += Point3D(x, y, 0.07f, Color.White, sizeScale = 0.90f)
        }
    }

    // 3. Layered 3D over-ear cups (inner plush cushion + metallic bezel + red domed driver)
    for (side in listOf(-1f, 1f)) {
        val cupCenterX = side * 0.74f
        val cupCenterY = 0.30f
        val ringSteps = 26
        val rz = 0.36f
        val ry = 0.44f

        for (i in 0 until ringSteps) {
            val a = (2.0 * PI * i / ringSteps).toFloat()
            val y = cupCenterY + sin(a) * ry
            val z = cos(a) * rz

            // Outer red acoustic ring
            pts += Point3D(cupCenterX + side * 0.16f, y, z, PausifyRed, sizeScale = 1.05f)
            // Sculpted white outer housing rim
            pts += Point3D(cupCenterX + side * 0.04f, cupCenterY + sin(a) * ry * 1.02f, z * 1.02f, Color.White, sizeScale = 0.94f)
            // Thick inner cushion ring
            pts += Point3D(cupCenterX - side * 0.08f, cupCenterY + sin(a) * ry * 0.88f, z * 0.88f, Color.White.copy(alpha = 0.78f), sizeScale = 0.86f)
            pts += Point3D(cupCenterX - side * 0.16f, cupCenterY + sin(a) * ry * 0.74f, z * 0.72f, Color.White.copy(alpha = 0.55f), sizeScale = 0.74f)
        }

        // Recessed driver mesh rings on outer faceplate
        for (rFrac in listOf(0.58f, 0.32f)) {
            val n = if (rFrac > 0.4f) 14 else 8
            for (i in 0 until n) {
                val a = (2.0 * PI * i / n).toFloat()
                pts += Point3D(
                    x = cupCenterX + side * 0.21f,
                    y = cupCenterY + sin(a) * ry * rFrac,
                    z = cos(a) * rz * rFrac,
                    baseColor = if (rFrac > 0.4f) Color.White.copy(alpha = 0.65f) else PausifyRed,
                    sizeScale = 0.78f
                )
            }
        }
        pts += Point3D(cupCenterX + side * 0.23f, cupCenterY, 0f, PausifyRed, sizeScale = 1.25f)
    }

    // 4. Animated dotted audio waveform flowing between left and right earcups
    val columns = 11
    for (col in 0 until columns) {
        val x = lerp(-0.46f, 0.46f, col / (columns - 1f))
        val isAccent = col % 2 == 1
        for (row in -2..2) {
            val baseY = row * 0.11f // Scaled dynamically in Canvas around cupCenterY
            pts += Point3D(
                x = x,
                y = baseY,
                z = 0f,
                baseColor = if (isAccent) PausifyRed else Color.White,
                sizeScale = if (row == 0) 1.05f else 0.82f,
                waveCol = col
            )
        }
    }

    return pts
}

private fun buildPrismPoints(): List<Point3D> {
    val pts = mutableListOf<Point3D>()

    // Crisp equilateral triangular prism extruded along Z
    val top = Triple(0f, -0.74f, 0f)
    val left = Triple(-0.66f, 0.48f, 0f)
    val right = Triple(0.66f, 0.48f, 0f)
    val halfDepth = 0.44f

    fun addEdge(a: Triple<Float, Float, Float>, b: Triple<Float, Float, Float>, steps: Int, color: Color, size: Float = 1.0f) {
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            pts += Point3D(
                x = lerp(a.first, b.first, t),
                y = lerp(a.second, b.second, t),
                z = lerp(a.third, b.third, t),
                baseColor = color,
                sizeScale = size
            )
        }
    }

    val frontTop = Triple(top.first, top.second, -halfDepth)
    val frontLeft = Triple(left.first, left.second, -halfDepth)
    val frontRight = Triple(right.first, right.second, -halfDepth)
    val backTop = Triple(top.first, top.second, halfDepth)
    val backLeft = Triple(left.first, left.second, halfDepth)
    val backRight = Triple(right.first, right.second, halfDepth)

    // Dense crisp outer edges
    addEdge(frontTop, frontLeft, 18, Color.White, 1.08f)
    addEdge(frontLeft, frontRight, 18, Color.White, 1.08f)
    addEdge(frontRight, frontTop, 18, Color.White, 1.08f)

    addEdge(backTop, backLeft, 18, Color.White.copy(alpha = 0.88f), 0.96f)
    addEdge(backLeft, backRight, 18, Color.White.copy(alpha = 0.88f), 0.96f)
    addEdge(backRight, backTop, 18, Color.White.copy(alpha = 0.88f), 0.96f)

    addEdge(frontTop, backTop, 12, Color.White, 1.02f)
    addEdge(frontLeft, backLeft, 12, Color.White, 1.02f)
    addEdge(frontRight, backRight, 12, Color.White, 1.02f)

    // Translucent crystal face dot lattice on front, left, and right facets
    for (u in 1..4) {
        val fu = u / 5f
        val z = lerp(-halfDepth, halfDepth, fu)
        for (v in 1..4) {
            val fv = v / 5f
            // Left glass facet
            pts += Point3D(
                x = lerp(top.first, left.first, fv),
                y = lerp(top.second, left.second, fv),
                z = z,
                baseColor = Color.White.copy(alpha = 0.28f),
                sizeScale = 0.62f
            )
            // Right glass facet
            pts += Point3D(
                x = lerp(top.first, right.first, fv),
                y = lerp(top.second, right.second, fv),
                z = z,
                baseColor = Color.White.copy(alpha = 0.28f),
                sizeScale = 0.62f
            )
        }
    }

    // Incoming bright white dotted light beam
    val entryX = -0.32f
    val entryY = -0.08f
    for (i in 0..14) {
        val t = i / 14f
        pts += Point3D(
            x = lerp(-1.24f, entryX, t),
            y = lerp(-0.16f, entryY, t),
            z = 0f,
            baseColor = Color.White,
            sizeScale = 1.10f,
            beamProgress = t * 0.34f
        )
    }

    // Glowing refraction node cluster at entry face
    for (a in 0 until 6) {
        val rad = a * (PI / 3.0).toFloat()
        pts += Point3D(
            x = entryX + cos(rad) * 0.045f,
            y = entryY + sin(rad) * 0.045f,
            z = 0f,
            baseColor = Color.White,
            sizeScale = 0.85f,
            beamProgress = 0.35f
        )
    }

    // Internal refracted beam expanding slightly toward exit face
    val exitX = 0.36f
    val exitY = 0.02f
    for (i in 1..8) {
        val t = i / 9f
        pts += Point3D(
            x = lerp(entryX, exitX, t),
            y = lerp(entryY, exitY, t),
            z = 0f,
            baseColor = lerp(Color.White, PausifyRed, t * 0.45f),
            sizeScale = 1.0f,
            beamProgress = 0.34f + t * 0.20f
        )
        if (i >= 4) {
            pts += Point3D(
                x = lerp(entryX, exitX, t),
                y = lerp(entryY, exitY + 0.08f, t),
                z = 0f,
                baseColor = Color.White.copy(alpha = 0.70f),
                sizeScale = 0.76f,
                beamProgress = 0.34f + t * 0.20f
            )
        }
    }

    // 6 dispersed spectral rays fanning smoothly out of the right face (classy Pausify palette)
    val rays = listOf(
        Pair(-0.24f, PausifyRed),
        Pair(-0.11f, Color(0xFFFF4D6D)),
        Pair(0.02f, Color(0xFFFF8A80)),
        Pair(0.15f, Color(0xFFFFD180)),
        Pair(0.28f, Color(0xFFE0E0E0)),
        Pair(0.41f, Color(0xFF9E9E9E))
    )
    for ((dy, rayColor) in rays) {
        for (i in 0..13) {
            val t = i / 13f
            pts += Point3D(
                x = lerp(exitX, 1.24f, t),
                y = exitY + dy * (0.20f + t * 1.05f),
                z = 0f,
                baseColor = rayColor,
                sizeScale = 0.94f,
                beamProgress = 0.54f + t * 0.46f
            )
        }
    }

    return pts
}
