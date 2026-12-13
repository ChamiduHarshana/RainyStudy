package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.models.UiState
import com.example.services.AuthActionResult
import com.example.services.AuthService
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudyHeatmapCard
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.RainyFocusViewModel
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    authService: AuthService,
    isGuestMode: Boolean,
    viewModel: RainyFocusViewModel,
    selectedTheme: AppThemeOption,
    onOpenSettings: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenThemeSheet: () -> Unit,
    bottomExtraPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val palette = LocalGlassPalette.current

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val atmosphere by viewModel.atmosphereConfig.collectAsStateWithLifecycle()
    val analytics by viewModel.analyticsSummary.collectAsStateWithLifecycle()
    val profile = (profileState as? UiState.Success)?.data

    var isLinkingGoogle by remember { mutableStateOf(false) }
    var authNotice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 24.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Profile",
                subtitle = "Your focus identity & study progress",
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = onOpenThemeSheet,
                            modifier = Modifier.testTag("profile_theme_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "Switch glass theme",
                                tint = palette.accentPrimary,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSettings()
                            },
                            modifier = Modifier.testTag("profile_settings_gear"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open settings",
                                tint = palette.textPrimary,
                            )
                        }
                    }
                },
            )
        }

        if (authNotice != null) {
            item {
                GlassCard(glowColor = palette.warningColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(authNotice.orEmpty(), color = palette.textPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { authNotice = null }) {
                            Text("Dismiss", color = palette.warningColor)
                        }
                    }
                }
            }
        }

        // User Identity Card
        item {
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val photoUrl = profile?.photoUrl
                    if (!photoUrl.isNullOrBlank() && !isGuestMode) {
                        AsyncImage(
                            model = photoUrl,
                            contentDescription = "User avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, palette.accentPrimary, CircleShape),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(palette.accentPrimary.copy(alpha = 0.24f))
                                .border(
                                    width = 1.5.dp,
                                    color = if (isGuestMode) palette.warningColor else palette.accentPrimary,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = (profile?.displayName?.firstOrNull() ?: if (isGuestMode) 'G' else 'S').uppercase(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary,
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = profile?.displayName ?: if (isGuestMode) "Guest Learner" else "Rainy Scholar",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (isGuestMode) {
                                "Local device session"
                            } else {
                                profile?.email.orEmpty().ifBlank { "Google Account" }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isGuestMode) {
                                GlassPill(
                                    text = stringResource(R.string.guest_mode_label),
                                    selected = true,
                                    leadingIcon = Icons.Rounded.CloudOff,
                                    accentOverride = palette.warningColor,
                                    modifier = Modifier.testTag("guest_mode_badge"),
                                )
                            }
                            GlassPill(
                                text = atmosphere.compactSummaryLabel.ifBlank { selectedTheme.displayName },
                                selected = atmosphere.isMixed,
                                onClick = onOpenThemeSheet,
                            )
                        }
                    }
                }
            }
        }

        // Guest Upgrade Card
        if (isGuestMode) {
            item {
                GlassCard(
                    strong = true,
                    glowColor = palette.accentPrimary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Sync & Unlock Study Rooms",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Link a Google account anytime to back up your focus logs, flashcards, schedule, and files to the cloud.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        GlassPrimaryButton(
                            text = if (isLinkingGoogle) "Linking Google Account…" else stringResource(R.string.link_google_account),
                            icon = Icons.AutoMirrored.Rounded.Login,
                            enabled = !isLinkingGoogle,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                authNotice = null
                                isLinkingGoogle = true
                                scope.launch {
                                    when (val result = authService.signInWithGoogle(context, credentialManager)) {
                                        is AuthActionResult.Success -> isLinkingGoogle = false
                                        is AuthActionResult.Cancelled -> {
                                            isLinkingGoogle = false
                                            authNotice = result.message
                                        }
                                        is AuthActionResult.Error -> {
                                            isLinkingGoogle = false
                                            authNotice = result.message
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("link_google_button"),
                        )
                        if (isLinkingGoogle) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = palette.accentPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Opening Google Sign-In…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Focus Summary Row
        item {
            val totalHours = (profile?.totalFocusMinutes ?: 0L) / 60f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlassCard(
                    glowColor = palette.accentPrimary,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = palette.accentPrimary)
                        Text(
                            text = "%.1f hrs".format(totalHours),
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text("Total Focus", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
                GlassCard(
                    glowColor = palette.warningColor,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = palette.warningColor)
                        Text(
                            text = "${analytics.currentStreakDays} day${if (analytics.currentStreakDays == 1L) "" else "s"}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text("Study Streak", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
        }

        // Consistency Heatmap & Insights shortcut
        item {
            StudyHeatmapCard(
                analytics = analytics,
                modifier = Modifier,
            )
        }

        item {
            GlassCard(
                onClick = onOpenAnalytics,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_open_analytics"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, tint = palette.accentPrimary)
                        Column {
                            Text(
                                text = "Full Analytics & Syllabus",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Subject breakdown, exam countdown & chapters",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Text("Open →", style = MaterialTheme.typography.labelLarge, color = palette.accentPrimary)
                }
            }
        }
    }
}
