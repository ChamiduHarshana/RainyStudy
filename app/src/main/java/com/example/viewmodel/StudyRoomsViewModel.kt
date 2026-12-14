package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.models.ParticipantStatus
import com.example.models.RoomActivityType
import com.example.models.RoomTimerPhase
import com.example.models.RoomTimerSyncMode
import com.example.models.StudyRoom
import com.example.models.StudyRoomSnapshot
import com.example.models.UiState
import com.example.services.FirestoreStudyRoomService
import com.example.services.LocalSimulatedRoomService
import com.example.services.NetworkConnectivityObserver
import com.example.services.OfflineSyncQueue
import com.example.services.OfflineSyncStatus
import com.example.services.StudyRoomNotFoundException
import com.example.services.StudyRoomService
import com.example.services.StudyRoomSyncMode
import com.example.services.SyncActionType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalCoroutinesApi::class)
class StudyRoomsViewModel(
    private val liveService: FirestoreStudyRoomService?,
    private val localService: LocalSimulatedRoomService,
    val currentUserId: String,
    val isGuestMode: Boolean = false,
    private val offlineSyncQueue: OfflineSyncQueue? = null,
    private val connectivityObserver: NetworkConnectivityObserver? = null,
) : ViewModel() {

    private val _syncMode = MutableStateFlow(
        if (!isGuestMode && liveService != null) StudyRoomSyncMode.LIVE_CLOUD
        else StudyRoomSyncMode.LOCAL_PREVIEW
    )
    val syncMode: StateFlow<StudyRoomSyncMode> = _syncMode.asStateFlow()

    val isOnline: StateFlow<Boolean> = (connectivityObserver?.isOnline ?: flowOf(true))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val pendingSyncCount: StateFlow<Int> = (offlineSyncQueue?.pendingCount ?: flowOf(0))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val syncStatus: StateFlow<OfflineSyncStatus> = combine(
        _syncMode,
        isOnline,
        pendingSyncCount,
        offlineSyncQueue?.isFlushing ?: flowOf(false),
    ) { mode, online, pending, flushing ->
        when {
            isGuestMode || mode == StudyRoomSyncMode.LOCAL_PREVIEW -> OfflineSyncStatus.LOCAL_ONLY
            flushing -> OfflineSyncStatus.SYNCING
            !online -> OfflineSyncStatus.OFFLINE
            pending > 0 -> OfflineSyncStatus.QUEUED
            else -> OfflineSyncStatus.SYNCED
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        if (isGuestMode) OfflineSyncStatus.LOCAL_ONLY else OfflineSyncStatus.SYNCED,
    )

    private val activeServiceFlow = _syncMode.map { mode ->
        if (mode == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && liveService != null) {
            liveService
        } else {
            localService
        }
    }

    private fun currentService(): StudyRoomService =
        if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && liveService != null) {
            liveService
        } else {
            localService
        }

    private val _selectedRoomCode = MutableStateFlow<String?>(null)
    val selectedRoomCode: StateFlow<String?> = _selectedRoomCode.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _roomMessage = MutableStateFlow<String?>(null)
    val roomMessage: StateFlow<String?> = _roomMessage.asStateFlow()

    private val _joinError = MutableStateFlow<String?>(null)
    val joinError: StateFlow<String?> = _joinError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val myRooms: StateFlow<UiState<List<StudyRoom>>> = combine(activeServiceFlow, _retryTrigger) { service, _ ->
        service
    }.flatMapLatest { service ->
        service.observeMyRooms()
            .map<List<StudyRoom>, UiState<List<StudyRoom>>> { UiState.Success(it) }
            .catch { err -> emit(handleFlowError(err, "Failed to load study rooms")) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeRoomSnapshot: StateFlow<UiState<StudyRoomSnapshot>> = combine(
        activeServiceFlow,
        _selectedRoomCode,
        _retryTrigger,
    ) { service, code, _ ->
        service to code
    }.flatMapLatest { (service, code) ->
        if (code == null) {
            flowOf<UiState<StudyRoomSnapshot>>(UiState.Success(StudyRoomSnapshot()))
        } else {
            service.watchRoom(code)
                .map<StudyRoomSnapshot, UiState<StudyRoomSnapshot>> { UiState.Success(it) }
                .catch { err -> emit(handleFlowError(err, "Unable to sync room $code")) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(StudyRoomSnapshot()))

    // Drift-free local display countdown computed from timerEndEpochMs when running
    private val _displayRemainingSeconds = MutableStateFlow(1500L)
    val displayRemainingSeconds: StateFlow<Long> = _displayRemainingSeconds.asStateFlow()

    private var fallbackStartedAtMs: Long = 0L
    private var fallbackInitialRemaining: Long = 0L

    init {
        viewModelScope.launch {
            activeRoomSnapshot.collect { state ->
                val room = (state as? UiState.Success)?.data?.room
                if (room != null) {
                    if (room.timerRunning) {
                        val endEpoch = room.timerEndEpochMs
                        if (endEpoch != null && endEpoch > 0L) {
                            _displayRemainingSeconds.value =
                                ((endEpoch - System.currentTimeMillis() + 500L) / 1000L).coerceIn(0L, 10800L)
                        } else {
                            fallbackStartedAtMs = System.currentTimeMillis()
                            fallbackInitialRemaining = room.timerRemainingSeconds
                            _displayRemainingSeconds.value = room.timerRemainingSeconds
                        }
                    } else {
                        _displayRemainingSeconds.value = room.timerRemainingSeconds
                    }
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(500L)
                val room = (activeRoomSnapshot.value as? UiState.Success)?.data?.room
                if (room != null && room.timerRunning) {
                    val endEpoch = room.timerEndEpochMs
                    val computed = if (endEpoch != null && endEpoch > 0L) {
                        ((endEpoch - System.currentTimeMillis() + 500L) / 1000L).coerceIn(0L, 10800L)
                    } else {
                        val elapsed = ((System.currentTimeMillis() - fallbackStartedAtMs) / 1000L).coerceAtLeast(0L)
                        (fallbackInitialRemaining - elapsed).coerceAtLeast(0L)
                    }
                    _displayRemainingSeconds.value = computed
                }
            }
        }
        if (offlineSyncQueue != null && !isGuestMode) {
            viewModelScope.launch {
                isOnline.collect { online ->
                    if (online && _syncMode.value == StudyRoomSyncMode.LIVE_CLOUD) {
                        flushRoomSyncQueue()
                    }
                }
            }
        }
    }

    fun flushRoomSyncQueue() {
        val queue = offlineSyncQueue ?: return
        val live = liveService ?: return
        if (isGuestMode) return
        viewModelScope.launch {
            val flushed = queue.flush { action ->
                val obj = JSONObject(action.payloadJson)
                when (action.type) {
                    SyncActionType.ROOM_STATUS -> {
                        val members = obj.optJSONArray("memberUids").toStringList()
                        live.updateMemberStatus(
                            roomCode = obj.optString("roomCode"),
                            displayName = obj.optString("displayName"),
                            status = ParticipantStatus.fromName(obj.optString("status")),
                            subject = obj.optString("subject"),
                            memberUids = members,
                        )
                    }
                    SyncActionType.ROOM_TIMER -> {
                        val endEpoch = if (obj.isNull("targetEndEpochMs")) null else obj.optLong("targetEndEpochMs")
                        live.updateTimerState(
                            roomCode = obj.optString("roomCode"),
                            isRunning = obj.optBoolean("isRunning", false),
                            durationMinutes = obj.optLong("durationMinutes", 25L),
                            remainingSeconds = obj.optLong("remainingSeconds", 1500L),
                            targetEndEpochMs = endEpoch,
                            mode = RoomTimerPhase.fromName(obj.optString("mode")),
                        )
                    }
                    SyncActionType.ROOM_ACTIVITY -> {
                        val members = obj.optJSONArray("memberUids").toStringList()
                        live.sendNudge(
                            roomCode = obj.optString("roomCode"),
                            senderName = obj.optString("senderName"),
                            message = obj.optString("message"),
                            memberUids = members,
                            type = RoomActivityType.fromName(obj.optString("activityType")),
                        )
                    }
                    else -> Result.success(Unit)
                }
            }
            if (flushed > 0) {
                _roomMessage.value = "Back online • Synced $flushed queued room update${if (flushed == 1) "" else "s"}."
                retrySync()
            }
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val s = optString(i)
            if (s.isNotBlank()) out.add(s)
        }
        return out
    }

    private fun isLiveCloudOfflineOrTransient(error: Throwable?): Boolean =
        _syncMode.value == StudyRoomSyncMode.LIVE_CLOUD &&
            !isGuestMode &&
            (!isOnline.value || OfflineSyncQueue.isTransientNetworkFailure(error))

    private fun <T> handleFlowError(error: Throwable, fallback: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("StudyRoomsVM", fallback, root)
        return UiState.Error(root.message ?: fallback)
    }

    fun switchSyncMode(mode: StudyRoomSyncMode) {
        if (mode == StudyRoomSyncMode.LIVE_CLOUD && (isGuestMode || liveService == null)) {
            _roomMessage.value = "Sign in with Google to use Live Cloud Sync across devices."
            return
        }
        if (_syncMode.value != mode) {
            _selectedRoomCode.value = null
            _joinError.value = null
            _syncMode.value = mode
        }
    }

    fun retrySync() {
        _retryTrigger.value += 1
    }

    fun clearMessage() {
        _roomMessage.value = null
    }

    fun clearJoinError() {
        _joinError.value = null
    }

    fun showMessage(msg: String) {
        _roomMessage.value = msg
    }

    fun openRoom(code: String) {
        _joinError.value = null
        _selectedRoomCode.value = code
    }

    fun closeRoom() {
        _selectedRoomCode.value = null
    }

    fun canControlTimer(room: StudyRoom): Boolean =
        room.hostUid == currentUserId ||
            RoomTimerSyncMode.fromName(room.timerSyncMode) == RoomTimerSyncMode.COLLABORATIVE

    fun createRoom(
        name: String,
        subjectGoal: String,
        syncMode: RoomTimerSyncMode,
        durationMinutes: Long,
        hostName: String,
    ) {
        if (_isBusy.value) return
        _isBusy.value = true
        _joinError.value = null
        viewModelScope.launch {
            val res = currentService().createRoom(name, subjectGoal, durationMinutes, syncMode, hostName)
            _isBusy.value = false
            res.onSuccess { room ->
                _selectedRoomCode.value = room.roomCode
                _roomMessage.value = "Room ${room.roomCode} is ready to share!"
            }.onFailure { err ->
                _roomMessage.value = err.localizedMessage ?: "Unable to create room."
            }
        }
    }

    fun joinRoom(roomCode: String, displayName: String, subject: String) {
        if (_isBusy.value) return
        _isBusy.value = true
        _joinError.value = null
        viewModelScope.launch {
            val res = currentService().joinRoom(roomCode, displayName, subject)
            _isBusy.value = false
            res.onSuccess { room ->
                _selectedRoomCode.value = room.roomCode
                _roomMessage.value = "Joined room ${room.roomCode}"
            }.onFailure { err ->
                val message = when (err) {
                    is StudyRoomNotFoundException -> err.message
                    else -> err.localizedMessage ?: "Unable to join room."
                }
                _joinError.value = message
            }
        }
    }

    fun toggleRoomTimer(room: StudyRoom) {
        if (!canControlTimer(room)) {
            _roomMessage.value = "Only host (${room.hostName}) can control the timer in Host Sync mode."
            return
        }
        viewModelScope.launch {
            val phase = RoomTimerPhase.fromName(room.timerMode)
            val nextRunning = !room.timerRunning
            val baseSeconds = _displayRemainingSeconds.value
            val nextRemaining = if (nextRunning && baseSeconds <= 0L) {
                room.timerDurationMinutes * 60L
            } else {
                baseSeconds
            }
            val targetEndEpochMs = if (nextRunning) {
                System.currentTimeMillis() + nextRemaining * 1000L
            } else {
                null
            }
            val action = OfflineSyncQueue.roomTimerAction(
                roomCode = room.roomCode,
                isRunning = nextRunning,
                durationMinutes = room.timerDurationMinutes,
                remainingSeconds = nextRemaining,
                targetEndEpochMs = targetEndEpochMs,
                mode = phase,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — timer update queued for sync."
                return@launch
            }
            val res = currentService().updateTimerState(
                roomCode = room.roomCode,
                isRunning = nextRunning,
                durationMinutes = room.timerDurationMinutes,
                remainingSeconds = nextRemaining,
                targetEndEpochMs = targetEndEpochMs,
                mode = phase,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — timer update queued for sync."
                } else {
                    _roomMessage.value = err?.localizedMessage
                        ?: "Only host can control timer in Host Sync mode."
                }
            }
        }
    }

    fun resetRoomTimer(room: StudyRoom) {
        if (!canControlTimer(room)) {
            _roomMessage.value = "Only host (${room.hostName}) can reset the timer in Host Sync mode."
            return
        }
        viewModelScope.launch {
            val phase = RoomTimerPhase.fromName(room.timerMode)
            val action = OfflineSyncQueue.roomTimerAction(
                roomCode = room.roomCode,
                isRunning = false,
                durationMinutes = room.timerDurationMinutes,
                remainingSeconds = room.timerDurationMinutes * 60L,
                targetEndEpochMs = null,
                mode = phase,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — timer reset queued for sync."
                return@launch
            }
            val res = currentService().updateTimerState(
                roomCode = room.roomCode,
                isRunning = false,
                durationMinutes = room.timerDurationMinutes,
                remainingSeconds = room.timerDurationMinutes * 60L,
                targetEndEpochMs = null,
                mode = phase,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — timer reset queued for sync."
                } else {
                    _roomMessage.value = err?.localizedMessage ?: "Unable to reset room timer."
                }
            }
        }
    }

    fun switchTimerPhase(room: StudyRoom, phase: RoomTimerPhase) {
        if (!canControlTimer(room)) {
            _roomMessage.value = "Only host (${room.hostName}) can switch Focus/Break mode in Host Sync mode."
            return
        }
        viewModelScope.launch {
            val nextMinutes = if (phase == RoomTimerPhase.BREAK) 5L else 25L
            val action = OfflineSyncQueue.roomTimerAction(
                roomCode = room.roomCode,
                isRunning = false,
                durationMinutes = nextMinutes,
                remainingSeconds = nextMinutes * 60L,
                targetEndEpochMs = null,
                mode = phase,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — phase change queued for sync."
                return@launch
            }
            val res = currentService().updateTimerState(
                roomCode = room.roomCode,
                isRunning = false,
                durationMinutes = nextMinutes,
                remainingSeconds = nextMinutes * 60L,
                targetEndEpochMs = null,
                mode = phase,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — phase change queued for sync."
                } else {
                    _roomMessage.value = err?.localizedMessage ?: "Unable to switch room timer mode."
                }
            }
        }
    }

    fun updateMyStatus(room: StudyRoom, displayName: String, status: ParticipantStatus, subject: String) {
        viewModelScope.launch {
            val action = OfflineSyncQueue.roomStatusAction(
                roomCode = room.roomCode,
                displayName = displayName,
                status = status,
                subject = subject,
                memberUids = room.memberUids,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — status queued & will sync automatically."
                return@launch
            }
            val res = currentService().updateMemberStatus(
                roomCode = room.roomCode,
                displayName = displayName,
                status = status,
                subject = subject,
                memberUids = room.memberUids,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — status queued & will sync automatically."
                } else {
                    _roomMessage.value = err?.localizedMessage ?: "Unable to update status."
                }
            }
        }
    }

    fun sendNudge(room: StudyRoom, senderName: String, nudgeMessage: String) {
        viewModelScope.launch {
            val action = OfflineSyncQueue.roomActivityAction(
                roomCode = room.roomCode,
                senderName = senderName,
                message = nudgeMessage,
                memberUids = room.memberUids,
                activityType = RoomActivityType.NUDGE,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — nudge queued for sync."
                return@launch
            }
            val res = currentService().sendNudge(
                roomCode = room.roomCode,
                senderName = senderName,
                message = nudgeMessage,
                memberUids = room.memberUids,
                type = RoomActivityType.NUDGE,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — nudge queued for sync."
                } else {
                    _roomMessage.value = err?.localizedMessage ?: "Unable to send nudge."
                }
            } else {
                _roomMessage.value = "Sent \"$nudgeMessage\""
            }
        }
    }

    fun postNote(room: StudyRoom, authorName: String, message: String) {
        viewModelScope.launch {
            val action = OfflineSyncQueue.roomActivityAction(
                roomCode = room.roomCode,
                senderName = authorName,
                message = message,
                memberUids = room.memberUids,
                activityType = RoomActivityType.NOTE,
            )
            if (_syncMode.value == StudyRoomSyncMode.LIVE_CLOUD && !isGuestMode && !isOnline.value) {
                offlineSyncQueue?.enqueue(action)
                _roomMessage.value = "Offline — note queued for sync."
                return@launch
            }
            val res = currentService().sendNudge(
                roomCode = room.roomCode,
                senderName = authorName,
                message = message,
                memberUids = room.memberUids,
                type = RoomActivityType.NOTE,
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (isLiveCloudOfflineOrTransient(err)) {
                    offlineSyncQueue?.enqueue(action)
                    _roomMessage.value = "Offline — note queued for sync."
                } else {
                    _roomMessage.value = err?.localizedMessage ?: "Unable to post note."
                }
            }
        }
    }

    fun leaveOrDeleteRoom(room: StudyRoom) {
        viewModelScope.launch {
            val res = currentService().leaveRoom(room)
            if (res.isSuccess) {
                _selectedRoomCode.value = null
            } else {
                _roomMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Unable to leave room."
            }
        }
    }
}
