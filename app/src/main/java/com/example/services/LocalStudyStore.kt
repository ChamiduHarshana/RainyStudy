package com.example.services

import android.content.Context
import android.util.Log
import com.example.models.Flashcard
import com.example.models.FlashcardDeck
import com.example.models.FocusSessionLog
import com.example.models.GeneratedCardDraft
import com.example.models.StudyBlock
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import com.example.models.StudyPriority
import com.example.models.TimerMode
import com.example.models.UserProfile
import com.example.ui.theme.AppThemeOption
import com.google.firebase.Timestamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class GuestMigrationSnapshot(
    val profile: UserProfile,
    val focusLogs: List<FocusSessionLog>,
    val decks: List<FlashcardDeck>,
    val flashcards: List<Flashcard>,
    val studyBlocks: List<StudyBlock>,
    val studyFiles: List<StudyFileItem>,
) {
    fun hasContent(): Boolean =
        focusLogs.isNotEmpty() ||
            decks.isNotEmpty() ||
            flashcards.isNotEmpty() ||
            studyBlocks.isNotEmpty() ||
            studyFiles.isNotEmpty() ||
            profile.totalFocusMinutes > 0L ||
            profile.displayName != DEFAULT_GUEST_NAME ||
            profile.studyStream != DEFAULT_STREAM ||
            profile.dailyGoalHours != 4L

    companion object {
        const val DEFAULT_GUEST_NAME = "Guest Learner"
        const val DEFAULT_STREAM = "A/L Combined Maths, Physics, ICT"
    }
}

class LocalStudyStore(context: Context) {
    private val storeFile = File(context.applicationContext.filesDir, STORE_FILE_NAME)
    private val ioMutex = Mutex()
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialLoadJob: Job

    private val _profile = MutableStateFlow(defaultGuestProfile(AppThemeOption.RAINY))
    private val _focusLogs = MutableStateFlow<List<FocusSessionLog>>(emptyList())
    private val _decks = MutableStateFlow<List<FlashcardDeck>>(emptyList())
    private val _flashcards = MutableStateFlow<List<Flashcard>>(emptyList())
    private val _studyBlocks = MutableStateFlow<List<StudyBlock>>(emptyList())
    private val _studyFiles = MutableStateFlow<List<StudyFileItem>>(emptyList())

    init {
        initialLoadJob = storeScope.launch {
            ioMutex.withLock {
                loadFromDiskLocked()
            }
        }
    }

    private suspend fun <T> withLoadedLock(block: suspend () -> T): T {
        initialLoadJob.join()
        return ioMutex.withLock { block() }
    }

    fun observeProfile(): Flow<UserProfile?> = _profile.asStateFlow()
    fun observeFocusLogs(): Flow<List<FocusSessionLog>> = _focusLogs.asStateFlow()
    fun observeDecks(): Flow<List<FlashcardDeck>> = _decks.asStateFlow()
    fun observeFlashcards(): Flow<List<Flashcard>> = _flashcards.asStateFlow()
    fun observeStudyBlocks(): Flow<List<StudyBlock>> = _studyBlocks.asStateFlow()
    fun observeStudyFiles(): Flow<List<StudyFileItem>> = _studyFiles.asStateFlow()

    suspend fun ensureGuestProfile(defaultTheme: AppThemeOption) {
        withLoadedLock {
            if (!storeFile.exists()) {
                _profile.value = defaultGuestProfile(defaultTheme)
                persistLocked()
            }
        }
    }

    suspend fun updateProfile(
        displayName: String,
        studyStream: String,
        dailyGoalHours: Long,
        selectedTheme: AppThemeOption,
    ) {
        withLoadedLock {
            val now = Timestamp.now()
            _profile.value = _profile.value.copy(
                displayName = displayName.trim().take(80).ifBlank { GuestMigrationSnapshot.DEFAULT_GUEST_NAME },
                studyStream = studyStream.trim().take(120),
                dailyGoalHours = dailyGoalHours.coerceIn(1L, 24L),
                selectedTheme = selectedTheme.id,
                guestMode = true,
                updatedAt = now,
            )
            persistLocked()
        }
    }

