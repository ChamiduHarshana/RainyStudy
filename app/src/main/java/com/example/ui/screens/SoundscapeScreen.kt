package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.services.CalmSoundPreset
import com.example.ui.components.CalmSoundTrackCard
import com.example.ui.components.CalmSoundscapeEffect
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.SoundscapeViewModel
import kotlin.math.roundToInt

@Composable
fun SoundscapeScreen(
    viewModel: SoundscapeViewModel,
    onBack: (() -> Unit)? = null,
    bottomExtraPadding: Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val masterVolume by viewModel.masterVolume.collectAsStateWithLifecycle()
    val visualEnergy by viewModel.visualEnergy.collectAsStateWithLifecycle()
    val audioError by viewModel.audioError.collectAsStateWithLifecycle()
    val sourceLabel by viewModel.sourceLabel.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 20.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("soundscape_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary,
                        )
                    }
                }
                SectionHeader(
                    title = "Calm Audio",
                    subtitle = "$sourceLabel • Offline ready",
                )
            }
        }

        // Visualizer & Master Control Card
        item {
            GlassCard(
                strong = true,
                glowColor = if (isPlaying && !isMuted) palette.accentPrimary else null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CalmSoundscapeEffect(
                        isPlaying = isPlaying,
                        isMuted = isMuted,
                        energy = visualEnergy,
                        compact = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp),
                    )
                    Text(
                        text = when {
                            isPlaying && isMuted -> "Soundscape Muted"
                            isPlaying -> "Soundscape Flowing"
                            else -> "Soundscape Paused"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${tracks.count { it.enabled }} active layer(s) • Smooth fade mixer",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleMute()
                            },
                            modifier = Modifier.testTag("soundscape_mute_toggle"),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Unmute calm audio" else "Mute calm audio",
                                tint = if (isMuted) palette.warningColor else palette.accentPrimary,
                            )
                        }
                        Slider(
                            value = if (isMuted) 0f else masterVolume,
                            onValueChange = { viewModel.setMasterVolume(it) },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accentPrimary,
                                activeTrackColor = palette.accentPrimary,
                                inactiveTrackColor = palette.glassSurfaceStrong,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (isMuted) "Mute" else "${(masterVolume * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    GlassPrimaryButton(
                        text = if (isPlaying) "Fade Out & Pause" else "Play Soundscape",
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleMaster()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("soundscape_master_toggle"),
                    )
                }
            }
        }

        if (audioError != null) {
            item {
                GlassCard(glowColor = palette.errorColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = audioError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.retryPlayback() }) {
                            Text("Retry", color = palette.accentPrimary)
                        }
                    }
                }
            }
        }

        // Quick 1-tap mood presets
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CalmSoundPreset.entries.forEach { preset ->
                    GlassPill(
                        text = preset.label,
                        selected = false,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.applyPreset(preset)
                        },
                        modifier = Modifier.testTag("soundscape_preset_${preset.id}"),
                    )
                }
            }
        }

        items(tracks, key = { it.type.id }) { track ->
            CalmSoundTrackCard(
                track = track,
                onToggle = { enabled ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.setTrackEnabled(track.type, enabled)
                },
                onVolumeChange = { vol -> viewModel.setTrackVolume(track.type, vol) },
            )
        }
    }
}
