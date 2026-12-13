package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.StudyBlock
import com.example.models.StudyPriority
import com.example.models.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassModalBottomSheet
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudyDeskEmptyState
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.RainyFocusViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DAY_LABELS = listOf(
    1L to "Mon",
    2L to "Tue",
    3L to "Wed",
    4L to "Thu",
    5L to "Fri",
    6L to "Sat",
    7L to "Sun",
)

@Composable
fun TimetableScreen(
    viewModel: RainyFocusViewModel,
    bottomExtraPadding: Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val blocksState by viewModel.studyBlocks.collectAsStateWithLifecycle()

    val todayIsoDay = remember {
        val cal = Calendar.getInstance()
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1L
            Calendar.TUESDAY -> 2L
            Calendar.WEDNESDAY -> 3L
            Calendar.THURSDAY -> 4L
            Calendar.FRIDAY -> 5L
            Calendar.SATURDAY -> 6L
            else -> 7L
        }
    }
    val nowTimeStr = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    var selectedDayFilter by remember { mutableLongStateOf(todayIsoDay) } // 0L = All week
    var editingBlock by remember { mutableStateOf<StudyBlock?>(null) }
    var showBlockDialog by remember { mutableStateOf(false) }

    val allBlocks = (blocksState as? UiState.Success)?.data.orEmpty()
    val upcomingBlock = remember(allBlocks, todayIsoDay, nowTimeStr) {
        allBlocks.firstOrNull { !it.completed && it.dayOfWeek == todayIsoDay && it.endTime >= nowTimeStr }
            ?: allBlocks.firstOrNull { !it.completed }
    }
    val filteredBlocks = remember(allBlocks, selectedDayFilter) {
        if (selectedDayFilter == 0L) allBlocks else allBlocks.filter { it.dayOfWeek == selectedDayFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 20.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionHeader(
                title = "Study Schedule",
                subtitle = "Plan blocks & highlight your next session",
                trailing = {
                    GlassPrimaryButton(
                        text = "+ Add",
                        onClick = {
                            editingBlock = null
                            showBlockDialog = true
                        },
                        modifier = Modifier.testTag("add_study_block_button"),
                    )
                },
            )
        }

        // Up Next Highlight Card
        if (upcomingBlock != null) {
            item {
                val dayName = DAY_LABELS.firstOrNull { it.first == upcomingBlock.dayOfWeek }?.second ?: "Today"
                val isActiveNow = upcomingBlock.dayOfWeek == todayIsoDay &&
                    upcomingBlock.startTime <= nowTimeStr && upcomingBlock.endTime >= nowTimeStr
                GlassCard(
                    strong = true,
                    glowColor = if (isActiveNow) palette.successColor else palette.accentPrimary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassPill(
                            text = if (isActiveNow) "ACTIVE STUDY BLOCK" else "UP NEXT • $dayName",
                            leadingIcon = Icons.Rounded.Schedule,
                            selected = true,
                            accentOverride = if (isActiveNow) palette.successColor else palette.accentPrimary,
                        )
                        Text(
                            text = upcomingBlock.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${upcomingBlock.subject} • ${upcomingBlock.startTime} – ${upcomingBlock.endTime}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // Day Filter Row (Daily / Weekly)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPill(
                    text = "Week",
                    selected = selectedDayFilter == 0L,
                    onClick = { selectedDayFilter = 0L },
                )
                DAY_LABELS.forEach { (dayNum, label) ->
                    GlassPill(
                        text = if (dayNum == todayIsoDay) "$label (Today)" else label,
                        selected = selectedDayFilter == dayNum,
                        onClick = { selectedDayFilter = dayNum },
                    )
                }
            }
        }

        when (val state = blocksState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accentPrimary)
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
                if (filteredBlocks.isEmpty()) {
                    item {
                        StudyDeskEmptyState(
                            title = "No Study Blocks Scheduled",
                            subtitle = "Add a focused block for Combined Maths, Physics, or past paper revision.",
                            actionLabel = "+ Add Study Block",
                            onAction = {
                                editingBlock = null
                                showBlockDialog = true
                            },
                        )
                    }
                } else {
                    items(filteredBlocks, key = { it.id }) { block ->
                        val priority = StudyPriority.fromName(block.priority)
                        val priorityColor = when (priority) {
                            StudyPriority.HIGH -> palette.errorColor
                            StudyPriority.MEDIUM -> palette.warningColor
                            StudyPriority.LOW -> palette.successColor
                        }
                        val dayText = DAY_LABELS.firstOrNull { it.first == block.dayOfWeek }?.second ?: ""

                        GlassCard(
                            glowColor = if (block.id == upcomingBlock?.id) palette.accentPrimary else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { viewModel.toggleStudyBlock(block) },
                                    modifier = Modifier.testTag("toggle_block_${block.id}"),
                                ) {
                                    Icon(
                                        imageVector = if (block.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (block.completed) "Completed" else "Mark completed",
                                        tint = if (block.completed) palette.successColor else palette.accentPrimary,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GlassPill(text = "$dayText ${block.startTime}–${block.endTime}")
                                        GlassPill(
                                            text = priority.label,
                                            selected = true,
                                            accentOverride = priorityColor,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (block.completed) palette.textSecondary else palette.textPrimary,
                                        textDecoration = if (block.completed) TextDecoration.LineThrough else null,
                                    )
                                    Text(
                                        text = block.subject + (if (!block.notes.isNullOrBlank()) " • ${block.notes}" else ""),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                    )
                                }
                                Column {
                                    IconButton(onClick = {
                                        editingBlock = block
                                        showBlockDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit block", tint = palette.textSecondary)
                                    }
                                    IconButton(onClick = { viewModel.deleteStudyBlock(block.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete block", tint = palette.errorColor)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBlockDialog) {
        StudyBlockDialog(
            initialBlock = editingBlock,
            defaultDay = if (selectedDayFilter in 1L..7L) selectedDayFilter else todayIsoDay,
            onDismiss = { showBlockDialog = false },
            onSave = { title, subject, day, start, end, priority, notes ->
                viewModel.saveStudyBlock(
                    existingId = editingBlock?.id,
                    title = title,
                    subject = subject,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    priority = priority,
                    completed = editingBlock?.completed ?: false,
                    notes = notes,
                )
                showBlockDialog = false
            },
        )
    }
}

@Composable
private fun StudyBlockDialog(
    initialBlock: StudyBlock?,
    defaultDay: Long,
    onDismiss: () -> Unit,
    onSave: (String, String, Long, String, String, StudyPriority, String?) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var title by remember { mutableStateOf(initialBlock?.title.orEmpty()) }
    var subject by remember { mutableStateOf(initialBlock?.subject ?: "Combined Maths") }
    var day by remember { mutableLongStateOf(initialBlock?.dayOfWeek ?: defaultDay) }
    var startTime by remember { mutableStateOf(initialBlock?.startTime ?: "18:00") }
    var endTime by remember { mutableStateOf(initialBlock?.endTime ?: "19:30") }
    var priority by remember { mutableStateOf(StudyPriority.fromName(initialBlock?.priority)) }
    var notes by remember { mutableStateOf(initialBlock?.notes.orEmpty()) }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = if (initialBlock == null) "New Study Block" else "Edit Study Block",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = title,
            onValueChange = { title = it },
            label = "Topic / Task",
            placeholder = "e.g., 2022 Past Paper Part II",
        )
        GlassTextField(
            value = subject,
            onValueChange = { subject = it },
            label = "Subject",
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DAY_LABELS.forEach { (d, label) ->
                GlassPill(text = label, selected = day == d, onClick = { day = d })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassTextField(
                value = startTime,
                onValueChange = { startTime = it },
                label = "Start",
                modifier = Modifier.weight(1f),
            )
            GlassTextField(
                value = endTime,
                onValueChange = { endTime = it },
                label = "End",
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StudyPriority.entries.forEach { p ->
                GlassPill(text = p.label, selected = priority == p, onClick = { priority = p })
            }
        }
        GlassTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Notes (optional)",
            singleLine = false,
            maxLines = 2,
        )
        GlassPrimaryButton(
            text = "Save Study Block",
            onClick = { onSave(title, subject, day, startTime, endTime, priority, notes) },
            enabled = title.isNotBlank() && subject.isNotBlank() && startTime.length >= 4 && endTime.length >= 4,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
