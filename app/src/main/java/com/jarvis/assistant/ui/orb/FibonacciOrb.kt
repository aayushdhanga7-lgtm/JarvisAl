package com.jarvis.assistant.ui.orb

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class OrbVisualState(val displayLabel: String) {
    STANDBY("STANDBY"),
    WAKE_ARMED("WAKE ARMED"),
    LISTENING("LISTENING"),
    THINKING("THINKING"),
    SPEAKING("SPEAKING"),
    RECONNECTING("RECONNECTING"),
    ERROR("OFFLINE")
}

enum class OrbModelStyle(val label: String, val subtitle: String) {
    ARC_SPHERE("ARC SPHERE", "700-node neural sphere + gyro rings + HUD ticks"),
    TORUS_CORE("QUANTUM TORUS", "3D rotating torus vortex lattice + stabilizer rings"),
    HELIX_SPHERE("ORBITAL HELIX", "Triple-ribbon 3D helical matrix + inner nucleus");

    fun next(): OrbModelStyle {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

private data class CorePoint(val x: Float, val y: Float, val z: Float, val lat: Float, val lon: Float)

private const val PARTICLE_COUNT = 700
private const val GYRO_SEGMENTS = 64
private const val HUD_TICK_COUNT = 60
private const val EQ_TICK_COUNT = 72

private fun generateFibonacciSphere(count: Int): List<CorePoint> {
    val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
    return List(count) { i ->
        val y = 1f - (i.toFloat() / (count - 1).toFloat()) * 2f
        val r = sqrt((1f - y * y).coerceAtLeast(0f))
        val theta = goldenAngle * i.toFloat()
        CorePoint(x = cos(theta) * r, y = y, z = sin(theta) * r, lat = y, lon = theta)
    }
}

/**
 * Generates a 3D Torus Knot / Vortex Ring with exactly 700 particles.
 */
private fun generateQuantumTorus(count: Int): List<CorePoint> {
    val majorR = 0.72f
    val minorR = 0.28f
    return List(count) { i ->
        val t = i.toFloat() / count.toFloat()
        val u = t * (2.0 * PI * 14.0).toFloat()
        val v = t * (2.0 * PI * 3.0).toFloat() + (i % 19) * 0.33f
        val cosV = cos(v)
        val r = majorR + minorR * cosV
        val x = r * cos(u)
        val z = r * sin(u)
        val y = minorR * sin(v)
        CorePoint(x = x, y = y, z = z, lat = sin(v), lon = u)
    }
}

/**
 * Generates a 3D triple-ribbon spherical helix lattice with exactly 700 particles.
 */
private fun generateHelixSphere(count: Int): List<CorePoint> {
    val ribbons = 3
    return List(count) { i ->
        val ribbon = i % ribbons
        val idxInRibbon = i / ribbons
        val totalPerRibbon = (count / ribbons).coerceAtLeast(1)
        val u = idxInRibbon.toFloat() / totalPerRibbon.toFloat()
        val lat = 1f - u * 2f
        val envelope = sqrt((1f - lat * lat).coerceAtLeast(0.02f))
        val twists = 5.5f
        val angle = u * (2.0 * PI * twists).toFloat() + ribbon * ((2.0 * PI / ribbons).toFloat())
        val radius = envelope * 0.96f
        CorePoint(
            x = cos(angle) * radius,
            y = lat * 0.98f,
            z = sin(angle) * radius,
            lat = lat,
            lon = angle
        )
    }
}

/**
 * Precomputes sparse geometric constellation edges between nearby Fibonacci nodes
 * for an ultra-crisp 3D geodesic neural mesh without heavy per-frame O(N^2) math.
 */
private fun buildConstellationEdges(points: List<CorePoint>, maxDistSq: Float, maxEdges: Int): IntArray {
    val edges = ArrayList<Int>(maxEdges * 2)
    val n = points.size
    var count = 0
    for (i in 0 until n step 2) {
        val a = points[i]
        var linkedForNode = 0
        for (j in i + 1 until n) {
            val b = points[j]
            val dx = a.x - b.x
            val dy = a.y - b.y
            val dz = a.z - b.z
            val dSq = dx * dx + dy * dy + dz * dz
            if (dSq in 0.008f..maxDistSq) {
                edges.add(i)
                edges.add(j)
                linkedForNode++
                count++
                if (linkedForNode >= 2 || count >= maxEdges) break
            }
        }
        if (count >= maxEdges) break
    }
    return edges.toIntArray()
}

/**
 * Upgraded pure monochrome 3D Jarvis holographic core:
 * - 700 individual particles with true perspective projection
 * - 3 selectable 3D models (Arc Sphere, Quantum Torus, Orbital Helix)
 * - Counter-rotating 3D gyroscope orbital rings & inner nucleus
 * - Precision HUD calibration reticle + audio-reactive radial equalizer spikes
 * - Touch drag to spin/tilt the 3D hologram freely with smooth inertia
 * Zero neon glow, zero colorful gradients — crisp futuristic monochrome precision.
 */
@Composable
fun FibonacciOrb(
    state: OrbVisualState,
    audioLevel: Float,
    particleColor: Color,
    mutedParticleColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    modelStyle: OrbModelStyle = OrbModelStyle.ARC_SPHERE
) {
    val spherePoints = remember { generateFibonacciSphere(PARTICLE_COUNT) }
    val torusPoints = remember { generateQuantumTorus(PARTICLE_COUNT) }
    val helixPoints = remember { generateHelixSphere(PARTICLE_COUNT) }

    val sphereEdges = remember(spherePoints) { buildConstellationEdges(spherePoints, maxDistSq = 0.036f, maxEdges = 260) }
    val helixEdges = remember(helixPoints) { buildConstellationEdges(helixPoints, maxDistSq = 0.048f, maxEdges = 240) }

    val projected = remember { Array(PARTICLE_COUNT) { FloatArray(4) } } // sx, sy, depth, radius

    val points = when (modelStyle) {
        OrbModelStyle.ARC_SPHERE -> spherePoints
        OrbModelStyle.TORUS_CORE -> torusPoints
        OrbModelStyle.HELIX_SPHERE -> helixPoints
    }
    val edges = when (modelStyle) {
        OrbModelStyle.ARC_SPHERE -> sphereEdges
        OrbModelStyle.HELIX_SPHERE -> helixEdges
        OrbModelStyle.TORUS_CORE -> IntArray(0)
    }

    // Interactive touch-orbit offsets
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "orb_audio"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_motion")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 26000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val fastPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_fast_pulse"
    )
    val gyroSpin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_gyro"
    )