    suspend fun updateTheme(theme: AppThemeOption) {
        withLoadedLock {
            _profile.value = _profile.value.copy(
                selectedTheme = theme.id,
                updatedAt = Timestamp.now(),
            )
            persistLocked()
        }
    }

    suspend fun recordFocusSession(subject: String, durationMinutes: Long, mode: TimerMode) {
        withLoadedLock {
            val now = Timestamp.now()
            val clamped = durationMinutes.coerceIn(1L, 300L)
            val newLog = FocusSessionLog(
                id = UUID.randomUUID().toString(),
                userId = AuthSession.GUEST_USER_ID,
                subject = subject.trim().take(80).ifBlank { "General Study" },
                durationMinutes = clamped,
                mode = mode.name,
                completedAt = now,
            )
            _focusLogs.value = listOf(newLog) + _focusLogs.value
            if (!mode.isBreak) {
                _profile.value = _profile.value.copy(
                    totalFocusMinutes = _profile.value.totalFocusMinutes + clamped,
                    updatedAt = now,
                )
            }
            persistLocked()
        }
    }

    suspend fun createDeck(title: String, subject: String): String = withLoadedLock {
        val now = Timestamp.now()
        val id = UUID.randomUUID().toString()
        val deck = FlashcardDeck(
            id = id,
            userId = AuthSession.GUEST_USER_ID,
            title = title.trim().take(80),
            subject = subject.trim().take(60),
            cardCount = 0L,
            masteredCount = 0L,
            createdAt = now,
            updatedAt = now,
        )
        _decks.value = listOf(deck) + _decks.value
        persistLocked()
        id
    }

    suspend fun updateDeck(deckId: String, title: String, subject: String) {
        withLoadedLock {
            val now = Timestamp.now()
            _decks.value = _decks.value.map { deck ->
                if (deck.id == deckId) {
                    deck.copy(title = title.trim().take(80), subject = subject.trim().take(60), updatedAt = now)
                } else deck
            }
            persistLocked()
        }
    }

    suspend fun deleteDeck(deckId: String) {
        withLoadedLock {
            _decks.value = _decks.value.filterNot { it.id == deckId }
            _flashcards.value = _flashcards.value.filterNot { it.deckId == deckId }
            persistLocked()
        }
    }

    suspend fun addFlashcard(deckId: String, front: String, back: String) {
        withLoadedLock {
            val now = Timestamp.now()
            val card = Flashcard(
                id = UUID.randomUUID().toString(),
                userId = AuthSession.GUEST_USER_ID,
                deckId = deckId,
                front = front.trim().take(500),
                back = back.trim().take(1500),
                masteryLevel = 0L,
                reviewCount = 0L,
                createdAt = now,
                updatedAt = now,
            )
            _flashcards.value = _flashcards.value + card
            recomputeDeckCountsLocked(deckId, now)
            persistLocked()
        }
    }

    suspend fun updateFlashcard(cardId: String, front: String, back: String) {
        withLoadedLock {
            val now = Timestamp.now()
            _flashcards.value = _flashcards.value.map { card ->
                if (card.id == cardId) {
                    card.copy(front = front.trim().take(500), back = back.trim().take(1500), updatedAt = now)
                } else card
            }
            persistLocked()
        }
    }

    suspend fun rateFlashcard(card: Flashcard, newMasteryLevel: Long) {
        withLoadedLock {
            val now = Timestamp.now()
            val clamped = newMasteryLevel.coerceIn(0L, 5L)
            _flashcards.value = _flashcards.value.map { item ->
                if (item.id == card.id) {
                    item.copy(
                        masteryLevel = clamped,
                        reviewCount = item.reviewCount + 1L,
                        updatedAt = now,
                    )
                } else item
            }
            recomputeDeckCountsLocked(card.deckId, now)
            persistLocked()
        }
    }

