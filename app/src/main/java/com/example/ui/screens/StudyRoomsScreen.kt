package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.ParticipantStatus
import com.example.models.RoomActivity
import com.example.models.RoomActivityType
import com.example.models.RoomParticipant
import com.example.models.RoomTimerPhase
import com.example.models.RoomTimerSyncMode
import com.example.models.StudyRoom
import com.example.models.StudyRoomSnapshot
import com.example.models.UiState
import com.example.services.OfflineSyncStatus
import com.example.services.StudyRoomSyncMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassModalBottomSheet
import com.example.ui.components.GlassPill
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudyDeskEmptyState
import com.example.ui.components.SyncStatusIndicatorPill
import com.example.ui.theme.LocalGlassPalette
import com.example.viewmodel.StudyRoomsViewModel

private val QUICK_NUDGES = listOf(
    "💧 Stay Focused",
    "☕ Break Time",
    "🔥 Keep Going",
    "✨ Great Pace",
)

@Composable
fun StudyRoomsScreen(
    viewModel: StudyRoomsViewModel,
    userDisplayName: String,
    activeSubject: String,
    isGuestMode: Boolean = false,
    onSignInWithGoogle: () -> Unit = {},
    bottomExtraPadding: Dp = 0.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val selectedCode by viewModel.selectedRoomCode.collectAsStateWithLifecycle()
    val syncMode by viewModel.syncMode.collectAsStateWithLifecycle()
    val offlineSyncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val myRoomsState by viewModel.myRooms.collectAsStateWithLifecycle()
    val snapshotState by viewModel.activeRoomSnapshot.collectAsStateWithLifecycle()
    val displayRemaining by viewModel.displayRemainingSeconds.collectAsStateWithLifecycle()
    val roomMessage by viewModel.roomMessage.collectAsStateWithLifecycle()
    val joinError by viewModel.joinError.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var joinCodeInput by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (selectedCode != null) {
        BackHandler { viewModel.closeRoom() }
        RoomSnapshotRoute(
            roomCode = selectedCode.orEmpty(),
            snapshotState = snapshotState,
            syncMode = syncMode,
            offlineSyncStatus = offlineSyncStatus,
            pendingSyncCount = pendingSyncCount,
            onFlushSync = { viewModel.flushRoomSyncQueue() },
            currentUserId = viewModel.currentUserId,
            remainingSeconds = displayRemaining,
            userDisplayName = userDisplayName,
            defaultSubject = activeSubject,
            roomMessage = roomMessage,
            onClearMessage = { viewModel.clearMessage() },
            onShowMessage = { viewModel.showMessage(it) },
            onRetry = { viewModel.retrySync() },
            onBack = { viewModel.closeRoom() },
            onToggleTimer = { room -> viewModel.toggleRoomTimer(room) },
            onResetTimer = { room -> viewModel.resetRoomTimer(room) },
            onSwitchPhase = { room, phase -> viewModel.switchTimerPhase(room, phase) },
            onUpdateStatus = { room, status, subj ->
                viewModel.updateMyStatus(room, userDisplayName, status, subj)
            },
            onSendNudge = { room, msg -> viewModel.sendNudge(room, userDisplayName, msg) },
            onPostNote = { room, msg -> viewModel.postNote(room, userDisplayName, msg) },
            onLeaveOrDelete = { room -> viewModel.leaveOrDeleteRoom(room) },
            canControlTimer = { room -> viewModel.canControlTimer(room) },
            bottomExtraPadding = bottomExtraPadding,
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 24.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionHeader(
                title = "Study Rooms",
                subtitle = "Focus live with friends & synced timers",
                trailing = {
                    GlassPrimaryButton(
                        text = "+ Create",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showCreateDialog = true
                        },
                        modifier = Modifier.testTag("create_room_button"),
                    )
                },
            )
        }

        // Sync Connection Mode Banner (Live Cloud vs Local Preview)
        item {
            GlassCard(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                glowColor = if (syncMode == StudyRoomSyncMode.LIVE_CLOUD) palette.successColor else palette.accentSecondary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            SyncStatusBadge(syncMode = syncMode)
                            Text(
                                text = if (syncMode == StudyRoomSyncMode.LIVE_CLOUD) {
                                    "Multi-device real-time sync"
                                } else {
                                    "Interactive local buddies"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        SyncStatusIndicatorPill(
                            status = offlineSyncStatus,
                            pendingCount = pendingSyncCount,
                            onClick = { viewModel.flushRoomSyncQueue() },
                        )
                    }

                    if (isGuestMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Link Google anytime for live multi-device rooms.",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            GlassPill(
                                text = "Link Google",
                                selected = true,
                                leadingIcon = Icons.AutoMirrored.Rounded.Login,
                                onClick = onSignInWithGoogle,
                                modifier = Modifier.testTag("rooms_link_google_button"),
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudyRoomSyncMode.entries.forEach { mode ->
                                GlassPill(
                                    text = mode.badgeText,
                                    selected = syncMode == mode,
                                    leadingIcon = if (mode == StudyRoomSyncMode.LIVE_CLOUD) {
                                        Icons.Rounded.CloudDone
                                    } else {
                                        Icons.Rounded.WifiTethering
                                    },
                                    onClick = { viewModel.switchSyncMode(mode) },
                                    modifier = Modifier.testTag("sync_mode_${mode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (roomMessage != null) {
            item {
                GlassCard(
                    glowColor = palette.accentPrimary,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = roomMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.clearMessage() }) {
                            Text("OK", color = palette.accentPrimary)
                        }
                    }
                }
            }
        }

        // Join by 6-Character Room Code Card
        item {
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Join with 6-Character Code",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassTextField(
                            value = joinCodeInput,
                            onValueChange = { raw ->
                                joinCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                                if (joinError != null) viewModel.clearJoinError()
                            },
                            label = "Room Code",
                            placeholder = "e.g., RAIN42",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_room_code_input"),
                        )
                        GlassPrimaryButton(
                            text = if (isBusy) "..." else "Join",
                            icon = Icons.AutoMirrored.Rounded.Login,
                            enabled = joinCodeInput.trim().length >= 4 && !isBusy,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.joinRoom(joinCodeInput, userDisplayName, activeSubject)
                            },
                            modifier = Modifier.testTag("join_room_button"),
                        )
                    }

                    if (syncMode == StudyRoomSyncMode.LOCAL_PREVIEW) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Quick preview:",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                            )
                            listOf("RAIN42", "ZEN808").forEach { sampleCode ->
                                GlassPill(
                                    text = "Try $sampleCode",
                                    selected = joinCodeInput == sampleCode,
                                    onClick = {
                                        joinCodeInput = sampleCode
                                        viewModel.joinRoom(sampleCode, userDisplayName, activeSubject)
                                    },
                                    modifier = Modifier.testTag("quick_join_$sampleCode"),
                                )
                            }
                        }
                    }

                    if (joinError != null) {
                        GlassCard(
                            glowColor = palette.errorColor,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = joinError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.errorColor,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { viewModel.clearJoinError() }) {
                                    Text("Dismiss", color = palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Your Active Rooms",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
        }

        when (val state = myRoomsState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accentPrimary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    GlassCard(glowColor = palette.errorColor, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(state.message, color = palette.errorColor)
                            GlassPill(
                                text = "Retry Sync",
                                selected = true,
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = { viewModel.retrySync() },
                            )
                        }
                    }
                }
            }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        StudyDeskEmptyState(
                            title = "No Active Study Rooms",
                            subtitle = "Create a calm study room and share the 6-character code with friends to focus together.",
                            actionLabel = "+ Create Study Room",
                            onAction = { showCreateDialog = true },
                        )
                    }
                } else {
                    items(state.data, key = { it.roomCode }) { room ->
                        val phase = RoomTimerPhase.fromName(room.timerMode)
                        GlassCard(
                            onClick = { viewModel.openRoom(room.roomCode) },
                            glowColor = if (room.timerRunning) palette.successColor else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("room_card_${room.roomCode}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassPill(text = room.roomCode, selected = true)
                                        GlassPill(
                                            text = "${room.memberUids.size} studying",
                                            leadingIcon = Icons.Rounded.Groups,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = room.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${room.subjectGoal} • ${phase.label} (${RoomTimerSyncMode.fromName(room.timerSyncMode).label})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                GlassPill(
                                    text = if (room.timerRunning) "LIVE" else "Enter →",
                                    selected = room.timerRunning,
                                    accentOverride = if (room.timerRunning) palette.successColor else palette.accentPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateRoomDialog(
            defaultSubject = activeSubject,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, goal, mode, mins ->
                viewModel.createRoom(name, goal, mode, mins, userDisplayName)
                showCreateDialog = false
            },
        )
    }
}

@Composable
private fun RoomSnapshotRoute(
    roomCode: String,
    snapshotState: UiState<StudyRoomSnapshot>,
    syncMode: StudyRoomSyncMode,
    offlineSyncStatus: OfflineSyncStatus,
    pendingSyncCount: Int,
    onFlushSync: () -> Unit,
    currentUserId: String,
    remainingSeconds: Long,
    userDisplayName: String,
    defaultSubject: String,
    roomMessage: String?,
    onClearMessage: () -> Unit,
    onShowMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onToggleTimer: (StudyRoom) -> Unit,
    onResetTimer: (StudyRoom) -> Unit,
    onSwitchPhase: (StudyRoom, RoomTimerPhase) -> Unit,
    onUpdateStatus: (StudyRoom, ParticipantStatus, String) -> Unit,
    onSendNudge: (StudyRoom, String) -> Unit,
    onPostNote: (StudyRoom, String) -> Unit,
    onLeaveOrDelete: (StudyRoom) -> Unit,
    canControlTimer: (StudyRoom) -> Boolean,
    bottomExtraPadding: Dp,
) {
    val palette = LocalGlassPalette.current
    when (snapshotState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = palette.accentPrimary)
                    Text(
                        text = "Connecting to room $roomCode...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                GlassCard(glowColor = palette.errorColor, strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Connection Interrupted",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = snapshotState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.errorColor,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassPrimaryButton(
                                text = "Retry",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRetry,
                                modifier = Modifier.weight(1f),
                            )
                            GlassPill(
                                text = "Back",
                                selected = false,
                                onClick = onBack,
                            )
                        }
                    }
                }
            }
        }
        is UiState.Success -> {
            val room = snapshotState.data.room
            if (!snapshotState.data.roomExists || room == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Room $roomCode Ended or Not Found",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "This study room may have been closed by the host or the code is no longer active.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                            GlassPrimaryButton(
                                text = "Return to Study Rooms",
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                onClick = onBack,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            } else {
                RoomDetailScreen(
                    room = room,
                    participants = snapshotState.data.participants,
                    activities = snapshotState.data.activities,
                    syncMode = syncMode,
                    offlineSyncStatus = offlineSyncStatus,
                    pendingSyncCount = pendingSyncCount,
                    onFlushSync = onFlushSync,
                    currentUserId = currentUserId,
                    remainingSeconds = remainingSeconds,
                    userDisplayName = userDisplayName,
                    defaultSubject = defaultSubject,
                    roomMessage = roomMessage,
                    canControlTimer = canControlTimer(room),
                    onClearMessage = onClearMessage,
                    onShowMessage = onShowMessage,
                    onBack = onBack,
                    onToggleTimer = { onToggleTimer(room) },
                    onResetTimer = { onResetTimer(room) },
                    onSwitchPhase = { phase -> onSwitchPhase(room, phase) },
                    onUpdateStatus = { status, subj -> onUpdateStatus(room, status, subj) },
                    onSendNudge = { msg -> onSendNudge(room, msg) },
                    onPostNote = { msg -> onPostNote(room, msg) },
                    onLeaveOrDelete = { onLeaveOrDelete(room) },
                    bottomExtraPadding = bottomExtraPadding,
                )
            }
        }
    }
}