    val stateDescription = when (state) {
        OrbVisualState.STANDBY -> "Jarvis 3D ${modelStyle.label} in standby. Drag to rotate, tap to start live voice."
        OrbVisualState.WAKE_ARMED -> "Jarvis wake word armed. Say Hey Jarvis or tap to speak."
        OrbVisualState.LISTENING -> "Jarvis is listening. Tap to stop."
        OrbVisualState.THINKING -> "Jarvis is thinking."
        OrbVisualState.SPEAKING -> "Jarvis is speaking. Tap to interrupt or stop."
        OrbVisualState.RECONNECTING -> "Jarvis is reconnecting."
        OrbVisualState.ERROR -> "Jarvis is offline. Tap to retry or check Settings."
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .semantics { contentDescription = stateDescription }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragYaw += dragAmount.x * 0.0085f
                    dragPitch = (dragPitch + dragAmount.y * 0.0085f).coerceIn(-1.2f, 1.2f)
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val baseRadius = minDim * 0.34f

            val speedMult = when (state) {
                OrbVisualState.STANDBY -> 1.0f
                OrbVisualState.WAKE_ARMED -> 1.4f
                OrbVisualState.LISTENING -> 2.1f
                OrbVisualState.THINKING -> 3.5f
                OrbVisualState.SPEAKING -> 2.4f
                OrbVisualState.RECONNECTING -> 2.9f
                OrbVisualState.ERROR -> 0.4f
            }

            val rotY = phase * speedMult + dragYaw
            val autoPitch = when (modelStyle) {
                OrbModelStyle.TORUS_CORE -> 0.58f + sin(phase * 0.8f) * 0.25f
                OrbModelStyle.HELIX_SPHERE -> 0.22f + sin(phase * 0.7f) * 0.32f
                OrbModelStyle.ARC_SPHERE -> sin(phase * 0.7f + 0.4f) * when (state) {
                    OrbVisualState.THINKING -> 0.55f
                    OrbVisualState.LISTENING -> 0.36f
                    else -> 0.24f
                }
            }
            val rotX = autoPitch + dragPitch

            val cosY = cos(rotY)
            val sinY = sin(rotY)
            val cosX = cos(rotX)
            val sinX = sin(rotX)

            val breathing = when (state) {
                OrbVisualState.STANDBY -> 1f + sin(fastPulse) * 0.016f
                OrbVisualState.WAKE_ARMED -> 1f + sin(fastPulse * 1.2f) * 0.024f
                OrbVisualState.LISTENING -> 1f + smoothedAudio * 0.14f + sin(fastPulse * 1.5f) * 0.02f
                OrbVisualState.THINKING -> 0.94f + sin(fastPulse * 2.4f) * 0.042f
                OrbVisualState.SPEAKING -> 1f + smoothedAudio * 0.18f + sin(fastPulse * 2.0f) * 0.025f
                OrbVisualState.RECONNECTING -> 0.92f + sin(fastPulse * 3.0f) * 0.048f
                OrbVisualState.ERROR -> 0.88f
            }

            // 1. Outer precision HUD calibration reticle + audio-reactive equalizer ticks
            drawHudReticle(
                cx = cx,
                cy = cy,
                radius = baseRadius * (1.28f + smoothedAudio * 0.08f),
                rotation = -phase * 0.55f,
                pulse = fastPulse,
                audioLevel = smoothedAudio,
                state = state,
                primary = particleColor,
                muted = mutedParticleColor
            )

            // 2. Inner counter-rotating 3D Gyroscope Core Rings
            val gyroSpeed = if (state == OrbVisualState.THINKING) 2.2f else 1.0f
            drawGyroRing3D(
                cx = cx, cy = cy,
                radius = baseRadius * (0.62f + smoothedAudio * 0.08f),
                yaw = -gyroSpin * gyroSpeed + dragYaw * 0.6f,
                pitch = 0.72f + sin(gyroSpin) * 0.35f + dragPitch * 0.6f,
                roll = 0.45f,
                color = particleColor.copy(alpha = 0.32f),
                strokePx = 1.1.dp.toPx()
            )
            drawGyroRing3D(
                cx = cx, cy = cy,
                radius = baseRadius * (0.48f + smoothedAudio * 0.06f),
                yaw = gyroSpin * 1.35f * gyroSpeed + dragYaw * 0.8f,
                pitch = -0.88f + cos(gyroSpin * 0.9f) * 0.3f + dragPitch * 0.8f,
                roll = -0.62f,
                color = mutedParticleColor.copy(alpha = 0.42f),
                strokePx = 0.9.dp.toPx()
            )
            // Outer sleek tilted orbital track around the sphere
            drawGyroRing3D(
                cx = cx, cy = cy,
                radius = baseRadius * 1.14f,
                yaw = phase * 0.65f + dragYaw,
                pitch = 1.24f + sin(phase * 0.5f) * 0.14f + dragPitch,
                roll = 0.2f,
                color = mutedParticleColor.copy(alpha = 0.22f),
                strokePx = 0.85.dp.toPx()
            )

            // Minimal geometric center nucleus dot + crosshairs
            val corePulseR = (3.5.dp.toPx() + smoothedAudio * 4.dp.toPx()) *
                if (state == OrbVisualState.THINKING) (0.85f + sin(fastPulse * 3f) * 0.25f) else 1f
            drawCircle(
                color = particleColor.copy(alpha = 0.22f),
                radius = corePulseR * 2.1f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.9.dp.toPx())
            )
            drawCircle(
                color = particleColor.copy(alpha = 0.92f),
                radius = corePulseR * 0.7f,
                center = Offset(cx, cy)
            )

