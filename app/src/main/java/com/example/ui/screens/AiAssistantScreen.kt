package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.models.AiAttachment
import com.example.models.AiTutorLanguage
import com.example.models.GeneratedCardDraft
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import com.example.services.AiAttachmentLoader
import com.example.ui.components.AiDeckGeneratorDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassModalBottomSheet
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.AiAssistantViewModel

@Composable
fun AiAssistantScreen(
    viewModel: AiAssistantViewModel,
    studyStream: String,
    studyFiles: List<StudyFileItem> = emptyList(),
    onSaveGeneratedDeck: (title: String, subject: String, cards: List<GeneratedCardDraft>) -> Unit,
    bottomExtraPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current

    val apiKey by viewModel.savedApiKey.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedModel.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val isAttaching by viewModel.isAttaching.collectAsStateWithLifecycle()
    val attachmentError by viewModel.attachmentError.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var inputPrompt by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(false) }
    var showDeckGeneratorDialog by remember { mutableStateOf(false) }
    var showStudyFilePicker by remember { mutableStateOf(false) }
    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val listState = rememberLazyListState()

    val hasKey = apiKey.isNotBlank()
    val canSend = (inputPrompt.isNotBlank() || pendingAttachments.isNotEmpty()) && !isLoading && !isAttaching

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageUri(context, uri, fromCamera = false)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.attachImageUri(context, uri, fromCamera = true)
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val uri = AiAttachmentLoader.createCameraPhotoUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { err ->
            viewModel.showAttachmentError(err.localizedMessage ?: "Unable to open device camera.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.showAttachmentError("Camera permission denied. Choose a photo from Gallery or Study Vault instead.")
        }
    }

    val quickDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val meta = readPickedDocForAi(context, uri)
            viewModel.attachStudyFile(context, meta)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 8.dp,
                bottom = 14.dp + bottomExtraPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionHeader(
            title = "AI Study Tutor",
            subtitle = "Sinhala • Singlish • English | Study Vault & Photo Solver",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPill(
                        text = if (hasKey) "Key Active" else "Add Key",
                        selected = hasKey,
                        leadingIcon = Icons.Rounded.Key,
                        accentOverride = if (hasKey) palette.successColor else palette.warningColor,
                        onClick = { showKeyDialog = true },
                        modifier = Modifier.testTag("ai_api_key_button"),
                    )
                    IconButton(onClick = { viewModel.clearConversation() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = palette.textSecondary)
                    }
                }
            },
        )

        // Language preference pill selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = palette.accentPrimary,
                modifier = Modifier.size(16.dp),
            )
            AiTutorLanguage.entries.forEach { lang ->
                GlassPill(
                    text = lang.fullLabel,
                    selected = selectedLanguage == lang,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectLanguage(lang)
                    },
                    modifier = Modifier.testTag("ai_lang_${lang.name.lowercase()}"),
                )
            }
        }

        if (banner != null) {
            GlassCard(
                glowColor = palette.successColor,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(banner.orEmpty(), color = palette.textPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.clearBanner() }) { Text("OK") }
                }
            }
        }

        // Quick Explain Modes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val explainPresets = listOf(
                Triple(
                    "60-Sec Rush Summary",
                    "ai_quick_rush_summary",
                    "Give me a 60-second rush summary: key formulas, high-yield concepts, and fast exam recall hooks for ",
                ),
                Triple(
                    "Common Student Mistakes",
                    "ai_quick_common_mistakes",
                    "List the most common student mistakes, misconceptions, and unit/sign traps to avoid for ",
                ),
                Triple(
                    "Step-by-Step Solution",
                    "ai_quick_step_by_step",
                    "Solve or explain step-by-step clearly, showing every formula, substitution, and reason for ",
                ),
            )
            explainPresets.forEach { (label, tag, prefix) ->
                GlassPill(
                    text = label,
                    leadingIcon = Icons.Rounded.AutoAwesome,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val stagedText = inputPrompt.trim()
                        if ((stagedText.isNotEmpty() || pendingAttachments.isNotEmpty()) && hasKey && !isLoading) {
                            val combined = if (stagedText.isNotEmpty()) {
                                "$prefix$stagedText"
                            } else {
                                "${prefix}the attached study material."
                            }
                            if (viewModel.sendMessage(combined, studyStream)) {
                                inputPrompt = ""
                            }
                        } else {
                            inputPrompt = prefix
                        }
                    },
                    modifier = Modifier.testTag(tag),
                )
            }
            GlassPill(
                text = "Make Flashcards",
                selected = true,
                leadingIcon = Icons.Rounded.AutoAwesome,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (inputPrompt.isBlank()) {
                        val lastModelText = messages.lastOrNull { it.role == "model" && !it.isError }?.content
                        val attachmentHint = pendingAttachments.firstOrNull()?.name
                        inputPrompt = when {
                            attachmentHint != null -> "Key exam questions and answers from $attachmentHint"
                            lastModelText != null -> lastModelText.take(600)
                            else -> ""
                        }
                    }
                    showDeckGeneratorDialog = true
                },
                modifier = Modifier.testTag("ai_make_flashcards_chip"),
            )
        }

        // Chat message list
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    GlassCard(
                        strong = isUser,
                        glowColor = when {
                            msg.isError -> palette.errorColor
                            isUser -> palette.accentPrimary
                            else -> palette.accentSecondary
                        },
                        modifier = Modifier.fillMaxWidth(0.90f),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isUser) "You" else "Gemini Tutor ($selectedModel)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.isError) palette.errorColor else palette.accentPrimary,
                                )
                                Text(
                                    text = msg.timestampLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                )
                            }

                            if (msg.attachments.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    msg.attachments.forEach { badge ->
                                        if (badge.isImage && badge.uriString.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(Uri.parse(badge.uriString))
                                                    .size(220)
                                                    .crossfade(180)
                                                    .build(),
                                                contentDescription = badge.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        1.dp,
                                                        palette.glassBorderTop.copy(alpha = 0.55f),
                                                        RoundedCornerShape(12.dp),
                                                    ),
                                            )
                                        } else {
                                            GlassPill(
                                                text = badge.name,
                                                leadingIcon = if (badge.mimeType.contains("pdf")) {
                                                    Icons.Rounded.PictureAsPdf
                                                } else {
                                                    Icons.Rounded.Description
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (msg.isError) palette.errorColor else palette.textPrimary,
                            )

                            if (msg.isError && !hasKey) {
                                TextButton(
                                    onClick = { showKeyDialog = true },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                ) {
                                    Text("Tap here to add Gemini API Key →", color = palette.accentPrimary)
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(0.75f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = palette.accentPrimary,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Reading material & solving step-by-step…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Attachment / Size / Permission Error Banner
        if (attachmentError != null) {
            GlassCard(
                glowColor = palette.errorColor,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = attachmentError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.errorColor,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.clearAttachmentError() }) {
                        Text("Dismiss", color = palette.textSecondary)
                    }
                }
            }
        }

        // Removable Pending Attachments & Photo Thumbnail Preview Strip
        AnimatedVisibility(visible = pendingAttachments.isNotEmpty() || isAttaching) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isAttaching) {
                    GlassCard(
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accentPrimary,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Preparing attachment…",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
                pendingAttachments.forEach { attachment ->
                    PendingAttachmentChip(
                        attachment = attachment,
                        onRemove = { viewModel.removeAttachment(attachment.id) },
                    )
                }
            }
        }

        // Attachment Toolbar: Study Files + Photo / Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPill(
                text = "Attach Study File",
                leadingIcon = Icons.Rounded.FolderOpen,
                selected = pendingAttachments.any { !it.isImage },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showStudyFilePicker = true
                },
                modifier = Modifier.testTag("ai_attach_study_file_button"),
            )
            GlassPill(
                text = "Photo / Camera",
                leadingIcon = Icons.Rounded.AddAPhoto,
                selected = pendingAttachments.any { it.isImage },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showPhotoSourceSheet = true
                },
                modifier = Modifier.testTag("ai_attach_photo_button"),
            )
        }

        // Input Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassTextField(
                value = inputPrompt,
                onValueChange = { inputPrompt = it },
                label = "Ask in English, සිංහල, or Singlish...",
                singleLine = false,
                maxLines = 4,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input"),
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val sent = viewModel.sendMessage(inputPrompt, studyStream)
                    if (sent) inputPrompt = ""
                },
                enabled = canSend,
                shape = RoundedCornerShape(18.dp),
                color = if (canSend) palette.accentPrimary else palette.glassSurface,
                modifier = Modifier
                    .size(54.dp)
                    .testTag("ai_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send prompt",
                    tint = if (canSend) palette.bgTop else palette.textSecondary,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }

    if (showPhotoSourceSheet) {
        GlassModalBottomSheet(onDismiss = { showPhotoSourceSheet = false }) {
            Text(
                text = "Solve from Photo",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            Text(
                text = "Snap a textbook problem, past paper question, or handwritten note — works with English, Sinhala, equations & diagrams.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
            GlassPrimaryButton(
                text = "Take Photo (Camera)",
                icon = Icons.Rounded.CameraAlt,
                onClick = {
                    showPhotoSourceSheet = false
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        launchCameraCapture()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_camera_capture_option"),
            )
            GlassCard(
                onClick = {
                    showPhotoSourceSheet = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_gallery_picker_option"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = palette.accentPrimary)
                    Column {
                        Text(
                            text = "Choose from Photo Gallery",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "Uses Android Photo Picker (no storage permissions needed)",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }
    }

    if (showStudyFilePicker) {
        StudyFilePickerSheet(
            studyFiles = studyFiles,
            onDismiss = { showStudyFilePicker = false },
            onSelectFile = { file ->
                showStudyFilePicker = false
                viewModel.attachStudyFile(context, file)
            },
            onPickDeviceDocument = {
                showStudyFilePicker = false
                quickDocLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
            },
        )
    }

    if (showKeyDialog) {
        GeminiApiKeyDialog(
            initialKey = apiKey,
            initialModel = selectedModel,
            onDismiss = { showKeyDialog = false },
            onSave = { newKey, newModel ->
                viewModel.saveApiKey(newKey)
                viewModel.selectModel(newModel)
                showKeyDialog = false
            },
        )
    }

    if (showDeckGeneratorDialog) {
        AiDeckGeneratorDialog(
            aiViewModel = viewModel,
            studyStream = studyStream,
            initialNotes = inputPrompt,
            onDismiss = { showDeckGeneratorDialog = false },
            onSaveDeck = onSaveGeneratedDeck,
        )
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: AiAttachment,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current

    if (attachment.isImage && attachment.uriString.isNotBlank()) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(palette.glassSurface)
                .border(1.dp, palette.accentPrimary.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(6.dp)
                .testTag("pending_image_chip_${attachment.name}"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(Uri.parse(attachment.uriString))
                        .size(200)
                        .crossfade(160)
                        .build(),
                    contentDescription = attachment.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.width(105.dp)) {
                    Text(
                        text = attachment.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${attachment.sourceLabel} • ${formatAttachmentBytes(attachment.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove ${attachment.name}",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    } else {
        val fileIcon = when {
            attachment.mimeType.contains("pdf", ignoreCase = true) -> Icons.Rounded.PictureAsPdf
            attachment.isImage -> Icons.Rounded.Image
            else -> Icons.Rounded.Description
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(palette.accentPrimary.copy(alpha = 0.16f))
                .border(0.9.dp, palette.accentPrimary.copy(alpha = 0.48f), RoundedCornerShape(16.dp))
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                .testTag("pending_file_chip_${attachment.name}"),
        ) {
            Icon(fileIcon, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
            Column {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(140.dp),
                )
                Text(
                    text = "${attachment.sourceLabel} • ${formatAttachmentBytes(attachment.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove ${attachment.name}",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun StudyFilePickerSheet(
    studyFiles: List<StudyFileItem>,
    onDismiss: () -> Unit,
    onSelectFile: (StudyFileItem) -> Unit,
    onPickDeviceDocument: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    var search by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf<StudyFileCategory?>(null) }

    val filtered = remember(studyFiles, search, selectedCat) {
        studyFiles.filter { f ->
            val catMatch = selectedCat == null || f.category == selectedCat?.name
            val qMatch = search.isBlank() ||
                f.name.contains(search, ignoreCase = true) ||
                f.folderName.contains(search, ignoreCase = true) ||
                (f.notes?.contains(search, ignoreCase = true) == true)
            catMatch && qMatch
        }
    }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Attach from Study Files",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Past Papers, Model Papers, Tutes & Notes",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            GlassPill(
                text = "From Device",
                leadingIcon = Icons.Rounded.UploadFile,
                onClick = onPickDeviceDocument,
                modifier = Modifier.testTag("ai_pick_device_doc_button"),
            )
        }

        GlassTextField(
            value = search,
            onValueChange = { search = it },
            label = "Search your Study Vault",
            placeholder = "e.g., 2023 Physics or Integration",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassPill(
                text = "All (${studyFiles.size})",
                selected = selectedCat == null,
                onClick = { selectedCat = null },
            )
            StudyFileCategory.entries.forEach { cat ->
                GlassPill(
                    text = cat.label,
                    selected = selectedCat == cat,
                    onClick = { selectedCat = if (selectedCat == cat) null else cat },
                )
            }
        }

        if (filtered.isEmpty()) {
            GlassCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (studyFiles.isEmpty()) {
                            "Your Study Vault has no saved files yet."
                        } else {
                            "No saved files match \"$search\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    GlassPrimaryButton(
                        text = "Pick PDF / TXT / Image from Device",
                        icon = Icons.Rounded.UploadFile,
                        onClick = onPickDeviceDocument,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { file ->
                    val cat = StudyFileCategory.fromName(file.category)
                    val icon = when {
                        file.mimeType.contains("pdf", ignoreCase = true) -> Icons.Rounded.PictureAsPdf
                        file.mimeType.startsWith("image/", ignoreCase = true) -> Icons.Rounded.Image
                        else -> Icons.Rounded.Description
                    }
                    GlassCard(
                        onClick = { onSelectFile(file) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_pick_item_${file.id}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = palette.accentPrimary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${cat.label} • ${file.folderName} • ${formatAttachmentBytes(file.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "Attach",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accentPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun readPickedDocForAi(context: Context, uri: Uri): StudyFileItem {
    var displayName = "Study_Document.pdf"
    var sizeBytes = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
            if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
        }
    }
    val mime = context.contentResolver.getType(uri) ?: "application/pdf"
    return StudyFileItem(
        id = "picked_${System.currentTimeMillis()}",
        name = displayName,
        category = StudyFileCategory.PAST_PAPERS.name,
        folderName = "Device",
        mimeType = mime,
        uriString = uri.toString(),
        sizeBytes = sizeBytes,
    )
}

private fun formatAttachmentBytes(bytes: Long): String = when {
    bytes <= 0L -> "Note"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

@Composable
fun GeminiApiKeyDialog(
    initialKey: String,
    initialModel: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var keyInput by remember { mutableStateOf(initialKey) }
    var model by remember { mutableStateOf(initialModel) }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google AI (Gemini) API Key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your personal Gemini API key is encrypted with Android Keystore and stored only on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("Gemini API Key") },
                    placeholder = { Text("AIza...") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility",
                            )
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-2.5-flash", "gemini-2.5-flash-lite").forEach { m ->
                        GlassPill(
                            text = if (m == "gemini-2.5-flash") "2.5 Flash" else "2.5 Flash-Lite",
                            selected = model == m,
                            onClick = { model = m },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(keyInput, model) }) {
                Text("Save Key")
            }
        },
        dismissButton = {
            Row {
                if (initialKey.isNotBlank()) {
                    TextButton(onClick = { onSave("", model) }) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