@Composable
private fun RoomDetailScreen(
    room: StudyRoom,
    participants: List<RoomParticipant>,
    activities: List<RoomActivity>,
    syncMode: StudyRoomSyncMode,
    offlineSyncStatus: OfflineSyncStatus,
    pendingSyncCount: Int,
    onFlushSync: () -> Unit,
    currentUserId: String,
    remainingSeconds: Long,
    userDisplayName: String,
    defaultSubject: String,
    roomMessage: String?,
    canControlTimer: Boolean,
    onClearMessage: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onSwitchPhase: (RoomTimerPhase) -> Unit,
    onUpdateStatus: (ParticipantStatus, String) -> Unit,
    onSendNudge: (String) -> Unit,
    onPostNote: (String) -> Unit,
    onLeaveOrDelete: () -> Unit,
    bottomExtraPadding: Dp,
) {
    val palette = LocalGlassPalette.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val myParticipant = participants.firstOrNull { it.uid == currentUserId }
    val myStatus = ParticipantStatus.fromName(myParticipant?.status)

    var noteInput by remember { mutableStateOf("") }
    var subjectInput by remember(room.roomCode) {
        mutableStateOf(myParticipant?.currentSubject?.ifBlank { defaultSubject } ?: defaultSubject)
    }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val timerPhase = RoomTimerPhase.fromName(room.timerMode)
    val isHost = room.hostUid == currentUserId

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 14.dp,
            bottom = 24.dp + bottomExtraPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Shareable Code + Sync Badge
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("room_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to rooms", tint = palette.textPrimary)
                        }
                        Column {
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = room.subjectGoal,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassPill(
                            text = room.roomCode,
                            selected = true,
                            leadingIcon = Icons.Rounded.ContentCopy,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                clipboard.setText(AnnotatedString(room.roomCode))
                                onShowMessage("Copied room code ${room.roomCode} — share it with friends!")
                            },
                            modifier = Modifier.testTag("copy_room_code_button"),
                        )
                        IconButton(
                            onClick = { showLeaveConfirm = true },
                            modifier = Modifier.testTag("leave_room_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                contentDescription = if (isHost) "Close study room" else "Leave study room",
                                tint = palette.errorColor,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SyncStatusBadge(syncMode = syncMode)
                    SyncStatusIndicatorPill(
                        status = offlineSyncStatus,
                        pendingCount = pendingSyncCount,
                        onClick = onFlushSync,
                    )
                    GlassPill(
                        text = "${participants.size} online",
                        leadingIcon = Icons.Rounded.Groups,
                    )
                    GlassPill(
                        text = RoomTimerSyncMode.fromName(room.timerSyncMode).label,
                    )
                }
            }
        }

        if (roomMessage != null) {
            item {
                GlassCard(
                    glowColor = palette.accentPrimary,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = palette.accentPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = roomMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                        }
                        TextButton(onClick = onClearMessage) {
                            Text("OK", color = palette.accentPrimary)
                        }
                    }
                }
            }
        }

        // Synced Pomodoro Timer Card
        item {
            GlassCard(
                strong = true,
                glowColor = if (room.timerRunning) {
                    if (timerPhase == RoomTimerPhase.BREAK) palette.warningColor else palette.successColor
                } else {
                    palette.accentPrimary
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoomTimerPhase.entries.forEach { phase ->
                            GlassPill(
                                text = phase.label,
                                selected = timerPhase == phase,
                                accentOverride = if (phase == RoomTimerPhase.BREAK) palette.warningColor else palette.accentPrimary,
                                onClick = {
                                    if (canControlTimer) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSwitchPhase(phase)
                                    } else {
                                        onShowMessage("Host controls Focus/Break switching in Host Sync mode.")
                                    }
                                },
                                modifier = Modifier.testTag("room_phase_${phase.name.lowercase()}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = formatTimer(remainingSeconds.toInt()),
                        style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                        color = palette.textPrimary,
                        modifier = Modifier.testTag("room_timer_display"),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (room.timerRunning) {
                            "${timerPhase.label} session synced live"
                        } else {
                            "Paused • ${room.timerDurationMinutes}m ${timerPhase.label}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassPrimaryButton(
                            text = if (room.timerRunning) "Pause Room" else "Start Room",
                            icon = if (room.timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            enabled = canControlTimer,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTimer()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("room_timer_toggle_button"),
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onResetTimer()
                            },
                            enabled = canControlTimer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("room_timer_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset room timer",
                                tint = if (canControlTimer) palette.textPrimary else palette.textSecondary.copy(alpha = 0.45f),
                            )
                        }
                    }
                    if (!canControlTimer) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Host (${room.hostName}) controls the shared timer in Host Sync mode.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        // My Status & Active Topic Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your Status ($userDisplayName)",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    GlassTextField(
                        value = subjectInput,
                        onValueChange = { subjectInput = it.take(80) },
                        label = "Current Subject / Topic",
                        placeholder = "e.g., Physics Mechanics",
                        modifier = Modifier.testTag("room_subject_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ParticipantStatus.entries.forEach { st ->
                            val statusColor = statusAccentColor(st)
                            GlassPill(
                                text = st.label,
                                selected = myStatus == st,
                                accentOverride = statusColor,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUpdateStatus(st, subjectInput)
                                },
                                modifier = Modifier.testTag("status_pill_${st.name.lowercase()}"),
                            )
                        }
                    }
                }
            }
        }

        // Live Room Members
        item {
            Text(
                text = "Studying Together (${participants.size})",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
        }

        items(participants, key = { it.uid }) { participant ->
            val st = ParticipantStatus.fromName(participant.status)
            val statusColor = statusAccentColor(st)
            val isMe = participant.uid == currentUserId
            val isRoomHost = participant.uid == room.hostUid
            val initial = participant.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "S"

            GlassCard(
                glowColor = if (isMe) statusColor else null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("participant_card_${participant.uid}"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(statusColor.copy(alpha = 0.22f))
                                    .border(1.dp, statusColor.copy(alpha = 0.55f), CircleShape),
                            ) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (participant.online) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(palette.successColor)
                                        .border(1.5.dp, palette.bgMid, CircleShape),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = participant.displayName + if (isMe) " (You)" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isRoomHost) {
                                    Text(
                                        text = "HOST",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Text(
                                text = participant.currentSubject,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    GlassPill(
                        text = st.label,
                        selected = true,
                        accentOverride = statusColor,
                    )
                }
            }
        }

        // Calm Encouragement Nudges & Live Feed
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Calm Nudges & Feed",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_NUDGES.forEachIndexed { idx, nudge ->
                        GlassPill(
                            text = nudge,
                            selected = false,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendNudge(nudge)
                            },
                            modifier = Modifier.testTag("nudge_chip_$idx"),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it.take(240) },
                        label = "Share progress with room",
                        placeholder = "e.g., Finished Q3!",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("room_note_input"),
                    )
                    IconButton(
                        onClick = {
                            if (noteInput.isNotBlank()) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPostNote(noteInput)
                                noteInput = ""
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("room_note_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send progress note",
                            tint = palette.accentPrimary,
                        )
                    }
                }
            }
        }

        items(activities.take(20), key = { it.id.ifBlank { "${it.uid}_${it.message}" } }) { act ->
            val actType = RoomActivityType.fromName(act.type)
            val actAccent = when (actType) {
                RoomActivityType.NUDGE -> palette.accentPrimary
                RoomActivityType.FOCUS -> palette.successColor
                RoomActivityType.BREAK -> palette.warningColor
                RoomActivityType.JOIN -> palette.accentSecondary
                RoomActivityType.NOTE -> palette.textSecondary
            }
            GlassCard(
                glowColor = if (actType == RoomActivityType.NUDGE) actAccent else null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = act.authorName,
                            style = MaterialTheme.typography.labelLarge,
                            color = actAccent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = act.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                    }
                }
            }
        }
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            containerColor = palette.bgMid,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(if (isHost) "Close Study Room?" else "Leave Study Room?")
            },
            text = {
                Text(
                    if (isHost) {
                        "You are the host of ${room.roomCode}. Closing it will end the shared session for everyone."
                    } else {
                        "Leave ${room.name} (${room.roomCode})? You can rejoin anytime using the room code."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveOrDelete()
                    },
                ) {
                    Text(
                        text = if (isHost) "Close Room" else "Leave",
                        color = palette.errorColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Cancel", color = palette.textPrimary)
                }
            },
        )
    }
}

