package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereConfiguration
import com.example.ui.theme.AtmosphereIntensity
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.paletteFor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSwitcherSheet(
    atmosphere: AtmosphereConfiguration,
    onSelectSingleTheme: (AppThemeOption) -> Unit,
    onToggleMixTheme: (AppThemeOption) -> Unit,
    onSetPrimaryTheme: (AppThemeOption) -> Unit,
    onClearMix: () -> Unit,
    onSelectIntensity: (AtmosphereIntensity) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    var mixMode by remember(atmosphere.isMixed) { mutableStateOf(atmosphere.isMixed) }
    val activeThemes = atmosphere.normalizedActiveThemes

    GlassModalBottomSheet(onDismiss = onDismiss) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = palette.accentPrimary,
                )
                Column {
                    Text(
                        text = "Atmosphere Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "10 calm moods • Mix up to 4 layers",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("theme_sheet_close"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close atmosphere studio",
                    tint = palette.textSecondary,
                )
            }
        }

        // Mode toggle: Single vs Combine Themes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill(
                text = "Single Mood",
                selected = !mixMode,
                leadingIcon = Icons.Rounded.AutoAwesome,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    mixMode = false
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("theme_mode_single"),
            )
            GlassPill(
                text = "Combine Themes",
                selected = mixMode,
                leadingIcon = Icons.Rounded.Layers,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    mixMode = true
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("theme_mode_mix"),
            )
        }

        // Active Mix Summary & Quick Reset
        GlassCard(
            cornerRadius = 18.dp,
            glowColor = if (atmosphere.isMixed) palette.accentSecondary else palette.accentPrimary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Active: ${atmosphere.summaryLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    AnimatedVisibility(visible = atmosphere.isMixed) {
                        GlassPill(
                            text = "Single",
                            selected = false,
                            leadingIcon = Icons.Rounded.ClearAll,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClearMix()
                                mixMode = false
                            },
                            modifier = Modifier.testTag("clear_theme_mix_button"),
                        )
                    }
                }

                if (atmosphere.isMixed) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        activeThemes.forEach { theme ->
                            val isPrimary = theme == atmosphere.primaryTheme
                            val tPalette = paletteFor(theme)
                            GlassPill(
                                text = if (isPrimary) "${theme.shortLabel} (Base)" else theme.shortLabel,
                                selected = isPrimary,
                                leadingIcon = if (isPrimary) Icons.Rounded.Star else Icons.Rounded.Close,
                                accentOverride = tPalette.accentPrimary,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!isPrimary) onToggleMixTheme(theme)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Ambient Motion Intensity
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Motion:",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            AtmosphereIntensity.entries.forEach { level ->
                GlassPill(
                    text = level.label,
                    selected = atmosphere.intensity == level,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectIntensity(level)
                    },
                    modifier = Modifier.testTag("atmosphere_intensity_${level.id.lowercase()}"),
                )
            }
        }

        // Scrollable list of all 10 themes
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppThemeOption.entries.forEach { option ->
                val optPalette = paletteFor(option)
                val isPrimary = option == atmosphere.primaryTheme
                val isActive = option in activeThemes
                val borderColor by animateColorAsState(
                    targetValue = when {
                        isPrimary -> optPalette.accentPrimary
                        isActive -> optPalette.accentSecondary.copy(alpha = 0.8f)
                        else -> palette.glassBorderBottom
                    },
                    animationSpec = tween(240),
                    label = "theme_card_border_${option.id}",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    optPalette.bgMid.copy(alpha = if (isActive) 0.92f else 0.70f),
                                    optPalette.bgBottom.copy(alpha = if (isActive) 0.92f else 0.70f),
                                )
                            )
                        )
                        .border(
                            width = if (isActive) 1.5.dp else 0.9.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(20.dp),
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (mixMode) {
                                onToggleMixTheme(option)
                            } else {
                                onSelectSingleTheme(option)
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("theme_sheet_option_${option.id.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Dual-tone gradient mood orb
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(optPalette.accentPrimary, optPalette.accentSecondary)
                                )
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = optPalette.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            if (isPrimary) {
                                Text(
                                    text = if (atmosphere.isMixed) "• Base" else "• Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = optPalette.accentPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else if (isActive) {
                                Text(
                                    text = "• Layer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = optPalette.accentSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Text(
                            text = option.effectSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = optPalette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (mixMode && isActive && !isPrimary) {
                        GlassPill(
                            text = "Base",
                            selected = false,
                            accentOverride = optPalette.accentPrimary,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetPrimaryTheme(option)
                            },
                        )
                    } else if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(optPalette.accentPrimary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Active theme",
                                tint = optPalette.accentPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else if (mixMode) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(palette.glassSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add theme layer",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