            // 3. Project all 700 3D particles
            val baseDotPx = (minDim * 0.0076f).coerceIn(1.6f, 3.8f)
            val cameraDist = 3.2f

            for (i in 0 until PARTICLE_COUNT) {
                val p = points[i]

                val disp = when (state) {
                    OrbVisualState.STANDBY -> sin(p.lat * 3f - fastPulse) * 0.008f
                    OrbVisualState.WAKE_ARMED -> sin(p.lat * 4f - fastPulse * 2f) * 0.022f
                    OrbVisualState.LISTENING -> {
                        sin(p.lat * 6f - fastPulse * 3.4f + p.lon * 0.5f) * (0.022f + smoothedAudio * 0.14f)
                    }
                    OrbVisualState.THINKING -> {
                        sin(p.lat * 8f + fastPulse * 4.2f) * cos(p.lon * 2f - fastPulse * 2f) * 0.092f
                    }
                    OrbVisualState.SPEAKING -> {
                        (sin(p.lat * 5f + fastPulse * 4.8f) + cos(p.lon * 3f - fastPulse * 3f) * 0.5f) *
                            (0.028f + smoothedAudio * 0.16f)
                    }
                    OrbVisualState.RECONNECTING -> if (sin(p.lat * 10f - fastPulse * 5f) > 0.2f) 0.045f else -0.04f
                    OrbVisualState.ERROR -> if (i % 3 == 0) -0.03f else 0.01f
                }

                val rScale = breathing + disp
                val px = p.x * rScale
                val py = p.y * rScale
                val pz = p.z * rScale

                // Rotate around Y axis
                val x1 = px * cosY + pz * sinY
                val z1 = -px * sinY + pz * cosY

                // Rotate around X axis
                val y2 = py * cosX - z1 * sinX
                val z2 = py * sinX + z1 * cosX

                val persp = cameraDist / (cameraDist - z2)
                val sx = cx + x1 * baseRadius * persp
                val sy = cy + y2 * baseRadius * persp
                val depthNorm = ((z2 + 1.25f) / 2.5f).coerceIn(0f, 1f)

                val dotRadius = baseDotPx * (0.42f + depthNorm * 0.96f) *
                    (1f + smoothedAudio * 0.22f * depthNorm)

                val slot = projected[i]
                slot[0] = sx
                slot[1] = sy
                slot[2] = depthNorm
                slot[3] = dotRadius
            }

