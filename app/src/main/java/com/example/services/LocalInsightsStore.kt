package com.example.services

import android.content.Context
import android.util.Log
import com.example.models.ExamCountdown
import com.example.models.FlashcardConfidence
import com.example.models.FlashcardSrsEntry
import com.example.models.StudyReflection
import com.example.models.SyllabusTopic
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

class LocalInsightsStore(
    context: Context,
    userId: String,
) {
    private val safeId = userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    private val storeFile = File(context.applicationContext.filesDir, "rainyfocus_insights_$safeId.json")
    private val ioMutex = Mutex()
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialLoadJob: Job

    private val _examCountdown = MutableStateFlow(defaultCountdown())
    private val _syllabusTopics = MutableStateFlow<List<SyllabusTopic>>(emptyList())
    private val _longestStreakDays = MutableStateFlow(1L)
    private val _flashcardSrsMap = MutableStateFlow<Map<String, FlashcardSrsEntry>>(emptyMap())
    private val _studyReflections = MutableStateFlow<List<StudyReflection>>(emptyList())

    val examCountdownFlow: Flow<ExamCountdown> = _examCountdown.asStateFlow()
    val syllabusTopicsFlow: Flow<List<SyllabusTopic>> = _syllabusTopics.asStateFlow()
    val longestStreakFlow: Flow<Long> = _longestStreakDays.asStateFlow()
    val flashcardSrsFlow: Flow<Map<String, FlashcardSrsEntry>> = _flashcardSrsMap.asStateFlow()
    val studyReflectionsFlow: Flow<List<StudyReflection>> = _studyReflections.asStateFlow()

    init {
        initialLoadJob = storeScope.launch {
            ioMutex.withLock {
                loadLocked()
            }
        }
    }

    private suspend fun <T> withLoadedLock(block: suspend () -> T): T {
        initialLoadJob.join()
        return ioMutex.withLock { block() }
    }

    suspend fun saveExamCountdown(title: String, targetEpochMillis: Long) {
        withLoadedLock {
            _examCountdown.value = ExamCountdown(
                title = title.trim().take(80).ifBlank { "Target Examination" },
                targetEpochMillis = targetEpochMillis,
            )
            persistLocked()
        }
    }

    suspend fun addSyllabusTopic(subject: String, title: String) {
        val cleanSubject = subject.trim().take(60)
        val cleanTitle = title.trim().take(120)
        if (cleanSubject.isEmpty() || cleanTitle.isEmpty()) return
        withLoadedLock {
            val item = SyllabusTopic(
                id = UUID.randomUUID().toString(),
                subject = cleanSubject,
                title = cleanTitle,
                completed = false,
            )
            _syllabusTopics.value = _syllabusTopics.value + item
            persistLocked()
        }
    }

    suspend fun toggleSyllabusTopic(topicId: String) {
        withLoadedLock {
            _syllabusTopics.value = _syllabusTopics.value.map { topic ->
                if (topic.id == topicId) topic.copy(completed = !topic.completed) else topic
            }
            persistLocked()
        }
    }

    suspend fun deleteSyllabusTopic(topicId: String) {
        withLoadedLock {
            _syllabusTopics.value = _syllabusTopics.value.filterNot { it.id == topicId }
            persistLocked()
        }
    }

    suspend fun recordFlashcardConfidence(
        cardId: String,
        confidence: FlashcardConfidence,
    ) {
        if (cardId.isBlank()) return
        withLoadedLock {
            val now = System.currentTimeMillis()
            val prev = _flashcardSrsMap.value[cardId]
            val nextCount = (prev?.localReviewCount ?: 0L) + 1L
            val multiplier = when (confidence) {
                FlashcardConfidence.AGAIN -> 1L
                FlashcardConfidence.HARD -> 1L
                FlashcardConfidence.GOOD -> nextCount.coerceIn(1L, 3L)
                FlashcardConfidence.EASY -> nextCount.coerceIn(1L, 5L)
            }
            val nextDue = now + confidence.intervalMillis * multiplier
            val updated = FlashcardSrsEntry(
                cardId = cardId,
                confidence = confidence,
                localReviewCount = nextCount,
                lastReviewedAtMs = now,
                nextDueEpochMs = nextDue,
            )
            _flashcardSrsMap.value = _flashcardSrsMap.value + (cardId to updated)
            persistLocked()
        }
    }

    suspend fun addStudyReflection(
        subject: String,
        durationMinutes: Long,
        note: String,
    ) {
        val cleanNote = note.trim().take(240)
        if (cleanNote.isEmpty()) return
        withLoadedLock {
            val item = StudyReflection(
                id = UUID.randomUUID().toString(),
                subject = subject.trim().take(60).ifBlank { "General Study" },
                durationMinutes = durationMinutes.coerceAtLeast(1L),
                note = cleanNote,
                createdAtMs = System.currentTimeMillis(),
            )
            _studyReflections.value = (listOf(item) + _studyReflections.value).take(50)
            persistLocked()
        }
    }

    suspend fun updateLongestStreakIfHigher(candidateDays: Long) {
        if (candidateDays <= _longestStreakDays.value) return
        withLoadedLock {
            if (candidateDays > _longestStreakDays.value) {
                _longestStreakDays.value = candidateDays
                persistLocked()
            }
        }
    }

    suspend fun replaceFromBackup(
        countdown: ExamCountdown,
        topics: List<SyllabusTopic>,
        longestStreak: Long,
    ) {
        withLoadedLock {
            _examCountdown.value = countdown
            _syllabusTopics.value = topics
            _longestStreakDays.value = maxOf(_longestStreakDays.value, longestStreak, 1L)
            persistLocked()
        }
    }

    fun currentCountdown(): ExamCountdown = _examCountdown.value
    fun currentTopics(): List<SyllabusTopic> = _syllabusTopics.value
    fun currentLongestStreak(): Long = _longestStreakDays.value
    fun currentFlashcardSrs(): Map<String, FlashcardSrsEntry> = _flashcardSrsMap.value

    private fun loadLocked() {
        try {
            if (!storeFile.exists()) return
            val root = JSONObject(storeFile.readText())
            root.optJSONObject("examCountdown")?.let { obj ->
                _examCountdown.value = ExamCountdown(
                    title = obj.optString("title", "Target Examination"),
                    targetEpochMillis = obj.optLong("targetEpochMillis", defaultCountdown().targetEpochMillis),
                )
            }
            _longestStreakDays.value = root.optLong("longestStreakDays", 1L).coerceAtLeast(1L)
            root.optJSONArray("syllabusTopics")?.let { arr ->
                val list = ArrayList<SyllabusTopic>(arr.length())
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { item ->
                        list.add(
                            SyllabusTopic(
                                id = item.optString("id", UUID.randomUUID().toString()),
                                subject = item.optString("subject", "General"),
                                title = item.optString("title", "Topic"),
                                completed = item.optBoolean("completed", false),
                            )
                        )
                    }
                }
                _syllabusTopics.value = list
            }
            root.optJSONArray("flashcardSrs")?.let { arr ->
                val map = LinkedHashMap<String, FlashcardSrsEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { item ->
                        val cardId = item.optString("cardId", "")
                        if (cardId.isNotBlank()) {
                            map[cardId] = FlashcardSrsEntry(
                                cardId = cardId,
                                confidence = FlashcardConfidence.fromName(item.optString("confidence")),
                                localReviewCount = item.optLong("localReviewCount", 0L),
                                lastReviewedAtMs = item.optLong("lastReviewedAtMs", 0L),
                                nextDueEpochMs = item.optLong("nextDueEpochMs", 0L),
                            )
                        }
                    }
                }
                _flashcardSrsMap.value = map
            }
            root.optJSONArray("studyReflections")?.let { arr ->
                val list = ArrayList<StudyReflection>(arr.length())
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { item ->
                        list.add(
                            StudyReflection(
                                id = item.optString("id", UUID.randomUUID().toString()),
                                subject = item.optString("subject", "General Study"),
                                durationMinutes = item.optLong("durationMinutes", 25L),
                                note = item.optString("note", ""),
                                createdAtMs = item.optLong("createdAtMs", 0L),
                            )
                        )
                    }
                }
                _studyReflections.value = list
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read insights store", e)
        }
    }

    private suspend fun persistLocked() {
        val root = JSONObject().apply {
            val cd = _examCountdown.value
            put(
                "examCountdown",
                JSONObject().apply {
                    put("title", cd.title)
                    put("targetEpochMillis", cd.targetEpochMillis)
                }
            )
            put("longestStreakDays", _longestStreakDays.value)
            put(
                "syllabusTopics",
                JSONArray().apply {
                    _syllabusTopics.value.forEach { topic ->
                        put(
                            JSONObject().apply {
                                put("id", topic.id)
                                put("subject", topic.subject)
                                put("title", topic.title)
                                put("completed", topic.completed)
                            }
                        )
                    }
                }
            )
            put(
                "flashcardSrs",
                JSONArray().apply {
                    _flashcardSrsMap.value.values.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("cardId", entry.cardId)
                                put("confidence", entry.confidence.name)
                                put("localReviewCount", entry.localReviewCount)
                                put("lastReviewedAtMs", entry.lastReviewedAtMs)
                                put("nextDueEpochMs", entry.nextDueEpochMs)
                            }
                        )
                    }
                }
            )
            put(
                "studyReflections",
                JSONArray().apply {
                    _studyReflections.value.forEach { ref ->
                        put(
                            JSONObject().apply {
                                put("id", ref.id)
                                put("subject", ref.subject)
                                put("durationMinutes", ref.durationMinutes)
                                put("note", ref.note)
                                put("createdAtMs", ref.createdAtMs)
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

    private fun defaultCountdown(): ExamCountdown = ExamCountdown(
        title = "Target Examination",
        targetEpochMillis = System.currentTimeMillis() + 30L * 24L * 3600L * 1000L,
    )

    private companion object {
        const val TAG = "LocalInsightsStore"
    }
}
