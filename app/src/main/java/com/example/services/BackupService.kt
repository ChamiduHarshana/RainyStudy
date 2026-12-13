package com.example.services

import com.example.models.ExamCountdown
import com.example.models.Flashcard
import com.example.models.FlashcardDeck
import com.example.models.FocusSessionLog
import com.example.models.StudyBlock
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import com.example.models.StudyPriority
import com.example.models.SyllabusTopic
import com.example.models.TimerMode
import com.example.models.UserProfile
import com.example.ui.theme.AppThemeOption
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RainyFocusBackup(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val displayName: String,
    val studyStream: String,
    val dailyGoalHours: Long,
    val totalFocusMinutes: Long,
    val streakDays: Long,
    val longestStreakDays: Long,
    val selectedTheme: String,
    val activeSubject: String,
    val keepScreenAwake: Boolean,
    val examCountdown: ExamCountdown,
    val syllabusTopics: List<SyllabusTopic>,
    val focusLogs: List<FocusSessionLog>,
    val decks: List<FlashcardDeck>,
    val flashcards: List<Flashcard>,
    val studyBlocks: List<StudyBlock>,
    val studyFiles: List<StudyFileItem>,
)

object BackupService {
    fun buildBackupJson(
        profile: UserProfile?,
        activeSubject: String,
        selectedTheme: AppThemeOption,
        keepScreenAwake: Boolean,
        longestStreakDays: Long,
        examCountdown: ExamCountdown,
        syllabusTopics: List<SyllabusTopic>,
        focusLogs: List<FocusSessionLog>,
        decks: List<FlashcardDeck>,
        flashcards: List<Flashcard>,
        studyBlocks: List<StudyBlock>,
        studyFiles: List<StudyFileItem>,
    ): String {
        val root = JSONObject().apply {
            put("app", "RainyFocus")
            put("version", 1)
            put("exportedAtMillis", System.currentTimeMillis())

            put(
                "settings",
                JSONObject().apply {
                    put("displayName", profile?.displayName ?: "Rainy Scholar")
                    put("studyStream", profile?.studyStream ?: "A/L Combined Maths, Physics, ICT")
                    put("dailyGoalHours", profile?.dailyGoalHours ?: 4L)
                    put("totalFocusMinutes", profile?.totalFocusMinutes ?: 0L)
                    put("streakDays", profile?.streakDays ?: 1L)
                    put("longestStreakDays", longestStreakDays.coerceAtLeast(1L))
                    put("selectedTheme", selectedTheme.id)
                    put("activeSubject", activeSubject)
                    put("keepScreenAwake", keepScreenAwake)
                }
            )

            put(
                "examCountdown",
                JSONObject().apply {
                    put("title", examCountdown.title)
                    put("targetEpochMillis", examCountdown.targetEpochMillis)
                }
            )

            put(
                "syllabusTopics",
                JSONArray().apply {
                    syllabusTopics.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("id", t.id)
                                put("subject", t.subject)
                                put("title", t.title)
                                put("completed", t.completed)
                            }
                        )
                    }
                }
            )

            put(
                "focusLogs",
                JSONArray().apply {
                    focusLogs.forEach { log ->
                        put(
                            JSONObject().apply {
                                put("subject", log.subject)
                                put("durationMinutes", log.durationMinutes)
                                put("mode", log.mode)
                                put("completedAtSec", log.completedAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                            }
                        )
                    }
                }
            )

            put(
                "decks",
                JSONArray().apply {
                    decks.forEach { deck ->
                        put(
                            JSONObject().apply {
                                put("id", deck.id)
                                put("title", deck.title)
                                put("subject", deck.subject)
                                put("cardCount", deck.cardCount)
                                put("masteredCount", deck.masteredCount)
                            }
                        )
                    }
                }
            )

            put(
                "flashcards",
                JSONArray().apply {
                    flashcards.forEach { card ->
                        put(
                            JSONObject().apply {
                                put("deckId", card.deckId)
                                put("front", card.front)
                                put("back", card.back)
                                put("masteryLevel", card.masteryLevel)
                                put("reviewCount", card.reviewCount)
                            }
                        )
                    }
                }
            )

            put(
                "studyBlocks",
                JSONArray().apply {
                    studyBlocks.forEach { b ->
                        put(
                            JSONObject().apply {
                                put("title", b.title)
                                put("subject", b.subject)
                                put("dayOfWeek", b.dayOfWeek)
                                put("startTime", b.startTime)
                                put("endTime", b.endTime)
                                put("priority", b.priority)
                                put("completed", b.completed)
                                put("notes", b.notes ?: "")
                            }
                        )
                    }
                }
            )

            put(
                "studyFiles",
                JSONArray().apply {
                    studyFiles.forEach { f ->
                        put(
                            JSONObject().apply {
                                put("name", f.name)
                                put("category", f.category)
                                put("folderName", f.folderName)
                                put("mimeType", f.mimeType)
                                put("uriString", f.uriString)
                                put("sizeBytes", f.sizeBytes)
                                put("starred", f.starred)
                                put("notes", f.notes ?: "")
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2)
    }

    fun parseBackupJson(raw: String): Result<RainyFocusBackup> {
        return try {
            val root = JSONObject(raw)
            if (root.optString("app") != "RainyFocus" && !root.has("settings") && !root.has("decks")) {
                return Result.failure(IllegalArgumentException("This file does not look like a RainyFocus JSON backup."))
            }

            val settings = root.optJSONObject("settings") ?: JSONObject()
            val cdObj = root.optJSONObject("examCountdown")
            val countdown = ExamCountdown(
                title = cdObj?.optString("title", "Target Examination")?.take(80) ?: "Target Examination",
                targetEpochMillis = cdObj?.optLong(
                    "targetEpochMillis",
                    System.currentTimeMillis() + 30L * 24L * 3600L * 1000L
                ) ?: (System.currentTimeMillis() + 30L * 24L * 3600L * 1000L),
            )

            val topics = mutableListOf<SyllabusTopic>()
            root.optJSONArray("syllabusTopics")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val title = obj.optString("title").trim()
                        if (title.isNotEmpty()) {
                            topics.add(
                                SyllabusTopic(
                                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    subject = obj.optString("subject", "General").trim().take(60),
                                    title = title.take(120),
                                    completed = obj.optBoolean("completed", false),
                                )
                            )
                        }
                    }
                }
            }

            val logs = mutableListOf<FocusSessionLog>()
            root.optJSONArray("focusLogs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val secs = obj.optLong("completedAtSec", System.currentTimeMillis() / 1000L)
                        logs.add(
                            FocusSessionLog(
                                id = UUID.randomUUID().toString(),
                                subject = obj.optString("subject", "General Study").take(80),
                                durationMinutes = obj.optLong("durationMinutes", 25L).coerceIn(1L, 300L),
                                mode = TimerMode.fromName(obj.optString("mode")).name,
                                completedAt = Timestamp(secs, 0),
                            )
                        )
                    }
                }
            }

            val decks = mutableListOf<FlashcardDeck>()
            root.optJSONArray("decks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val title = obj.optString("title").trim()
                        if (title.isNotEmpty()) {
                            decks.add(
                                FlashcardDeck(
                                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    title = title.take(80),
                                    subject = obj.optString("subject", "General").trim().take(60),
                                    cardCount = obj.optLong("cardCount", 0L).coerceAtLeast(0L),
                                    masteredCount = obj.optLong("masteredCount", 0L).coerceAtLeast(0L),
                                )
                            )
                        }
                    }
                }
            }

            val cards = mutableListOf<Flashcard>()
            root.optJSONArray("flashcards")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val front = obj.optString("front").trim()
                        val back = obj.optString("back").trim()
                        if (front.isNotEmpty() && back.isNotEmpty()) {
                            cards.add(
                                Flashcard(
                                    id = UUID.randomUUID().toString(),
                                    deckId = obj.optString("deckId"),
                                    front = front.take(500),
                                    back = back.take(1500),
                                    masteryLevel = obj.optLong("masteryLevel", 0L).coerceIn(0L, 5L),
                                    reviewCount = obj.optLong("reviewCount", 0L).coerceAtLeast(0L),
                                )
                            )
                        }
                    }
                }
            }

            val blocks = mutableListOf<StudyBlock>()
            root.optJSONArray("studyBlocks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val title = obj.optString("title").trim()
                        if (title.isNotEmpty()) {
                            blocks.add(
                                StudyBlock(
                                    id = UUID.randomUUID().toString(),
                                    title = title.take(100),
                                    subject = obj.optString("subject", "General").trim().take(60),
                                    dayOfWeek = obj.optLong("dayOfWeek", 1L).coerceIn(1L, 7L),
                                    startTime = obj.optString("startTime", "18:00").take(10),
                                    endTime = obj.optString("endTime", "19:00").take(10),
                                    priority = StudyPriority.fromName(obj.optString("priority")).name,
                                    completed = obj.optBoolean("completed", false),
                                    notes = obj.optString("notes").trim().take(400).takeIf { it.isNotEmpty() },
                                )
                            )
                        }
                    }
                }
            }

            val files = mutableListOf<StudyFileItem>()
            root.optJSONArray("studyFiles")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        val name = obj.optString("name").trim()
                        if (name.isNotEmpty()) {
                            files.add(
                                StudyFileItem(
                                    id = UUID.randomUUID().toString(),
                                    name = name.take(120),
                                    category = StudyFileCategory.fromName(obj.optString("category")).name,
                                    folderName = obj.optString("folderName", "General").trim().take(80),
                                    mimeType = obj.optString("mimeType", "application/pdf").take(120),
                                    uriString = obj.optString("uriString").take(1000),
                                    sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                                    starred = obj.optBoolean("starred", false),
                                    notes = obj.optString("notes").trim().take(400).takeIf { it.isNotEmpty() },
                                )
                            )
                        }
                    }
                }
            }

            Result.success(
                RainyFocusBackup(
                    version = root.optInt("version", 1),
                    exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
                    displayName = settings.optString("displayName", "Rainy Scholar").take(80),
                    studyStream = settings.optString("studyStream", "A/L Combined Maths, Physics, ICT").take(120),
                    dailyGoalHours = settings.optLong("dailyGoalHours", 4L).coerceIn(1L, 24L),
                    totalFocusMinutes = settings.optLong("totalFocusMinutes", 0L).coerceAtLeast(0L),
                    streakDays = settings.optLong("streakDays", 1L).coerceIn(1L, 10000L),
                    longestStreakDays = settings.optLong("longestStreakDays", 1L).coerceAtLeast(1L),
                    selectedTheme = AppThemeOption.fromId(settings.optString("selectedTheme")).id,
                    activeSubject = settings.optString("activeSubject", "Combined Maths").take(60),
                    keepScreenAwake = settings.optBoolean("keepScreenAwake", true),
                    examCountdown = countdown,
                    syllabusTopics = topics,
                    focusLogs = logs,
                    decks = decks,
                    flashcards = cards,
                    studyBlocks = blocks,
                    studyFiles = files,
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Unable to read backup file: ${e.localizedMessage ?: "Invalid JSON"}"))
        }
    }
}
