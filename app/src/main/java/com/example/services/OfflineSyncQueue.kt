package com.example.services

import android.content.Context
import android.util.Log
import com.example.models.ParticipantStatus
import com.example.models.RoomActivityType
import com.example.models.RoomTimerPhase
import com.example.models.TimerMode
import com.example.ui.theme.AppThemeOption
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

enum class SyncActionType {
    ROOM_STATUS,
    ROOM_TIMER,
    ROOM_ACTIVITY,
    USER_THEME,
    FOCUS_LOG,
    FLASHCARD_RATING;

    companion object {
        fun fromName(raw: String?): SyncActionType? =
            entries.firstOrNull { it.name == raw }
    }
}

data class QueuedSyncAction(
    val id: String = UUID.randomUUID().toString(),
    val type: SyncActionType,
    val dedupeKey: String,
    val payloadJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class OfflineSyncStatus {
    SYNCED,
    QUEUED,
    SYNCING,
    OFFLINE,
    LOCAL_ONLY,
}

/**
 * Persists deferred cloud synchronization actions locally in a per-user JSON queue.
 * Ensures Study Room status/timer actions, focus logs, theme selections, and flashcard ratings
 * never block or crash when offline, and automatically replay when connectivity returns.
 */
class OfflineSyncQueue(
    context: Context,
    userId: String,
) {
    private val safeId = userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    private val queueFile = File(context.applicationContext.filesDir, "rainyfocus_sync_queue_$safeId.json")
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialLoadJob: Job

    private val queue = mutableListOf<QueuedSyncAction>()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _isFlushing = MutableStateFlow(false)
    val isFlushing: StateFlow<Boolean> = _isFlushing.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow<Long?>(null)
    val lastSyncedAtMs: StateFlow<Long?> = _lastSyncedAtMs.asStateFlow()

    init {
        initialLoadJob = scope.launch {
            mutex.withLock {
                loadLocked()
                _pendingCount.value = queue.size
            }
        }
    }

    private suspend fun <T> withLoadedLock(block: suspend () -> T): T {
        initialLoadJob.join()
        return mutex.withLock { block() }
    }

    suspend fun enqueue(action: QueuedSyncAction) {
        withLoadedLock {
            if (action.dedupeKey.isNotBlank()) {
                queue.removeAll { it.type == action.type && it.dedupeKey == action.dedupeKey }
            }
            queue.add(action)
            if (queue.size > MAX_QUEUE_SIZE) {
                while (queue.size > MAX_QUEUE_SIZE) {
                    queue.removeAt(0)
                }
            }
            _pendingCount.value = queue.size
            persistLocked()
        }
    }

    suspend fun flush(
        executor: suspend (QueuedSyncAction) -> Result<Unit>,
    ): Int {
        initialLoadJob.join()
        val snapshot = mutex.withLock {
            if (queue.isEmpty() || _isFlushing.value) return 0
            _isFlushing.value = true
            queue.toList()
        }

        var syncedCount = 0
        val completedIds = mutableSetOf<String>()
        try {
            for (action in snapshot) {
                val res = runCatching { executor(action) }.getOrElse { Result.failure(it) }
                if (res.isSuccess) {
                    completedIds.add(action.id)
                    syncedCount++
                } else {
                    val err = res.exceptionOrNull()
                    if (isTransientNetworkFailure(err)) {
                        // Stop flushing and keep remaining actions in order until network recovers
                        break
                    } else {
                        // Drop permanent validation/permission errors so queue doesn't deadlock
                        Log.w(TAG, "Dropping non-retryable queued action ${action.type}", err)
                        completedIds.add(action.id)
                    }
                }
            }
        } finally {
            mutex.withLock {
                if (completedIds.isNotEmpty()) {
                    queue.removeAll { it.id in completedIds }
                    persistLocked()
                    _lastSyncedAtMs.value = System.currentTimeMillis()
                }
                _pendingCount.value = queue.size
                _isFlushing.value = false
            }
        }
        return syncedCount
    }

    suspend fun clearAll() {
        withLoadedLock {
            queue.clear()
            _pendingCount.value = 0
            persistLocked()
        }
    }

    private fun loadLocked() {
        try {
            if (!queueFile.exists()) return
            val arr = JSONArray(queueFile.readText())
            queue.clear()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    val type = SyncActionType.fromName(obj.optString("type")) ?: return@let
                    queue.add(
                        QueuedSyncAction(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            type = type,
                            dedupeKey = obj.optString("dedupeKey", ""),
                            payloadJson = obj.optString("payloadJson", "{}"),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading offline sync queue", e)
        }
    }

    private suspend fun persistLocked() {
        val arr = JSONArray().apply {
            queue.forEach { action ->
                put(
                    JSONObject().apply {
                        put("id", action.id)
                        put("type", action.type.name)
                        put("dedupeKey", action.dedupeKey)
                        put("payloadJson", action.payloadJson)
                        put("createdAtMs", action.createdAtMs)
                    }
                )
            }
        }
        withContext(Dispatchers.IO) {
            queueFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val TAG = "OfflineSyncQueue"
        private const val MAX_QUEUE_SIZE = 100

        fun isTransientNetworkFailure(error: Throwable?): Boolean {
            if (error == null) return false
            return generateSequence(error) { it.cause }.any { cause ->
                cause is IOException ||
                    cause is FirebaseNetworkException ||
                    (cause is FirebaseFirestoreException && (
                        cause.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                            cause.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
                            cause.code == FirebaseFirestoreException.Code.ABORTED
                        ))
            }
        }

        fun roomStatusAction(
            roomCode: String,
            displayName: String,
            status: ParticipantStatus,
            subject: String,
            memberUids: List<String>,
        ): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("roomCode", roomCode)
                put("displayName", displayName)
                put("status", status.name)
                put("subject", subject)
                put("memberUids", JSONArray(memberUids))
            }
            return QueuedSyncAction(
                type = SyncActionType.ROOM_STATUS,
                dedupeKey = "room_status_$roomCode",
                payloadJson = payload.toString(),
            )
        }

        fun roomTimerAction(
            roomCode: String,
            isRunning: Boolean,
            durationMinutes: Long,
            remainingSeconds: Long,
            targetEndEpochMs: Long?,
            mode: RoomTimerPhase,
        ): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("roomCode", roomCode)
                put("isRunning", isRunning)
                put("durationMinutes", durationMinutes)
                put("remainingSeconds", remainingSeconds)
                put("targetEndEpochMs", targetEndEpochMs ?: JSONObject.NULL)
                put("mode", mode.name)
            }
            return QueuedSyncAction(
                type = SyncActionType.ROOM_TIMER,
                dedupeKey = "room_timer_$roomCode",
                payloadJson = payload.toString(),
            )
        }

        fun roomActivityAction(
            roomCode: String,
            senderName: String,
            message: String,
            memberUids: List<String>,
            activityType: RoomActivityType,
        ): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("roomCode", roomCode)
                put("senderName", senderName)
                put("message", message)
                put("memberUids", JSONArray(memberUids))
                put("activityType", activityType.name)
            }
            return QueuedSyncAction(
                type = SyncActionType.ROOM_ACTIVITY,
                dedupeKey = "",
                payloadJson = payload.toString(),
            )
        }

        fun userThemeAction(theme: AppThemeOption): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("themeId", theme.id)
            }
            return QueuedSyncAction(
                type = SyncActionType.USER_THEME,
                dedupeKey = "user_theme",
                payloadJson = payload.toString(),
            )
        }

        fun focusLogAction(subject: String, durationMinutes: Long, mode: TimerMode): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("subject", subject)
                put("durationMinutes", durationMinutes)
                put("mode", mode.name)
            }
            return QueuedSyncAction(
                type = SyncActionType.FOCUS_LOG,
                dedupeKey = "",
                payloadJson = payload.toString(),
            )
        }

        fun flashcardRatingAction(
            cardId: String,
            deckId: String,
            front: String,
            back: String,
            reviewCount: Long,
            newMastery: Long,
            masteredCount: Long,
        ): QueuedSyncAction {
            val payload = JSONObject().apply {
                put("cardId", cardId)
                put("deckId", deckId)
                put("front", front)
                put("back", back)
                put("reviewCount", reviewCount)
                put("newMastery", newMastery)
                put("masteredCount", masteredCount)
            }
            return QueuedSyncAction(
                type = SyncActionType.FLASHCARD_RATING,
                dedupeKey = "card_rate_$cardId",
                payloadJson = payload.toString(),
            )
        }
    }
}
