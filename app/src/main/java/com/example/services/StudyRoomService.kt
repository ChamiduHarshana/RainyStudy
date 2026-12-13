package com.example.services

import android.util.Log
import com.example.models.ParticipantStatus
import com.example.models.RoomActivity
import com.example.models.RoomActivityType
import com.example.models.RoomParticipant
import com.example.models.RoomTimerPhase
import com.example.models.RoomTimerSyncMode
import com.example.models.StudyRoom
import com.example.models.StudyRoomSnapshot
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class StudyRoomSyncMode(val label: String, val badgeText: String) {
    LIVE_CLOUD("Live Cloud Sync", "Live Sync"),
    LOCAL_PREVIEW("Local Preview", "Local Preview"),
}

class StudyRoomNotFoundException(val roomCode: String) :
    IllegalStateException("No study room found for code $roomCode. Check the 6-character code with your friend.")

/**
 * Clean real-time abstraction for Collaborative Study Rooms.
 * Implemented by [FirestoreStudyRoomService] (live multi-device sync) and
 * [LocalSimulatedRoomService] (offline/Guest preview & fallback).
 * See [StudyRoomWebSocketCodec] for the WebSocket/JSON wire contract.
 */
interface StudyRoomService {
    val syncMode: StudyRoomSyncMode

    fun observeMyRooms(): Flow<List<StudyRoom>>

    fun watchRoom(roomCode: String): Flow<StudyRoomSnapshot>

    suspend fun createRoom(
        name: String,
        subject: String,
        focusMinutes: Long,
        syncMode: RoomTimerSyncMode,
        hostName: String,
    ): Result<StudyRoom>

    suspend fun joinRoom(
        roomCode: String,
        displayName: String,
        subject: String,
    ): Result<StudyRoom>

    suspend fun updateMemberStatus(
        roomCode: String,
        displayName: String,
        status: ParticipantStatus,
        subject: String,
        memberUids: List<String>,
    ): Result<Unit>

    suspend fun updateTimerState(
        roomCode: String,
        isRunning: Boolean,
        durationMinutes: Long,
        remainingSeconds: Long,
        targetEndEpochMs: Long?,
        mode: RoomTimerPhase,
    ): Result<Unit>

    suspend fun sendNudge(
        roomCode: String,
        senderName: String,
        message: String,
        memberUids: List<String>,
        type: RoomActivityType = RoomActivityType.NUDGE,
    ): Result<Unit>

    suspend fun leaveRoom(room: StudyRoom): Result<Unit>
}

