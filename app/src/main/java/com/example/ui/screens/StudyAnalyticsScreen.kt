package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.DailyStudyPoint
import com.example.models.ExamCountdown
import com.example.models.StudyAnalyticsSummary
import com.example.models.StudyReflection
import com.example.models.SyllabusTopic
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudyHeatmapCard
import com.example.ui.components.SubjectProgressRing
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.RainyFocusViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudyAnalyticsScreen(
    viewModel: RainyFocusViewModel,
    onBack: (() -> Unit)? = null,
    bottomExtraPadding: Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val analytics by viewModel.analyticsSummary.collectAsStateWithLifecycle()
    val countdown by viewModel.examCountdown.collectAsStateWithLifecycle()
    val syllabus by viewModel.syllabusTopics.collectAsStateWithLifecycle()
    val reflections by viewModel.studyReflections.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()

    var showExamDialog by remember { mutableStateOf(false) }
    var showAddTopicDialog by remember { mutableStateOf(false) }
    var selectedSubjectFilter by remember { mutableStateOf("All") }

    val subjectNames = remember(syllabus) {
        listOf("All") + syllabus.map { it.subject }.distinct().sorted()
    }
    val filteredTopics = remember(syllabus, selectedSubjectFilter) {
        if (selectedSubjectFilter == "All") syllabus
        else syllabus.filter { it.subject.equals(selectedSubjectFilter, ignoreCase = true) }
    }
    val completedTopicsCount = syllabus.count { it.completed }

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
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("analytics_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.textPrimary,
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = "Study Insights",
                        subtitle = "Daily goals, weekly analytics, exam countdown & syllabus",
                    )
                }
            }
        }

        // Daily Focus Goal Ring Card
        item {
            DailyFocusGoalCard(
                analytics = analytics,
                onSelectGoalHours = { hrs ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.updateDailyGoalHours(hrs)
                },
            )
        }

        // Current & Longest Study Streaks
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(
                    glowColor = palette.warningColor,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Current streak",
                            tint = palette.warningColor,
                        )
                        Text(
                            text = "${analytics.currentStreakDays} day${if (analytics.currentStreakDays == 1L) "" else "s"}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Current Streak",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                GlassCard(
                    glowColor = palette.accentSecondary,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = "Longest streak",
                            tint = palette.accentSecondary,
                        )
                        Text(
                            text = "${analytics.longestStreakDays} day${if (analytics.longestStreakDays == 1L) "" else "s"}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Longest Streak",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // Study Streak & 28-Day Consistency Heatmap
        item {
            StudyHeatmapCard(analytics = analytics)
        }

        // Weekly Study Hours Chart
        item {
            WeeklyHoursChartCard(
                weeklyPoints = analytics.weeklyHours,
                totalWeeklyMinutes = analytics.totalWeeklyMinutes,
            )
        }

        // Subject-Wise Distribution
        item {
            SubjectBreakdownCard(analytics = analytics)
        }

        if (reflections.isNotEmpty()) {
            item {
                StudyReflectionsCard(reflections = reflections.take(5))
            }
        }

        // Exam Countdown Card
        item {
            ExamCountdownDetailCard(
                countdown = countdown,
                onEdit = { showExamDialog = true },
            )
        }

        // Syllabus / Topic Checklist Header
        item {
            GlassCard(
                strong = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Syllabus Checklist",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "$completedTopicsCount of ${syllabus.size} chapters completed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                        GlassPill(
                            text = "Add Chapter",
                            selected = true,
                            leadingIcon = Icons.Rounded.Add,
                            onClick = { showAddTopicDialog = true },
                            modifier = Modifier.testTag("add_syllabus_topic_button"),
                        )
                    }

                    val progress = if (syllabus.isEmpty()) 0f else completedTopicsCount.toFloat() / syllabus.size.toFloat()
                    LinearProgressIndicator(
                        progress = { progress },
                        color = palette.successColor,
                        trackColor = palette.glassSurfaceStrong,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                    )

                    if (subjectNames.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            subjectNames.forEach { subj ->
                                GlassPill(
                                    text = subj,
                                    selected = selectedSubjectFilter == subj,
                                    onClick = { selectedSubjectFilter = subj },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredTopics.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No syllabus chapters yet. Tap \"Add Chapter\" to track topics across your subjects.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        } else {
            items(filteredTopics, key = { it.id }) { topic ->
                SyllabusTopicRow(
                    topic = topic,
                    onToggle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleSyllabusTopic(topic.id)
                    },
                    onDelete = { viewModel.deleteSyllabusTopic(topic.id) },
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (showExamDialog) {
        ExamCountdownDialog(
            initialCountdown = countdown,
            onDismiss = { showExamDialog = false },
            onSave = { title, epochMillis ->
                viewModel.saveExamCountdown(title, epochMillis)
                showExamDialog = false
            },
        )
    }

    if (showAddTopicDialog) {
        AddSyllabusTopicDialog(
            defaultSubject = timerState.activeSubject,
            onDismiss = { showAddTopicDialog = false },
            onAdd = { subject, title ->
                viewModel.addSyllabusTopic(subject, title)
                showAddTopicDialog = false
            },
        )
    }
}

@Composable
private fun DailyFocusGoalCard(
    analytics: StudyAnalyticsSummary,
    onSelectGoalHours: (Long) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = analytics.dailyGoalProgress,
        animationSpec = tween(550),
        label = "daily_goal_ring",
    )
    val todayHrs = analytics.todayMinutes / 60L
    val todayMins = analytics.todayMinutes % 60L
    val pct = (analytics.dailyGoalProgress * 100).toInt()

    GlassCard(
        strong = true,
        glowColor = palette.accentPrimary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(104.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 10.dp.toPx()
                        val inset = stroke / 2f + 4.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        val topLeft = Offset(inset, inset)

                        drawArc(
                            color = palette.glassSurfaceStrong,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        if (animatedProgress > 0.005f) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(palette.accentPrimary, palette.accentSecondary, palette.accentPrimary)
                                ),
                                startAngle = -90f,
                                sweepAngle = animatedProgress * 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Goal",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Today's Focus Goal",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${todayHrs}h ${todayMins}m completed of ${analytics.dailyGoalHours}h target",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Target:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                listOf(2L, 4L, 6L, 8L).forEach { hrs ->
                    GlassPill(
                        text = "${hrs}h/day",
                        selected = analytics.dailyGoalHours == hrs,
                        onClick = { onSelectGoalHours(hrs) },
                        modifier = Modifier.testTag("daily_goal_${hrs}h"),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyHoursChartCard(
    weeklyPoints: List<DailyStudyPoint>,
    totalWeeklyMinutes: Long,
) {
    val palette = LocalGlassPalette.current
    val maxHours = remember(weeklyPoints) {
        (weeklyPoints.maxOfOrNull { it.hours } ?: 0f).coerceAtLeast(1f)
    }
    val totalWeeklyHrs = totalWeeklyMinutes / 60f

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Weekly Study Hours",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Last 7 days from completed focus timers",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                GlassPill(
                    text = "%.1f hrs".format(totalWeeklyHrs),
                    selected = true,
                )
            }

            if (weeklyPoints.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .padding(top = 6.dp),
                ) {
                    val count = weeklyPoints.size
                    val slotWidth = size.width / count.toFloat()
                    val barWidth = (slotWidth * 0.48f).coerceAtMost(32.dp.toPx())
                    val trackHeight = size.height

                    weeklyPoints.forEachIndexed { index, point ->
                        val centerX = slotWidth * index + slotWidth / 2f
                        val left = centerX - barWidth / 2f
                        val ratio = (point.hours / maxHours).coerceIn(0f, 1f)
                        val barHeight = (trackHeight * ratio).coerceAtLeast(if (point.hours > 0f) 10.dp.toPx() else 6.dp.toPx())

                        // Background track
                        drawRoundRect(
                            color = palette.glassSurfaceStrong.copy(alpha = 0.45f),
                            topLeft = Offset(left, 0f),
                            size = Size(barWidth, trackHeight),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        )

                        // Active bar
                        val barColor = if (point.isToday) palette.accentPrimary else palette.accentSecondary
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(barColor, barColor.copy(alpha = 0.55f))
                            ),
                            topLeft = Offset(left, trackHeight - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    weeklyPoints.forEach { point ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "%.1f".format(point.hours),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (point.isToday) palette.accentPrimary else palette.textSecondary,
                            )
                            Text(
                                text = point.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (point.isToday) palette.textPrimary else palette.textSecondary,
                                fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectBreakdownCard(analytics: StudyAnalyticsSummary) {
    val palette = LocalGlassPalette.current
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "Subject Progress Rings",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )

            if (analytics.subjectBreakdown.isEmpty()) {
                Text(
                    text = "Complete a focus session to see your subject progress rings here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            } else {
                val barColors = listOf(
                    palette.accentPrimary,
                    palette.accentSecondary,
                    palette.successColor,
                    palette.warningColor,
                    palette.orbPrimary,
                    palette.orbSecondary,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    analytics.subjectBreakdown.forEachIndexed { index, slice ->
                        val color = barColors[index % barColors.size]
                        val pct = (slice.fraction * 100f).toInt()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SubjectProgressRing(
                                progress = slice.fraction.coerceAtLeast(0.06f),
                                color = color,
                                centerLabel = "$pct%",
                                ringSize = 62.dp,
                                strokeWidth = 6.dp,
                            )
                            Text(
                                text = slice.subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                analytics.subjectBreakdown.forEachIndexed { index, slice ->
                    val color = barColors[index % barColors.size]
                    val pct = (slice.fraction * 100f).toInt()
                    val hrsLabel = if (slice.minutes >= 60L) {
                        "${slice.minutes / 60L}h ${slice.minutes % 60L}m"
                    } else {
                        "${slice.minutes}m"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = slice.subject,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "$hrsLabel ($pct%)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = color,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(palette.glassSurfaceStrong),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(slice.fraction.coerceIn(0.03f, 1f))
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(color),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyReflectionsCard(reflections: List<StudyReflection>) {
    val palette = LocalGlassPalette.current
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Focus Check-In Reflections",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            reflections.forEach { ref ->
                GlassCard(
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = ref.subject,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accentPrimary,
                            )
                            Text(
                                text = "${ref.durationMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        Text(
                            text = ref.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamCountdownDetailCard(
    countdown: ExamCountdown,
    onEdit: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val diffMillis = (countdown.targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    val totalHours = diffMillis / (1000L * 60L * 60L)
    val daysLeft = totalHours / 24L
    val hoursLeft = totalHours % 24L
    val formattedDate = remember(countdown.targetEpochMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(countdown.targetEpochMillis))
    }

    GlassCard(
        strong = true,
        glowColor = palette.accentSecondary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        tint = palette.accentSecondary,
                    )
                    Column {
                        Text(
                            text = countdown.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
                GlassPill(
                    text = "Edit",
                    leadingIcon = Icons.Rounded.Edit,
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_exam_countdown_button"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard(
                    glowColor = palette.accentPrimary,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = daysLeft.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.accentPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Days Left", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                GlassCard(
                    glowColor = palette.accentSecondary,
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = hoursLeft.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.accentSecondary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Hours", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SyllabusTopicRow(
    topic: SyllabusTopic,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    GlassCard(
        glowColor = if (topic.completed) palette.successColor else null,
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("syllabus_topic_${topic.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = topic.completed,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = palette.successColor,
                    uncheckedColor = palette.textSecondary,
                ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topic.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (topic.completed) palette.textSecondary else palette.textPrimary,
                    textDecoration = if (topic.completed) TextDecoration.LineThrough else TextDecoration.None,
                )
                Text(
                    text = topic.subject,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accentPrimary,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete chapter",
                    tint = palette.errorColor.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamCountdownDialog(
    initialCountdown: ExamCountdown,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
) {
    var title by remember { mutableStateOf(initialCountdown.title) }
    var targetMillis by remember { mutableLongStateOf(initialCountdown.targetEpochMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    val formattedDate = remember(targetMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(targetMillis))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Exam Countdown") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Exam Title") },
                    placeholder = { Text("e.g., G.C.E. A/L Final Exam") },
                    singleLine = true,
                )
                GlassPill(
                    text = "Exam Date: $formattedDate",
                    selected = true,
                    leadingIcon = Icons.Rounded.CalendarToday,
                    onClick = { showDatePicker = true },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, targetMillis) },
                enabled = title.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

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
private fun AddSyllabusTopicDialog(
    defaultSubject: String,
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit,
) {
    var subject by remember { mutableStateOf(defaultSubject) }
    var title by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Syllabus Chapter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = "Subject",
                    placeholder = "e.g., Physics",
                )
                GlassTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Chapter / Topic",
                    placeholder = "e.g., Electromagnetic Induction",
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(subject, title) },
                enabled = subject.isNotBlank() && title.isNotBlank(),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
