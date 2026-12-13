package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.models.UiState
import com.example.services.AuthService
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereIntensity
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.paletteFor
import com.example.viewmodel.AiAssistantViewModel
import com.example.viewmodel.RainyFocusViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    authService: AuthService,
    viewModel: RainyFocusViewModel,
    aiViewModel: AiAssistantViewModel,
    selectedTheme: AppThemeOption,
    onOpenThemeSheet: () -> Unit,
    onBack: () -> Unit,
    bottomExtraPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val palette = LocalGlassPalette.current

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val atmosphere by viewModel.atmosphereConfig.collectAsStateWithLifecycle()
    val savedApiKey by aiViewModel.savedApiKey.collectAsStateWithLifecycle()
    val selectedModel by aiViewModel.selectedModel.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    var settingsMixMode by remember(atmosphere.isMixed) { mutableStateOf(atmosphere.isMixed) }

    val profile = (profileState as? UiState.Success)?.data
    var displayNameInput by remember { mutableStateOf("") }
    var streamInput by remember { mutableStateOf("") }
    var goalHours by remember { mutableLongStateOf(4L) }
    var showApiKeyDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val payload = viewModel.buildBackupJson(selectedTheme)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open destination file.")
        }.onSuccess {
            viewModel.notifyBackupMessage("Backup exported successfully as JSON.")
        }.onFailure { err ->
            viewModel.notifyBackupMessage(err.localizedMessage ?: "Failed to export backup.")
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read selected backup file.")
        }.onSuccess { rawJson ->
            viewModel.restoreFromBackupJson(rawJson)
        }.onFailure { err ->
            viewModel.notifyBackupMessage(err.localizedMessage ?: "Failed to import backup.")
        }
    }

    LaunchedEffect(profile?.userId, profile?.displayName, profile?.studyStream, profile?.dailyGoalHours) {
        if (profile != null) {
            displayNameInput = profile.displayName
            streamInput = profile.studyStream
            goalHours = profile.dailyGoalHours
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 24.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to profile",
                        tint = palette.textPrimary,
                    )
                }
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Themes, study goals, AI key & local backup",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        if (actionMessage != null) {
            item {
                GlassCard(glowColor = palette.successColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(actionMessage.orEmpty(), color = palette.textPrimary, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearMessage() }) {
                            Text("OK", color = palette.successColor)
                        }
                    }
                }
            }
        }

        // Theme & Atmosphere Engine Card
        item {
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Atmosphere & Themes", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                            Text(
                                text = "Active: ${atmosphere.summaryLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                        GlassPill(
                            text = "Studio",
                            selected = true,
                            leadingIcon = Icons.Rounded.Palette,
                            onClick = onOpenThemeSheet,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPill(
                            text = if (settingsMixMode) "Mix Mode On" else "Mix Themes",
                            selected = settingsMixMode,
                            leadingIcon = Icons.Rounded.Layers,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                settingsMixMode = !settingsMixMode
                            },
                        )
                        if (atmosphere.isMixed) {
                            GlassPill(
                                text = "Clear Mix",
                                selected = false,
                                leadingIcon = Icons.Rounded.ClearAll,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.clearAtmosphereMix()
                                    settingsMixMode = false
                                },
                            )
                        }
                        AtmosphereIntensity.entries.forEach { level ->
                            GlassPill(
                                text = level.label,
                                selected = atmosphere.intensity == level,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setAtmosphereIntensity(level)
                                },
                            )
                        }
                    }

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(AppThemeOption.entries, key = { it.id }) { option ->
                            val optPalette = paletteFor(option)
                            val isActive = option in atmosphere.normalizedActiveThemes
                            val isPrimary = option == atmosphere.primaryTheme
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            colors = listOf(
                                                optPalette.bgMid.copy(alpha = if (isActive) 0.92f else 0.72f),
                                                optPalette.bgBottom.copy(alpha = if (isActive) 0.92f else 0.72f),
                                            )
                                        )
                                    )
                                    .border(
                                        width = if (isActive) 1.5.dp else 0.9.dp,
                                        color = if (isPrimary) optPalette.accentPrimary else if (isActive) optPalette.accentSecondary else palette.glassBorderBottom,
                                        shape = RoundedCornerShape(18.dp),
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (settingsMixMode) {
                                            viewModel.toggleMixTheme(option)
                                        } else {
                                            viewModel.selectTheme(option)
                                        }
                                    }
                                    .padding(12.dp)
                                    .testTag("theme_option_${option.id.lowercase()}"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                androidx.compose.ui.graphics.Brush.linearGradient(
                                                    colors = listOf(optPalette.accentPrimary, optPalette.accentSecondary)
                                                )
                                            )
                                    )
                                    if (isActive) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Active theme",
                                            tint = optPalette.accentPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = option.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = optPalette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                Text(
                                    text = if (isPrimary && atmosphere.isMixed) "Base • ${option.shortLabel}" else option.effectSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = optPalette.textSecondary,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Study Goals & Stream
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Study Goals & Stream", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    GlassTextField(
                        value = displayNameInput,
                        onValueChange = { displayNameInput = it },
                        label = "Display Name",
                    )
                    GlassTextField(
                        value = streamInput,
                        onValueChange = { streamInput = it },
                        label = "Study Stream / Subjects",
                        placeholder = "e.g., A/L Combined Maths, Physics, ICT",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Daily Goal:", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        listOf(2L, 4L, 6L, 8L).forEach { hrs ->
                            GlassPill(
                                text = "${hrs}h",
                                selected = goalHours == hrs,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    goalHours = hrs
                                },
                            )
                        }
                    }
                    GlassPrimaryButton(
                        text = "Save Study Profile",
                        onClick = {
                            viewModel.updateProfile(displayNameInput, streamInput, goalHours, selectedTheme)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Google AI API Key Settings Card
        item {
            val hasKey = savedApiKey.isNotBlank()
            GlassCard(
                glowColor = if (hasKey) palette.successColor else palette.warningColor,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google AI (Gemini) Key", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(
                            text = if (hasKey) "Configured ($selectedModel) • Encrypted" else "Not configured yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    GlassPill(
                        text = if (hasKey) "Manage" else "Set Key",
                        selected = true,
                        leadingIcon = Icons.Rounded.Key,
                        onClick = { showApiKeyDialog = true },
                    )
                }
            }
        }

        // Local Data Backup & Restore (JSON)
        item {
            GlassCard(
                glowColor = palette.accentSecondary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Local Data Backup & Restore",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Export your flashcards, schedule, focus logs, exam countdown, syllabus checklist, and preferences as JSON.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPrimaryButton(
                            text = "Export JSON",
                            icon = Icons.Rounded.Upload,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                exportBackupLauncher.launch("rainyfocus-backup-${System.currentTimeMillis()}.json")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button"),
                        )
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("import_backup_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import JSON", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Sign Out / Switch Account
        item {
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        authService.signOut(credentialManager)
                    }
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.errorColor),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out_switch), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showApiKeyDialog) {
        GeminiApiKeyDialog(
            initialKey = savedApiKey,
            initialModel = selectedModel,
            onDismiss = { showApiKeyDialog = false },
            onSave = { key, model ->
                aiViewModel.saveApiKey(key)
                aiViewModel.selectModel(model)
                showApiKeyDialog = false
            },
        )
    }
}
