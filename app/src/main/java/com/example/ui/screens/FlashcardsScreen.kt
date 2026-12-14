package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.Flashcard
import com.example.models.FlashcardConfidence
import com.example.models.FlashcardDeck
import com.example.models.FlashcardSrsEntry
import com.example.models.UiState
import com.example.ui.components.AiDeckGeneratorDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassModalBottomSheet
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudyDeskEmptyState
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.AiAssistantViewModel
import com.example.viewmodel.RainyFocusViewModel

@Composable
fun FlashcardsScreen(
    viewModel: RainyFocusViewModel,
    aiViewModel: AiAssistantViewModel,
    studyStream: String,
    bottomExtraPadding: Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val decksState by viewModel.decks.collectAsStateWithLifecycle()
    val cardsState by viewModel.flashcards.collectAsStateWithLifecycle()
    val srsMap by viewModel.flashcardSrsMap.collectAsStateWithLifecycle()

    var selectedDeckId by remember { mutableStateOf<String?>(null) }
    var isStudying by remember { mutableStateOf(false) }

    var editingDeck by remember { mutableStateOf<FlashcardDeck?>(null) }
    var showDeckDialog by remember { mutableStateOf(false) }
    var showAiDeckDialog by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<Flashcard?>(null) }
    var showCardDialog by remember { mutableStateOf(false) }

    val decks = (decksState as? UiState.Success)?.data.orEmpty()
    val allCards = (cardsState as? UiState.Success)?.data.orEmpty()
    val selectedDeck = decks.firstOrNull { it.id == selectedDeckId }
    val deckCards = remember(allCards, selectedDeckId) {
        allCards.filter { it.deckId == selectedDeckId }
    }

    if (isStudying && selectedDeck != null) {
        BackHandler { isStudying = false }
        FlashcardStudyMode(
            deck = selectedDeck,
            cards = deckCards,
            srsMap = srsMap,
            onRateCard = { card, confidence ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.rateFlashcardWithConfidence(card, confidence)
            },
            onExit = { isStudying = false },
        )
        return
    }

    if (selectedDeck != null) {
        BackHandler { selectedDeckId = null }
        DeckDetailView(
            deck = selectedDeck,
            cards = deckCards,
            srsMap = srsMap,
            onBack = { selectedDeckId = null },
            onStartStudy = { isStudying = true },
            onAddCard = {
                editingCard = null
                showCardDialog = true
            },
            onEditCard = { card ->
                editingCard = card
                showCardDialog = true
            },
            onDeleteCard = { card -> viewModel.deleteFlashcard(card) },
        )
    } else {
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
                    title = "Flashcards",
                    subtitle = "3D flip decks with mastery tracking",
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPill(
                                text = "AI Deck",
                                selected = true,
                                leadingIcon = Icons.Rounded.AutoAwesome,
                                onClick = { showAiDeckDialog = true },
                                modifier = Modifier.testTag("ai_generate_deck_button"),
                            )
                            GlassPrimaryButton(
                                text = "+ Add",
                                onClick = {
                                    editingDeck = null
                                    showDeckDialog = true
                                },
                                modifier = Modifier.testTag("create_deck_button"),
                            )
                        }
                    },
                )
            }

            when (val state = decksState) {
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
                    if (state.data.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                StudyDeskEmptyState(
                                    title = "No Flashcard Decks Yet",
                                    subtitle = "Create a deck for key formulas, definitions, or generate one from notes with AI.",
                                    actionLabel = "+ Add Deck",
                                    onAction = {
                                        editingDeck = null
                                        showDeckDialog = true
                                    },
                                )
                                GlassPrimaryButton(
                                    text = "Generate Deck from Notes (AI)",
                                    icon = Icons.Rounded.AutoAwesome,
                                    onClick = { showAiDeckDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { deck ->
                            val cardsCount = allCards.count { it.deckId == deck.id }.coerceAtLeast(deck.cardCount.toInt())
                            val mastered = allCards.count { it.deckId == deck.id && it.masteryLevel >= 3L }
                            val progress = if (cardsCount > 0) mastered.toFloat() / cardsCount.toFloat() else 0f

                            GlassCard(
                                strong = true,
                                onClick = { selectedDeckId = deck.id },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("deck_card_${deck.id}"),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            GlassPill(text = deck.subject, selected = true)
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = deck.title,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = palette.textPrimary,
                                            )
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                editingDeck = deck
                                                showDeckDialog = true
                                            }) {
                                                Icon(
                                                    Icons.Rounded.Edit,
                                                    contentDescription = "Edit deck",
                                                    tint = palette.textSecondary,
                                                )
                                            }
                                            IconButton(onClick = { viewModel.deleteDeck(deck.id) }) {
                                                Icon(
                                                    Icons.Rounded.Delete,
                                                    contentDescription = "Delete deck",
                                                    tint = palette.errorColor,
                                                )
                                            }
                                        }
                                    }

                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = palette.accentPrimary,
                                        trackColor = palette.glassSurfaceStrong,
                                        modifier = Modifier.fillMaxWidth().height(6.dp),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "$cardsCount cards • $mastered mastered",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                        )
                                        Text(
                                            text = "Tap to open →",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.accentPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeckDialog) {
        DeckEditorDialog(
            initialDeck = editingDeck,
            onDismiss = { showDeckDialog = false },
            onSave = { title, subject ->
                val existing = editingDeck
                if (existing == null) {
                    viewModel.createDeck(title, subject)
                } else {
                    viewModel.updateDeck(existing.id, title, subject)
                }
                showDeckDialog = false
            },
        )
    }

    if (showCardDialog && selectedDeck != null) {
        CardEditorDialog(
            initialCard = editingCard,
            onDismiss = { showCardDialog = false },
            onSave = { front, back ->
                val existing = editingCard
                if (existing == null) {
                    viewModel.addFlashcard(selectedDeck.id, front, back)
                } else {
                    viewModel.updateFlashcard(existing.id, front, back)
                }
                showCardDialog = false
            },
        )
    }

    if (showAiDeckDialog) {
        AiDeckGeneratorDialog(
            aiViewModel = aiViewModel,
            studyStream = studyStream,
            onDismiss = { showAiDeckDialog = false },
            onSaveDeck = { title, subject, cards ->
                viewModel.saveGeneratedDeck(title, subject, cards) { createdId ->
                    selectedDeckId = createdId
                }
            },
        )
    }
}

