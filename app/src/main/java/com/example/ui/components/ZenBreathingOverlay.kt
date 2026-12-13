package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalGlassPalette
import kotlinx.coroutines.delay

private enum class BreathPhase(val label: String, val guidance: String) {
    INHALE("Inhale", "Breathe in slowly through your nose"),
    HOLD("Hold", "Soften your shoulders and rest"),
    EXHALE("Exhale", "Release tension gently through your mouth"),
}

private const val TOTAL_BREATH_MS = 60_000L
private const val CYCLE_MS = 12_000L
private const val PHASE_MS = 4_000L

@Composable
fun ZenBreathingOverlay(
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var restartNonce by remember { mutableIntStateOf(0) }

    val completed = elapsedMs >= TOTAL_BREATH_MS
    val cyclePosMs = elapsedMs % CYCLE_MS
    val currentCycle = ((elapsedMs / CYCLE_MS).toInt() + 1).coerceIn(1, 5)
    val remainingSeconds = (((TOTAL_BREATH_MS - elapsedMs) + 999L) / 1000L).toInt().coerceIn(0, 60)

    val phase = when {
        completed -> BreathPhase.EXHALE
        cyclePosMs < PHASE_MS -> BreathPhase.INHALE
        cyclePosMs < PHASE_MS * 2L -> BreathPhase.HOLD
        else -> BreathPhase.EXHALE
    }

    val orbScale = when {
        completed -> 0.56f
        cyclePosMs < PHASE_MS -> {
            val t = cyclePosMs.toFloat() / PHASE_MS.toFloat()
            0.48f + 0.52f * smoothStep(t)
        }
        cyclePosMs < PHASE_MS * 2L -> 1.0f
        else -> {
            val t = (cyclePosMs - PHASE_MS * 2L).toFloat() / PHASE_MS.toFloat()
            1.0f - 0.52f * smoothStep(t)
        }
    }

    val phaseTint by animateColorAsState(
        targetValue = when {
            completed -> palette.successColor
            phase == BreathPhase.INHALE -> palette.accentPrimary
            phase == BreathPhase.HOLD -> palette.orbSecondary
            else -> palette.accentSecondary
        },
        animationSpec = tween(550),
        label = "breath_phase_color",
    )

    LaunchedEffect(restartNonce) {
        elapsedMs = 0L
        while (elapsedMs < TOTAL_BREATH_MS) {
            delay(50L)
            elapsedMs = (elapsedMs + 50L).coerceAtMost(TOTAL_BREATH_MS)
        }
    }

    LaunchedEffect(phase, completed) {
        haptic.performHapticFeedback(
            if (completed) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.bgTop.copy(alpha = 0.96f),
                            palette.bgMid.copy(alpha = 0.96f),
                            palette.bgBottom.copy(alpha = 0.98f),
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPill(
                        text = if (completed) "Complete" else "1-Min Zen Reset • $currentCycle/5",
                        selected = true,
                        leadingIcon = Icons.Rounded.SelfImprovement,
                        accentOverride = phaseTint,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("zen_breathing_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Zen breathing",
                            tint = palette.textPrimary,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Box(
                        modifier = Modifier.size(268.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val maxRadius = size.minDimension * 0.44f
                            val radius = maxRadius * orbScale

                            // Outer ambient halo
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        phaseTint.copy(alpha = 0.34f),
                                        phaseTint.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    center = center,
                                    radius = radius * 1.38f,
                                ),
                                radius = radius * 1.38f,
                                center = center,
                            )

                            // Frosted glass orb body
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.38f),
                                        phaseTint.copy(alpha = 0.45f),
                                        palette.glassSurfaceStrong.copy(alpha = 0.65f),
                                    ),
                                    center = Offset(center.x - radius * 0.2f, center.y - radius * 0.25f),
                                    radius = radius,
                                ),
                                radius = radius,
                                center = center,
                            )

                            // Specular glass ring
                            drawCircle(
                                color = palette.glassBorderTop.copy(alpha = 0.78f),
                                radius = radius,
                                center = center,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (completed) "Centered" else phase.label,
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (completed) "Ready to focus" else "%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary.copy(alpha = 0.9f),
                            )
                        }
                    }

                    Text(
                        text = if (completed) {
                            "Your mind is calm and steady. Step back into deep work."
                        } else {
                            phase.guidance
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        onClick = { restartNonce++ },
                        shape = RoundedCornerShape(18.dp),
                        color = palette.glassSurface,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("zen_breathing_restart"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Restart breathing",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Restart", color = palette.textPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    GlassPrimaryButton(
                        text = if (completed) "Begin Focus" else "Finish Early",
                        icon = Icons.Rounded.Check,
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zen_breathing_done"),
                    )
                }
            }
        }
    }
}

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
