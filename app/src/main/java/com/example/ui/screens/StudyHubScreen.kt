package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.GeneratedCardDraft
import com.example.models.UiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.AiAssistantViewModel
import com.example.viewmodel.RainyFocusViewModel

enum class StudyHubSegment(val label: String, val icon: ImageVector) {
    FLASHCARDS("Flashcards", Icons.Rounded.Style),
    SCHEDULE("Schedule", Icons.Rounded.CalendarMonth),
    AI_TUTOR("AI Tutor", Icons.Rounded.AutoAwesome),
}

@Composable
fun StudyHubScreen(
    viewModel: RainyFocusViewModel,
    aiViewModel: AiAssistantViewModel,
    studyStream: String,
    bottomExtraPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val studyFilesState by viewModel.studyFiles.collectAsStateWithLifecycle()
    val savedStudyFiles = (studyFilesState as? UiState.Success)?.data.orEmpty()
    var selectedSegment by rememberSaveable { mutableStateOf(StudyHubSegment.FLASHCARDS) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // Clean segmented glass control
        GlassCard(
            strong = true,
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StudyHubSegment.entries.forEach { seg ->
                    val selected = seg == selectedSegment
                    val bg by animateColorAsState(
                        targetValue = if (selected) palette.accentPrimary.copy(alpha = 0.24f) else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "study_seg_bg_${seg.name}",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) palette.textPrimary else palette.textSecondary,
                        animationSpec = tween(180),
                        label = "study_seg_fg_${seg.name}",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(bg)
                            .then(
                                if (selected) Modifier.border(
                                    width = 0.8.dp,
                                    color = palette.accentPrimary.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(20.dp),
                                ) else Modifier
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedSegment = seg
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("study_segment_${seg.name.lowercase()}"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = seg.icon,
                            contentDescription = null,
                            tint = if (selected) palette.accentPrimary else palette.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = selectedSegment,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "study_hub_content",
            ) { segment ->
                when (segment) {
                    StudyHubSegment.FLASHCARDS -> FlashcardsScreen(
                        viewModel = viewModel,
                        aiViewModel = aiViewModel,
                        studyStream = studyStream,
                        bottomExtraPadding = bottomExtraPadding,
                    )
                    StudyHubSegment.SCHEDULE -> TimetableScreen(
                        viewModel = viewModel,
                        bottomExtraPadding = bottomExtraPadding,
                    )
                    StudyHubSegment.AI_TUTOR -> AiAssistantScreen(
                        viewModel = aiViewModel,
                        studyStream = studyStream,
                        studyFiles = savedStudyFiles,
                        onSaveGeneratedDeck = { title: String, subject: String, cards: List<GeneratedCardDraft> ->
                            viewModel.saveGeneratedDeck(title, subject, cards) {
                                selectedSegment = StudyHubSegment.FLASHCARDS
                            }
                        },
                        bottomExtraPadding = bottomExtraPadding,
                    )
                }
            }
        }
    }
}
