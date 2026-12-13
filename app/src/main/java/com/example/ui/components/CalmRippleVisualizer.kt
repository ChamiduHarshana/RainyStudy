package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalGlassPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CalmSoundscapeEffect(
    isPlaying: Boolean,
    energy: Float,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    compact: Boolean = false,
) {
    val palette = LocalGlassPalette.current
    val activeAudio = isPlaying && !isMuted
    val settledEnergy by animateFloatAsState(
        targetValue = if (activeAudio) energy.coerceIn(0.16f, 1f) else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "settled_audio_energy",
    )

    val transition = rememberInfiniteTransition(label = "calm_soundscape_effect")
    val ripplePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple_phase",
    )
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )
    val breatheScale by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe_scale",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * (if (compact) 0.25f else 0.21f) * (if (activeAudio) breatheScale else 1f)
            val boost = settledEnergy * (if (compact) 6.dp.toPx() else 20.dp.toPx())

            // Gentle breathing wave pulse across lower canvas in full mode
            if (!compact) {
                val wavePath = Path()
                val waveAmplitude = 3.5.dp.toPx() + settledEnergy * 9.dp.toPx()
                val waveYBase = size.height * 0.80f
                val steps = 32
                for (i in 0..steps) {
                    val frac = i.toFloat() / steps.toFloat()
                    val x = frac * size.width
                    val y = waveYBase + sin(frac * 2f * PI.toFloat() + orbitAngle) * waveAmplitude
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    color = palette.accentSecondary.copy(alpha = 0.12f + settledEnergy * 0.24f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Soft expanding water ripples synced with energy
            if (settledEnergy > 0.02f) {
                val ringCount = if (compact) 2 else 3
                for (ring in 0 until ringCount) {
                    val phase = (ripplePhase + ring * (1f / ringCount)) % 1f
                    val maxExpand = size.minDimension * (if (compact) 0.22f else 0.30f) + boost
                    val radius = baseRadius + phase * maxExpand
                    val alpha = (1f - phase) * (0.38f * settledEnergy + 0.08f)
                    drawCircle(
                        color = palette.accentPrimary.copy(alpha = alpha),
                        radius = radius,
                        center = center,
                        style = Stroke(width = if (compact) 1.2.dp.toPx() else 1.8.dp.toPx()),
                    )
                    if (!compact) {
                        drawCircle(
                            color = palette.accentPrimary.copy(alpha = alpha * 0.25f),
                            radius = radius,
                            center = center,
                        )
                    }
                }
            }

            // Gentle floating theme-tinted orbs
            val orbCount = if (compact) 2 else 4
            for (orb in 0 until orbCount) {
                val angle = orbitAngle + orb * (2f * PI.toFloat() / orbCount)
                val orbitDist = baseRadius * (if (compact) 1.32f else 1.48f) + boost * 0.55f
                val pos = Offset(
                    x = center.x + cos(angle) * orbitDist,
                    y = center.y + sin(angle) * orbitDist * (if (compact) 0.90f else 0.62f),
                )
                drawCircle(
                    color = (if (orb % 2 == 0) palette.orbPrimary else palette.orbSecondary)
                        .copy(alpha = 0.18f + settledEnergy * 0.44f),
                    radius = if (compact) (2.5.dp.toPx() + settledEnergy * 2.dp.toPx())
                    else (4.5.dp.toPx() + settledEnergy * 4.5.dp.toPx()),
                    center = pos,
                )
            }

            // Luminous breathing glass core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = 0.34f + settledEnergy * 0.52f),
                        palette.accentSecondary.copy(alpha = 0.12f + settledEnergy * 0.28f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = baseRadius * 1.42f + boost,
                ),
                radius = baseRadius * 1.42f + boost,
                center = center,
            )
        }
    }
}

@Composable
fun CalmRippleVisualizer(
    isPlaying: Boolean,
    energy: Float,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
) {
    CalmSoundscapeEffect(
        isPlaying = isPlaying,
        energy = energy,
        isMuted = isMuted,
        compact = false,
        modifier = modifier,
    )
}