// ---------------------------------------------------------------------------
// Live Firebase Firestore implementation
// ---------------------------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreStudyRoomService(
    private val dbProvider: () -> FirebaseFirestore,
    private val currentUserId: String,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : StudyRoomService {

    override val syncMode: StudyRoomSyncMode = StudyRoomSyncMode.LIVE_CLOUD

    private val db: FirebaseFirestore
        get() = dbProvider()

    private fun requireSignedInUid(): String {
        val activeUid = auth.currentUser?.uid
        if (activeUid.isNullOrBlank() || activeUid != currentUserId) {
            throw IllegalStateException("Google Sign-In required for Live Sync.")
        }
        return activeUid
    }

    override fun observeMyRooms(): Flow<List<StudyRoom>> = flow {
        val uid = auth.currentUser?.uid ?: currentUserId
        val stream = db.collection("study_rooms")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(StudyRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error -> rethrowCancellationOrWrap(error, "observeMyRooms") }
        stream.collect { emit(it) }
    }

    override fun watchRoom(roomCode: String): Flow<StudyRoomSnapshot> {
        val code = normalizeRoomCode(roomCode)
        if (code.length !in 4..12) {
            return flowOf(StudyRoomSnapshot(room = null, roomExists = false))
        }
        val uid = auth.currentUser?.uid ?: currentUserId
        val roomRef = db.collection("study_rooms").document(code)

        return roomRef.snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(StudyRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .flatMapLatest { room ->
                if (room == null) {
                    flowOf(StudyRoomSnapshot(room = null, roomExists = false))
                } else if (uid !in room.memberUids) {
                    flowOf(StudyRoomSnapshot(room = room, participants = emptyList(), activities = emptyList(), roomExists = true))
                } else {
                    val participantsFlow = roomRef.collection("participants")
                        .whereArrayContains("memberUids", uid)
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(RoomParticipant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedBy { it.joinedAt?.seconds ?: 0L }
                        }
                    val activitiesFlow = roomRef.collection("activities")
                        .whereArrayContains("memberUids", uid)
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(RoomActivity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedByDescending { it.createdAt?.seconds ?: 0L }
                        }
                    combine(participantsFlow, activitiesFlow) { participants, activities ->
                        StudyRoomSnapshot(
                            room = room,
                            participants = participants,
                            activities = activities,
                            roomExists = true,
                        )
                    }
                }
            }
            .catch { error -> rethrowCancellationOrWrap(error, "watchRoom($code)") }
    }

    override suspend fun createRoom(
        name: String,
        subject: String,
        focusMinutes: Long,
        syncMode: RoomTimerSyncMode,
        hostName: String,
    ): Result<StudyRoom> {
        return try {
            val uid = requireSignedInUid()
            val code = generateRoomCode()
            val cleanName = name.trim().take(80)
            val cleanGoal = subject.trim().take(80)
            val cleanHost = hostName.trim().take(80).ifBlank { "Rainy Scholar" }
            val clampedDuration = focusMinutes.coerceIn(5L, 120L)
            require(cleanName.isNotEmpty() && cleanGoal.isNotEmpty()) { "Room name and subject goal are required." }

            val roomRef = db.collection("study_rooms").document(code)
            val batch = db.batch()
            batch.set(
                roomRef,
                mapOf(
                    "roomCode" to code,
                    "name" to cleanName,
                    "subjectGoal" to cleanGoal,
                    "hostUid" to uid,
                    "hostName" to cleanHost,
                    "timerSyncMode" to syncMode.name,
                    "timerRunning" to false,
                    "timerDurationMinutes" to clampedDuration,
                    "timerRemainingSeconds" to clampedDuration * 60L,
                    "timerMode" to RoomTimerPhase.FOCUS.name,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                roomRef.collection("participants").document(uid),
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "displayName" to cleanHost,
                    "status" to ParticipantStatus.READY.name,
                    "currentSubject" to cleanGoal,
                    "online" to true,
                    "memberUids" to listOf(uid),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                roomRef.collection("activities").document(),
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "authorName" to cleanHost,
                    "message" to "Opened study room $code ($cleanGoal)",
                    "type" to RoomActivityType.JOIN.name,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            val created = StudyRoom(
                id = code,
                roomCode = code,
                name = cleanName,
                subjectGoal = cleanGoal,
                hostUid = uid,
                hostName = cleanHost,
                timerSyncMode = syncMode.name,
                timerRunning = false,
                timerDurationMinutes = clampedDuration,
                timerRemainingSeconds = clampedDuration * 60L,
                timerMode = RoomTimerPhase.FOCUS.name,
                timerEndEpochMs = null,
                memberUids = listOf(uid),
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "createRoom failed", e)
            Result.failure(e)
        }
    }

    override suspend fun joinRoom(
        roomCode: String,
        displayName: String,
        subject: String,
    ): Result<StudyRoom> {
        val code = normalizeRoomCode(roomCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        return try {
            val uid = requireSignedInUid()
            val roomRef = db.collection("study_rooms").document(code)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(StudyRoomNotFoundException(code))
            }
            val room = snap.toObject(StudyRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read room $code."))

            if (uid in room.memberUids) {
                return Result.success(room)
            }
            if (room.memberUids.size >= 20) {
                return Result.failure(IllegalStateException("Room $code is currently full (20/20)."))
            }

            val updatedMembers = (room.memberUids + uid).distinct()
            val cleanDisplay = displayName.trim().take(80).ifBlank { "Rainy Scholar" }
            val cleanSubject = subject.trim().take(80).ifBlank { room.subjectGoal }
            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            room.memberUids.forEach { existingUid ->
                batch.update(
                    roomRef.collection("participants").document(existingUid),
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.set(
                roomRef.collection("participants").document(uid),
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "displayName" to cleanDisplay,
                    "status" to ParticipantStatus.READY.name,
                    "currentSubject" to cleanSubject,
                    "online" to true,
                    "memberUids" to updatedMembers,
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                roomRef.collection("activities").document(),
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "authorName" to cleanDisplay,
                    "message" to "Joined the room studying $cleanSubject",
                    "type" to RoomActivityType.JOIN.name,
                    "memberUids" to updatedMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(room.copy(memberUids = updatedMembers))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "joinRoom($code) failed", e)
            Result.failure(e)
        }
    }

    override suspend fun updateMemberStatus(
        roomCode: String,
        displayName: String,
        status: ParticipantStatus,
        subject: String,
        memberUids: List<String>,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        return try {
            val uid = requireSignedInUid()
            val cleanSubject = subject.trim().take(80).ifBlank { "Focus Session" }
            val cleanName = displayName.trim().take(80).ifBlank { "Scholar" }
            val roomRef = db.collection("study_rooms").document(code)
            val batch = db.batch()
            batch.update(
                roomRef.collection("participants").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "status" to status.name,
                    "currentSubject" to cleanSubject,
                    "online" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            val actType = when (status) {
                ParticipantStatus.ON_BREAK -> RoomActivityType.BREAK
                ParticipantStatus.FOCUSING -> RoomActivityType.FOCUS
                ParticipantStatus.READY -> RoomActivityType.JOIN
            }
            batch.set(
                roomRef.collection("activities").document(),
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "authorName" to cleanName,
                    "message" to "${status.label} • $cleanSubject",
                    "type" to actType.name,
                    "memberUids" to memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "updateMemberStatus failed", e)
            Result.failure(e)
        }
    }

    override suspend fun updateTimerState(
        roomCode: String,
        isRunning: Boolean,
        durationMinutes: Long,
        remainingSeconds: Long,
        targetEndEpochMs: Long?,
        mode: RoomTimerPhase,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        return try {
            requireSignedInUid()
            val payload = mutableMapOf<String, Any>(
                "timerRunning" to isRunning,
                "timerDurationMinutes" to durationMinutes.coerceIn(1L, 180L),
                "timerRemainingSeconds" to remainingSeconds.coerceIn(0L, 10800L),
                "timerMode" to mode.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            payload["timerEndEpochMs"] = if (isRunning && targetEndEpochMs != null && targetEndEpochMs > 0L) {
                targetEndEpochMs
            } else {
                FieldValue.delete()
            }
            db.collection("study_rooms").document(code).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "updateTimerState failed", e)
            Result.failure(e)
        }
    }

    override suspend fun sendNudge(
        roomCode: String,
        senderName: String,
        message: String,
        memberUids: List<String>,
        type: RoomActivityType,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        return try {
            val uid = requireSignedInUid()
            val cleanMsg = message.trim().take(240)
            require(cleanMsg.isNotEmpty()) { "Message cannot be empty." }
            db.collection("study_rooms").document(code).collection("activities").document().set(
                mapOf(
                    "roomId" to code,
                    "uid" to uid,
                    "authorName" to senderName.trim().take(80).ifBlank { "Scholar" },
                    "message" to cleanMsg,
                    "type" to type.name,
                    "memberUids" to memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "sendNudge failed", e)
            Result.failure(e)
        }
    }

    override suspend fun leaveRoom(room: StudyRoom): Result<Unit> {
        return try {
            val uid = requireSignedInUid()
            val roomRef = db.collection("study_rooms").document(room.roomCode)
            if (room.hostUid == uid) {
                val batch = db.batch()
                room.memberUids.forEach { memberId ->
                    batch.delete(roomRef.collection("participants").document(memberId))
                }
                batch.delete(roomRef)
                batch.commit().await()
            } else {
                val remaining = room.memberUids.filter { it != uid }
                val batch = db.batch()
                batch.update(
                    roomRef,
                    mapOf(
                        "memberUids" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                remaining.forEach { otherUid ->
                    batch.update(
                        roomRef.collection("participants").document(otherUid),
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.delete(roomRef.collection("participants").document(uid))
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("StudyRoomService", "leaveRoom failed", e)
            Result.failure(e)
        }
    }

    private fun rethrowCancellationOrWrap(error: Throwable, tag: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w("StudyRoomService", "Flow error in $tag", firestoreError ?: error)
        throw (firestoreError ?: error)
    }
}

// ---------------------------------------------------------------------------
// Local Simulated Study Room implementation (Guest Mode & Preview Fallback)
// ---------------------------------------------------------------------------

class LocalSimulatedRoomService(
    private val currentUserId: String,
    private val defaultUserName: String = "Guest Learner",
) : StudyRoomService {

    override val syncMode: StudyRoomSyncMode = StudyRoomSyncMode.LOCAL_PREVIEW

    private data class SimRoomState(
        val room: StudyRoom,
        val participants: List<RoomParticipant>,
        val activities: List<RoomActivity>,
    )

    private val simScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val roomsState = MutableStateFlow<Map<String, SimRoomState>>(buildSeedRooms(currentUserId, defaultUserName))

    init {
        // Gently keep simulated study buddies feeling alive while previewing locally
        simScope.launch {
            var tick = 0
            while (isActive) {
                delay(18000L)
                tick++
                roomsState.update { current ->
                    val rainRoom = current["RAIN42"] ?: return@update current
                    if (currentUserId !in rainRoom.room.memberUids) return@update current
                    val buddyUid = if (tick % 2 == 0) "sim_maya" else "sim_liam"
                    val nextStatus = when (tick % 3) {
                        0 -> ParticipantStatus.FOCUSING
                        1 -> ParticipantStatus.READY
                        else -> ParticipantStatus.ON_BREAK
                    }
                    val updatedParticipants = rainRoom.participants.map { p ->
                        if (p.uid == buddyUid) p.copy(status = nextStatus.name, updatedAt = Timestamp.now()) else p
                    }
                    val buddy = updatedParticipants.firstOrNull { it.uid == buddyUid }
                    val updatedActivities = if (buddy != null && tick % 2 == 1) {
                        val nudge = RoomActivity(
                            id = "sim_act_${System.currentTimeMillis()}",
                            roomId = rainRoom.room.roomCode,
                            uid = buddy.uid,
                            authorName = buddy.displayName,
                            message = if (nextStatus == ParticipantStatus.ON_BREAK) "☕ Stretching for 5 mins!" else "💧 Stay Focused — deep work block",
                            type = RoomActivityType.NUDGE.name,
                            memberUids = rainRoom.room.memberUids,
                            createdAt = Timestamp.now(),
                        )
                        (listOf(nudge) + rainRoom.activities).take(25)
                    } else {
                        rainRoom.activities
                    }
                    current + ("RAIN42" to rainRoom.copy(participants = updatedParticipants, activities = updatedActivities))
                }
            }
        }
    }

    override fun observeMyRooms(): Flow<List<StudyRoom>> =
        roomsState.map { map ->
            map.values
                .map { it.room }
                .filter { currentUserId in it.memberUids }
                .sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }

    override fun watchRoom(roomCode: String): Flow<StudyRoomSnapshot> {
        val code = normalizeRoomCode(roomCode)
        return roomsState.map { map ->
            val state = map[code]
            if (state == null) {
                StudyRoomSnapshot(room = null, roomExists = false)
            } else {
                StudyRoomSnapshot(
                    room = state.room,
                    participants = state.participants,
                    activities = state.activities,
                    roomExists = true,
                )
            }
        }
    }

    override suspend fun createRoom(
        name: String,
        subject: String,
        focusMinutes: Long,
        syncMode: RoomTimerSyncMode,
        hostName: String,
    ): Result<StudyRoom> {
        val cleanName = name.trim().take(80)
        val cleanGoal = subject.trim().take(80)
        val cleanHost = hostName.trim().take(80).ifBlank { defaultUserName }
        if (cleanName.isEmpty() || cleanGoal.isEmpty()) {
            return Result.failure(IllegalArgumentException("Room name and subject goal are required."))
        }
        val code = generateUniqueCode(roomsState.value.keys)
        val clampedDuration = focusMinutes.coerceIn(5L, 120L)
        val now = Timestamp.now()
        val room = StudyRoom(
            id = code,
            roomCode = code,
            name = cleanName,
            subjectGoal = cleanGoal,
            hostUid = currentUserId,
            hostName = cleanHost,
            timerSyncMode = syncMode.name,
            timerRunning = false,
            timerDurationMinutes = clampedDuration,
            timerRemainingSeconds = clampedDuration * 60L,
            timerMode = RoomTimerPhase.FOCUS.name,
            timerEndEpochMs = null,
            memberUids = listOf(currentUserId),
            createdAt = now,
            updatedAt = now,
        )
        val hostParticipant = RoomParticipant(
            id = currentUserId,
            roomId = code,
            uid = currentUserId,
            displayName = cleanHost,
            status = ParticipantStatus.READY.name,
            currentSubject = cleanGoal,
            online = true,
            memberUids = listOf(currentUserId),
            joinedAt = now,
            updatedAt = now,
        )
        val activity = RoomActivity(
            id = "loc_${System.currentTimeMillis()}",
            roomId = code,
            uid = currentUserId,
            authorName = cleanHost,
            message = "Opened preview room $code ($cleanGoal)",
            type = RoomActivityType.JOIN.name,
            memberUids = listOf(currentUserId),
            createdAt = now,
        )
        roomsState.update { it + (code to SimRoomState(room, listOf(hostParticipant), listOf(activity))) }
        return Result.success(room)
    }

    override suspend fun joinRoom(
        roomCode: String,
        displayName: String,
        subject: String,
    ): Result<StudyRoom> {
        val code = normalizeRoomCode(roomCode)
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        val existing = roomsState.value[code] ?: return Result.failure(StudyRoomNotFoundException(code))
        if (currentUserId in existing.room.memberUids) {
            return Result.success(existing.room)
        }
        val now = Timestamp.now()
        val cleanName = displayName.trim().take(80).ifBlank { defaultUserName }
        val cleanSubject = subject.trim().take(80).ifBlank { existing.room.subjectGoal }
        val updatedMembers = (existing.room.memberUids + currentUserId).distinct()
        val updatedRoom = existing.room.copy(memberUids = updatedMembers, updatedAt = now)
        val newMember = RoomParticipant(
            id = currentUserId,
            roomId = code,
            uid = currentUserId,
            displayName = cleanName,
            status = ParticipantStatus.READY.name,
            currentSubject = cleanSubject,
            online = true,
            memberUids = updatedMembers,
            joinedAt = now,
            updatedAt = now,
        )
        val joinAct = RoomActivity(
            id = "loc_${System.currentTimeMillis()}",
            roomId = code,
            uid = currentUserId,
            authorName = cleanName,
            message = "Joined the room studying $cleanSubject",
            type = RoomActivityType.JOIN.name,
            memberUids = updatedMembers,
            createdAt = now,
        )
        roomsState.update { map ->
            map + (code to SimRoomState(
                room = updatedRoom,
                participants = existing.participants.map { it.copy(memberUids = updatedMembers) } + newMember,
                activities = (listOf(joinAct) + existing.activities).take(25),
            ))
        }
        return Result.success(updatedRoom)
    }

    override suspend fun updateMemberStatus(
        roomCode: String,
        displayName: String,
        status: ParticipantStatus,
        subject: String,
        memberUids: List<String>,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        val existing = roomsState.value[code] ?: return Result.failure(StudyRoomNotFoundException(code))
        val cleanName = displayName.trim().take(80).ifBlank { defaultUserName }
        val cleanSubject = subject.trim().take(80).ifBlank { existing.room.subjectGoal }
        val now = Timestamp.now()
        val updatedParticipants = existing.participants.map { p ->
            if (p.uid == currentUserId) {
                p.copy(
                    displayName = cleanName,
                    status = status.name,
                    currentSubject = cleanSubject,
                    online = true,
                    updatedAt = now,
                )
            } else {
                p
            }
        }
        val actType = when (status) {
            ParticipantStatus.ON_BREAK -> RoomActivityType.BREAK
            ParticipantStatus.FOCUSING -> RoomActivityType.FOCUS
            ParticipantStatus.READY -> RoomActivityType.JOIN
        }
        val activity = RoomActivity(
            id = "loc_${System.currentTimeMillis()}",
            roomId = code,
            uid = currentUserId,
            authorName = cleanName,
            message = "${status.label} • $cleanSubject",
            type = actType.name,
            memberUids = existing.room.memberUids,
            createdAt = now,
        )
        roomsState.update { map ->
            map + (code to existing.copy(
                participants = updatedParticipants,
                activities = (listOf(activity) + existing.activities).take(25),
            ))
        }
        return Result.success(Unit)
    }

    override suspend fun updateTimerState(
        roomCode: String,
        isRunning: Boolean,
        durationMinutes: Long,
        remainingSeconds: Long,
        targetEndEpochMs: Long?,
        mode: RoomTimerPhase,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        val existing = roomsState.value[code] ?: return Result.failure(StudyRoomNotFoundException(code))
        val now = Timestamp.now()
        val updatedRoom = existing.room.copy(
            timerRunning = isRunning,
            timerDurationMinutes = durationMinutes.coerceIn(1L, 180L),
            timerRemainingSeconds = remainingSeconds.coerceIn(0L, 10800L),
            timerMode = mode.name,
            timerEndEpochMs = if (isRunning) targetEndEpochMs else null,
            updatedAt = now,
        )
        roomsState.update { map -> map + (code to existing.copy(room = updatedRoom)) }
        return Result.success(Unit)
    }

    override suspend fun sendNudge(
        roomCode: String,
        senderName: String,
        message: String,
        memberUids: List<String>,
        type: RoomActivityType,
    ): Result<Unit> {
        val code = normalizeRoomCode(roomCode)
        val existing = roomsState.value[code] ?: return Result.failure(StudyRoomNotFoundException(code))
        val cleanMsg = message.trim().take(240)
        if (cleanMsg.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        val activity = RoomActivity(
            id = "loc_${System.currentTimeMillis()}",
            roomId = code,
            uid = currentUserId,
            authorName = senderName.trim().take(80).ifBlank { defaultUserName },
            message = cleanMsg,
            type = type.name,
            memberUids = existing.room.memberUids,
            createdAt = Timestamp.now(),
        )
        roomsState.update { map ->
            map + (code to existing.copy(activities = (listOf(activity) + existing.activities).take(25)))
        }
        return Result.success(Unit)
    }

    override suspend fun leaveRoom(room: StudyRoom): Result<Unit> {
        val code = normalizeRoomCode(room.roomCode)
        roomsState.update { map ->
            val existing = map[code] ?: return@update map
            if (existing.room.hostUid == currentUserId) {
                map - code
            } else {
                val remaining = existing.room.memberUids.filter { it != currentUserId }
                map + (code to existing.copy(
                    room = existing.room.copy(memberUids = remaining, updatedAt = Timestamp.now()),
                    participants = existing.participants.filter { it.uid != currentUserId }.map { it.copy(memberUids = remaining) },
                ))
            }
        }
        return Result.success(Unit)
    }

    companion object {
        private fun buildSeedRooms(userId: String, userName: String): Map<String, SimRoomState> {
            val now = Timestamp.now()
            val rainMembers = listOf("sim_maya", "sim_liam", "sim_nethmi", userId)
            val rainRoom = StudyRoom(
                id = "RAIN42",
                roomCode = "RAIN42",
                name = "Rainy Night A/L Sprint",
                subjectGoal = "Physics & Combined Maths",
                hostUid = "sim_maya",
                hostName = "Maya Lin",
                timerSyncMode = RoomTimerSyncMode.COLLABORATIVE.name,
                timerRunning = true,
                timerDurationMinutes = 25L,
                timerRemainingSeconds = 1140L,
                timerMode = RoomTimerPhase.FOCUS.name,
                timerEndEpochMs = System.currentTimeMillis() + 1140L * 1000L,
                memberUids = rainMembers,
                createdAt = now,
                updatedAt = now,
            )
            val rainParticipants = listOf(
                RoomParticipant(
                    id = "sim_maya",
                    roomId = "RAIN42",
                    uid = "sim_maya",
                    displayName = "Maya Lin",
                    status = ParticipantStatus.FOCUSING.name,
                    currentSubject = "Mechanics Past Papers",
                    online = true,
                    memberUids = rainMembers,
                    joinedAt = now,
                    updatedAt = now,
                ),
                RoomParticipant(
                    id = "sim_liam",
                    roomId = "RAIN42",
                    uid = "sim_liam",
                    displayName = "Liam Silva",
                    status = ParticipantStatus.ON_BREAK.name,
                    currentSubject = "Organic Chemistry",
                    online = true,
                    memberUids = rainMembers,
                    joinedAt = now,
                    updatedAt = now,
                ),
                RoomParticipant(
                    id = "sim_nethmi",
                    roomId = "RAIN42",
                    uid = "sim_nethmi",
                    displayName = "Nethmi Perera",
                    status = ParticipantStatus.READY.name,
                    currentSubject = "ICT Algorithms",
                    online = true,
                    memberUids = rainMembers,
                    joinedAt = now,
                    updatedAt = now,
                ),
                RoomParticipant(
                    id = userId,
                    roomId = "RAIN42",
                    uid = userId,
                    displayName = userName,
                    status = ParticipantStatus.FOCUSING.name,
                    currentSubject = "Combined Maths",
                    online = true,
                    memberUids = rainMembers,
                    joinedAt = now,
                    updatedAt = now,
                ),
            )
            val rainActivities = listOf(
                RoomActivity(
                    id = "seed_1",
                    roomId = "RAIN42",
                    uid = "sim_maya",
                    authorName = "Maya Lin",
                    message = "💧 Stay Focused — 19 mins left in this sprint",
                    type = RoomActivityType.NUDGE.name,
                    memberUids = rainMembers,
                    createdAt = now,
                ),
                RoomActivity(
                    id = "seed_2",
                    roomId = "RAIN42",
                    uid = "sim_nethmi",
                    authorName = "Nethmi Perera",
                    message = "Ready • ICT Algorithms",
                    type = RoomActivityType.JOIN.name,
                    memberUids = rainMembers,
                    createdAt = now,
                ),
            )

            // Second discoverable/joinable room code in Local Preview: ZEN808
            val zenMembers = listOf("sim_arjun")
            val zenRoom = StudyRoom(
                id = "ZEN808",
                roomCode = "ZEN808",
                name = "Quiet Library Pod",
                subjectGoal = "Calculus & Revision",
                hostUid = "sim_arjun",
                hostName = "Arjun K.",
                timerSyncMode = RoomTimerSyncMode.COLLABORATIVE.name,
                timerRunning = false,
                timerDurationMinutes = 50L,
                timerRemainingSeconds = 3000L,
                timerMode = RoomTimerPhase.FOCUS.name,
                timerEndEpochMs = null,
                memberUids = zenMembers,
                createdAt = now,
                updatedAt = now,
            )
            val zenParticipants = listOf(
                RoomParticipant(
                    id = "sim_arjun",
                    roomId = "ZEN808",
                    uid = "sim_arjun",
                    displayName = "Arjun K.",
                    status = ParticipantStatus.READY.name,
                    currentSubject = "Integration Q4",
                    online = true,
                    memberUids = zenMembers,
                    joinedAt = now,
                    updatedAt = now,
                ),
            )
            val zenActivities = listOf(
                RoomActivity(
                    id = "seed_zen_1",
                    roomId = "ZEN808",
                    uid = "sim_arjun",
                    authorName = "Arjun K.",
                    message = "Opened study room ZEN808 (Calculus & Revision)",
                    type = RoomActivityType.JOIN.name,
                    memberUids = zenMembers,
                    createdAt = now,
                ),
            )

            return mapOf(
                "RAIN42" to SimRoomState(rainRoom, rainParticipants, rainActivities),
                "ZEN808" to SimRoomState(zenRoom, zenParticipants, zenActivities),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// WebSocket / JSON Message Contract Adapter (for custom real-time backends)
// ---------------------------------------------------------------------------

sealed interface StudyRoomWireEvent {
    val type: String
    val roomCode: String

    data class TimerSync(
        override val roomCode: String,
        val isRunning: Boolean,
        val mode: RoomTimerPhase,
        val durationMinutes: Long,
        val remainingSeconds: Long,
        val targetEndEpochMs: Long?,
    ) : StudyRoomWireEvent {
        override val type: String = "timer_sync"
    }

    data class MemberStatus(
        override val roomCode: String,
        val uid: String,
        val displayName: String,
        val status: ParticipantStatus,
        val subject: String,
    ) : StudyRoomWireEvent {
        override val type: String = "member_status"
    }

    data class Nudge(
        override val roomCode: String,
        val uid: String,
        val authorName: String,
        val message: String,
        val activityType: RoomActivityType,
    ) : StudyRoomWireEvent {
        override val type: String = "nudge"
    }
}

object StudyRoomWebSocketCodec {
    fun encode(event: StudyRoomWireEvent): String {
        val json = JSONObject()
        json.put("type", event.type)
        json.put("roomCode", event.roomCode)
        when (event) {
            is StudyRoomWireEvent.TimerSync -> {
                json.put("isRunning", event.isRunning)
                json.put("mode", event.mode.name)
                json.put("durationMinutes", event.durationMinutes)
                json.put("remainingSeconds", event.remainingSeconds)
                json.put("targetEndEpochMs", event.targetEndEpochMs ?: JSONObject.NULL)
            }
            is StudyRoomWireEvent.MemberStatus -> {
                json.put("uid", event.uid)
                json.put("displayName", event.displayName)
                json.put("status", event.status.name)
                json.put("subject", event.subject)
            }
            is StudyRoomWireEvent.Nudge -> {
                json.put("uid", event.uid)
                json.put("authorName", event.authorName)
                json.put("message", event.message)
                json.put("activityType", event.activityType.name)
            }
        }
        return json.toString()
    }

    fun decode(rawJson: String): StudyRoomWireEvent? = runCatching {
        val obj = JSONObject(rawJson)
        val type = obj.optString("type")
        val roomCode = normalizeRoomCode(obj.optString("roomCode"))
        when (type) {
            "timer_sync" -> StudyRoomWireEvent.TimerSync(
                roomCode = roomCode,
                isRunning = obj.optBoolean("isRunning", false),
                mode = RoomTimerPhase.fromName(obj.optString("mode")),
                durationMinutes = obj.optLong("durationMinutes", 25L),
                remainingSeconds = obj.optLong("remainingSeconds", 1500L),
                targetEndEpochMs = if (obj.isNull("targetEndEpochMs")) null else obj.optLong("targetEndEpochMs"),
            )
            "member_status" -> StudyRoomWireEvent.MemberStatus(
                roomCode = roomCode,
                uid = obj.optString("uid"),
                displayName = obj.optString("displayName"),
                status = ParticipantStatus.fromName(obj.optString("status")),
                subject = obj.optString("subject"),
            )
            "nudge" -> StudyRoomWireEvent.Nudge(
                roomCode = roomCode,
                uid = obj.optString("uid"),
                authorName = obj.optString("authorName"),
                message = obj.optString("message"),
                activityType = RoomActivityType.fromName(obj.optString("activityType")),
            )
            else -> null
        }
    }.getOrNull()

    fun encodeSnapshot(snapshot: StudyRoomSnapshot): String {
        val obj = JSONObject()
        obj.put("roomExists", snapshot.roomExists)
        snapshot.room?.let { room ->
            obj.put("roomCode", room.roomCode)
            obj.put("timerRunning", room.timerRunning)
            obj.put("timerMode", room.timerMode)
            obj.put("timerRemainingSeconds", room.timerRemainingSeconds)
            obj.put("timerEndEpochMs", room.timerEndEpochMs ?: JSONObject.NULL)
        }
        val members = JSONArray()
        snapshot.participants.forEach { p ->
            members.put(
                JSONObject()
                    .put("uid", p.uid)
                    .put("displayName", p.displayName)
                    .put("status", p.status)
                    .put("currentSubject", p.currentSubject)
                    .put("online", p.online)
            )
        }
        obj.put("participants", members)
        return obj.toString()
    }
}

private fun normalizeRoomCode(raw: String): String =
    raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")

private fun generateRoomCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return buildString {
        repeat(6) {
            append(chars.random())
        }
    }
}

private fun generateUniqueCode(existingCodes: Set<String>): String {
    repeat(12) {
        val candidate = generateRoomCode()
        if (candidate !in existingCodes) return candidate
    }
    return generateRoomCode()
}
