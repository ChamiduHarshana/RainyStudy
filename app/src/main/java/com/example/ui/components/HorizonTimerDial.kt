package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalGlassPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class CelestialBodyMode(
    val id: String,
    val label: String,
    val sceneSubtitle: String,
) {
    SUN("SUN", "Sunset", "Sunset into sea"),
    MOON("MOON", "Moonset", "Moonset over sea");

    companion object {
        fun fromId(raw: String?): CelestialBodyMode =
            entries.firstOrNull { it.id == raw } ?: SUN
    }
}

@Composable
fun HorizonTimerDial(
    remainingSeconds: Int,
    progress: Float,
    modeLabel: String,
    isBreak: Boolean,
    isRunning: Boolean,
    celestialBody: CelestialBodyMode,
    onSelectCelestialBody: (CelestialBodyMode) -> Unit,
    modifier: Modifier = Modifier,
    dialSize: Dp = 264.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current

    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "horizon_progress",
    )
    val moonWeight by animateFloatAsState(
        targetValue = if (celestialBody == CelestialBodyMode.MOON) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "sun_moon_blend",
    )

    val transition = rememberInfiniteTransition(label = "horizon_ocean")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val shimmerPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_phase",
    )

    val ringPrimary by animateColorAsState(
        targetValue = when {
            isBreak -> palette.successColor
            celestialBody == CelestialBodyMode.SUN -> lerp(Color(0xFFFBBF24), palette.accentPrimary, 0.35f)
            else -> lerp(Color(0xFF93C5FD), palette.accentPrimary, 0.45f)
        },
        animationSpec = tween(durationMillis = 600),
        label = "ring_primary",
    )
    val ringSecondary by animateColorAsState(
        targetValue = when {
            isBreak -> palette.orbSecondary
            celestialBody == CelestialBodyMode.SUN -> Color(0xFFFB7185)
            else -> palette.accentSecondary
        },
        animationSpec = tween(durationMillis = 600),
        label = "ring_secondary",
    )

    val clipCirclePath = remember { Path() }
    val wavePath = remember { Path() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(dialSize)
                .graphicsLayer { },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val strokeWidth = 12.dp.toPx()
                val ringInset = strokeWidth / 2f + 12.dp.toPx()
                val arcSize = Size(size.width - ringInset * 2f, size.height - ringInset * 2f)
                val arcTopLeft = Offset(ringInset, ringInset)
                val innerRadius = (size.minDimension / 2f - ringInset - strokeWidth * 0.72f).coerceAtLeast(40f)

                // Outer celestial glow halo
                val haloColor = lerp(Color(0xFFF59E0B), Color(0xFF60A5FA), moonWeight)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(haloColor, ringPrimary, 0.35f).copy(alpha = if (isRunning) 0.28f else 0.14f),
                            ringSecondary.copy(alpha = if (isRunning) 0.10f else 0.03f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension * 0.50f,
                    ),
                    radius = size.minDimension * 0.50f,
                    center = center,
                )

                // Clipped inner horizon scene inside the circular dial
                clipCirclePath.reset()
                clipCirclePath.addOval(
                    Rect(
                        left = center.x - innerRadius,
                        top = center.y - innerRadius,
                        right = center.x + innerRadius,
                        bottom = center.y + innerRadius,
                    )
                )

                clipPath(clipCirclePath) {
                    val dialTop = center.y - innerRadius
                    val dialBottom = center.y + innerRadius
                    val horizonY = center.y + innerRadius * 0.24f

                    // Sky gradient smoothly morphing between Sunset & Moonset and deepening with progress
                    val sunSkyTop = lerp(Color(0xFF171834), Color(0xFF0E1024), animatedProgress)
                    val sunSkyMid = lerp(Color(0xFF472546), Color(0xFF331932), animatedProgress)
                    val sunSkyHorizon = lerp(Color(0xFFE07A48), Color(0xFFB44C3B), animatedProgress)

                    val moonSkyTop = Color(0xFF070D1D)
                    val moonSkyMid = Color(0xFF112140)
                    val moonSkyHorizon = lerp(Color(0xFF284F78), Color(0xFF1B3554), animatedProgress)

                    val skyTop = lerp(lerp(sunSkyTop, palette.bgTop, 0.25f), lerp(moonSkyTop, palette.bgTop, 0.25f), moonWeight)
                    val skyMid = lerp(sunSkyMid, moonSkyMid, moonWeight)
                    val skyHorizon = lerp(sunSkyHorizon, moonSkyHorizon, moonWeight)

                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(skyTop, skyMid, skyHorizon),
                            startY = dialTop,
                            endY = horizonY,
                        ),
                        topLeft = Offset(center.x - innerRadius, dialTop),
                        size = Size(innerRadius * 2f, (horizonY - dialTop).coerceAtLeast(1f)),
                    )

                    // Subtle stars during Moonset or late Sunset twilight
                    val starVisibility = (moonWeight * 0.85f + (animatedProgress - 0.45f).coerceAtLeast(0f) * 0.65f).coerceIn(0f, 1f)
                    if (starVisibility > 0.04f) {
                        for (s in 0..15) {
                            val sxNorm = (((s * 53 + 17) % 88 + 6) / 100f) * 2f - 1f
                            val syNorm = ((s * 37 + 11) % 72) / 100f
                            val sx = center.x + sxNorm * innerRadius * 0.78f
                            val sy = dialTop + syNorm * (horizonY - dialTop) * 0.78f
                            val twinkle = 0.45f + 0.55f * ((sin(shimmerPhase + s * 1.4f) + 1f) * 0.5f)
                            drawCircle(
                                color = Color(0xFFF8FAFC).copy(alpha = 0.55f * twinkle * starVisibility),
                                radius = (1.1f + (s % 2) * 0.7f).dp.toPx(),
                                center = Offset(sx, sy),
                            )
                        }
                    }

                    // Celestial body (Sun or Moon) descending smoothly as progress advances (0.0 -> 1.0)
                    val orbRadius = innerRadius * 0.205f
                    val startOrbY = horizonY - innerRadius * 0.56f
                    val endOrbY = horizonY + orbRadius * 1.05f
                    val orbCenter = Offset(
                        x = center.x + innerRadius * 0.04f,
                        y = startOrbY + animatedProgress * (endOrbY - startOrbY),
                    )

                    // Celestial glow bloom
                    val sunGlowColor = Color(0xFFFCA55D)
                    val moonGlowColor = Color(0xFFBFDBFE)
                    val activeBloom = lerp(sunGlowColor, moonGlowColor, moonWeight)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeBloom.copy(alpha = 0.52f),
                                activeBloom.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                            center = orbCenter,
                            radius = orbRadius * 2.9f,
                        ),
                        radius = orbRadius * 2.9f,
                        center = orbCenter,
                    )

                    // Celestial core disc
                    val coreTop = lerp(Color(0xFFFFF7CC), Color(0xFFFFFFFF), moonWeight)
                    val coreBottom = lerp(Color(0xFFF97316), Color(0xFF93C5FD), moonWeight)
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(coreTop, coreBottom),
                            startY = orbCenter.y - orbRadius,
                            endY = orbCenter.y + orbRadius,
                        ),
                        radius = orbRadius,
                        center = orbCenter,
                    )

                    // Soft lunar mare texture when in Moonset mode
                    if (moonWeight > 0.05f) {
                        drawCircle(
                            color = Color(0xFF64748B).copy(alpha = 0.18f * moonWeight),
                            radius = orbRadius * 0.32f,
                            center = Offset(orbCenter.x - orbRadius * 0.26f, orbCenter.y - orbRadius * 0.14f),
                        )
                        drawCircle(
                            color = Color(0xFF64748B).copy(alpha = 0.14f * moonWeight),
                            radius = orbRadius * 0.22f,
                            center = Offset(orbCenter.x + orbRadius * 0.28f, orbCenter.y + orbRadius * 0.18f),
                        )
                    }

                    // Calm ocean water surface below horizon (clips/submerges setting Sun/Moon naturally)
                    val sunSeaTop = lerp(Color(0xFF282042), Color(0xFF191633), animatedProgress)
                    val sunSeaBottom = Color(0xFF0A1022)
                    val moonSeaTop = Color(0xFF0C2440)
                    val moonSeaBottom = Color(0xFF050B18)

                    val seaTop = lerp(sunSeaTop, moonSeaTop, moonWeight)
                    val seaBottom = lerp(sunSeaBottom, moonSeaBottom, moonWeight)

                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(seaTop, seaBottom),
                            startY = horizonY,
                            endY = dialBottom,
                        ),
                        topLeft = Offset(center.x - innerRadius, horizonY),
                        size = Size(innerRadius * 2f, (dialBottom - horizonY).coerceAtLeast(1f)),
                    )

                    // Soft shimmering light reflection path on the water below the celestial orb
                    val reflectionColor = lerp(Color(0xFFFDBA74), Color(0xFFBAE6FD), moonWeight)
                    val seaDepth = (dialBottom - horizonY).coerceAtLeast(1f)
                    for (r in 0..6) {
                        val depthFrac = (r + 0.5f) / 7f
                        val ry = horizonY + depthFrac * seaDepth * 0.85f
                        val sway = sin(wavePhase + r * 1.15f) * (3f + depthFrac * 4f).dp.toPx()
                        val halfWidth = orbRadius * (1.35f - depthFrac * 0.92f) *
                            (0.85f + 0.15f * cos(shimmerPhase + r))
                        val alpha = (0.48f - depthFrac * 0.36f).coerceAtLeast(0.06f)
                        drawLine(
                            color = reflectionColor.copy(alpha = alpha),
                            start = Offset(orbCenter.x - halfWidth + sway, ry),
                            end = Offset(orbCenter.x + halfWidth + sway, ry),
                            strokeWidth = (2.6f - depthFrac * 1.1f).dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Gentle animated sea waves
                    val waveColor = lerp(Color(0xFFFDA4AF), Color(0xFF7DD3FC), moonWeight)
                    for (w in 0..2) {
                        wavePath.reset()
                        val baseWaveY = horizonY + seaDepth * (0.20f + w * 0.25f)
                        val waveAmp = (1.8f + w * 0.8f).dp.toPx()
                        val steps = 22
                        for (step in 0..steps) {
                            val frac = step / steps.toFloat()
                            val wx = (center.x - innerRadius) + frac * (innerRadius * 2f)
                            val wy = baseWaveY + sin(frac * 3f * PI.toFloat() + wavePhase * (w + 1) * 0.5f + w) * waveAmp
                            if (step == 0) wavePath.moveTo(wx, wy) else wavePath.lineTo(wx, wy)
                        }
                        drawPath(
                            path = wavePath,
                            color = waveColor.copy(alpha = 0.22f - w * 0.04f),
                            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Crisp glowing horizon seam
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                lerp(Color(0xFFFDE68A), Color(0xFFBAE6FD), moonWeight).copy(alpha = 0.55f),
                                Color.Transparent,
                            ),
                            startX = center.x - innerRadius,
                            endX = center.x + innerRadius,
                        ),
                        start = Offset(center.x - innerRadius, horizonY),
                        end = Offset(center.x + innerRadius, horizonY),
                        strokeWidth = 1.3.dp.toPx(),
                    )

                    // Subtle frosted readability scrim behind central timer numerals
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF060B18).copy(alpha = 0.42f),
                                Color(0xFF060B18).copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = Offset(center.x, center.y - innerRadius * 0.05f),
                            radius = innerRadius * 0.72f,
                        ),
                        radius = innerRadius * 0.72f,
                        center = Offset(center.x, center.y - innerRadius * 0.05f),
                    )
                }

                // Inner iOS glass lens hairline bezel
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.08f),
                            ringSecondary.copy(alpha = 0.24f),
                        ),
                        start = Offset(center.x - innerRadius, center.y - innerRadius),
                        end = Offset(center.x + innerRadius, center.y + innerRadius),
                    ),
                    radius = innerRadius,
                    center = center,
                    style = Stroke(width = 1.1.dp.toPx()),
                )

                // Outer crisp progress track
                drawArc(
                    color = palette.glassSurfaceStrong.copy(alpha = 0.55f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                // Smooth animated progress sweep arc
                if (animatedProgress > 0.002f) {
                    val sweep = animatedProgress * 360f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(ringPrimary, ringSecondary, ringPrimary),
                            center = center,
                        ),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )

                    // Glowing progress tip indicator
                    val tipAngleRad = ((-90f + sweep) * (PI / 180f)).toFloat()
                    val ringRadius = arcSize.width / 2f
                    val tipOffset = Offset(
                        x = center.x + cos(tipAngleRad) * ringRadius,
                        y = center.y + sin(tipAngleRad) * ringRadius,
                    )
                    drawCircle(
                        color = ringPrimary.copy(alpha = 0.45f),
                        radius = strokeWidth * 0.85f,
                        center = tipOffset,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.95f),
                        radius = strokeWidth * 0.34f,
                        center = tipOffset,
                    )
                }
            }

            // Tabular countdown typography & phase label centered inside glass dial
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Text(
                    text = modeLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ringPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatDialCountdown(remainingSeconds),
                    style = MaterialTheme.typography.displayLarge,
                    color = Color(0xFFF9FBFF),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isRunning) {
                        "${celestialBody.sceneSubtitle} • ${(animatedProgress * 100).toInt()}%"
                    } else {
                        celestialBody.sceneSubtitle
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFDCE7F8),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Sun / Moon Horizon Mode Toggle Pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(palette.glassSurface.copy(alpha = 0.55f))
                .border(1.dp, palette.glassBorderTop.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CelestialBodyMode.entries.forEach { mode ->
                val selected = mode == celestialBody
                val accent = if (mode == CelestialBodyMode.SUN) Color(0xFFFBBF24) else Color(0xFF93C5FD)
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accent.copy(alpha = 0.24f) else Color.Transparent)
                        .then(
                            if (selected) Modifier.border(
                                width = 1.dp,
                                color = accent.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(50),
                            ) else Modifier
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectCelestialBody(mode)
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("celestial_toggle_${mode.id.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (mode == CelestialBodyMode.SUN) Icons.Rounded.WbTwilight else Icons.Rounded.DarkMode,
                        contentDescription = mode.sceneSubtitle,
                        tint = if (selected) accent else palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private fun formatDialCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}
