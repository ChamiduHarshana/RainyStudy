package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereConfiguration
import com.example.ui.theme.AtmosphereIntensity
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.paletteFor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AtmosphereCanvas(
    atmosphere: AtmosphereConfiguration,
    modifier: Modifier = Modifier,
    soundBoost: Float = 0f,
) {
    val palette = LocalGlassPalette.current
    val intensity = atmosphere.intensity
    val activeThemes = remember(atmosphere) { atmosphere.normalizedActiveThemes }

    val slowCycle: Float
    val fastCycle: Float
    val breatheAngle: Float

    if (intensity == AtmosphereIntensity.OFF) {
        slowCycle = 0.25f
        fastCycle = 0.25f
        breatheAngle = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "atmosphere_canvas")
        val slow by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "slow_cycle",
        )
        val fast by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "fast_cycle",
        )
        val breathe by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "breathe_angle",
        )
        slowCycle = slow
        fastCycle = fast
        breatheAngle = breathe
    }

    val reusablePath = remember { Path() }
    val strengthScale = intensity.multiplier * (1f + soundBoost.coerceIn(0f, 0.35f))

    Canvas(modifier = modifier.fillMaxSize()) {
        // Always paint calm atmospheric radial orbs first for depth behind glass surfaces
        val orb1Center = Offset(
            x = size.width * (0.22f + 0.08f * cos(breatheAngle)),
            y = size.height * (0.18f + 0.06f * sin(breatheAngle)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbPrimary.copy(alpha = 0.28f), Color.Transparent),
                center = orb1Center,
                radius = size.minDimension * 0.68f,
            ),
            radius = size.minDimension * 0.68f,
            center = orb1Center,
        )

        val orb2Center = Offset(
            x = size.width * (0.82f - 0.08f * sin(breatheAngle)),
            y = size.height * (0.76f + 0.06f * cos(breatheAngle)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.orbSecondary.copy(alpha = 0.25f), Color.Transparent),
                center = orb2Center,
                radius = size.minDimension * 0.72f,
            ),
            radius = size.minDimension * 0.72f,
            center = orb2Center,
        )

        if (intensity == AtmosphereIntensity.OFF || strengthScale <= 0.01f) {
            return@Canvas
        }

        // Layer up to 4 active themes smoothly with balanced opacity so text stays legible
        val count = activeThemes.size
        activeThemes.forEachIndexed { index, theme ->
            val layerWeight = when {
                index == 0 -> 1.0f
                count == 2 -> 0.82f
                else -> 0.66f
            } * strengthScale
            val themeAccent = paletteFor(theme).accentPrimary
            val themeSecondary = paletteFor(theme).accentSecondary

            when (theme) {
                AppThemeOption.RAINY -> drawRainyLayer(
                    fastCycle = fastCycle,
                    slowCycle = slowCycle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    weight = layerWeight,
                )
                AppThemeOption.SUMMER -> drawSummerLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    weight = layerWeight,
                )
                AppThemeOption.RIVER -> drawRiverLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    path = reusablePath,
                    weight = layerWeight,
                )
                AppThemeOption.NATURE -> drawNatureLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    path = reusablePath,
                    weight = layerWeight,
                )
                AppThemeOption.SNOW -> drawSnowLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    weight = layerWeight,
                )
                AppThemeOption.CLOUD -> drawCloudLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    path = reusablePath,
                    weight = layerWeight,
                )
                AppThemeOption.HIMA -> drawHimaLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    weight = layerWeight,
                )
                AppThemeOption.SAKURA_FLOWER -> drawSakuraLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    path = reusablePath,
                    weight = layerWeight,
                )
                AppThemeOption.ZEN_TEMPLE -> drawZenTempleLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    weight = layerWeight,
                )
                AppThemeOption.FOREST -> drawForestLayer(
                    slowCycle = slowCycle,
                    breatheAngle = breatheAngle,
                    accent = themeAccent,
                    secondary = themeSecondary,
                    path = reusablePath,
                    weight = layerWeight,
                )
            }
        }
    }
}

private fun DrawScope.drawRainyLayer(
    fastCycle: Float,
    slowCycle: Float,
    accent: Color,
    secondary: Color,
    weight: Float,
) {
    val dropCount = 26
    for (i in 0 until dropCount) {
        val seedX = ((i * 73 + 19) % 100) / 100f
        val speedMul = 1f + (i % 3).toFloat() // Integer multiplier prevents loop seam jumps
        val progress = (fastCycle * speedMul + i * 0.137f) % 1f
        val startX = seedX * size.width
        val startY = progress * (size.height + 160f) - 80f
        val length = 18f + (i % 3) * 14f
        drawLine(
            color = accent.copy(alpha = 0.14f * weight),
            start = Offset(startX, startY),
            end = Offset(startX - 5f, startY + length),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round,
        )
    }

    // Gentle expanding glass droplet rings
    for (r in 0..4) {
        val phase = (slowCycle * 4f + r * 0.21f) % 1f
        val cx = size.width * (((r * 37 + 14) % 86 + 7) / 100f)
        val cy = size.height * (((r * 53 + 29) % 72 + 14) / 100f)
        val radius = 6.dp.toPx() + phase * 26.dp.toPx()
        val alpha = (1f - phase) * 0.16f * weight
        drawCircle(
            color = secondary.copy(alpha = alpha),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f),
        )
    }
}