    suspend fun deleteFlashcard(card: Flashcard) {
        withLoadedLock {
            val now = Timestamp.now()
            _flashcards.value = _flashcards.value.filterNot { it.id == card.id }
            recomputeDeckCountsLocked(card.deckId, now)
            persistLocked()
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
    ) {
        withLoadedLock {
            val now = Timestamp.now()
            val cleanTitle = title.trim().take(100)
            val cleanSubject = subject.trim().take(60)
            val cleanNotes = notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() }
            if (existingId.isNullOrBlank()) {
                val block = StudyBlock(
                    id = UUID.randomUUID().toString(),
                    userId = AuthSession.GUEST_USER_ID,
                    title = cleanTitle,
                    subject = cleanSubject,
                    dayOfWeek = dayOfWeek.coerceIn(1L, 7L),
                    startTime = startTime.trim().take(10),
                    endTime = endTime.trim().take(10),
                    priority = priority.name,
                    completed = completed,
                    notes = cleanNotes,
                    createdAt = now,
                    updatedAt = now,
                )
                _studyBlocks.value = (_studyBlocks.value + block)
                    .sortedWith(compareBy<StudyBlock> { it.dayOfWeek }.thenBy { it.startTime })
            } else {
                _studyBlocks.value = _studyBlocks.value.map { item ->
                    if (item.id == existingId) {
                        item.copy(
                            title = cleanTitle,
                            subject = cleanSubject,
                            dayOfWeek = dayOfWeek.coerceIn(1L, 7L),
                            startTime = startTime.trim().take(10),
                            endTime = endTime.trim().take(10),
                            priority = priority.name,
                            completed = completed,
                            notes = cleanNotes,
                            updatedAt = now,
                        )
                    } else item
                }.sortedWith(compareBy<StudyBlock> { it.dayOfWeek }.thenBy { it.startTime })
            }
            persistLocked()
        }
    }

    suspend fun toggleStudyBlockCompleted(blockId: String, completed: Boolean) {
        withLoadedLock {
            val now = Timestamp.now()
            _studyBlocks.value = _studyBlocks.value.map { block ->
                if (block.id == blockId) block.copy(completed = completed, updatedAt = now) else block
            }
            persistLocked()
        }
    }

    suspend fun deleteStudyBlock(blockId: String) {
        withLoadedLock {
            _studyBlocks.value = _studyBlocks.value.filterNot { it.id == blockId }
            persistLocked()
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
    ) {
        withLoadedLock {
            val now = Timestamp.now()
            val item = StudyFileItem(
                id = UUID.randomUUID().toString(),
                userId = AuthSession.GUEST_USER_ID,
                name = name.trim().take(120),
                category = category.name,
                folderName = folderName.trim().take(80).ifBlank { category.label },
                mimeType = mimeType.take(120),
                uriString = uriString.take(1000),
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                starred = false,
                notes = notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() },
                createdAt = now,
                updatedAt = now,
            )
            _studyFiles.value = (listOf(item) + _studyFiles.value)
                .sortedWith(compareByDescending<StudyFileItem> { it.starred }.thenByDescending { it.updatedAt?.seconds ?: 0L })
            persistLocked()
        }
    }

    suspend fun updateStudyFile(
        fileId: String,
        name: String,
        category: StudyFileCategory,
        folderName: String,
        starred: Boolean,
        notes: String?,
    ) {
        withLoadedLock {
            val now = Timestamp.now()
            _studyFiles.value = _studyFiles.value.map { item ->
                if (item.id == fileId) {
                    item.copy(
                        name = name.trim().take(120),
                        category = category.name,
                        folderName = folderName.trim().take(80).ifBlank { category.label },
                        starred = starred,
                        notes = notes?.trim()?.take(400)?.takeIf { it.isNotEmpty() },
                        updatedAt = now,
                    )
                } else item
            }.sortedWith(compareByDescending<StudyFileItem> { it.starred }.thenByDescending { it.updatedAt?.seconds ?: 0L })
            persistLocked()
        }
    }

