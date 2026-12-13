package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.models.AiAttachment
import com.example.models.AiAttachmentBadge
import com.example.models.AiChatMessage
import com.example.models.AiTutorLanguage
import com.example.models.GeneratedFlashcardDeck
import com.example.models.StudyFileItem
import com.example.services.AiAttachmentLoader
import com.example.services.GeminiApiService
import com.example.services.LocalPreferencesService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AiAssistantViewModel(
    private val preferences: LocalPreferencesService,
    private val geminiService: GeminiApiService = GeminiApiService(),
) : ViewModel() {

    val savedApiKey: StateFlow<String> = preferences.geminiApiKeyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val selectedModel: StateFlow<String> = preferences.geminiModelFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalPreferencesService.DEFAULT_GEMINI_MODEL)

    val selectedLanguage: StateFlow<AiTutorLanguage> = preferences.aiTutorLanguageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AiTutorLanguage.AUTO)

    private val _messages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = "welcome",
                role = "model",
                content = "Welcome to RainyFocus AI Tutor! Attach Past Papers, Tutes, or a photo of any question, and ask in Sinhala (සිංහල), Singlish, or English.",
                timestampLabel = "Ready",
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<AiAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<AiAttachment>> = _pendingAttachments.asStateFlow()

    private val _isAttaching = MutableStateFlow(false)
    val isAttaching: StateFlow<Boolean> = _isAttaching.asStateFlow()

    private val _attachmentError = MutableStateFlow<String?>(null)
    val attachmentError: StateFlow<String?> = _attachmentError.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isGeneratingDeck = MutableStateFlow(false)
    val isGeneratingDeck: StateFlow<Boolean> = _isGeneratingDeck.asStateFlow()

    private val _generatedDeckPreview = MutableStateFlow<GeneratedFlashcardDeck?>(null)
    val generatedDeckPreview: StateFlow<GeneratedFlashcardDeck?> = _generatedDeckPreview.asStateFlow()

    private val _deckGenError = MutableStateFlow<String?>(null)
    val deckGenError: StateFlow<String?> = _deckGenError.asStateFlow()

    fun saveApiKey(rawKey: String) {
        viewModelScope.launch {
            preferences.saveGeminiApiKey(rawKey)
            _statusBanner.value = if (rawKey.trim().isBlank()) {
                "API key cleared from device."
            } else {
                "Personal Gemini API key encrypted & saved on-device."
            }
        }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch {
            preferences.saveGeminiModel(modelId)
        }
    }

    fun selectLanguage(language: AiTutorLanguage) {
        viewModelScope.launch {
            preferences.saveAiTutorLanguage(language)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearAttachmentError() {
        _attachmentError.value = null
    }

    fun showAttachmentError(message: String) {
        _attachmentError.value = message
    }

    fun clearGeneratedDeck() {
        _generatedDeckPreview.value = null
        _deckGenError.value = null
    }

    fun clearConversation() {
        _messages.value = listOf(
            AiChatMessage(
                id = "welcome_${System.currentTimeMillis()}",
                role = "model",
                content = "Conversation cleared. Ask any question in Sinhala, Singlish, or English, or attach a past paper or photo!",
                timestampLabel = timeLabel(),
            )
        )
    }

    fun attachStudyFile(context: Context, file: StudyFileItem) {
        if (_isAttaching.value) return
        if (_pendingAttachments.value.size >= 4) {
            _attachmentError.value = "You can attach up to 4 files or photos per message."
            return
        }
        val alreadyAttached = _pendingAttachments.value.any {
            (file.uriString.isNotBlank() && it.uriString == file.uriString) ||
                (file.uriString.isBlank() && it.name == file.name)
        }
        if (alreadyAttached) {
            _attachmentError.value = "\"${file.name}\" is already attached."
            return
        }

        _attachmentError.value = null
        _isAttaching.value = true
        viewModelScope.launch {
            val res = AiAttachmentLoader.loadFromStudyFile(context.applicationContext, file)
            _isAttaching.value = false
            res.onSuccess { attachment ->
                addAttachmentChecked(attachment)
            }.onFailure { err ->
                _attachmentError.value = err.localizedMessage ?: "Unable to attach \"${file.name}\"."
            }
        }
    }

    fun attachImageUri(context: Context, uri: Uri, fromCamera: Boolean) {
        if (_isAttaching.value) return
        if (_pendingAttachments.value.size >= 4) {
            _attachmentError.value = "You can attach up to 4 files or photos per message."
            return
        }
        _attachmentError.value = null
        _isAttaching.value = true
        viewModelScope.launch {
            val res = AiAttachmentLoader.loadFromImageUri(
                context = context.applicationContext,
                uri = uri,
                sourceLabel = if (fromCamera) "Camera Photo" else "Gallery Photo",
                displayNameHint = if (fromCamera) "Captured Question" else "Study Photo",
            )
            _isAttaching.value = false
            res.onSuccess { attachment ->
                addAttachmentChecked(attachment)
            }.onFailure { err ->
                _attachmentError.value = err.localizedMessage ?: "Unable to load selected photo."
            }
        }
    }

    private fun addAttachmentChecked(attachment: AiAttachment) {
        val currentInline = _pendingAttachments.value
            .filter { !it.base64Data.isNullOrBlank() }
            .sumOf { it.sizeBytes }
        val addingInline = if (!attachment.base64Data.isNullOrBlank()) attachment.sizeBytes else 0L
        if (currentInline + addingInline > GeminiApiService.MAX_TOTAL_INLINE_BYTES) {
            _attachmentError.value =
                "Combined attachments exceed the 15 MB limit. Remove a file or attach photos of key pages."
            return
        }
        _pendingAttachments.update { it + attachment }
    }

    fun removeAttachment(attachmentId: String) {
        _pendingAttachments.update { list -> list.filterNot { it.id == attachmentId } }
    }

    fun generateDeckFromNotes(notesOrTopic: String, studyStream: String, cardCount: Int = 6) {
        if (_isGeneratingDeck.value) return
        _deckGenError.value = null
        _generatedDeckPreview.value = null
        _isGeneratingDeck.value = true

        viewModelScope.launch {
            val result = geminiService.generateFlashcardDeck(
                apiKey = savedApiKey.value,
                preferredModel = selectedModel.value,
                studyStream = studyStream,
                sourceNotesOrTopic = notesOrTopic,
                cardCount = cardCount,
            )
            _isGeneratingDeck.value = false
            result.onSuccess { deck ->
                _generatedDeckPreview.value = deck
            }.onFailure { err ->
                _deckGenError.value = err.localizedMessage ?: "Failed to generate flashcard deck."
            }
        }
    }

    fun sendMessage(promptText: String, studyStream: String): Boolean {
        val clean = promptText.trim()
        val attachmentsToSend = _pendingAttachments.value
        if ((clean.isEmpty() && attachmentsToSend.isEmpty()) || _isLoading.value) return false

        val currentKey = savedApiKey.value
        val modelId = selectedModel.value
        val language = selectedLanguage.value

        if (currentKey.isBlank()) {
            _messages.update {
                it + AiChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "model",
                    content = "No Google Gemini API key is configured yet. Tap \"Add Key\" above to enter and save your personal key.",
                    timestampLabel = timeLabel(),
                    isError = true,
                )
            }
            return false
        }

        val displayContent = clean.ifBlank {
            "Analyze attached study material (${attachmentsToSend.joinToString { it.name }})"
        }
        val badges = attachmentsToSend.map { att ->
            AiAttachmentBadge(
                name = att.name,
                mimeType = att.mimeType,
                uriString = att.uriString,
                isImage = att.isImage,
            )
        }

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = displayContent,
            timestampLabel = timeLabel(),
            attachments = badges,
        )
        _messages.update { it + userMsg }
        _pendingAttachments.value = emptyList()
        _attachmentError.value = null

        _isLoading.value = true
        viewModelScope.launch {
            val historyPairs = _messages.value
                .filter { !it.isError && !it.id.startsWith("welcome") && it.id != userMsg.id }
                .map { it.role to it.content }

            val result = geminiService.sendStudyPrompt(
                apiKey = currentKey,
                preferredModel = modelId,
                studyStream = studyStream,
                language = language,
                history = historyPairs,
                userPrompt = clean,
                attachments = attachmentsToSend,
            )

            _isLoading.value = false
            result.onSuccess { reply ->
                _messages.update {
                    it + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "model",
                        content = reply,
                        timestampLabel = timeLabel(),
                    )
                }
            }.onFailure { err ->
                _messages.update {
                    it + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "model",
                        content = err.localizedMessage ?: "Failed to get response from Gemini API.",
                        timestampLabel = timeLabel(),
                        isError = true,
                    )
                }
            }
        }
        return true
    }

    private fun timeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
