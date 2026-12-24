package com.rohit.voicepause.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.google.android.filament.LightManager
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.Scene
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Both GLBs have earcups along Z; ~58 deg yaw presents a 3/4 hero angle showing both cups
private const val REST_YAW_DEG = 58f
private const val REST_PITCH_DEG = 6f
private const val IDLE_RETURN_DELAY_MS = 2_000L

private fun axisAngleQuat(ax: Float, ay: Float, az: Float, deg: Float): Quaternion {
    val halfRad = Math.toRadians(deg.toDouble()) * 0.5
    val s = sin(halfRad).toFloat()
    return Quaternion(x = ax * s, y = ay * s, z = az * s, w = cos(halfRad).toFloat())
}

private fun mulQuat(a: Quaternion, b: Quaternion): Quaternion {
    val x = a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y
    val y = a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x
    val z = a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w
    val w = a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z
    val len = sqrt(x * x + y * y + z * z + w * w).coerceAtLeast(1e-6f)
    return Quaternion(x / len, y / len, z / len, w / len)
}

private fun restingOrientation(): Quaternion =
    mulQuat(axisAngleQuat(1f, 0f, 0f, REST_PITCH_DEG), axisAngleQuat(0f, 1f, 0f, REST_YAW_DEG))

fun hasGlbModelAsset(context: Context, fileName: String): Boolean = try {
    val entries = context.assets.list("models") ?: emptyArray()
    fileName in entries
} catch (_: Exception) {
    false
}

/**
 * Renders the textured solid 3D Kraken headphones (.glb) via Google Filament (SceneView 2.3.0).
 *
 * Crash safety:
 * - Uses Scene's own managed View (avoids manual View teardown race).
 * - Creates ALL child nodes inside a single `rememberNodes {}` block (prevents double-destroy).
 * - Applies transform updates strictly inside `onFrame` (never touches native entities mid-dispose).
 */
