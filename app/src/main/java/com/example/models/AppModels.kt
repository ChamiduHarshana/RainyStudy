package com.example.models

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TimerMode(val label: String, val defaultMinutes: Int, val isBreak: Boolean) {
    FOCUS("Focus", 25, false),
    DEEP_FOCUS("Deep Focus", 50, false),
    SHORT_BREAK("Short Break", 5, true),
    LONG_BREAK("Long Break", 15, true),
    CUSTOM("Custom", 30, false);

    companion object {
        fun fromName(raw: String?): TimerMode =
            entries.firstOrNull { it.name == raw } ?: FOCUS
    }
}

enum class StudyPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromName(raw: String?): StudyPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class StudyFileCategory(val label: String) {
    PAST_PAPERS("Past Papers"),
    MODEL_PAPERS("Model Papers"),
    TUTES("Tutes"),
    CUSTOM("Custom");

    companion object {
        fun fromName(raw: String?): StudyFileCategory =
            entries.firstOrNull { it.name == raw } ?: TUTES
    }
}

enum class RoomTimerSyncMode(val label: String) {
    HOST_SYNC("Host Controlled"),
    COLLABORATIVE("Collaborative Sync");

    companion object {
        fun fromName(raw: String?): RoomTimerSyncMode =
            entries.firstOrNull { it.name == raw } ?: COLLABORATIVE
    }
}

enum class ParticipantStatus(val label: String) {
    FOCUSING("Focusing"),
    ON_BREAK("On Break"),
    READY("Ready");

    companion object {
        fun fromName(raw: String?): ParticipantStatus = when (raw) {
            "FOCUSING" -> FOCUSING
            "ON_BREAK" -> ON_BREAK
            "READY", "REVIEWING" -> READY
            else -> FOCUSING
        }
    }
}

enum class RoomTimerPhase(val label: String, val defaultMinutes: Long) {
    FOCUS("Focus", 25L),
    BREAK("Break", 5L);

    companion object {
        fun fromName(raw: String?): RoomTimerPhase =
            entries.firstOrNull { it.name == raw } ?: FOCUS
    }
}

enum class RoomActivityType {
    JOIN, FOCUS, BREAK, NUDGE, NOTE;

