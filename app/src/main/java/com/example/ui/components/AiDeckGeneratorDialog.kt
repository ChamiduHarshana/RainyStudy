package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.GeneratedCardDraft
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.AiAssistantViewModel

@Composable
fun AiDeckGeneratorDialog(
    aiViewModel: AiAssistantViewModel,
    studyStream: String,
    initialNotes: String = "",
    onDismiss: () -> Unit,
    onSaveDeck: (title: String, subject: String, cards: List<GeneratedCardDraft>) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val apiKey by aiViewModel.savedApiKey.collectAsStateWithLifecycle()
    val isGenerating by aiViewModel.isGeneratingDeck.collectAsStateWithLifecycle()
    val preview by aiViewModel.generatedDeckPreview.collectAsStateWithLifecycle()
    val genError by aiViewModel.deckGenError.collectAsStateWithLifecycle()

    var notesInput by remember(initialNotes) { mutableStateOf(initialNotes) }
    var cardCount by remember { mutableIntStateOf(6) }

    Dialog(
        onDismissRequest = {
            aiViewModel.clearGeneratedDeck()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            strong = true,
            glowColor = palette.accentPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = palette.accentPrimary,
                        )
                        Text(
                            text = "AI Notes → Flashcard Deck",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                    }
                    IconButton(onClick = {
                        aiViewModel.clearGeneratedDeck()
                        onDismiss()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close AI deck generator",
                            tint = palette.textSecondary,
                        )
                    }
                }

                if (apiKey.isBlank()) {
                    GlassCard(
                        glowColor = palette.warningColor,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Set your personal Gemini API key in AI Tutor or Profile first to generate decks directly from study notes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.warningColor,
                        )
                    }
                }

                GlassTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = "Paste study notes or enter a topic",
                    placeholder = "e.g., Newton's laws of motion, Circular motion formulas, or paste lecture notes…",
                    singleLine = false,
                    maxLines = 6,
                    modifier = Modifier.testTag("ai_deck_notes_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cards:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    listOf(4, 6, 8, 10).forEach { count ->
                        GlassPill(
                            text = "$count",
                            selected = cardCount == count,
                            onClick = { cardCount = count },
                        )
                    }
                }

                GlassPrimaryButton(
                    text = if (isGenerating) "Generating Deck…" else "Generate Flashcards",
                    icon = Icons.Rounded.AutoAwesome,
                    enabled = notesInput.isNotBlank() && !isGenerating && apiKey.isNotBlank(),
                    onClick = {
                        aiViewModel.generateDeckFromNotes(
                            notesOrTopic = notesInput,
                            studyStream = studyStream,
                            cardCount = cardCount,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_generate_deck_submit"),
                )

                if (isGenerating) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = palette.accentPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "Distilling notes into Q/A cards…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }

                if (genError != null) {
                    GlassCard(
                        glowColor = palette.errorColor,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = genError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.errorColor,
                        )
                    }
                }

                val generated = preview
                if (generated != null) {
                    GlassCard(
                        glowColor = palette.successColor,
                        contentPadding = PaddingValues(14.dp),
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
                                        text = generated.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${generated.cards.size} cards ready to save",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary,
                                    )
                                }
                                GlassPill(text = generated.subject, selected = true)
                            }

                            generated.cards.forEachIndexed { idx, card ->
                                GlassCard(
                                    contentPadding = PaddingValues(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Q${idx + 1}. ${card.front}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = card.back,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextButton(
                                    onClick = { aiViewModel.clearGeneratedDeck() },
                                ) {
                                    Text("Discard", color = palette.textSecondary)
                                }
                                GlassPrimaryButton(
                                    text = "Save to Flashcards",
                                    icon = Icons.Rounded.Style,
                                    onClick = {
                                        onSaveDeck(generated.title, generated.subject, generated.cards)
                                        aiViewModel.clearGeneratedDeck()
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_save_generated_deck_button"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