            // 4. Subtle front-hemisphere neural constellation mesh lines
            if (edges.isNotEmpty()) {
                val meshBaseAlpha = when (state) {
                    OrbVisualState.THINKING -> 0.24f
                    OrbVisualState.SPEAKING -> 0.18f + smoothedAudio * 0.12f
                    OrbVisualState.LISTENING -> 0.14f + smoothedAudio * 0.10f
                    else -> 0.09f
                }
                val lineStroke = 0.7.dp.toPx()
                var e = 0
                while (e + 1 < edges.size) {
                    val a = projected[edges[e]]
                    val b = projected[edges[e + 1]]
                    val avgDepth = (a[2] + b[2]) * 0.5f
                    if (avgDepth > 0.42f) {
                        val alpha = ((avgDepth - 0.35f) * meshBaseAlpha * 1.8f).coerceIn(0.03f, 0.34f)
                        drawLine(
                            color = particleColor.copy(alpha = alpha),
                            start = Offset(a[0], a[1]),
                            end = Offset(b[0], b[1]),
                            strokeWidth = lineStroke
                        )
                    }
                    e += 2
                }
            }

            // 5. Back-pass particles (muted grayscale depth)
            for (i in 0 until PARTICLE_COUNT) {
                val slot = projected[i]
                val depth = slot[2]
                if (depth < 0.48f) {
                    val alpha = (0.12f + depth * 0.70f).coerceIn(0.10f, 0.45f)
                    drawCircle(
                        color = mutedParticleColor.copy(alpha = alpha),
                        radius = slot[3],
                        center = Offset(slot[0], slot[1])
                    )
                }
            }