    companion object {
        fun fromName(raw: String?): RoomActivityType =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Scholar",
    val email: String = "",
    val photoUrl: String? = null,
    val guestMode: Boolean = false,
    val studyStream: String = "A/L Combined Maths, Physics, ICT",
    val dailyGoalHours: Long = 4L,
    val totalFocusMinutes: Long = 0L,
    val streakDays: Long = 1L,
    val selectedTheme: String = "RAINY",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FocusSessionLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "General Study",
    val durationMinutes: Long = 25L,
    val mode: String = TimerMode.FOCUS.name,
    @ServerTimestamp val completedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FlashcardDeck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val cardCount: Long = 0L,
    val masteredCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Flashcard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deckId: String = "",
    val front: String = "",
    val back: String = "",
    val masteryLevel: Long = 0L,
    val reviewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyBlock(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "",
    val dayOfWeek: Long = 1L,
    val startTime: String = "18:00",
    val endTime: String = "19:30",
    val priority: String = StudyPriority.MEDIUM.name,
    val completed: Boolean = false,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyFileItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = StudyFileCategory.PAST_PAPERS.name,
    val folderName: String = "General",
    val mimeType: String = "application/pdf",
    val uriString: String = "",
    val sizeBytes: Long = 0L,
    val starred: Boolean = false,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val name: String = "",
    val subjectGoal: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val timerSyncMode: String = RoomTimerSyncMode.COLLABORATIVE.name,
    val timerRunning: Boolean = false,
    val timerDurationMinutes: Long = 25L,
    val timerRemainingSeconds: Long = 1500L,
    val timerMode: String = RoomTimerPhase.FOCUS.name,
    val timerEndEpochMs: Long? = null,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoomParticipant(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val uid: String = "",
    val displayName: String = "",
    val status: String = ParticipantStatus.FOCUSING.name,
    val currentSubject: String = "",
    val online: Boolean = true,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoomActivity(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val uid: String = "",
    val authorName: String = "",
    val message: String = "",
    val type: String = RoomActivityType.NOTE.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class StudyRoomSnapshot(
    val room: StudyRoom? = null,
    val participants: List<RoomParticipant> = emptyList(),
    val activities: List<RoomActivity> = emptyList(),
    val roomExists: Boolean = room != null,
)

enum class AmbientTrackType(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultVolume: Float,
) {
    GENTLE_RAIN("gentle_rain", "Gentle Rain", "Warm filtered rain & window droplets", 0.65f),
    THUNDERSTORM("thunderstorm", "Soft Thunder", "Distant rolling thunder & steady rain", 0.40f),
    FOREST_BREEZE("forest_breeze", "Forest Breeze", "Rustling night leaves & mountain wind", 0.35f),
    OCEAN_WAVES("ocean_waves", "Ocean Waves", "Slow rhythmic coastal surf swell", 0.45f),
    SOFT_LOFI("soft_lofi", "Lo-Fi Warm Hum", "Warm electric piano chords & tape hum", 0.50f),
    ZEN_CHIME("zen_chime", "Zen Chime", "432 Hz resonant singing bowl", 0.30f),
}

data class SoundTrackState(
    val type: AmbientTrackType,
    val enabled: Boolean = false,
    val volume: Float = type.defaultVolume,
    val usingAsset: Boolean = false,
)

enum class AiTutorLanguage(
    val shortLabel: String,
    val fullLabel: String,
) {
    AUTO("Auto", "Auto (සිංහල / Singlish / EN)"),
    SINHALA("සිංහල", "සිංහල"),
    ENGLISH("English", "English");

    companion object {
        fun fromName(raw: String?): AiTutorLanguage =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

data class AiAttachmentBadge(
    val name: String,
    val mimeType: String,
    val uriString: String = "",
    val isImage: Boolean = mimeType.startsWith("image/", ignoreCase = true),
)

data class AiAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val sourceLabel: String,
    val uriString: String = "",
    val textContent: String? = null,
    val base64Data: String? = null,
    val sizeBytes: Long = 0L,
    val isImage: Boolean = mimeType.startsWith("image/", ignoreCase = true),
)

data class AiChatMessage(
    val id: String,
    val role: String, // "user" or "model"
    val content: String,
    val timestampLabel: String = "",
    val isError: Boolean = false,
    val attachments: List<AiAttachmentBadge> = emptyList(),
)

data class ExamCountdown(
    val title: String = "Final Examination",
    val targetEpochMillis: Long = System.currentTimeMillis() + 45L * 24L * 3600L * 1000L,
)

data class SyllabusTopic(
    val id: String,
    val subject: String,
    val title: String,
    val completed: Boolean = false,
)

data class GeneratedCardDraft(
    val front: String,
    val back: String,
)

data class GeneratedFlashcardDeck(
    val title: String,
    val subject: String,
    val cards: List<GeneratedCardDraft>,
)

data class DailyStudyPoint(
    val dayLabel: String,
    val hours: Float,
    val isToday: Boolean = false,
)

data class SubjectStudySlice(
    val subject: String,
    val minutes: Long,
    val fraction: Float,
)

data class HeatmapDayCell(
    val dateKey: String,
    val shortLabel: String,
    val minutes: Long,
    val level: Int, // 0..4
    val isToday: Boolean = false,
)

data class StudyAnalyticsSummary(
    val todayMinutes: Long = 0L,
    val dailyGoalHours: Long = 4L,
    val weeklyHours: List<DailyStudyPoint> = emptyList(),
    val totalWeeklyMinutes: Long = 0L,
    val subjectBreakdown: List<SubjectStudySlice> = emptyList(),
    val heatmapDays: List<HeatmapDayCell> = emptyList(),
    val currentStreakDays: Long = 1L,
    val longestStreakDays: Long = 1L,
) {
    val dailyGoalProgress: Float
        get() {
            val targetMins = (dailyGoalHours.coerceAtLeast(1L) * 60L).toFloat()
            return (todayMinutes.toFloat() / targetMins).coerceIn(0f, 1f)
        }
}

enum class FlashcardConfidence(
    val label: String,
    val masteryLevel: Long,
    val intervalHint: String,
    val intervalMillis: Long,
) {
    AGAIN("Again", 1L, "Now", 0L),
    HARD("Hard", 2L, "12h", 12L * 3600L * 1000L),
    GOOD("Good", 3L, "1d", 24L * 3600L * 1000L),
    EASY("Easy", 5L, "4d", 4L * 24L * 3600L * 1000L);

    companion object {
        fun fromName(raw: String?): FlashcardConfidence =
            entries.firstOrNull { it.name == raw } ?: GOOD

        fun fromMastery(level: Long): FlashcardConfidence = when {
            level >= 5L -> EASY
            level >= 3L -> GOOD
            level >= 2L -> HARD
            else -> AGAIN
        }
    }
}

data class FlashcardSrsEntry(
    val cardId: String,
    val confidence: FlashcardConfidence = FlashcardConfidence.GOOD,
    val localReviewCount: Long = 0L,
    val lastReviewedAtMs: Long = 0L,
    val nextDueEpochMs: Long = 0L,
)

data class StudyReflection(
    val id: String,
    val subject: String,
    val durationMinutes: Long,
    val note: String,
    val createdAtMs: Long,
)

data class DistractionCheckInState(
    val awaySeconds: Long,
    val activeSubject: String,
    val mode: TimerMode,
    val elapsedMinutes: Int,
)
