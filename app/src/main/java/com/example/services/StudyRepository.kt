package com.example.services

import android.content.Context
import com.example.R
import com.example.models.Flashcard
import com.example.models.FlashcardDeck
import com.example.models.FocusSessionLog
import com.example.models.GeneratedCardDraft
import com.example.models.ParticipantStatus
import com.example.models.RoomActivity
import com.example.models.RoomActivityType
import com.example.models.RoomParticipant
import com.example.models.RoomTimerSyncMode
import com.example.models.StudyBlock
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import com.example.models.StudyPriority
import com.example.models.StudyRoom
import com.example.models.TimerMode
import com.example.models.UserProfile
import com.example.ui.theme.AppThemeOption
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudyRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val localStore: LocalStudyStore? = null,
    private val isGuestMode: Boolean = false,
) {
    private val db: FirebaseFirestore by lazy { dbProvider() }

    constructor(
        db: FirebaseFirestore,
        auth: FirebaseAuth = Firebase.auth,
        localStore: LocalStudyStore? = null,
        isGuestMode: Boolean = false,
    ) : this(
        dbProvider = { db },
        auth = auth,
        localStore = localStore,
        isGuestMode = isGuestMode,
    )

    constructor(
        context: Context,
        localStore: LocalStudyStore? = null,
        isGuestMode: Boolean = false,
    ) : this(
        dbProvider = {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        },
        localStore = localStore,
        isGuestMode = isGuestMode,
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.wrapFirestoreFlow(operationType: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operationType, path)
            }
            throw error
        }

    // --- User Profile & Focus Logs ---

    suspend fun ensureUserProfile(defaultTheme: AppThemeOption): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.ensureGuestProfile(defaultTheme)
            return Result.success(Unit)
        }
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = currentUser.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val guestSnapshot = localStore?.snapshotForMigration()
            if (!snap.exists()) {
                val googleName = currentUser.displayName?.take(80)?.ifBlank { "Rainy Scholar" } ?: "Rainy Scholar"
                val chosenName = if (guestSnapshot != null &&
                    guestSnapshot.profile.displayName.isNotBlank() &&
                    guestSnapshot.profile.displayName != GuestMigrationSnapshot.DEFAULT_GUEST_NAME
                ) {
                    guestSnapshot.profile.displayName.take(80)
                } else {
                    googleName
                }
                val chosenTheme = guestSnapshot?.profile?.selectedTheme
                    ?.let { AppThemeOption.fromId(it).id }
                    ?: defaultTheme.id

                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to chosenName,
                    "email" to (currentUser.email?.take(120) ?: ""),
                    "studyStream" to (guestSnapshot?.profile?.studyStream?.take(120)
                        ?: GuestMigrationSnapshot.DEFAULT_STREAM),
                    "dailyGoalHours" to (guestSnapshot?.profile?.dailyGoalHours?.coerceIn(1L, 24L) ?: 4L),
                    "totalFocusMinutes" to (guestSnapshot?.profile?.totalFocusMinutes?.coerceAtLeast(0L) ?: 0L),
                    "streakDays" to (guestSnapshot?.profile?.streakDays?.coerceIn(1L, 10000L) ?: 1L),
                    "selectedTheme" to chosenTheme,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                currentUser.photoUrl?.toString()?.take(500)?.let { payload["photoUrl"] = it }
                docRef.set(payload).await()
            } else if (guestSnapshot != null && guestSnapshot.profile.totalFocusMinutes > 0L) {
                docRef.update(
                    mapOf(
                        "totalFocusMinutes" to FieldValue.increment(guestSnapshot.profile.totalFocusMinutes),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            if (guestSnapshot != null) {
                migrateGuestRecordsToFirestore(uid, guestSnapshot)
                localStore.clearAll()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun migrateGuestRecordsToFirestore(uid: String, snapshot: GuestMigrationSnapshot) {
        val userDoc = db.collection("users").document(uid)
        var batch = db.batch()
        var opsInBatch = 0

        suspend fun commitIfNearLimit() {
            if (opsInBatch >= 400) {
                batch.commit().await()
                batch = db.batch()
                opsInBatch = 0
            }
        }

        val deckIdMap = mutableMapOf<String, String>()
        snapshot.decks.forEach { deck ->
            val deckRef = userDoc.collection("decks").document()
            deckIdMap[deck.id] = deckRef.id
            val cardsForDeck = snapshot.flashcards.filter { it.deckId == deck.id }
            val masteredCount = cardsForDeck.count { it.masteryLevel >= 3L }.toLong()
            batch.set(
                deckRef,
                mapOf(
                    "userId" to uid,
                    "title" to deck.title.trim().take(80).ifBlank { "Study Deck" },
                    "subject" to deck.subject.trim().take(60).ifBlank { "General" },
                    "cardCount" to cardsForDeck.size.toLong(),
                    "masteredCount" to masteredCount,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            opsInBatch++
            commitIfNearLimit()
        }

        snapshot.flashcards.forEach { card ->
            val targetDeckId = deckIdMap[card.deckId] ?: return@forEach
            val cardRef = userDoc.collection("flashcards").document()
            batch.set(
                cardRef,
                mapOf(
                    "userId" to uid,
                    "deckId" to targetDeckId,
                    "front" to card.front.trim().take(500).ifBlank { "Question" },
                    "back" to card.back.trim().take(1500).ifBlank { "Answer" },
                    "masteryLevel" to card.masteryLevel.coerceIn(0L, 5L),
                    "reviewCount" to card.reviewCount.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            opsInBatch++
            commitIfNearLimit()
        }

        snapshot.focusLogs.forEach { log ->
            val logRef = userDoc.collection("focus_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "subject" to log.subject.trim().take(80).ifBlank { "General Study" },
                    "durationMinutes" to log.durationMinutes.coerceIn(1L, 300L),
                    "mode" to TimerMode.fromName(log.mode).name,
                    "completedAt" to FieldValue.serverTimestamp(),
                )
            )
            opsInBatch++
            commitIfNearLimit()
        }

        snapshot.studyBlocks.forEach { block ->
            val blockRef = userDoc.collection("study_blocks").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to block.title.trim().take(100).ifBlank { "Study Block" },
                "subject" to block.subject.trim().take(60).ifBlank { "General" },
                "dayOfWeek" to block.dayOfWeek.coerceIn(1L, 7L),
                "startTime" to block.startTime.trim().take(10).ifBlank { "18:00" },
                "endTime" to block.endTime.trim().take(10).ifBlank { "19:00" },
                "priority" to StudyPriority.fromName(block.priority).name,
                "completed" to block.completed,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            block.notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it }
            batch.set(blockRef, payload)
            opsInBatch++
            commitIfNearLimit()
        }

        snapshot.studyFiles.forEach { file ->
            val fileRef = userDoc.collection("study_files").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to file.name.trim().take(120).ifBlank { "Study File" },
                "category" to StudyFileCategory.fromName(file.category).name,
                "folderName" to file.folderName.trim().take(80).ifBlank { "General" },
                "mimeType" to file.mimeType.take(120),
                "uriString" to file.uriString.take(1000),
                "sizeBytes" to file.sizeBytes.coerceAtLeast(0L),
                "starred" to file.starred,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            file.notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it }
            batch.set(fileRef, payload)
            opsInBatch++
            commitIfNearLimit()
        }

        if (opsInBatch > 0) {
            batch.commit().await()
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        if (isGuestMode && localStore != null) {
            localStore.observeProfile()
        } else {
            flow {
                val path = "users/$uid"
                emitAll(
                    db.collection("users").document(uid)
                        .snapshots()
                        .map { snap ->
                            if (snap.exists()) {
                                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            } else null
                        }
                        .wrapFirestoreFlow(OperationType.GET, path, uid)
                )
            }
        }

    suspend fun updateProfile(
        displayName: String,
        studyStream: String,
        dailyGoalHours: Long,
        selectedTheme: AppThemeOption,
    ): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.updateProfile(displayName, studyStream, dailyGoalHours, selectedTheme)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            requireUserId()
            val cleanName = displayName.trim().take(80).ifBlank { "Rainy Scholar" }
            val cleanStream = studyStream.trim().take(120)
            val clampedGoal = dailyGoalHours.coerceIn(1L, 24L)
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "studyStream" to cleanStream,
                    "dailyGoalHours" to clampedGoal,
                    "selectedTheme" to selectedTheme.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserTheme(theme: AppThemeOption): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.updateTheme(theme)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "selectedTheme" to theme.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeFocusLogs(uid: String): Flow<List<FocusSessionLog>> =
        if (isGuestMode && localStore != null) {
            localStore.observeFocusLogs()
        } else {
            flow {
                val path = "users/$uid/focus_logs"
                emitAll(
                    db.collection("users").document(uid).collection("focus_logs")
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(FocusSessionLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedByDescending { it.completedAt?.seconds ?: 0L }
                        }
                        .wrapFirestoreFlow(OperationType.LIST, path, uid)
                )
            }
        }

    suspend fun recordFocusSession(subject: String, durationMinutes: Long, mode: TimerMode): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.recordFocusSession(subject, durationMinutes, mode)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/focus_logs"
        return try {
            requireUserId()
            val clampedMins = durationMinutes.coerceIn(1L, 300L)
            val batch = db.batch()
            val logRef = db.collection("users").document(uid).collection("focus_logs").document()
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "subject" to subject.trim().take(80).ifBlank { "General Study" },
                    "durationMinutes" to clampedMins,
                    "mode" to mode.name,
                    "completedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (!mode.isBreak) {
                val userRef = db.collection("users").document(uid)
                batch.update(
                    userRef,
                    mapOf(
                        "totalFocusMinutes" to FieldValue.increment(clampedMins),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Flashcard Decks & Flashcards ---

    fun observeDecks(uid: String): Flow<List<FlashcardDeck>> =
        if (isGuestMode && localStore != null) {
            localStore.observeDecks()
        } else {
            flow {
                val path = "users/$uid/decks"
                emitAll(
                    db.collection("users").document(uid).collection("decks")
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(FlashcardDeck::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                        }
                        .wrapFirestoreFlow(OperationType.LIST, path, uid)
                )
            }
        }

    fun observeFlashcards(uid: String): Flow<List<Flashcard>> =
        if (isGuestMode && localStore != null) {
            localStore.observeFlashcards()
        } else {
            flow {
                val path = "users/$uid/flashcards"
                emitAll(
                    db.collection("users").document(uid).collection("flashcards")
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(Flashcard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedBy { it.createdAt?.seconds ?: 0L }
                        }
                        .wrapFirestoreFlow(OperationType.LIST, path, uid)
                )
            }
        }

    suspend fun createDeck(title: String, subject: String): Result<String> {
        if (isGuestMode && localStore != null) {
            val cleanTitle = title.trim().take(80)
            val cleanSubject = subject.trim().take(60)
            if (cleanTitle.isEmpty() || cleanSubject.isEmpty()) {
                return Result.failure(IllegalArgumentException("Deck title and subject are required."))
            }
            return Result.success(localStore.createDeck(cleanTitle, cleanSubject))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/decks"
        return try {
            requireUserId()
            val cleanTitle = title.trim().take(80)
            val cleanSubject = subject.trim().take(60)
            require(cleanTitle.isNotEmpty() && cleanSubject.isNotEmpty()) { "Deck title and subject are required." }
            val docRef = db.collection("users").document(uid).collection("decks").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "cardCount" to 0L,
                    "masteredCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDeck(deckId: String, title: String, subject: String): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.updateDeck(deckId, title, subject)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/decks/$deckId"
        return try {
            requireUserId()
            require(deckId.isNotBlank())
            db.collection("users").document(uid).collection("decks").document(deckId).update(
                mapOf(
                    "title" to title.trim().take(80),
                    "subject" to subject.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeck(deckId: String, cardIdsInDeck: List<String>): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.deleteDeck(deckId)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/decks/$deckId"
        return try {
            requireUserId()
            val batch = db.batch()
            val userDoc = db.collection("users").document(uid)
            batch.delete(userDoc.collection("decks").document(deckId))
            cardIdsInDeck.forEach { cardId ->
                batch.delete(userDoc.collection("flashcards").document(cardId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addFlashcard(deckId: String, front: String, back: String): Result<Unit> {
        if (isGuestMode && localStore != null) {
            val cleanFront = front.trim().take(500)
            val cleanBack = back.trim().take(1500)
            if (deckId.isBlank() || cleanFront.isEmpty() || cleanBack.isEmpty()) {
                return Result.failure(IllegalArgumentException("Front and back content are required."))
            }
            localStore.addFlashcard(deckId, cleanFront, cleanBack)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/flashcards"
        return try {
            requireUserId()
            val cleanFront = front.trim().take(500)
            val cleanBack = back.trim().take(1500)
            require(deckId.isNotBlank() && cleanFront.isNotEmpty() && cleanBack.isNotEmpty()) {
                "Front and back content are required."
            }
            val userDoc = db.collection("users").document(uid)
            val cardRef = userDoc.collection("flashcards").document()
            val deckRef = userDoc.collection("decks").document(deckId)
            val batch = db.batch()
            batch.set(
                cardRef,
                mapOf(
                    "userId" to uid,
                    "deckId" to deckId,
                    "front" to cleanFront,
                    "back" to cleanBack,
                    "masteryLevel" to 0L,
                    "reviewCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                deckRef,
                mapOf(
                    "cardCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFlashcard(cardId: String, front: String, back: String): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.updateFlashcard(cardId, front, back)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/flashcards/$cardId"
        return try {
            requireUserId()
            db.collection("users").document(uid).collection("flashcards").document(cardId).update(
                mapOf(
                    "front" to front.trim().take(500),
                    "back" to back.trim().take(1500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rateFlashcard(card: Flashcard, newMasteryLevel: Long, masteredCountForDeck: Long): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.rateFlashcard(card, newMasteryLevel)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/flashcards/${card.id}"
        return try {
            requireUserId()
            val clampedMastery = newMasteryLevel.coerceIn(0L, 5L)
            val userDoc = db.collection("users").document(uid)
            val batch = db.batch()
            batch.update(
                userDoc.collection("flashcards").document(card.id),
                mapOf(
                    "masteryLevel" to clampedMastery,
                    "reviewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                userDoc.collection("decks").document(card.deckId),
                mapOf(
                    "masteredCount" to masteredCountForDeck.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFlashcard(card: Flashcard): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.deleteFlashcard(card)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/flashcards/${card.id}"
        return try {
            requireUserId()
            val userDoc = db.collection("users").document(uid)
            val batch = db.batch()
            batch.delete(userDoc.collection("flashcards").document(card.id))
            batch.update(
                userDoc.collection("decks").document(card.deckId),
                mapOf(
                    "cardCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Study Schedule / Timetable ---

    fun observeStudyBlocks(uid: String): Flow<List<StudyBlock>> =
        if (isGuestMode && localStore != null) {
            localStore.observeStudyBlocks()
        } else {
            flow {
                val path = "users/$uid/study_blocks"
                emitAll(
                    db.collection("users").document(uid).collection("study_blocks")
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(StudyBlock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedWith(compareBy<StudyBlock> { it.dayOfWeek }.thenBy { it.startTime })
                        }
                        .wrapFirestoreFlow(OperationType.LIST, path, uid)
                )
            }
        }

    suspend fun saveStudyBlock(
        existingId: String?,
        title: String,
        subject: String,
        dayOfWeek: Long,
        startTime: String,
        endTime: String,
        priority: StudyPriority,
        completed: Boolean,
        notes: String?,
    ): Result<Unit> {
        if (isGuestMode && localStore != null) {
            val cleanTitle = title.trim().take(100)
            val cleanSubject = subject.trim().take(60)
            if (cleanTitle.isEmpty() || cleanSubject.isEmpty()) {
                return Result.failure(IllegalArgumentException("Title and subject are required."))
            }
            localStore.saveStudyBlock(existingId, title, subject, dayOfWeek, startTime, endTime, priority, completed, notes)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val collection = db.collection("users").document(uid).collection("study_blocks")
        val path = if (existingId.isNullOrBlank()) "users/$uid/study_blocks" else "users/$uid/study_blocks/$existingId"
        return try {
            requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanSubject = subject.trim().take(60)
            require(cleanTitle.isNotEmpty() && cleanSubject.isNotEmpty()) { "Title and subject are required." }
            val cleanNotes = notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }

            if (existingId.isNullOrBlank()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "dayOfWeek" to dayOfWeek.coerceIn(1L, 7L),
                    "startTime" to startTime.trim().take(10),
                    "endTime" to endTime.trim().take(10),
                    "priority" to priority.name,
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanNotes != null) payload["notes"] = cleanNotes
                collection.document().set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "dayOfWeek" to dayOfWeek.coerceIn(1L, 7L),
                    "startTime" to startTime.trim().take(10),
                    "endTime" to endTime.trim().take(10),
                    "priority" to priority.name,
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                updatePayload["notes"] = cleanNotes ?: FieldValue.delete()
                collection.document(existingId).update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStudyBlockCompleted(blockId: String, completed: Boolean): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.toggleStudyBlockCompleted(blockId, completed)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/study_blocks/$blockId"
        return try {
            requireUserId()
            db.collection("users").document(uid).collection("study_blocks").document(blockId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyBlock(blockId: String): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.deleteStudyBlock(blockId)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/study_blocks/$blockId"
        return try {
            requireUserId()
            db.collection("users").document(uid).collection("study_blocks").document(blockId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Built-in File Manager ---

    fun observeStudyFiles(uid: String): Flow<List<StudyFileItem>> =
        if (isGuestMode && localStore != null) {
            localStore.observeStudyFiles()
        } else {
            flow {
                val path = "users/$uid/study_files"
                emitAll(
                    db.collection("users").document(uid).collection("study_files")
                        .snapshots()
                        .map { snap ->
                            snap.toObjects(StudyFileItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                .sortedWith(compareByDescending<StudyFileItem> { it.starred }.thenByDescending { it.updatedAt?.seconds ?: 0L })
                        }
                        .wrapFirestoreFlow(OperationType.LIST, path, uid)
                )
            }
        }

    suspend fun addStudyFile(
        name: String,
        category: StudyFileCategory,
        folderName: String,
        mimeType: String,
        uriString: String,
        sizeBytes: Long,
        notes: String?,
    ): Result<Unit> {
        if (isGuestMode && localStore != null) {
            val cleanName = name.trim().take(120)
            if (cleanName.isEmpty()) {
                return Result.failure(IllegalArgumentException("File name cannot be empty."))
            }
            localStore.addStudyFile(cleanName, category, folderName, mimeType, uriString, sizeBytes, notes)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/study_files"
        return try {
            requireUserId()
            val cleanName = name.trim().take(120)
            val cleanFolder = folderName.trim().take(80).ifBlank { category.label }
            require(cleanName.isNotEmpty()) { "File name cannot be empty." }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to cleanName,
                "category" to category.name,
                "folderName" to cleanFolder,
                "mimeType" to mimeType.take(120),
                "uriString" to uriString.take(1000),
                "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                "starred" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it }
            db.collection("users").document(uid).collection("study_files").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudyFile(
        fileId: String,
        name: String,
        category: StudyFileCategory,
        folderName: String,
        starred: Boolean,
        notes: String?,
    ): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.updateStudyFile(fileId, name, category, folderName, starred, notes)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/study_files/$fileId"
        return try {
            requireUserId()
            val cleanNotes = notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }
            val updateMap = mutableMapOf<String, Any>(
                "name" to name.trim().take(120),
                "category" to category.name,
                "folderName" to folderName.trim().take(80).ifBlank { category.label },
                "starred" to starred,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            updateMap["notes"] = cleanNotes ?: FieldValue.delete()
            db.collection("users").document(uid).collection("study_files").document(fileId).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyFile(fileId: String): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.deleteStudyFile(fileId)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/study_files/$fileId"
        return try {
            requireUserId()
            db.collection("users").document(uid).collection("study_files").document(fileId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Collaborative Study Rooms ---

    fun observeMyRooms(uid: String): Flow<List<StudyRoom>> = flow {
        val path = "study_rooms"
        emitAll(
            db.collection("study_rooms")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StudyRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .wrapFirestoreFlow(OperationType.LIST, path, uid)
        )
    }

    fun observeRoom(roomCode: String, uid: String): Flow<StudyRoom?> = flow {
        val path = "study_rooms/$roomCode"
        emitAll(
            db.collection("study_rooms").document(roomCode)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(StudyRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .wrapFirestoreFlow(OperationType.GET, path, uid)
        )
    }

    fun observeRoomParticipants(roomCode: String, uid: String): Flow<List<RoomParticipant>> = flow {
        val path = "study_rooms/$roomCode/participants"
        emitAll(
            db.collection("study_rooms").document(roomCode).collection("participants")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomParticipant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.joinedAt?.seconds ?: 0L }
                }
                .wrapFirestoreFlow(OperationType.LIST, path, uid)
        )
    }

    fun observeRoomActivities(roomCode: String, uid: String): Flow<List<RoomActivity>> = flow {
        val path = "study_rooms/$roomCode/activities"
        emitAll(
            db.collection("study_rooms").document(roomCode).collection("activities")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomActivity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .wrapFirestoreFlow(OperationType.LIST, path, uid)
        )
    }

    suspend fun createStudyRoom(
        name: String,
        subjectGoal: String,
        syncMode: RoomTimerSyncMode,
        durationMinutes: Long,
        hostName: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = generateRoomCode()
        val path = "study_rooms/$code"
        return try {
            requireUserId()
            val cleanName = name.trim().take(80)
            val cleanGoal = subjectGoal.trim().take(80)
            val cleanHost = hostName.trim().take(80).ifBlank { "Rainy Scholar" }
            val clampedDuration = durationMinutes.coerceIn(5L, 120L)
            require(cleanName.isNotEmpty() && cleanGoal.isNotEmpty()) { "Room name and goal are required." }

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
                    "timerMode" to "FOCUS",
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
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
                )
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
                )
            )
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(roomCodeInput: String, displayName: String, subject: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = roomCodeInput.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (code.length !in 4..12) {
            return Result.failure(IllegalArgumentException("Enter a valid 4-12 character room code."))
        }
        val path = "study_rooms/$code"
        return try {
            requireUserId()
            val roomRef = db.collection("study_rooms").document(code)
            val snap = roomRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("No study room found with code $code."))
            }
            val room = snap.toObject(StudyRoom::class.java)
                ?: return Result.failure(IllegalStateException("Unable to read room $code."))
            if (uid in room.memberUids) {
                return Result.success(code)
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
                )
            )
            room.memberUids.forEach { existingUid ->
                batch.update(
                    roomRef.collection("participants").document(existingUid),
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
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
                )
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
                )
            )
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncRoomTimer(
        roomCode: String,
        running: Boolean,
        durationMinutes: Long,
        remainingSeconds: Long,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "study_rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("study_rooms").document(roomCode).update(
                mapOf(
                    "timerRunning" to running,
                    "timerDurationMinutes" to durationMinutes.coerceIn(1L, 180L),
                    "timerRemainingSeconds" to remainingSeconds.coerceIn(0L, 10800L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateParticipantStatus(
        roomCode: String,
        displayName: String,
        status: ParticipantStatus,
        subject: String,
        memberUids: List<String>,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "study_rooms/$roomCode/participants/$uid"
        return try {
            requireUserId()
            val cleanSubject = subject.trim().take(80).ifBlank { "Focus Session" }
            val cleanName = displayName.trim().take(80).ifBlank { "Scholar" }
            val roomRef = db.collection("study_rooms").document(roomCode)
            val batch = db.batch()
            batch.update(
                roomRef.collection("participants").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "status" to status.name,
                    "currentSubject" to cleanSubject,
                    "online" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val actType = when (status) {
                ParticipantStatus.ON_BREAK -> RoomActivityType.BREAK
                ParticipantStatus.FOCUSING -> RoomActivityType.FOCUS
                ParticipantStatus.READY -> RoomActivityType.JOIN
            }
            batch.set(
                roomRef.collection("activities").document(),
                mapOf(
                    "roomId" to roomCode,
                    "uid" to uid,
                    "authorName" to cleanName,
                    "message" to "${status.label} • $cleanSubject",
                    "type" to actType.name,
                    "memberUids" to memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun postRoomActivity(
        roomCode: String,
        authorName: String,
        message: String,
        memberUids: List<String>,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "study_rooms/$roomCode/activities"
        return try {
            requireUserId()
            val cleanMsg = message.trim().take(240)
            require(cleanMsg.isNotEmpty()) { "Message cannot be empty." }
            db.collection("study_rooms").document(roomCode).collection("activities").document().set(
                mapOf(
                    "roomId" to roomCode,
                    "uid" to uid,
                    "authorName" to authorName.trim().take(80).ifBlank { "Scholar" },
                    "message" to cleanMsg,
                    "type" to RoomActivityType.NOTE.name,
                    "memberUids" to memberUids.ifEmpty { listOf(uid) },
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveOrDeleteRoom(room: StudyRoom): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "study_rooms/${room.roomCode}"
        return try {
            requireUserId()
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
                    )
                )
                remaining.forEach { otherUid ->
                    batch.update(
                        roomRef.collection("participants").document(otherUid),
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.delete(roomRef.collection("participants").document(uid))
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveGeneratedDeck(
        title: String,
        subject: String,
        cards: List<GeneratedCardDraft>,
    ): Result<String> {
        val cleanTitle = title.trim().take(80).ifBlank { "AI Study Deck" }
        val cleanSubject = subject.trim().take(60).ifBlank { "General Study" }
        val validCards = cards.mapNotNull { draft ->
            val f = draft.front.trim().take(500)
            val b = draft.back.trim().take(1500)
            if (f.isEmpty() || b.isEmpty()) null else GeneratedCardDraft(f, b)
        }
        if (validCards.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid flashcards to save."))
        }

        if (isGuestMode && localStore != null) {
            return Result.success(localStore.saveGeneratedDeck(cleanTitle, cleanSubject, validCards))
        }

        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/decks"
        return try {
            requireUserId()
            val userDoc = db.collection("users").document(uid)
            val deckRef = userDoc.collection("decks").document()
            val batch = db.batch()
            batch.set(
                deckRef,
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "subject" to cleanSubject,
                    "cardCount" to validCards.size.toLong(),
                    "masteredCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            validCards.take(50).forEach { draft ->
                val cardRef = userDoc.collection("flashcards").document()
                batch.set(
                    cardRef,
                    mapOf(
                        "userId" to uid,
                        "deckId" to deckRef.id,
                        "front" to draft.front,
                        "back" to draft.back,
                        "masteryLevel" to 0L,
                        "reviewCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(deckRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreBackupData(backup: RainyFocusBackup): Result<Unit> {
        if (isGuestMode && localStore != null) {
            localStore.restoreFromBackup(backup)
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            requireUserId()
            val userDoc = db.collection("users").document(uid)
            userDoc.update(
                mapOf(
                    "studyStream" to backup.studyStream.trim().take(120),
                    "dailyGoalHours" to backup.dailyGoalHours.coerceIn(1L, 24L),
                    "selectedTheme" to AppThemeOption.fromId(backup.selectedTheme).id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            var batch = db.batch()
            var opsInBatch = 0
            suspend fun commitIfNearLimit() {
                if (opsInBatch >= 400) {
                    batch.commit().await()
                    batch = db.batch()
                    opsInBatch = 0
                }
            }

            val deckIdMap = mutableMapOf<String, String>()
            backup.decks.forEach { deck ->
                val deckRef = userDoc.collection("decks").document()
                deckIdMap[deck.id] = deckRef.id
                val cardsInDeck = backup.flashcards.filter { it.deckId == deck.id }
                val mastered = cardsInDeck.count { it.masteryLevel >= 3L }.toLong()
                batch.set(
                    deckRef,
                    mapOf(
                        "userId" to uid,
                        "title" to deck.title.trim().take(80).ifBlank { "Restored Deck" },
                        "subject" to deck.subject.trim().take(60).ifBlank { "General" },
                        "cardCount" to cardsInDeck.size.toLong(),
                        "masteredCount" to mastered,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                opsInBatch++
                commitIfNearLimit()
            }

            backup.flashcards.forEach { card ->
                val targetDeckId = deckIdMap[card.deckId] ?: return@forEach
                val cardRef = userDoc.collection("flashcards").document()
                batch.set(
                    cardRef,
                    mapOf(
                        "userId" to uid,
                        "deckId" to targetDeckId,
                        "front" to card.front.trim().take(500).ifBlank { "Question" },
                        "back" to card.back.trim().take(1500).ifBlank { "Answer" },
                        "masteryLevel" to card.masteryLevel.coerceIn(0L, 5L),
                        "reviewCount" to card.reviewCount.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                opsInBatch++
                commitIfNearLimit()
            }

            backup.focusLogs.forEach { log ->
                val logRef = userDoc.collection("focus_logs").document()
                batch.set(
                    logRef,
                    mapOf(
                        "userId" to uid,
                        "subject" to log.subject.trim().take(80).ifBlank { "General Study" },
                        "durationMinutes" to log.durationMinutes.coerceIn(1L, 300L),
                        "mode" to TimerMode.fromName(log.mode).name,
                        "completedAt" to FieldValue.serverTimestamp(),
                    )
                )
                opsInBatch++
                commitIfNearLimit()
            }

            backup.studyBlocks.forEach { block ->
                val blockRef = userDoc.collection("study_blocks").document()
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "title" to block.title.trim().take(100).ifBlank { "Study Block" },
                    "subject" to block.subject.trim().take(60).ifBlank { "General" },
                    "dayOfWeek" to block.dayOfWeek.coerceIn(1L, 7L),
                    "startTime" to block.startTime.trim().take(10).ifBlank { "18:00" },
                    "endTime" to block.endTime.trim().take(10).ifBlank { "19:00" },
                    "priority" to StudyPriority.fromName(block.priority).name,
                    "completed" to block.completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                block.notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it }
                batch.set(blockRef, payload)
                opsInBatch++
                commitIfNearLimit()
            }

            backup.studyFiles.forEach { file ->
                val fileRef = userDoc.collection("study_files").document()
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to file.name.trim().take(120).ifBlank { "Study File" },
                    "category" to StudyFileCategory.fromName(file.category).name,
                    "folderName" to file.folderName.trim().take(80).ifBlank { "General" },
                    "mimeType" to file.mimeType.take(120),
                    "uriString" to file.uriString.take(1000),
                    "sizeBytes" to file.sizeBytes.coerceAtLeast(0L),
                    "starred" to file.starred,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                file.notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { payload["notes"] = it }
                batch.set(fileRef, payload)
                opsInBatch++
                commitIfNearLimit()
            }

            if (opsInBatch > 0) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            repeat(6) {
                append(chars.random())
            }
        }
    }
}
