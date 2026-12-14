package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.models.DistractionCheckInState
import com.example.models.ExamCountdown
import com.example.models.StudyAnalyticsSummary
import com.example.models.SubjectStudySlice
import com.example.services.OfflineSyncStatus
import com.example.ui.theme.LocalGlassPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubjectProgressRing(
    progress: Float,
    color: Color,
    centerLabel: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 62.dp,
    strokeWidth: Dp = 6.dp,
) {
    val palette = LocalGlassPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "subject_ring_progress",
    )

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            drawArc(
                color = palette.glassSurfaceStrong.copy(alpha = 0.65f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val sweep = (animatedProgress * 360f).coerceAtLeast(if (animatedProgress > 0f) 14f else 0f)
            if (sweep > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = centerLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun SyncStatusIndicatorPill(
    status: OfflineSyncStatus,
    pendingCount: Int = 0,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val (label, icon, accent, selected) = when (status) {
        OfflineSyncStatus.SYNCED -> Quad("Synced", Icons.Rounded.CloudDone, palette.successColor, true)
        OfflineSyncStatus.SYNCING -> Quad("Syncing $pendingCount…", Icons.Rounded.Sync, palette.accentPrimary, true)
        OfflineSyncStatus.QUEUED -> Quad("Queued ($pendingCount)", Icons.Rounded.CloudQueue, palette.warningColor, true)
        OfflineSyncStatus.OFFLINE -> Quad(
            if (pendingCount > 0) "Offline • $pendingCount queued" else "Offline Mode",
            Icons.Rounded.CloudOff,
            palette.warningColor,
            true,
        )
        OfflineSyncStatus.LOCAL_ONLY -> Quad("Offline Local", Icons.Rounded.CloudDone, palette.accentSecondary, false)
    }
    GlassPill(
        text = label,
        selected = selected,
        leadingIcon = icon,
        accentOverride = accent,
        onClick = onClick,
        modifier = modifier.testTag("sync_status_indicator"),
    )
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun ExamCountdownAndRingsCard(
    countdown: ExamCountdown,
    analytics: StudyAnalyticsSummary,
    activeSubject: String,
    completedTopics: Int,
    totalTopics: Int,
    onEditCountdown: () -> Unit,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val diffMillis = (countdown.targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    val daysLeft = diffMillis / (1000L * 60L * 60L * 24L)
    val hoursLeft = (diffMillis / (1000L * 60L * 60L)) % 24L
    val todayHrs = analytics.todayMinutes / 60L
    val todayMins = analytics.todayMinutes % 60L

    val ringColors = listOf(
        palette.accentPrimary,
        palette.accentSecondary,
        palette.successColor,
        palette.warningColor,
    )

    val displayedSlices = remember(analytics.subjectBreakdown, activeSubject) {
        if (analytics.subjectBreakdown.isNotEmpty()) {
            analytics.subjectBreakdown.take(4)
        } else {
            listOf(
                SubjectStudySlice(subject = activeSubject, minutes = 0L, fraction = 0f),
            )
        }
    }

    GlassCard(
        onClick = onOpenAnalytics,
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_insights_preview_card"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Event,
                            contentDescription = null,
                            tint = palette.accentSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = countdown.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Today: ${todayHrs}h ${todayMins}m / ${analytics.dailyGoalHours}h Goal • Syllabus $completedTopics/$totalTopics",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GlassPill(
                        text = "${daysLeft}d ${hoursLeft}h",
                        selected = true,
                        accentOverride = palette.accentSecondary,
                        onClick = onEditCountdown,
                        modifier = Modifier.testTag("dashboard_exam_countdown_pill"),
                    )
                    IconButton(
                        onClick = onEditCountdown,
                        modifier = Modifier.testTag("dashboard_edit_exam_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit exam countdown",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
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

            // Subject Progress Rings row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                displayedSlices.forEachIndexed { idx, slice ->
                    val color = ringColors[idx % ringColors.size]
                    val pct = (slice.fraction * 100f).toInt()
                    val minsLabel = if (slice.minutes >= 60L) {
                        "${slice.minutes / 60L}h${slice.minutes % 60L}m"
                    } else {
                        "${slice.minutes}m"
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        SubjectProgressRing(
                            progress = if (slice.minutes > 0L) slice.fraction.coerceAtLeast(0.08f) else 0f,
                            color = color,
                            centerLabel = if (slice.minutes > 0L) "$pct%" else "0%",
                            ringSize = 54.dp,
                            strokeWidth = 5.dp,
                        )
                        Text(
                            text = slice.subject,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = minsLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamCountdownEditorSheet(
    initialCountdown: ExamCountdown,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var title by remember(initialCountdown.title) { mutableStateOf(initialCountdown.title) }
    var targetMillis by remember(initialCountdown.targetEpochMillis) { mutableLongStateOf(initialCountdown.targetEpochMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    val formattedDate = remember(targetMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(targetMillis))
    }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = "Exam / Milestone Countdown",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            text = "Set your upcoming exam or target milestone date.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        GlassTextField(
            value = title,
            onValueChange = { title = it.take(80) },
            label = "Milestone Title",
            placeholder = "e.g., G.C.E. A/L Final Exam",
            modifier = Modifier.testTag("exam_title_input"),
        )
        GlassPill(
            text = "Target Date: $formattedDate",
            selected = true,
            leadingIcon = Icons.Rounded.CalendarToday,
            onClick = { showDatePicker = true },
            modifier = Modifier.testTag("exam_date_picker_pill"),
        )
        GlassPrimaryButton(
            text = "Save Countdown",
            onClick = { onSave(title, targetMillis) },
            enabled = title.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_exam_countdown_button"),
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = targetMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { targetMillis = it }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun DistractionCheckInDialog(
    state: DistractionCheckInState,
    onResume: () -> Unit,
    onTwoMinuteReset: () -> Unit,
    onLogAndFinish: (reflectionNote: String) -> Unit,
    onDismissKeepPaused: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var reflectionNote by remember { mutableStateOf("") }

    val awayText = remember(state.awaySeconds) {
        val mins = state.awaySeconds / 60L
        val secs = state.awaySeconds % 60L
        if (mins > 0L) "${mins}m ${secs}s away" else "${secs}s away"
    }

    Dialog(
        onDismissRequest = onDismissKeepPaused,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            strong = true,
            glowColor = palette.accentPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .widthIn(max = 460.dp)
                .testTag("distraction_checkin_dialog"),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelfImprovement,
                        contentDescription = null,
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Back in focus — ready to continue?",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "$awayText • ${state.activeSubject} (${state.elapsedMinutes}m elapsed)",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                GlassTextField(
                    value = reflectionNote,
                    onValueChange = { reflectionNote = it.take(180) },
                    label = "Optional check-in note (saved locally)",
                    placeholder = "e.g., Looked up formula, ready to finish Q3",
                    singleLine = true,
                    modifier = Modifier.testTag("checkin_reflection_input"),
                )

                GlassPrimaryButton(
                    text = "Resume Timer",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkin_resume_button"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassCard(
                        glowColor = palette.accentSecondary,
                        onClick = onTwoMinuteReset,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("checkin_reset_2min_button"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = palette.accentSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "2-Min Reset",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    GlassCard(
                        glowColor = palette.successColor,
                        onClick = { onLogAndFinish(reflectionNote) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("checkin_log_finish_button"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = palette.successColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "Log & Finish",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.successColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
