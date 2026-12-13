package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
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

@Composable
fun FilesScreen(
    viewModel: RainyFocusViewModel,
    bottomExtraPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current
    val filesState by viewModel.studyFiles.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf<StudyFileCategory?>(null) }
    var starredOnly by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var customFolders by remember { mutableStateOf(listOf("Combined Maths", "Physics", "ICT")) }

    var pendingImportMeta by remember { mutableStateOf<ImportedDocMeta?>(null) }
    var editingFile by remember { mutableStateOf<StudyFileItem?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showManualNoteDialog by remember { mutableStateOf(false) }
    var openErrorMsg by remember { mutableStateOf<String?>(null) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            pendingImportMeta = readDocumentMetadata(context, uri)
        }
    }

    val allFiles = (filesState as? UiState.Success)?.data.orEmpty()
    val folderOptions = remember(allFiles, customFolders) {
        (customFolders + allFiles.map { it.folderName }).filter { it.isNotBlank() }.distinct()
    }

    val filteredFiles = remember(allFiles, selectedCategory, starredOnly, searchQuery, selectedFolder) {
        allFiles.filter { item ->
            val matchCat = selectedCategory == null || item.category == selectedCategory?.name
            val matchStar = !starredOnly || item.starred
            val matchFolder = selectedFolder == null || item.folderName.equals(selectedFolder, ignoreCase = true)
            val matchQuery = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.folderName.contains(searchQuery, ignoreCase = true) ||
                (item.notes?.contains(searchQuery, ignoreCase = true) == true)
            matchCat && matchStar && matchFolder && matchQuery
        }
    }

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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionHeader(
                title = "Study Vault",
                subtitle = "Past Papers, Model Papers & Tutes",
                trailing = {
                    GlassPrimaryButton(
                        text = "+ Add",
                        icon = Icons.Rounded.UploadFile,
                        onClick = {
                            openDocLauncher.launch(arrayOf("application/pdf", "text/*", "image/*", "*/*"))
                        },
                        modifier = Modifier.testTag("import_study_file_button"),
                    )
                },
            )
        }

        // Search & Quick actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search papers, tutes, or notes",
                    placeholder = "e.g., 2023 Physics",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassPill(
                        text = "All",
                        selected = selectedCategory == null && !starredOnly,
                        onClick = {
                            selectedCategory = null
                            starredOnly = false
                        },
                    )
                    GlassPill(
                        text = "Starred",
                        selected = starredOnly,
                        leadingIcon = Icons.Rounded.Star,
                        onClick = { starredOnly = !starredOnly },
                    )
                    StudyFileCategory.entries.forEach { cat ->
                        GlassPill(
                            text = cat.label,
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                        )
                    }
                }
            }
        }

        // Folders row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(
                    text = "New Folder",
                    leadingIcon = Icons.Rounded.CreateNewFolder,
                    onClick = { showNewFolderDialog = true },
                )
                GlassPill(
                    text = "New Note",
                    leadingIcon = Icons.Rounded.Add,
                    onClick = { showManualNoteDialog = true },
                )
                GlassPill(
                    text = "All Folders",
                    selected = selectedFolder == null,
                    onClick = { selectedFolder = null },
                )
                folderOptions.forEach { folder ->
                    GlassPill(
                        text = folder,
                        leadingIcon = Icons.Rounded.Folder,
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
                    )
                }
            }
        }

        if (openErrorMsg != null) {
            item {
                GlassCard(glowColor = palette.warningColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(openErrorMsg.orEmpty(), color = palette.warningColor, modifier = Modifier.weight(1f))
                        TextButton(onClick = { openErrorMsg = null }) { Text("Dismiss") }
                    }
                }
            }
        }

        when (val state = filesState) {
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
                if (filteredFiles.isEmpty()) {
                    item {
                        StudyDeskEmptyState(
                            title = "Your Study Vault Is Empty",
                            subtitle = "Import PDFs, past papers, model papers, or create study notes organized by folder.",
                            actionLabel = "+ Add Document",
                            onAction = {
                                openDocLauncher.launch(arrayOf("application/pdf", "text/*", "image/*", "*/*"))
                            },
                        )
                    }
                } else {
                    items(filteredFiles, key = { it.id }) { file ->
                        val cat = StudyFileCategory.fromName(file.category)
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = palette.accentPrimary,
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp),
                                    ) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "${cat.label} • ${file.folderName} • ${formatBytes(file.sizeBytes)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.toggleFileStar(file) }) {
                                        Icon(
                                            imageVector = if (file.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = "Favorite file",
                                            tint = if (file.starred) palette.warningColor else palette.textSecondary,
                                        )
                                    }
                                }

                                if (!file.notes.isNullOrBlank()) {
                                    Text(
                                        text = file.notes.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    if (file.uriString.isNotBlank()) {
                                        TextButton(onClick = {
                                            val opened = openDocumentUri(context, file.uriString, file.mimeType)
                                            if (!opened) {
                                                openErrorMsg = "No app found to open ${file.name}, or file permission expired."
                                            }
                                        }) {
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = palette.accentPrimary)
                                            Text(" Open", color = palette.accentPrimary)
                                        }
                                    }
                                    IconButton(onClick = { editingFile = file }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename or move file", tint = palette.textSecondary)
                                    }
                                    IconButton(onClick = { viewModel.deleteStudyFile(file.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete file", tint = palette.errorColor)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingImportMeta?.let { meta ->
        FileMetadataDialog(
            title = "Organize Imported File",
            initialName = meta.name,
            initialCategory = selectedCategory ?: StudyFileCategory.PAST_PAPERS,
            initialFolder = selectedFolder ?: folderOptions.firstOrNull() ?: "General",
            initialNotes = "",
            folders = folderOptions,
            onDismiss = { pendingImportMeta = null },
            onSave = { name, cat, folder, notes ->
                viewModel.addStudyFile(
                    name = name,
                    category = cat,
                    folderName = folder,
                    mimeType = meta.mimeType,
                    uriString = meta.uriString,
                    sizeBytes = meta.sizeBytes,
                    notes = notes,
                )
                if (folder !in customFolders) customFolders = customFolders + folder
                pendingImportMeta = null
            },
        )
    }

    if (showManualNoteDialog) {
        FileMetadataDialog(
            title = "Create Study Note / Reference",
            initialName = "",
            initialCategory = selectedCategory ?: StudyFileCategory.TUTES,
            initialFolder = selectedFolder ?: folderOptions.firstOrNull() ?: "General",
            initialNotes = "",
            folders = folderOptions,
            onDismiss = { showManualNoteDialog = false },
            onSave = { name, cat, folder, notes ->
                viewModel.addStudyFile(
                    name = name,
                    category = cat,
                    folderName = folder,
                    mimeType = "text/plain",
                    uriString = "",
                    sizeBytes = (notes?.length ?: 0).toLong(),
                    notes = notes,
                )
                if (folder !in customFolders) customFolders = customFolders + folder
                showManualNoteDialog = false
            },
        )
    }

    editingFile?.let { file ->
        FileMetadataDialog(
            title = "Rename / Move File",
            initialName = file.name,
            initialCategory = StudyFileCategory.fromName(file.category),
            initialFolder = file.folderName,
            initialNotes = file.notes.orEmpty(),
            folders = folderOptions,
            onDismiss = { editingFile = null },
            onSave = { name, cat, folder, notes ->
                viewModel.updateStudyFile(
                    fileId = file.id,
                    name = name,
                    category = cat,
                    folderName = folder,
                    starred = file.starred,
                    notes = notes,
                )
                if (folder !in customFolders) customFolders = customFolders + folder
                editingFile = null
            },
        )
    }

    if (showNewFolderDialog) {
        var folderInput by remember { mutableStateOf("") }
        GlassModalBottomSheet(onDismiss = { showNewFolderDialog = false }) {
            Text(
                text = "Create Custom Folder",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            GlassTextField(
                value = folderInput,
                onValueChange = { folderInput = it },
                label = "Folder Name",
                placeholder = "e.g., Organic Chemistry",
            )
            GlassPrimaryButton(
                text = "Create Folder",
                onClick = {
                    val clean = folderInput.trim()
                    if (clean.isNotEmpty() && clean !in customFolders) {
                        customFolders = customFolders + clean
                        selectedFolder = clean
                    }
                    showNewFolderDialog = false
                },
                enabled = folderInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class ImportedDocMeta(
    val name: String,
    val mimeType: String,
    val uriString: String,
    val sizeBytes: Long,
)

private fun readDocumentMetadata(context: Context, uri: Uri): ImportedDocMeta {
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
    return ImportedDocMeta(displayName, mime, uri.toString(), sizeBytes)
}

private fun openDocumentUri(context: Context, uriString: String, mimeType: String): Boolean {
    return try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "Note"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

@Composable
private fun FileMetadataDialog(
    title: String,
    initialName: String,
    initialCategory: StudyFileCategory,
    initialFolder: String,
    initialNotes: String,
    folders: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, StudyFileCategory, String, String?) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var name by remember { mutableStateOf(initialName) }
    var category by remember { mutableStateOf(initialCategory) }
    var folder by remember { mutableStateOf(initialFolder) }
    var notes by remember { mutableStateOf(initialNotes) }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = name,
            onValueChange = { name = it },
            label = "File / Note Name",
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudyFileCategory.entries.forEach { cat ->
                GlassPill(text = cat.label, selected = category == cat, onClick = { category = cat })
            }
        }
        GlassTextField(
            value = folder,
            onValueChange = { folder = it },
            label = "Folder",
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            folders.forEach { f ->
                GlassPill(text = f, selected = folder == f, onClick = { folder = f })
            }
        }
        GlassTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "Summary / Notes (optional)",
            singleLine = false,
            maxLines = 3,
        )
        GlassPrimaryButton(
            text = "Save to Vault",
            onClick = { onSave(name, category, folder, notes) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
