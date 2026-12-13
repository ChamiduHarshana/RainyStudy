package com.example.services

import android.content.Context
import android.util.Log
import com.example.models.ExamCountdown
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

    val examCountdownFlow: Flow<ExamCountdown> = _examCountdown.asStateFlow()
    val syllabusTopicsFlow: Flow<List<SyllabusTopic>> = _syllabusTopics.asStateFlow()
    val longestStreakFlow: Flow<Long> = _longestStreakDays.asStateFlow()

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