private fun DrawScope.drawSummerLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    weight: Float,
) {
    // Soft upper-right golden sun-glow & gentle rays
    val sunCenter = Offset(size.width * 0.88f, size.height * 0.08f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = 0.20f * weight),
                accent.copy(alpha = 0.06f * weight),
                Color.Transparent,
            ),
            center = sunCenter,
            radius = size.minDimension * 0.85f,
        ),
        radius = size.minDimension * 0.85f,
        center = sunCenter,
    )

    for (ray in 0..2) {
        val pulse = 0.65f + 0.35f * sin(breatheAngle + ray * 1.4f)
        val endX = size.width * (0.12f + ray * 0.24f)
        val endY = size.height * (0.55f + ray * 0.12f)
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.13f * pulse * weight),
                    Color.Transparent,
                ),
                start = sunCenter,
                end = Offset(endX, endY),
            ),
            start = sunCenter,
            end = Offset(endX, endY),
            strokeWidth = (36 + ray * 14).dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // Warm floating light motes
    for (m in 0..13) {
        val progress = (slowCycle * (1f + m % 2) + m * 0.09f) % 1f
        val x = size.width * (((m * 43 + 11) % 90 + 5) / 100f) + sin(breatheAngle + m) * 16.dp.toPx()
        val y = size.height * (1f - progress)
        val radius = (2.2f + (m % 3) * 1.3f).dp.toPx()
        val moteAlpha = (0.4f + 0.6f * sin(progress * PI.toFloat())) * 0.24f * weight
        drawCircle(
            color = (if (m % 3 == 0) secondary else accent).copy(alpha = moteAlpha),
            radius = radius,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawRiverLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    path: Path,
    weight: Float,
) {
    // 3 calm flowing sinusoidal wave ribbons along the lower backdrop
    for (w in 0..2) {
        path.reset()
        val baseY = size.height * (0.72f + w * 0.085f)
        val amp = (10f + w * 4f).dp.toPx()
        val waveShift = slowCycle * (2f * PI.toFloat()) * (w + 1)
        val steps = 20
        for (s in 0..steps) {
            val fraction = s / steps.toFloat()
            val x = fraction * size.width
            val y = baseY + sin(fraction * 2.5f * PI.toFloat() + waveShift + w) * amp
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = (if (w % 2 == 0) accent else secondary).copy(alpha = (0.16f - w * 0.03f) * weight),
            style = Stroke(width = (2.2f - w * 0.35f).dp.toPx(), cap = StrokeCap.Round),
        )
    }

    // Concentric gentle water ripples
    for (r in 0..3) {
        val phase = (slowCycle * 2f + r * 0.25f) % 1f
        val cx = size.width * (0.20f + r * 0.21f)
        val cy = size.height * (0.64f + (r % 2) * 0.14f)
        val rx = (18f + phase * 52f).dp.toPx()
        val ry = rx * 0.36f
        val alpha = (1f - phase) * 0.18f * weight
        drawOval(
            color = accent.copy(alpha = alpha),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = 1.4f),
        )
    }

    // Soft surface sheen particles drifting horizontally
    for (p in 0..7) {
        val x = ((slowCycle * (1f + p % 2) + p * 0.14f) % 1f) * (size.width + 60f) - 30f
        val y = size.height * (0.68f + (p % 4) * 0.07f) + sin(breatheAngle + p) * 4.dp.toPx()
        drawLine(
            color = accent.copy(alpha = 0.14f * weight),
            start = Offset(x, y),
            end = Offset(x + 24.dp.toPx(), y),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawNatureLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    path: Path,
    weight: Float,
) {
    // Gently floating botanical leaves
    for (i in 0..8) {
        val progress = (slowCycle * 1f + i * 0.115f) % 1f
        val baseX = ((i * 67 + 23) % 90 + 5) / 100f * size.width
        val sway = sin(breatheAngle + i * 0.9f) * 26.dp.toPx()
        val x = baseX + sway
        val y = progress * (size.height + 100f) - 50f
        val leafSize = (7f + (i % 3) * 2.5f).dp.toPx()
        val angleDeg = (slowCycle * 360f + i * 47f) % 360f

        rotate(degrees = angleDeg, pivot = Offset(x, y)) {
            path.reset()
            path.moveTo(x, y - leafSize)
            path.quadraticBezierTo(x + leafSize * 0.95f, y, x, y + leafSize)
            path.quadraticBezierTo(x - leafSize * 0.95f, y, x, y - leafSize)
            path.close()
            drawPath(
                path = path,
                color = (if (i % 2 == 0) accent else secondary).copy(alpha = 0.18f * weight),
            )
        }
    }

    // Soft firefly glow orbs
    for (f in 0..9) {
        val pulse = 0.35f + 0.65f * ((sin(breatheAngle * 2f + f * 1.3f) + 1f) * 0.5f)
        val x = size.width * (((f * 53 + 17) % 88 + 6) / 100f) + cos(breatheAngle + f) * 14.dp.toPx()
        val y = size.height * (((f * 41 + 29) % 78 + 11) / 100f) + sin(breatheAngle + f) * 12.dp.toPx()
        val glowRadius = (10f + (f % 3) * 4f).dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFDE68A).copy(alpha = 0.32f * pulse * weight),
                    accent.copy(alpha = 0.10f * pulse * weight),
                    Color.Transparent,
                ),
                center = Offset(x, y),
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawSnowLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    weight: Float,
) {
    val flakeCount = 26
    for (i in 0 until flakeCount) {
        val speedMul = 1f + (i % 2).toFloat()
        val progress = (slowCycle * speedMul + i * 0.083f) % 1f
        val seedX = ((i * 59 + 13) % 96 + 2) / 100f
        val sway = cos(breatheAngle + i * 0.7f) * 18.dp.toPx()
        val x = seedX * size.width + sway
        val y = progress * (size.height + 80f) - 40f
        val radius = (1.8f + (i % 4) * 0.95f).dp.toPx()
        drawCircle(
            color = accent.copy(alpha = (0.16f + (i % 3) * 0.07f) * weight),
            radius = radius,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawCloudLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    path: Path,
    weight: Float,
) {
    // Slow drifting misty cloud bands
    for (c in 0..4) {
        val progress = (slowCycle * 1f + c * 0.21f) % 1f
        val cloudW = size.width * (0.48f + (c % 2) * 0.18f)
        val cloudH = (54f + (c % 3) * 18f).dp.toPx()
        val cx = progress * (size.width + cloudW) - cloudW * 0.5f
        val cy = size.height * (0.14f + c * 0.16f) + sin(breatheAngle + c) * 6.dp.toPx()
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (c % 2 == 0) accent else secondary).copy(alpha = 0.11f * weight),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = cloudW * 0.55f,
            ),
            topLeft = Offset(cx - cloudW * 0.5f, cy - cloudH * 0.5f),
            size = Size(cloudW, cloudH),
        )
    }

    // Soft calm breeze / wind streamlines
    for (w in 0..3) {
        val progress = (slowCycle * 2f + w * 0.27f) % 1f
        val startX = progress * (size.width + 180f) - 180f
        val y = size.height * (0.24f + w * 0.19f)
        val len = 110.dp.toPx()
        path.reset()
        path.moveTo(startX, y)
        path.quadraticBezierTo(startX + len * 0.5f, y - 10.dp.toPx(), startX + len, y + 2.dp.toPx())
        drawPath(
            path = path,
            color = accent.copy(alpha = 0.13f * weight),
            style = Stroke(width = 1.6f, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawHimaLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    weight: Float,
) {
    // Delicate 6-point frost crystals drifting slowly downward
    for (i in 0..8) {
        val progress = (slowCycle * 1f + i * 0.11f) % 1f
        val x = size.width * (((i * 61 + 19) % 88 + 6) / 100f) + sin(breatheAngle + i) * 12.dp.toPx()
        val y = progress * (size.height + 90f) - 45f
        val r = (7f + (i % 3) * 3f).dp.toPx()
        val rot = (slowCycle * 360f + i * 35f) % 360f
        val alpha = 0.20f * weight

        rotate(degrees = rot, pivot = Offset(x, y)) {
            for (axis in 0..2) {
                val theta = (axis * 60f) * (PI / 180f).toFloat()
                val dx = cos(theta) * r
                val dy = sin(theta) * r
                drawLine(
                    color = (if (i % 2 == 0) accent else secondary).copy(alpha = alpha),
                    start = Offset(x - dx, y - dy),
                    end = Offset(x + dx, y + dy),
                    strokeWidth = 1.3f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }

    // Fine chilly mist specks
    for (s in 0..14) {
        val progress = (slowCycle * 2f + s * 0.07f) % 1f
        val x = size.width * (((s * 47 + 7) % 94 + 3) / 100f)
        val y = progress * size.height
        drawCircle(
            color = accent.copy(alpha = 0.14f * weight),
            radius = 1.6.dp.toPx(),
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawSakuraLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    path: Path,
    weight: Float,
) {
    // Gently falling & swaying sakura blossom petals
    for (i in 0..13) {
        val speedMul = 1f + (i % 2).toFloat()
        val progress = (slowCycle * speedMul + i * 0.078f) % 1f
        val seedX = ((i * 71 + 17) % 92 + 4) / 100f
        val sway = sin(breatheAngle * 1.5f + i * 0.85f) * 28.dp.toPx()
        val driftX = (progress - 0.5f) * 28.dp.toPx()
        val x = seedX * size.width + sway + driftX
        val y = progress * (size.height + 110f) - 55f
        val petalLen = (6.5f + (i % 3) * 2.2f).dp.toPx()
        val angleDeg = (slowCycle * 360f * (if (i % 2 == 0) 1f else -1f) + i * 43f) % 360f

        rotate(degrees = angleDeg, pivot = Offset(x, y)) {
            path.reset()
            path.moveTo(x, y - petalLen)
            path.cubicTo(
                x + petalLen * 0.9f,
                y - petalLen * 0.45f,
                x + petalLen * 0.75f,
                y + petalLen * 0.65f,
                x,
                y + petalLen,
            )
            path.cubicTo(
                x - petalLen * 0.75f,
                y + petalLen * 0.65f,
                x - petalLen * 0.9f,
                y - petalLen * 0.45f,
                x,
                y - petalLen,
            )
            path.close()
            drawPath(
                path = path,
                color = (if (i % 3 == 0) secondary else accent).copy(alpha = 0.25f * weight),
            )
        }
    }
}

private fun DrawScope.drawZenTempleLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    weight: Float,
) {
    // Serene concentric Zen circle arcs centered softly in upper-mid space
    val center = Offset(size.width * 0.5f, size.height * 0.36f)
    val breatheScale = 1f + 0.03f * sin(breatheAngle)
    for (ring in 0..2) {
        val radius = size.minDimension * (0.24f + ring * 0.11f) * breatheScale
        drawCircle(
            color = (if (ring % 2 == 0) accent else secondary).copy(alpha = (0.10f - ring * 0.02f) * weight),
            radius = radius,
            center = center,
            style = Stroke(width = 1.4.dp.toPx()),
        )
    }

    // Warm rising lantern & incense glow orbs
    for (i in 0..10) {
        val progress = (slowCycle * 1f + i * 0.095f) % 1f
        val x = size.width * (((i * 49 + 13) % 86 + 7) / 100f) + sin(breatheAngle + i * 0.9f) * 14.dp.toPx()
        val y = size.height * (1f - progress)
        val fade = sin(progress * PI.toFloat()).coerceAtLeast(0f)
        val radius = (7f + (i % 3) * 4f).dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.24f * fade * weight),
                    Color.Transparent,
                ),
                center = Offset(x, y),
                radius = radius,
            ),
            radius = radius,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawForestLayer(
    slowCycle: Float,
    breatheAngle: Float,
    accent: Color,
    secondary: Color,
    path: Path,
    weight: Float,
) {
    // Soft dappled canopy light shafts filtering down diagonally
    for (shaft in 0..2) {
        val pulse = 0.65f + 0.35f * cos(breatheAngle + shaft * 1.1f)
        val topX = size.width * (0.18f + shaft * 0.28f)
        val bottomX = topX + size.width * 0.14f
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.10f * pulse * weight),
                    Color.Transparent,
                ),
                start = Offset(topX, 0f),
                end = Offset(bottomX, size.height * 0.68f),
            ),
            start = Offset(topX, 0f),
            end = Offset(bottomX, size.height * 0.68f),
            strokeWidth = (42 + shaft * 14).dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // Quiet woodland drifting leaves/spores
    for (i in 0..11) {
        val progress = (slowCycle * 1f + i * 0.088f) % 1f
        val x = size.width * (((i * 57 + 21) % 90 + 5) / 100f) + sin(breatheAngle + i) * 18.dp.toPx()
        val y = progress * (size.height + 80f) - 40f
        if (i % 3 == 0) {
            val s = 5.5.dp.toPx()
            rotate(degrees = (slowCycle * 360f + i * 50f) % 360f, pivot = Offset(x, y)) {
                path.reset()
                path.moveTo(x, y - s)
                path.quadraticBezierTo(x + s, y, x, y + s)
                path.quadraticBezierTo(x - s, y, x, y - s)
                path.close()
                drawPath(path = path, color = accent.copy(alpha = 0.16f * weight))
            }
        } else {
            drawCircle(
                color = secondary.copy(alpha = 0.18f * weight),
                radius = 2.2.dp.toPx(),
                center = Offset(x, y),
            )
        }
    }
}