@Composable
fun Model3DViewer(
    activeGlbFileName: String?,
    isActive: Boolean,
    isMusicPlaying: Boolean,
    albumArt: Bitmap? = null,
    spinTrigger: Int = 0,
    spinDirection: Int = 1,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasStudio = remember { hasGlbModelAsset(context, "headphones.glb") }
    val hasRetro = remember { hasGlbModelAsset(context, "cassette_headphones.glb") }
    val showModel = activeGlbFileName != null &&
        ((activeGlbFileName == "headphones.glb" && hasStudio) ||
            (activeGlbFileName == "cassette_headphones.glb" && hasRetro))
    val currentGlb by rememberUpdatedState(activeGlbFileName)

    val view = LocalView.current
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    val cameraNode = rememberCameraNode(engine) {
        position = Position(x = 0f, y = 0f, z = 2.95f)
        lookAt(Position(x = 0f, y = 0f, z = 0f))
    }

    // Balanced neutral studio 3-point rig so PBR materials stay vibrant on OLED black
    val keyLight = rememberMainLightNode(engine) {
        intensity = 68_000f
        rotation = Rotation(x = -28f, y = 32f, z = 0f)
    }

    // Single ownership container preloading both GLBs — instant switching with zero Filament crash
    val studioNodeRef = remember { arrayOfNulls<ModelNode>(1) }
    val retroNodeRef = remember { arrayOfNulls<ModelNode>(1) }
    val studioBaseScale = remember { floatArrayOf(1f) }
    val retroBaseScale = remember { floatArrayOf(1f) }

    val childNodes = rememberNodes {
        if (hasStudio) {
            val instance = try {
                modelLoader.createModelInstance(assetFileLocation = "models/headphones.glb")
            } catch (_: Exception) {
                null
            }
            if (instance != null) {
                val node = ModelNode(
                    modelInstance = instance,
                    scaleToUnits = 1.64f,
                    centerOrigin = Position(0f, 0f, 0f),
                    autoAnimate = false
                )
                studioBaseScale[0] = node.scale.x
                node.position = Position(0f, 0f, 0f)
                node.isVisible = activeGlbFileName == "headphones.glb"
                studioNodeRef[0] = node
                add(node)
            }
        }
        if (hasRetro) {
            val instance = try {
                modelLoader.createModelInstance(assetFileLocation = "models/cassette_headphones.glb")
            } catch (_: Exception) {
                null
            }
            if (instance != null) {
                val node = ModelNode(
                    modelInstance = instance,
                    scaleToUnits = 1.72f,
                    centerOrigin = Position(0f, 0f, 0f),
                    autoAnimate = false
                )
                retroBaseScale[0] = node.scale.x
                node.position = Position(0f, 0f, 0f)
                node.isVisible = activeGlbFileName == "cassette_headphones.glb"
                retroNodeRef[0] = node
                add(node)
            }
        }
        // Crisp cool-white rim light from behind to separate dark leather/plastic edges from #000000
        add(
            LightNode(
                engine = engine,
                type = LightManager.Type.DIRECTIONAL,
                apply = {
                    color(0.92f, 0.95f, 1.0f)
                    intensity(46_000f)
                    direction(-0.62f, -0.30f, 0.72f)
                    castShadows(false)
                }
            )
        )
        // Neutral front-low fill to keep carbon weave, brushed gunmetal & red accents rich
        add(
            LightNode(
                engine = engine,
                type = LightManager.Type.DIRECTIONAL,
                apply = {
                    color(1.0f, 0.99f, 0.97f)
                    intensity(30_000f)
                    direction(0.25f, 0.35f, -0.90f)
                    castShadows(false)
                }
            )
        )
    }

    val targetActivity = if (isActive && isMusicPlaying) 1f else 0f
    val activityLevel by animateFloatAsState(
        targetValue = targetActivity,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "glbActivity"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "glbAnim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3600),
            repeatMode = RepeatMode.Restart
        ),
        label = "glbPhase"
    )

    // Screen-space quaternion orientation avoids Euler gimbal/axis-swap when front-faced
    var orientation by remember { mutableStateOf(restingOrientation()) }
    var velYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var isSpinBoost by remember { mutableStateOf(false) }
    var idleYawDir by remember { mutableFloatStateOf(1f) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    var tapPulse by remember { mutableFloatStateOf(0f) }
    var frameNowMs by remember { mutableLongStateOf(0L) }

    val artAlpha by animateFloatAsState(
        targetValue = when {
            !showModel || albumArt == null -> 0f
            isMusicPlaying -> 0.62f
            else -> 0.38f
        },
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "albumArtAlpha"
    )
    val artImage = remember(albumArt) {
        albumArt?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    // Fast spin-down with haptic feedback on Homepage activate (+) or deactivate (-)
    LaunchedEffect(spinTrigger) {
        if (spinTrigger <= 0) return@LaunchedEffect
        val dir = if (spinDirection < 0) -1f else 1f
        isDragging = false
        isSpinBoost = true
        idleYawDir = dir
        velYaw = dir * 1_080f
        velPitch = 0f
        tapPulse = 0.9f
        lastInteractionMs = frameNowMs
        val haptic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(haptic)
    }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                val nowMs = nanos / 1_000_000L
                frameNowMs = nowMs

                if (tapPulse > 0.001f) {
                    tapPulse *= (1f - (dt * 9f).coerceIn(0f, 0.5f))
                } else {
                    tapPulse = 0f
                }

                if (!isDragging) {
                    if (abs(velYaw) > 0.01f) {
                        orientation = mulQuat(axisAngleQuat(0f, 1f, 0f, velYaw * dt), orientation)
                    }
                    if (abs(velPitch) > 0.01f) {
                        orientation = mulQuat(axisAngleQuat(1f, 0f, 0f, velPitch * dt), orientation)
                    }

                    val baseDamping = if (isSpinBoost) 0.962f else 0.91f
                    val damping = baseDamping.pow(dt * 60f)
                    velYaw *= damping
                    velPitch *= damping

                    if (isSpinBoost && abs(velYaw) < 28f) {
                        isSpinBoost = false
                        velYaw = 0f
                        lastInteractionMs = 0L
                    }

                    val idle = !isSpinBoost && lastInteractionMs > 0L && nowMs - lastInteractionMs >= IDLE_RETURN_DELAY_MS
                    if (idle) {
                        // Gracefully self-right upright without snapping yaw back
                        val q = orientation
                        val ux = 2f * (q.x * q.y - q.w * q.z)
                        val uy = 1f - 2f * (q.x * q.x + q.z * q.z)
                        val uz = 2f * (q.y * q.z + q.w * q.x)
                        val ax = -uz
                        val az = ux
                        val sinA = sqrt(ax * ax + az * az)
                        if (sinA > 0.003f) {
                            val angleDeg = Math.toDegrees(atan2(sinA, uy).toDouble()).toFloat()
                            val stepDeg = angleDeg * (dt * 3.0f).coerceIn(0f, 1f)
                            orientation = mulQuat(axisAngleQuat(ax / sinA, 0f, az / sinA, stepDeg), orientation)
                        } else {
                            lastInteractionMs = 0L
                        }
                    } else if (!isSpinBoost && lastInteractionMs == 0L) {
                        // Calm continuous axial rotation while levitating in idle state
                        orientation = mulQuat(axisAngleQuat(0f, 1f, 0f, idleYawDir * 20f * dt), orientation)
                        val q = orientation
                        val ux = 2f * (q.x * q.y - q.w * q.z)
                        val uy = 1f - 2f * (q.x * q.x + q.z * q.z)
                        val uz = 2f * (q.y * q.z + q.w * q.x)
                        val ax = -uz
                        val az = ux
                        val sinA = sqrt(ax * ax + az * az)
                        if (sinA > 0.003f) {
                            val angleDeg = Math.toDegrees(atan2(sinA, uy).toDouble()).toFloat()
                            val stepDeg = angleDeg * (dt * 1.8f).coerceIn(0f, 1f)
                            orientation = mulQuat(axisAngleQuat(ax / sinA, 0f, az / sinA, stepDeg), orientation)
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (showModel) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures {
                                lastInteractionMs = frameNowMs
                                tapPulse = 1f
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    isSpinBoost = false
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
                                    val sens = 0.42f
                                    // Always rotate in screen space so front-faced drags tilt naturally on X & Y
                                    val dYaw = dragAmount.x * sens
                                    val dPitch = dragAmount.y * sens
                                    orientation = mulQuat(axisAngleQuat(0f, 1f, 0f, dYaw), orientation)
                                    orientation = mulQuat(axisAngleQuat(1f, 0f, 0f, dPitch), orientation)
                                    velYaw = (dYaw * 48f).coerceIn(-360f, 360f)
                                    velPitch = (dPitch * 48f).coerceIn(-240f, 240f)
                                }
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        // Larger, crisper dimmed album art with wide OLED black radial vignette behind the headset
        Crossfade(
            targetState = if (showModel) artImage else null,
            animationSpec = tween(durationMillis = 700),
            modifier = Modifier.fillMaxSize(),
            label = "albumArtBg"
        ) { bitmap ->
            if (bitmap != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(8.dp)
                            .graphicsLayer {
                                alpha = artAlpha
                                scaleX = 1.24f
                                scaleY = 1.24f
                            }
                    )
                    // Wide radial vignette melting gently into #000000 on edges
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    0.0f to Color.Black.copy(alpha = 0.14f),
                                    0.58f to Color.Black.copy(alpha = 0.42f),
                                    0.88f to Color.Black.copy(alpha = 0.86f),
                                    1.0f to Color.Black
                                )
                            )
                    )
                    // Soft top & bottom fade so text and controls stay sharp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black,
                                    0.10f to Color.Transparent,
                                    0.90f to Color.Transparent,
                                    1.0f to Color.Black
                                )
                            )
                    )
                }
            }
        }

        Scene(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            modelLoader = modelLoader,
            cameraNode = cameraNode,
            mainLightNode = keyLight,
            childNodes = childNodes,
            isOpaque = false,
            onFrame = {
                val bobY = sin(phase) * 0.055f
                val pulseScale = 1f + sin(phase * 2.5f) * 0.035f * activityLevel + tapPulse * 0.085f

                val showStudio = currentGlb == "headphones.glb"
                val showRetro = currentGlb == "cassette_headphones.glb"

                studioNodeRef[0]?.let { node ->
                    node.isVisible = showStudio
                    if (showStudio) {
                        node.position = Position(x = 0f, y = bobY, z = 0f)
                        node.quaternion = orientation
                        val s = studioBaseScale[0] * pulseScale
                        node.scale = Direction(x = s, y = s, z = s)
                    }
                }
                retroNodeRef[0]?.let { node ->
                    node.isVisible = showRetro
                    if (showRetro) {
                        node.position = Position(x = 0f, y = bobY, z = 0f)
                        node.quaternion = orientation
                        val s = retroBaseScale[0] * pulseScale
                        node.scale = Direction(x = s, y = s, z = s)
                    }
                }
            }
        )
    }
}
