package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.FocusSessionLog
import com.example.models.TimerMode
import com.example.models.UiState
import com.example.ui.components.CalmSoundsSheet
import com.example.ui.components.CelestialBodyMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassModalBottomSheet
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.HorizonTimerDial
import com.example.ui.components.QuickCalmAudioBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.ZenBreathingOverlay
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.PomodoroTimerState
import com.example.viewmodel.RainyFocusViewModel
import com.example.viewmodel.SoundscapeViewModel

private val DEFAULT_SUBJECTS = listOf("Combined Maths", "Physics", "ICT", "Chemistry", "Biology", "English")

@Composable
fun FocusTimerScreen(
    viewModel: RainyFocusViewModel,
    soundscapeViewModel: SoundscapeViewModel,
    isSoundPlaying: Boolean,
    onToggleSound: () -> Unit,
    onOpenSoundscape: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenThemeSheet: () -> Unit = {},
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val logsState by viewModel.focusLogs.collectAsStateWithLifecycle()
    val keepScreenAwake by viewModel.keepScreenAwake.collectAsStateWithLifecycle()
    val celestialBody by viewModel.celestialBodyMode.collectAsStateWithLifecycle()
    val analytics by viewModel.analyticsSummary.collectAsStateWithLifecycle()
    val countdown by viewModel.examCountdown.collectAsStateWithLifecycle()
    val syllabus by viewModel.syllabusTopics.collectAsStateWithLifecycle()

    var showCustomDurationDialog by remember { mutableStateOf(false) }
    var showCustomSubjectDialog by remember { mutableStateOf(false) }
    var showZenBreathing by remember { mutableStateOf(false) }
    var showCalmSoundsSheet by remember { mutableStateOf(false) }

    DisposableEffect(view, keepScreenAwake, timerState.isRunning) {
        view.keepScreenOn = keepScreenAwake && timerState.isRunning
        onDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(timerState.completedBannerMessage) {
        if (timerState.completedBannerMessage != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    if (timerState.distractionFree) {
        BackHandler { viewModel.toggleDistractionFree(false) }
        DistractionFreeFocusOverlay(
            timerState = timerState,
            celestialBody = celestialBody,
            onSelectCelestialBody = { viewModel.setCelestialBodyMode(it) },
            isSoundPlaying = isSoundPlaying,
            keepScreenAwake = keepScreenAwake,
            onTogglePlay = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (timerState.isRunning) viewModel.pauseTimer() else viewModel.startOrResumeTimer()
            },
            onReset = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.resetTimer()
            },
            onToggleSound = onToggleSound,
            onToggleKeepAwake = { viewModel.setKeepScreenAwake(!keepScreenAwake) },
            onOpenBreathing = { showZenBreathing = true },
            onExit = { viewModel.toggleDistractionFree(false) },
        )
        if (showZenBreathing) {
            ZenBreathingOverlay(onDismiss = { showZenBreathing = false })
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "RainyFocus",
                subtitle = "Calm Pomodoro flow",
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPill(
                            text = "Stats",
                            selected = false,
                            leadingIcon = Icons.Rounded.BarChart,
                            onClick = onOpenAnalytics,
                            modifier = Modifier.testTag("focus_analytics_pill"),
                        )
                        GlassPill(
                            text = if (isSoundPlaying) "Rain On" else "Sound",
                            selected = isSoundPlaying,
                            leadingIcon = Icons.Rounded.GraphicEq,
                            onClick = { showCalmSoundsSheet = true },
                            modifier = Modifier.testTag("focus_sound_pill"),
                        )
                        IconButton(
                            onClick = onOpenThemeSheet,
                            modifier = Modifier.testTag("focus_theme_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "Switch glass theme",
                                tint = palette.accentPrimary,
                            )
                        }
                    }
                },
            )
        }

        // Session completed notification banner
        item {
            AnimatedVisibility(visible = timerState.completedBannerMessage != null) {
                GlassCard(
                    strong = true,
                    glowColor = palette.successColor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Session completed",
                                tint = palette.successColor,
                            )
                            Text(
                                text = timerState.completedBannerMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                            )
                        }
                        TextButton(onClick = { viewModel.dismissCompletedBanner() }) {
                            Text("OK", color = palette.accentPrimary)
                        }
                    }
                }
            }
        }

        // Mode presets row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimerMode.entries.forEach { mode ->
                    val label = if (mode == TimerMode.CUSTOM) "Custom" else "${mode.label} ${mode.defaultMinutes}m"
                    GlassPill(
                        text = label,
                        selected = timerState.mode == mode,
                        leadingIcon = if (mode == TimerMode.CUSTOM) Icons.Rounded.Tune else null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (mode == TimerMode.CUSTOM) {
                                showCustomDurationDialog = true
                            } else {
                                viewModel.selectTimerMode(mode)
                            }
                        },
                        modifier = Modifier.testTag("timer_mode_${mode.name.lowercase()}"),
                    )
                }
            }
        }

        // Centerpiece Circular Timer Card
        item {
            GlassCard(
                strong = true,
                glowColor = if (timerState.mode.isBreak) palette.successColor else palette.accentPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPill(
                            text = timerState.activeSubject,
                            selected = true,
                            onClick = { showCustomSubjectDialog = true },
                            modifier = Modifier.testTag("active_subject_pill"),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPill(
                                text = "Zen Breathe",
                                selected = false,
                                leadingIcon = Icons.Rounded.SelfImprovement,
                                onClick = { showZenBreathing = true },
                                modifier = Modifier.testTag("zen_breathe_button"),
                            )
                            IconButton(
                                onClick = { viewModel.toggleDistractionFree(true) },
                                modifier = Modifier.testTag("distraction_free_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "Distraction-free focus view",
                                    tint = palette.textPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    HorizonTimerDial(
                        remainingSeconds = timerState.remainingSeconds,
                        progress = timerState.progress,
                        modeLabel = timerState.mode.label,
                        isBreak = timerState.mode.isBreak,
                        isRunning = timerState.isRunning,
                        celestialBody = celestialBody,
                        onSelectCelestialBody = { viewModel.setCelestialBodyMode(it) },
                    )

                    Spacer(Modifier.height(20.dp))

                    // Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.resetTimer()
                            },
                            shape = CircleShape,
                            color = palette.glassSurface,
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("timer_reset_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset timer",
                                    tint = palette.textPrimary,
                                )
                            }
                        }

                        GlassPrimaryButton(
                            text = when {
                                timerState.isRunning -> "Pause"
                                timerState.remainingSeconds < timerState.totalSeconds && timerState.remainingSeconds > 0 -> "Resume"
                                else -> "Start Focus"
                            },
                            icon = if (timerState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (timerState.isRunning) viewModel.pauseTimer() else viewModel.startOrResumeTimer()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("timer_start_pause_button"),
                        )

                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.skipToNextPhase()
                            },
                            shape = CircleShape,
                            color = palette.glassSurface,
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("timer_skip_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Skip to next phase",
                                    tint = palette.textPrimary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Focus Lock / Keep Screen Awake + Zen Breathing utility row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPill(
                            text = if (keepScreenAwake) "Screen Awake: On" else "Screen Awake: Off",
                            selected = keepScreenAwake,
                            leadingIcon = if (keepScreenAwake) Icons.Rounded.LightMode else Icons.Rounded.ScreenLockPortrait,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setKeepScreenAwake(!keepScreenAwake)
                            },
                            modifier = Modifier.testTag("keep_screen_awake_toggle"),
                        )
                        GlassPill(
                            text = "${analytics.currentStreakDays}d streak",
                            selected = false,
                            leadingIcon = Icons.Rounded.LocalFireDepartment,
                            accentOverride = palette.warningColor,
                            onClick = onOpenAnalytics,
                        )
                    }
                }
            }
        }

        // Quick Calm Audio Bar
        item {
            QuickCalmAudioBar(
                viewModel = soundscapeViewModel,
                onOpenMixerSheet = { showCalmSoundsSheet = true },
            )
        }

        // Compact Daily Goal, Exam Countdown & Syllabus Preview Card
        item {
            val diffMillis = (countdown.targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            val daysLeft = diffMillis / (1000L * 60L * 60L * 24L)
            val hoursLeft = (diffMillis / (1000L * 60L * 60L)) % 24L
            val completedTopics = syllabus.count { it.completed }
            val todayHrs = analytics.todayMinutes / 60L
            val todayMins = analytics.todayMinutes % 60L

            GlassCard(
                onClick = onOpenAnalytics,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_insights_preview_card"),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Today: ${todayHrs}h ${todayMins}m / ${analytics.dailyGoalHours}h Goal",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Syllabus: $completedTopics/${syllabus.size} chapters • Tap for Insights →",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        GlassPill(
                            text = "${daysLeft}d ${hoursLeft}h",
                            selected = true,
                            leadingIcon = Icons.Rounded.Event,
                            accentOverride = palette.accentSecondary,
                            onClick = onOpenAnalytics,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { analytics.dailyGoalProgress },
                        color = palette.accentPrimary,
                        trackColor = palette.glassSurfaceStrong,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                }
            }
        }

        // Quick Subject Tags
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Study Subject Tag",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        GlassPill(
                            text = "Custom",
                            leadingIcon = Icons.Rounded.Add,
                            onClick = { showCustomSubjectDialog = true },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DEFAULT_SUBJECTS.forEach { subj ->
                            GlassPill(
                                text = subj,
                                selected = timerState.activeSubject.equals(subj, ignoreCase = true),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setActiveSubject(subj)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Recent Focus Logs
        item {
            Text(
                text = "Recent Focus Sessions",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        when (val state = logsState) {
            is UiState.Loading -> {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Loading focus logs…", color = palette.textSecondary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    GlassCard(glowColor = palette.errorColor, modifier = Modifier.fillMaxWidth()) {
                        Text(state.message, color = palette.errorColor)
                    }
                }
            }
            is UiState.Success -> {
                val logs = state.data.take(6)
                if (logs.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Complete your first focus block to build your streak and focus hours.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                } else {
                    items(logs, key = { it.id.ifBlank { "${it.subject}_${it.completedAt}" } }) { log ->
                        FocusLogRow(log)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showCustomDurationDialog) {
        CustomDurationDialog(
            initialMinutes = (timerState.totalSeconds / 60).coerceIn(1, 180),
            onDismiss = { showCustomDurationDialog = false },
            onConfirm = { mins ->
                viewModel.selectTimerMode(TimerMode.CUSTOM, mins)
                showCustomDurationDialog = false
            },
        )
    }

    if (showCustomSubjectDialog) {
        CustomSubjectDialog(
            initialSubject = timerState.activeSubject,
            onDismiss = { showCustomSubjectDialog = false },
            onConfirm = { subj ->
                viewModel.setActiveSubject(subj)
                showCustomSubjectDialog = false
            },
        )
    }

    if (showZenBreathing) {
        ZenBreathingOverlay(onDismiss = { showZenBreathing = false })
    }

    if (showCalmSoundsSheet) {
        CalmSoundsSheet(
            viewModel = soundscapeViewModel,
            onDismiss = { showCalmSoundsSheet = false },
            onOpenFullScreen = onOpenSoundscape,
        )
    }
}

@Composable
private fun DistractionFreeFocusOverlay(
    timerState: PomodoroTimerState,
    celestialBody: CelestialBodyMode,
    onSelectCelestialBody: (CelestialBodyMode) -> Unit,
    isSoundPlaying: Boolean,
    keepScreenAwake: Boolean,
    onTogglePlay: () -> Unit,
    onReset: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onOpenBreathing: () -> Unit,
    onExit: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill(
                text = timerState.activeSubject,
                selected = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassPill(
                    text = "Breathe",
                    selected = false,
                    leadingIcon = Icons.Rounded.SelfImprovement,
                    onClick = onOpenBreathing,
                )
                GlassPill(
                    text = if (isSoundPlaying) "Sound On" else "Sound Off",
                    selected = isSoundPlaying,
                    leadingIcon = Icons.Rounded.GraphicEq,
                    onClick = onToggleSound,
                )
                IconButton(onClick = onExit) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = "Exit distraction-free mode",
                        tint = palette.textPrimary,
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizonTimerDial(
                remainingSeconds = timerState.remainingSeconds,
                progress = timerState.progress,
                modeLabel = timerState.mode.label,
                isBreak = timerState.mode.isBreak,
                isRunning = timerState.isRunning,
                celestialBody = celestialBody,
                onSelectCelestialBody = onSelectCelestialBody,
                dialSize = 280.dp,
            )
            GlassPill(
                text = if (keepScreenAwake) "Keep Screen Awake: On" else "Keep Screen Awake: Off",
                selected = keepScreenAwake,
                leadingIcon = if (keepScreenAwake) Icons.Rounded.LightMode else Icons.Rounded.ScreenLockPortrait,
                onClick = onToggleKeepAwake,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                onClick = onReset,
                shape = RoundedCornerShape(18.dp),
                color = palette.glassSurface,
                modifier = Modifier.height(50.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Reset", color = palette.textPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
            GlassPrimaryButton(
                text = if (timerState.isRunning) "Pause" else "Resume",
                icon = if (timerState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                onClick = onTogglePlay,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FocusLogRow(log: FocusSessionLog) {
    val palette = LocalGlassPalette.current
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.subject,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = TimerMode.fromName(log.mode).label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            GlassPill(
                text = "${log.durationMinutes} min",
                selected = true,
            )
        }
    }
}

@Composable
private fun CustomDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var input by remember { mutableStateOf(initialMinutes.toString()) }
    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = "Custom Focus Duration",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            text = "Choose any length from 1 to 180 minutes.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        OutlinedTextField(
            value = input,
            onValueChange = { if (it.length <= 3) input = it.filter(Char::isDigit) },
            label = { Text("Minutes (1 – 180)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        GlassPrimaryButton(
            text = "Apply Duration",
            onClick = {
                val mins = (input.toIntOrNull() ?: 25).coerceIn(1, 180)
                onConfirm(mins)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CustomSubjectDialog(
    initialSubject: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var subject by remember { mutableStateOf(initialSubject) }
    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = "Active Study Subject",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = subject,
            onValueChange = { subject = it },
            label = "Subject / Topic",
            placeholder = "e.g., A/L Combined Maths",
        )
        GlassPrimaryButton(
            text = "Save Subject",
            onClick = { onConfirm(subject) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

fun formatTimer(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}