            // 6. Front-pass particles (crisp high-contrast monochrome)
            for (i in 0 until PARTICLE_COUNT) {
                val slot = projected[i]
                val depth = slot[2]
                if (depth >= 0.48f) {
                    val alpha = (0.50f + (depth - 0.48f) * 0.96f).coerceIn(0.50f, 1.0f)
                    drawCircle(
                        color = particleColor.copy(alpha = alpha),
                        radius = slot[3],
                        center = Offset(slot[0], slot[1])
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawHudReticle(
    cx: Float,
    cy: Float,
    radius: Float,
    rotation: Float,
    pulse: Float,
    audioLevel: Float,
    state: OrbVisualState,
    primary: Color,
    muted: Color
) {
    // Hairline outer segmented arcs (4 crisp quadrants)
    val arcStroke = 1.dp.toPx()
    val arcSize = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
    val topLeft = Offset(cx - radius, cy - radius)
    val rotDeg = (rotation * 180.0 / PI).toFloat()
    val arcAlpha = if (state == OrbVisualState.STANDBY) 0.16f else 0.34f
    for (q in 0 until 4) {
        drawArc(
            color = muted.copy(alpha = arcAlpha),
            startAngle = rotDeg + q * 90f + 14f,
            sweepAngle = 62f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = arcStroke, cap = StrokeCap.Round)
        )
    }

    // Fine compass degree ticks around outer perimeter
    for (i in 0 until HUD_TICK_COUNT) {
        val angle = rotation * 0.5f + i * (2.0 * PI / HUD_TICK_COUNT).toFloat()
        val isMajor = i % 15 == 0
        val isMid = i % 5 == 0
        val innerR = radius * if (isMajor) 0.955f else if (isMid) 0.975f else 0.985f
        val outerR = radius * if (isMajor) 1.03f else 1.005f
        val cosA = cos(angle)
        val sinA = sin(angle)
        drawLine(
            color = (if (isMajor) primary else muted).copy(alpha = if (isMajor) 0.55f else 0.20f),
            start = Offset(cx + cosA * innerR, cy + sinA * innerR),
            end = Offset(cx + cosA * outerR, cy + sinA * outerR),
            strokeWidth = if (isMajor) 1.4.dp.toPx() else 0.8.dp.toPx()
        )
    }

    // Audio-reactive radial equalizer spikes when Listening / Speaking / Wake Armed
    if (state == OrbVisualState.LISTENING || state == OrbVisualState.SPEAKING || state == OrbVisualState.WAKE_ARMED) {
        val baseAmp = if (state == OrbVisualState.WAKE_ARMED) 0.03f else (0.04f + audioLevel * 0.18f)
        for (i in 0 until EQ_TICK_COUNT) {
            val angle = i * (2.0 * PI / EQ_TICK_COUNT).toFloat() - rotation
            val wave = ((sin(angle * 6f + pulse * 4f) + cos(angle * 4f - pulse * 3f)) * 0.5f + 0.5f)
            val len = radius * baseAmp * (0.3f + wave * 0.85f)
            val r0 = radius * 1.045f
            val r1 = r0 + len
            val cosA = cos(angle)
            val sinA = sin(angle)
            drawLine(
                color = primary.copy(alpha = (0.28f + wave * 0.52f).coerceIn(0.22f, 0.82f)),
                start = Offset(cx + cosA * r0, cy + sinA * r0),
                end = Offset(cx + cosA * r1, cy + sinA * r1),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawGyroRing3D(
    cx: Float,
    cy: Float,
    radius: Float,
    yaw: Float,
    pitch: Float,
    roll: Float,
    color: Color,
    strokePx: Float
) {
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosP = cos(pitch)
    val sinP = sin(pitch)
    val cosR = cos(roll)
    val sinR = sin(roll)
    val cameraDist = 3.2f
    val path = Path()

    for (s in 0..GYRO_SEGMENTS) {
        val a = (s.toFloat() / GYRO_SEGMENTS.toFloat()) * (2.0 * PI).toFloat()
        val x0 = cos(a)
        val y0 = sin(a) * 0f
        val z0 = sin(a)

        // Roll
        val xr = x0 * cosR - y0 * sinR
        val yr = x0 * sinR + y0 * cosR
        val zr = z0

        // Yaw (Y)
        val x1 = xr * cosY + zr * sinY
        val z1 = -xr * sinY + zr * cosY

        // Pitch (X)
        val y2 = yr * cosP - z1 * sinP
        val z2 = yr * sinP + z1 * cosP

        val persp = cameraDist / (cameraDist - z2)
        val sx = cx + x1 * radius * persp
        val sy = cy + y2 * radius * persp

        if (s == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
    }
    drawPath(path = path, color = color, style = Stroke(width = strokePx))
}