@Composable
private fun SyncStatusBadge(syncMode: StudyRoomSyncMode) {
    val palette = LocalGlassPalette.current
    val badgeColor = if (syncMode == StudyRoomSyncMode.LIVE_CLOUD) {
        palette.successColor
    } else {
        palette.accentSecondary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(badgeColor.copy(alpha = 0.16f))
            .border(0.8.dp, badgeColor.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(badgeColor),
        )
        Text(
            text = syncMode.badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun statusAccentColor(status: ParticipantStatus): Color {
    val palette = LocalGlassPalette.current
    return when (status) {
        ParticipantStatus.FOCUSING -> palette.successColor
        ParticipantStatus.ON_BREAK -> palette.warningColor
        ParticipantStatus.READY -> palette.accentSecondary
    }
}

@Composable
private fun CreateRoomDialog(
    defaultSubject: String,
    onDismiss: () -> Unit,
    onCreate: (String, String, RoomTimerSyncMode, Long) -> Unit,
) {
    val palette = LocalGlassPalette.current
    var name by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf(defaultSubject) }
    var syncMode by remember { mutableStateOf(RoomTimerSyncMode.COLLABORATIVE) }
    var duration by remember { mutableLongStateOf(25L) }

    GlassModalBottomSheet(onDismiss = onDismiss) {
        Text(
            text = "Create Study Room",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        GlassTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = "Room Name",
            placeholder = "e.g., Rainy Night Revision",
            modifier = Modifier.testTag("create_room_name_input"),
        )
        GlassTextField(
            value = goal,
            onValueChange = { goal = it.take(80) },
            label = "Subject / Goal",
            modifier = Modifier.testTag("create_room_goal_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(25L, 45L, 50L).forEach { mins ->
                GlassPill(
                    text = "${mins}m",
                    selected = duration == mins,
                    onClick = { duration = mins },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoomTimerSyncMode.entries.forEach { mode ->
                GlassPill(
                    text = if (mode == RoomTimerSyncMode.HOST_SYNC) "Host Sync" else "Collaborative",
                    selected = syncMode == mode,
                    onClick = { syncMode = mode },
                )
            }
        }
        GlassPrimaryButton(
            text = "Create Room",
            onClick = { onCreate(name, goal, syncMode, duration) },
            enabled = name.isNotBlank() && goal.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("confirm_create_room_button"),
        )
    }
}