@Composable
private fun DeckDetailView(
    deck: FlashcardDeck,
    cards: List<Flashcard>,
    srsMap: Map<String, FlashcardSrsEntry>,
    onBack: () -> Unit,
    onStartStudy: () -> Unit,
    onAddCard: () -> Unit,
    onEditCard: (Flashcard) -> Unit,
    onDeleteCard: (Flashcard) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val prioritizedCards = remember(cards, srsMap) {
        prioritizeFlashcardsForSrs(cards, srsMap)
    }
    val priorityDueCount = remember(prioritizedCards, srsMap) {
        prioritizedCards.count { card ->
            val conf = srsMap[card.id]?.confidence
            conf == FlashcardConfidence.AGAIN || conf == FlashcardConfidence.HARD
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to decks",
                            tint = palette.textPrimary,
                        )
                    }
                    Column {
                        Text(deck.title, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                        val dueSummary = if (priorityDueCount > 0) " • $priorityDueCount priority review" else ""
                        Text(
                            text = "${deck.subject} • ${cards.size} cards$dueSummary",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                GlassPrimaryButton(
                    text = "Add Card",
                    icon = Icons.Rounded.Add,
                    onClick = onAddCard,
                    modifier = Modifier.testTag("add_flashcard_button"),
                )
            }
        }

        if (cards.isNotEmpty()) {
            item {
                GlassPrimaryButton(
                    text = if (priorityDueCount > 0) {
                        "Start Spaced Revision ($priorityDueCount Priority)"
                    } else {
                        "Start 3D Study Session (${cards.size})"
                    },
                    icon = Icons.Rounded.School,
                    onClick = onStartStudy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_study_session_button"),
                )
            }
        }

        if (cards.isEmpty()) {
            item {
                StudyDeskEmptyState(
                    title = "Deck Is Empty",
                    subtitle = "Add question & answer cards to start interactive 3D flip studying.",
                    actionLabel = "Add First Card",
                    onAction = onAddCard,
                )
            }
        } else {
            items(prioritizedCards, key = { it.id }) { card ->
                val srs = srsMap[card.id]
                val confidence = srs?.confidence ?: if (card.masteryLevel > 0L) {
                    FlashcardConfidence.fromMastery(card.masteryLevel)
                } else null
                val reviews = maxOf(card.reviewCount, srs?.localReviewCount ?: 0L)
                val badgeText = when (confidence) {
                    FlashcardConfidence.AGAIN -> "Again • Priority"
                    FlashcardConfidence.HARD -> "Hard • Review Soon"
                    FlashcardConfidence.GOOD -> "Good • ${reviews}x"
                    FlashcardConfidence.EASY -> "Easy • Mastered"
                    null -> "New"
                }
                val badgeColor = when (confidence) {
                    FlashcardConfidence.AGAIN -> palette.errorColor
                    FlashcardConfidence.HARD -> palette.warningColor
                    FlashcardConfidence.GOOD -> palette.accentPrimary
                    FlashcardConfidence.EASY -> palette.successColor
                    null -> palette.accentSecondary
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPill(
                                text = badgeText,
                                selected = confidence != null,
                                accentOverride = badgeColor,
                            )
                            Row {
                                IconButton(onClick = { onEditCard(card) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit card", tint = palette.textSecondary)
                                }
                                IconButton(onClick = { onDeleteCard(card) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete card", tint = palette.errorColor)
                                }
                            }
                        }
                        Text(card.front, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(card.back, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardStudyMode(
    deck: FlashcardDeck,
    cards: List<Flashcard>,
    srsMap: Map<String, FlashcardSrsEntry>,
    onRateCard: (Flashcard, FlashcardConfidence) -> Unit,
    onExit: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density

    val sessionQueue = remember(deck.id) {
        mutableStateListOf<Flashcard>().apply {
            addAll(prioritizeFlashcardsForSrs(cards, srsMap))
        }
    }
    val requeueCounts = remember(deck.id) { mutableStateMapOf<String, Int>() }

    var currentIndex by remember(deck.id) { mutableIntStateOf(0) }
    var flipped by remember(deck.id) { mutableStateOf(false) }
    var hasFlippedCurrent by remember(deck.id) { mutableStateOf(false) }

    val safeIndex = currentIndex.coerceIn(0, (sessionQueue.size - 1).coerceAtLeast(0))
    val currentCard = sessionQueue.getOrNull(safeIndex)

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "card_flip",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onExit) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit study mode", tint = palette.textPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(deck.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    text = "Card ${safeIndex + 1} of ${sessionQueue.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
            }
            Spacer(Modifier.width(48.dp))
        }

        if (currentCard != null) {
            val showingBack = rotation > 90f
            val srsEntry = srsMap[currentCard.id]
            val reviewCount = maxOf(currentCard.reviewCount, srsEntry?.localReviewCount ?: 0L)

            GlassCard(
                strong = true,
                glowColor = if (showingBack) palette.accentSecondary else palette.accentPrimary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    flipped = !flipped
                    hasFlippedCurrent = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 18.dp)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 12f * density
                    }
                    .testTag("study_flip_card"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (showingBack) rotationY = 180f
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassPill(
                                text = if (showingBack) "ANSWER" else "QUESTION",
                                leadingIcon = Icons.Rounded.Flip,
                                selected = true,
                                accentOverride = if (showingBack) palette.accentSecondary else palette.accentPrimary,
                            )
                            if (reviewCount > 0L) {
                                GlassPill(
                                    text = "Reviews: $reviewCount",
                                    selected = false,
                                )
                            }
                        }
                        Text(
                            text = if (showingBack) currentCard.back else currentCard.front,
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (hasFlippedCurrent) "Choose recall confidence below" else "Tap card to reveal answer",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            if (!hasFlippedCurrent) {
                GlassCard(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        flipped = true
                        hasFlippedCurrent = true
                    },
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reveal_flashcard_answer_cta"),
                ) {
                    Text(
                        text = "Tap card to reveal answer & rate recall",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accentPrimary,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }

            AnimatedVisibility(
                visible = hasFlippedCurrent,
                enter = fadeIn(tween(200)) + expandVertically(),
                exit = fadeOut(tween(150)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val ratings: List<Pair<FlashcardConfidence, Color>> = listOf(
                        FlashcardConfidence.AGAIN to palette.errorColor,
                        FlashcardConfidence.HARD to palette.warningColor,
                        FlashcardConfidence.GOOD to palette.accentPrimary,
                        FlashcardConfidence.EASY to palette.successColor,
                    )
                    ratings.forEach { (confidence, color) ->
                        GlassCard(
                            glowColor = color,
                            onClick = {
                                onRateCard(currentCard, confidence)
                                val priorRequeues = requeueCounts[currentCard.id] ?: 0
                                if (confidence == FlashcardConfidence.AGAIN && priorRequeues < 2) {
                                    requeueCounts[currentCard.id] = priorRequeues + 1
                                    val insertAt = (currentIndex + 3).coerceAtMost(sessionQueue.size)
                                    sessionQueue.add(insertAt, currentCard)
                                } else if (confidence == FlashcardConfidence.HARD && priorRequeues == 0 && (sessionQueue.size - currentIndex) > 3) {
                                    requeueCounts[currentCard.id] = 1
                                    val insertAt = (currentIndex + 5).coerceAtMost(sessionQueue.size)
                                    sessionQueue.add(insertAt, currentCard)
                                }
                                flipped = false
                                hasFlippedCurrent = false
                                if (currentIndex + 1 < sessionQueue.size) {
                                    currentIndex++
                                } else {
                                    onExit()
                                }
                            },
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rate_${confidence.name.lowercase()}"),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = confidence.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = color,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = confidence.intervalHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun prioritizeFlashcardsForSrs(
    cards: List<Flashcard>,
    srsMap: Map<String, FlashcardSrsEntry>,
): List<Flashcard> {
    val now = System.currentTimeMillis()
    return cards.sortedWith(
        compareBy<Flashcard>(
            { card ->
                val entry = srsMap[card.id]
                when (entry?.confidence) {
                    FlashcardConfidence.AGAIN -> 0
                    FlashcardConfidence.HARD -> 1
                    null -> if (card.masteryLevel <= 1L) 2 else if (card.masteryLevel == 2L) 3 else 4
                    FlashcardConfidence.GOOD -> if (entry.nextDueEpochMs <= now) 2 else 4
                    FlashcardConfidence.EASY -> if (entry.nextDueEpochMs <= now) 3 else 5
                }
            },
            { card -> srsMap[card.id]?.nextDueEpochMs ?: 0L },
            { card -> card.masteryLevel },
        )
    )
}

@Composable
private fun DeckEditorDialog(
    initialDeck: FlashcardDeck?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var title by remember { mutableStateOf(initialDeck?.title.orEmpty()) }
    var subject by remember { mutableStateOf(initialDeck?.subject ?: "Physics") }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = if (initialDeck == null) "New Flashcard Deck" else "Edit Deck",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = title,
            onValueChange = { title = it },
            label = "Deck Title",
            placeholder = "e.g., Rotational Dynamics",
        )
        GlassTextField(
            value = subject,
            onValueChange = { subject = it },
            label = "Subject",
            placeholder = "e.g., Physics",
        )
        GlassPrimaryButton(
            text = "Save Deck",
            onClick = { if (title.isNotBlank() && subject.isNotBlank()) onSave(title, subject) },
            enabled = title.isNotBlank() && subject.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CardEditorDialog(
    initialCard: Flashcard?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var front by remember { mutableStateOf(initialCard?.front.orEmpty()) }
    var back by remember { mutableStateOf(initialCard?.back.orEmpty()) }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = if (initialCard == null) "Add Flashcard" else "Edit Flashcard",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = front,
            onValueChange = { front = it },
            label = "Front (Question)",
            singleLine = false,
            maxLines = 4,
        )
        GlassTextField(
            value = back,
            onValueChange = { back = it },
            label = "Back (Answer)",
            singleLine = false,
            maxLines = 5,
        )
        GlassPrimaryButton(
            text = "Save Flashcard",
            onClick = { if (front.isNotBlank() && back.isNotBlank()) onSave(front, back) },
            enabled = front.isNotBlank() && back.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