    suspend fun deleteStudyFile(fileId: String) {
        withLoadedLock {
            _studyFiles.value = _studyFiles.value.filterNot { it.id == fileId }
            persistLocked()
        }
    }

    suspend fun snapshotForMigration(): GuestMigrationSnapshot? = withLoadedLock {
        val snap = GuestMigrationSnapshot(
            profile = _profile.value,
            focusLogs = _focusLogs.value,
            decks = _decks.value,
            flashcards = _flashcards.value,
            studyBlocks = _studyBlocks.value,
            studyFiles = _studyFiles.value,
        )
        if (snap.hasContent()) snap else null
    }

    suspend fun saveGeneratedDeck(title: String, subject: String, cards: List<GeneratedCardDraft>): String =
        withLoadedLock {
            val now = Timestamp.now()
            val deckId = UUID.randomUUID().toString()
            val newCards = cards.mapNotNull { draft ->
                val f = draft.front.trim().take(500)
                val b = draft.back.trim().take(1500)
                if (f.isEmpty() || b.isEmpty()) null
                else Flashcard(
                    id = UUID.randomUUID().toString(),
                    userId = AuthSession.GUEST_USER_ID,
                    deckId = deckId,
                    front = f,
                    back = b,
                    masteryLevel = 0L,
                    reviewCount = 0L,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            val deck = FlashcardDeck(
                id = deckId,
                userId = AuthSession.GUEST_USER_ID,
                title = title.trim().take(80).ifBlank { "AI Study Deck" },
                subject = subject.trim().take(60).ifBlank { "General Study" },
                cardCount = newCards.size.toLong(),
                masteredCount = 0L,
                createdAt = now,
                updatedAt = now,
            )
            _decks.value = listOf(deck) + _decks.value
            _flashcards.value = _flashcards.value + newCards
            persistLocked()
            deckId
        }

    suspend fun restoreFromBackup(backup: RainyFocusBackup) {
        withLoadedLock {
            val now = Timestamp.now()
            _profile.value = _profile.value.copy(
                displayName = backup.displayName.trim().take(80).ifBlank { GuestMigrationSnapshot.DEFAULT_GUEST_NAME },
                studyStream = backup.studyStream.trim().take(120),
                dailyGoalHours = backup.dailyGoalHours.coerceIn(1L, 24L),
                totalFocusMinutes = backup.totalFocusMinutes.coerceAtLeast(0L),
                streakDays = backup.streakDays.coerceIn(1L, 10000L),
                selectedTheme = backup.selectedTheme,
                guestMode = true,
                updatedAt = now,
            )

            val deckIdMap = mutableMapOf<String, String>()
            val restoredDecks = backup.decks.map { d ->
                val newId = UUID.randomUUID().toString()
                deckIdMap[d.id] = newId
                d.copy(id = newId, userId = AuthSession.GUEST_USER_ID, createdAt = now, updatedAt = now)
            }
            val restoredCards = backup.flashcards.mapNotNull { c ->
                val targetDeckId = deckIdMap[c.deckId] ?: return@mapNotNull null
                c.copy(
                    id = UUID.randomUUID().toString(),
                    userId = AuthSession.GUEST_USER_ID,
                    deckId = targetDeckId,
                    createdAt = now,
                    updatedAt = now,
                )
            }

            _decks.value = restoredDecks.map { deck ->
                val cardsInDeck = restoredCards.filter { it.deckId == deck.id }
                deck.copy(
                    cardCount = cardsInDeck.size.toLong(),
                    masteredCount = cardsInDeck.count { it.masteryLevel >= 3L }.toLong(),
                )
            }
            _flashcards.value = restoredCards
            _focusLogs.value = backup.focusLogs.map {
                it.copy(id = UUID.randomUUID().toString(), userId = AuthSession.GUEST_USER_ID)
            }
            _studyBlocks.value = backup.studyBlocks.map {
                it.copy(id = UUID.randomUUID().toString(), userId = AuthSession.GUEST_USER_ID, createdAt = now, updatedAt = now)
            }.sortedWith(compareBy<StudyBlock> { it.dayOfWeek }.thenBy { it.startTime })
            _studyFiles.value = backup.studyFiles.map {
                it.copy(id = UUID.randomUUID().toString(), userId = AuthSession.GUEST_USER_ID, createdAt = now, updatedAt = now)
            }.sortedWith(compareByDescending<StudyFileItem> { it.starred }.thenByDescending { it.updatedAt?.seconds ?: 0L })

            persistLocked()
        }
    }

    suspend fun clearAll() {
        withLoadedLock {
            _profile.value = defaultGuestProfile(AppThemeOption.RAINY)
            _focusLogs.value = emptyList()
            _decks.value = emptyList()
            _flashcards.value = emptyList()
            _studyBlocks.value = emptyList()
            _studyFiles.value = emptyList()
            withContext(Dispatchers.IO) {
                if (storeFile.exists()) storeFile.delete()
            }
        }
    }

    private fun recomputeDeckCountsLocked(deckId: String, now: Timestamp) {
        val deckCards = _flashcards.value.filter { it.deckId == deckId }
        val mastered = deckCards.count { it.masteryLevel >= 3L }.toLong()
        _decks.value = _decks.value.map { deck ->
            if (deck.id == deckId) {
                deck.copy(cardCount = deckCards.size.toLong(), masteredCount = mastered, updatedAt = now)
            } else deck
        }
    }

    private fun loadFromDiskLocked() {
        try {
            if (!storeFile.exists()) return
            val root = JSONObject(storeFile.readText())
            root.optJSONObject("profile")?.let { p ->
                _profile.value = UserProfile(
                    id = AuthSession.GUEST_USER_ID,
                    userId = AuthSession.GUEST_USER_ID,
                    displayName = p.optString("displayName", GuestMigrationSnapshot.DEFAULT_GUEST_NAME),
                    email = "",
                    photoUrl = null,
                    guestMode = true,
                    studyStream = p.optString("studyStream", GuestMigrationSnapshot.DEFAULT_STREAM),
                    dailyGoalHours = p.optLong("dailyGoalHours", 4L),
                    totalFocusMinutes = p.optLong("totalFocusMinutes", 0L),
                    streakDays = p.optLong("streakDays", 1L),
                    selectedTheme = AppThemeOption.fromId(p.optString("selectedTheme", AppThemeOption.RAINY.id)).id,
                    createdAt = Timestamp(p.optLong("createdAtSec", Timestamp.now().seconds), 0),
                    updatedAt = Timestamp(p.optLong("updatedAtSec", Timestamp.now().seconds), 0),
                )
            }
            _focusLogs.value = root.optJSONArray("focusLogs")?.toList { obj ->
                FocusSessionLog(
                    id = obj.optString("id"),
                    userId = AuthSession.GUEST_USER_ID,
                    subject = obj.optString("subject", "General Study"),
                    durationMinutes = obj.optLong("durationMinutes", 25L),
                    mode = obj.optString("mode", TimerMode.FOCUS.name),
                    completedAt = Timestamp(obj.optLong("completedAtSec", Timestamp.now().seconds), 0),
                )
            }.orEmpty()
            _decks.value = root.optJSONArray("decks")?.toList { obj ->
                FlashcardDeck(
                    id = obj.optString("id"),
                    userId = AuthSession.GUEST_USER_ID,
                    title = obj.optString("title"),
                    subject = obj.optString("subject"),
                    cardCount = obj.optLong("cardCount", 0L),
                    masteredCount = obj.optLong("masteredCount", 0L),
                    createdAt = Timestamp(obj.optLong("createdAtSec", Timestamp.now().seconds), 0),
                    updatedAt = Timestamp(obj.optLong("updatedAtSec", Timestamp.now().seconds), 0),
                )
            }.orEmpty()
            _flashcards.value = root.optJSONArray("flashcards")?.toList { obj ->
                Flashcard(
                    id = obj.optString("id"),
                    userId = AuthSession.GUEST_USER_ID,
                    deckId = obj.optString("deckId"),
                    front = obj.optString("front"),
                    back = obj.optString("back"),
                    masteryLevel = obj.optLong("masteryLevel", 0L),
                    reviewCount = obj.optLong("reviewCount", 0L),
                    createdAt = Timestamp(obj.optLong("createdAtSec", Timestamp.now().seconds), 0),
                    updatedAt = Timestamp(obj.optLong("updatedAtSec", Timestamp.now().seconds), 0),
                )
            }.orEmpty()
            _studyBlocks.value = root.optJSONArray("studyBlocks")?.toList { obj ->
                StudyBlock(
                    id = obj.optString("id"),
                    userId = AuthSession.GUEST_USER_ID,
                    title = obj.optString("title"),
                    subject = obj.optString("subject"),
                    dayOfWeek = obj.optLong("dayOfWeek", 1L),
                    startTime = obj.optString("startTime", "18:00"),
                    endTime = obj.optString("endTime", "19:30"),
                    priority = obj.optString("priority", StudyPriority.MEDIUM.name),
                    completed = obj.optBoolean("completed", false),
                    notes = obj.optString("notes").takeIf { it.isNotBlank() },
                    createdAt = Timestamp(obj.optLong("createdAtSec", Timestamp.now().seconds), 0),
                    updatedAt = Timestamp(obj.optLong("updatedAtSec", Timestamp.now().seconds), 0),
                )
            }.orEmpty()
            _studyFiles.value = root.optJSONArray("studyFiles")?.toList { obj ->
                StudyFileItem(
                    id = obj.optString("id"),
                    userId = AuthSession.GUEST_USER_ID,
                    name = obj.optString("name"),
                    category = obj.optString("category", StudyFileCategory.PAST_PAPERS.name),
                    folderName = obj.optString("folderName", "General"),
                    mimeType = obj.optString("mimeType", "application/pdf"),
                    uriString = obj.optString("uriString"),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    starred = obj.optBoolean("starred", false),
                    notes = obj.optString("notes").takeIf { it.isNotBlank() },
                    createdAt = Timestamp(obj.optLong("createdAtSec", Timestamp.now().seconds), 0),
                    updatedAt = Timestamp(obj.optLong("updatedAtSec", Timestamp.now().seconds), 0),
                )
            }.orEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read local guest store; starting fresh", e)
        }
    }

    private suspend fun persistLocked() {
        val root = JSONObject().apply {
            val p = _profile.value
            put(
                "profile",
                JSONObject().apply {
                    put("displayName", p.displayName)
                    put("studyStream", p.studyStream)
                    put("dailyGoalHours", p.dailyGoalHours)
                    put("totalFocusMinutes", p.totalFocusMinutes)
                    put("streakDays", p.streakDays)
                    put("selectedTheme", p.selectedTheme)
                    put("createdAtSec", p.createdAt?.seconds ?: Timestamp.now().seconds)
                    put("updatedAtSec", p.updatedAt?.seconds ?: Timestamp.now().seconds)
                }
            )
            put(
                "focusLogs",
                JSONArray().apply {
                    _focusLogs.value.forEach { log ->
                        put(
                            JSONObject().apply {
                                put("id", log.id)
                                put("subject", log.subject)
                                put("durationMinutes", log.durationMinutes)
                                put("mode", log.mode)
                                put("completedAtSec", log.completedAt?.seconds ?: Timestamp.now().seconds)
                            }
                        )
                    }
                }
            )
            put(
                "decks",
                JSONArray().apply {
                    _decks.value.forEach { d ->
                        put(
                            JSONObject().apply {
                                put("id", d.id)
                                put("title", d.title)
                                put("subject", d.subject)
                                put("cardCount", d.cardCount)
                                put("masteredCount", d.masteredCount)
                                put("createdAtSec", d.createdAt?.seconds ?: Timestamp.now().seconds)
                                put("updatedAtSec", d.updatedAt?.seconds ?: Timestamp.now().seconds)
                            }
                        )
                    }
                }
            )
            put(
                "flashcards",
                JSONArray().apply {
                    _flashcards.value.forEach { c ->
                        put(
                            JSONObject().apply {
                                put("id", c.id)
                                put("deckId", c.deckId)
                                put("front", c.front)
                                put("back", c.back)
                                put("masteryLevel", c.masteryLevel)
                                put("reviewCount", c.reviewCount)
                                put("createdAtSec", c.createdAt?.seconds ?: Timestamp.now().seconds)
                                put("updatedAtSec", c.updatedAt?.seconds ?: Timestamp.now().seconds)
                            }
                        )
                    }
                }
            )
            put(
                "studyBlocks",
                JSONArray().apply {
                    _studyBlocks.value.forEach { b ->
                        put(
                            JSONObject().apply {
                                put("id", b.id)
                                put("title", b.title)
                                put("subject", b.subject)
                                put("dayOfWeek", b.dayOfWeek)
                                put("startTime", b.startTime)
                                put("endTime", b.endTime)
                                put("priority", b.priority)
                                put("completed", b.completed)
                                put("notes", b.notes ?: "")
                                put("createdAtSec", b.createdAt?.seconds ?: Timestamp.now().seconds)
                                put("updatedAtSec", b.updatedAt?.seconds ?: Timestamp.now().seconds)
                            }
                        )
                    }
                }
            )
            put(
                "studyFiles",
                JSONArray().apply {
                    _studyFiles.value.forEach { f ->
                        put(
                            JSONObject().apply {
                                put("id", f.id)
                                put("name", f.name)
                                put("category", f.category)
                                put("folderName", f.folderName)
                                put("mimeType", f.mimeType)
                                put("uriString", f.uriString)
                                put("sizeBytes", f.sizeBytes)
                                put("starred", f.starred)
                                put("notes", f.notes ?: "")
                                put("createdAtSec", f.createdAt?.seconds ?: Timestamp.now().seconds)
                                put("updatedAtSec", f.updatedAt?.seconds ?: Timestamp.now().seconds)
                            }
                        )
                    }
                }
            )
        }
        withContext(Dispatchers.IO) {
            storeFile.writeText(root.toString())
        }
    }

    private inline fun <T> JSONArray.toList(transform: (JSONObject) -> T): List<T> {
        val result = ArrayList<T>(length())
        for (i in 0 until length()) {
            optJSONObject(i)?.let { result.add(transform(it)) }
        }
        return result
    }

    private fun defaultGuestProfile(theme: AppThemeOption): UserProfile {
        val now = Timestamp.now()
        return UserProfile(
            id = AuthSession.GUEST_USER_ID,
            userId = AuthSession.GUEST_USER_ID,
            displayName = GuestMigrationSnapshot.DEFAULT_GUEST_NAME,
            email = "",
            photoUrl = null,
            guestMode = true,
            studyStream = GuestMigrationSnapshot.DEFAULT_STREAM,
            dailyGoalHours = 4L,
            totalFocusMinutes = 0L,
            streakDays = 1L,
            selectedTheme = theme.id,
            createdAt = now,
            updatedAt = now,
        )
    }

    private companion object {
        const val TAG = "LocalStudyStore"
        const val STORE_FILE_NAME = "rainyfocus_guest_store.json"
    }
}
