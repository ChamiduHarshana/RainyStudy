package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.AmbientTrackType
import com.example.models.SoundTrackState
import com.example.services.CalmSoundPreset
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.SoundscapeViewModel
import kotlin.math.roundToInt

fun calmTrackIcon(type: AmbientTrackType): ImageVector = when (type) {
    AmbientTrackType.GENTLE_RAIN -> Icons.Rounded.WaterDrop
    AmbientTrackType.THUNDERSTORM -> Icons.Rounded.Thunderstorm
    AmbientTrackType.FOREST_BREEZE -> Icons.Rounded.Forest
    AmbientTrackType.OCEAN_WAVES -> Icons.Rounded.Waves
    AmbientTrackType.SOFT_LOFI -> Icons.Rounded.MusicNote
    AmbientTrackType.ZEN_CHIME -> Icons.Rounded.SelfImprovement
}

@Composable
fun QuickCalmAudioBar(
    viewModel: SoundscapeViewModel,
    onOpenMixerSheet: () -> Unit,
    modifier: Modifier = Modifier,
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

    val enabledTracks = tracks.filter { it.enabled }
    val statusHeadline = when {
        isPlaying && isMuted -> "Calm Audio • Muted"
        isPlaying && enabledTracks.isNotEmpty() -> enabledTracks.joinToString(" + ") { it.type.title }
        else -> "Calm Audio • Paused"
    }

    GlassCard(
        strong = isPlaying && !isMuted,
        glowColor = if (isPlaying && !isMuted) palette.accentPrimary else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_calm_audio_bar"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CalmSoundscapeEffect(
                    isPlaying = isPlaying,
                    isMuted = isMuted,
                    energy = visualEnergy,
                    compact = true,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_calm_audio_effect"),
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$sourceLabel • ${enabledTracks.size} active",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleMute()
                    },
                    modifier = Modifier.testTag("quick_calm_mute_button"),
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Unmute calm audio" else "Mute calm audio",
                        tint = if (isMuted) palette.warningColor else palette.textSecondary,
                    )
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleMaster()
                    },
                    shape = CircleShape,
                    color = if (isPlaying) palette.accentPrimary.copy(alpha = 0.28f) else palette.glassSurfaceStrong,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .border(
                            width = 1.dp,
                            color = if (isPlaying) palette.accentPrimary else palette.glassBorderTop,
                            shape = CircleShape,
                        )
                        .testTag("quick_calm_play_pause_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause calm audio" else "Play calm audio",
                            tint = if (isPlaying) palette.accentPrimary else palette.textPrimary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = audioError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.errorColor.copy(alpha = 0.16f))
                        .border(0.8.dp, palette.errorColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = audioError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { viewModel.retryPlayback() },
                        modifier = Modifier.testTag("quick_calm_retry_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Retry", color = palette.accentPrimary)
                    }
                }
            }

            // Quick channel toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tracks.forEach { track ->
                    GlassPill(
                        text = track.type.title,
                        selected = track.enabled,
                        leadingIcon = calmTrackIcon(track.type),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setTrackEnabled(track.type, !track.enabled)
                        },
                        modifier = Modifier.testTag("quick_calm_channel_${track.type.id}"),
                    )
                }
            }

            // Volume & Mixer launcher row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Slider(
                    value = if (isMuted) 0f else masterVolume,
                    onValueChange = { viewModel.setMasterVolume(it) },
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accentPrimary,
                        activeTrackColor = palette.accentPrimary,
                        inactiveTrackColor = palette.glassSurfaceStrong,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_calm_volume_slider"),
                )
                Text(
                    text = if (isMuted) "Muted" else "${(masterVolume * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                GlassPill(
                    text = "Mixer",
                    selected = false,
                    leadingIcon = Icons.Rounded.Tune,
                    onClick = onOpenMixerSheet,
                    modifier = Modifier.testTag("quick_calm_open_mixer"),
                )
            }
        }
    }
}

@Composable
fun CalmSoundsSheet(
    viewModel: SoundscapeViewModel,
    onDismiss: () -> Unit,
    onOpenFullScreen: () -> Unit,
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

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = palette.accentPrimary,
                )
                Column {
                    Text(
                        text = "Calm Soundscape Mixer",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "$sourceLabel • ${tracks.count { it.enabled }} active layer(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenFullScreen()
                    },
                    modifier = Modifier.testTag("calm_sheet_fullscreen"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Open full soundscape screen",
                        tint = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("calm_sheet_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close calm soundscape sheet",
                        tint = palette.textSecondary,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassCard(
                    strong = true,
                    glowColor = if (isPlaying && !isMuted) palette.accentPrimary else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CalmSoundscapeEffect(
                            isPlaying = isPlaying,
                            isMuted = isMuted,
                            energy = visualEnergy,
                            compact = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp),
                        )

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
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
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

                        GlassPrimaryButton(
                            text = if (isPlaying) "Fade Out & Pause" else "Play Calm Audio",
                            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleMaster()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calm_sheet_master_toggle"),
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
                                style = MaterialTheme.typography.bodySmall,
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
                            modifier = Modifier.testTag("calm_preset_${preset.id}"),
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
}

@Composable
fun CalmSoundTrackCard(
    track: SoundTrackState,
    onToggle: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    GlassCard(
        strong = track.enabled,
        glowColor = if (track.enabled) palette.accentPrimary else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = calmTrackIcon(track.type),
                        contentDescription = track.type.title,
                        tint = if (track.enabled) palette.accentPrimary else palette.textSecondary,
                        modifier = Modifier.size(26.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = track.type.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = if (track.usingAsset) "Asset" else "Synth",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentSecondary,
                            )
                        }
                        Text(
                            text = track.type.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                Switch(
                    checked = track.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.bgTop,
                        checkedTrackColor = palette.accentPrimary,
                    ),
                    modifier = Modifier.testTag("switch_${track.type.id}"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Slider(
                    value = track.volume,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = if (track.enabled) palette.accentPrimary else palette.textSecondary,
                        activeTrackColor = if (track.enabled) palette.accentPrimary else palette.textSecondary,
                        inactiveTrackColor = palette.glassSurfaceStrong,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(track.volume * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}
