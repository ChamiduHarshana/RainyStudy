package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.models.DailyStudyPoint
import com.example.models.ExamCountdown
import com.example.models.Flashcard
import com.example.models.FlashcardDeck
import com.example.models.FocusSessionLog
import com.example.models.GeneratedCardDraft
import com.example.models.HeatmapDayCell
import com.example.models.StudyAnalyticsSummary
import com.example.models.StudyBlock
import com.example.models.StudyFileCategory
import com.example.models.StudyFileItem
import com.example.models.StudyPriority
import com.example.models.SubjectStudySlice
import com.example.models.SyllabusTopic
import com.example.models.TimerMode
import com.example.models.UiState
import com.example.models.UserProfile
import com.example.services.AmbientAudioEngine
import com.example.services.BackupService
import com.example.services.LocalInsightsStore
import com.example.services.LocalPreferencesService
import com.example.services.StudyRepository
import com.example.ui.components.CelestialBodyMode
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereConfiguration
import com.example.ui.theme.AtmosphereIntensity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PomodoroTimerState(
    val mode: TimerMode = TimerMode.FOCUS,
    val totalSeconds: Int = TimerMode.FOCUS.defaultMinutes * 60,
    val remainingSeconds: Int = TimerMode.FOCUS.defaultMinutes * 60,
    val isRunning: Boolean = false,
    val activeSubject: String = "Combined Maths",
    val distractionFree: Boolean = false,
    val completedBannerMessage: String? = null,
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            1f - (remainingSeconds.toFloat() / totalSeconds.toFloat())
        } else 0f
}

class RainyFocusViewModel(
    private val repository: StudyRepository,
    private val preferences: LocalPreferencesService,
    private val insightsStore: LocalInsightsStore,
    private val audioEngine: AmbientAudioEngine,
    private val currentUserId: String,
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _timerState = MutableStateFlow(PomodoroTimerState())
    val timerState: StateFlow<PomodoroTimerState> = _timerState.asStateFlow()

    private var timerJob: Job? = null

    val localTheme: StateFlow<AppThemeOption> = preferences.selectedThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppThemeOption.RAINY)

    val atmosphereConfig: StateFlow<AtmosphereConfiguration> = preferences.atmosphereConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AtmosphereConfiguration())

    val keepScreenAwake: StateFlow<Boolean> = preferences.keepScreenAwakeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

    val celestialBodyMode: StateFlow<CelestialBodyMode> = preferences.celestialBodyModeFlow
        .map { CelestialBodyMode.fromId(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CelestialBodyMode.SUN)

    val examCountdown: StateFlow<ExamCountdown> = insightsStore.examCountdownFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), insightsStore.currentCountdown())

    val syllabusTopics: StateFlow<List<SyllabusTopic>> = insightsStore.syllabusTopicsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), insightsStore.currentTopics())

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .toUiState("Failed to load profile")

    val focusLogs: StateFlow<UiState<List<FocusSessionLog>>> = repository.observeFocusLogs(currentUserId)
        .toUiState("Failed to load focus history")

    val decks: StateFlow<UiState<List<FlashcardDeck>>> = repository.observeDecks(currentUserId)
        .toUiState("Failed to load flashcard decks")

    val flashcards: StateFlow<UiState<List<Flashcard>>> = repository.observeFlashcards(currentUserId)
        .toUiState("Failed to load flashcards")

    val studyBlocks: StateFlow<UiState<List<StudyBlock>>> = repository.observeStudyBlocks(currentUserId)
        .toUiState("Failed to load study schedule")

    val studyFiles: StateFlow<UiState<List<StudyFileItem>>> = repository.observeStudyFiles(currentUserId)
        .toUiState("Failed to load study files")

    val analyticsSummary: StateFlow<StudyAnalyticsSummary> = combine(
        focusLogs,
        userProfile,
        insightsStore.longestStreakFlow,
    ) { logsState, profileState, storedLongest ->
        val logs = (logsState as? UiState.Success)?.data.orEmpty()
        val profile = (profileState as? UiState.Success)?.data
        computeAnalytics(logs, profile, storedLongest)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StudyAnalyticsSummary())

    init {
        viewModelScope.launch {
            val savedTheme = preferences.selectedThemeFlow.first()
            repository.ensureUserProfile(savedTheme)
            val savedSubject = preferences.activeSubjectFlow.first()
            _timerState.update { it.copy(activeSubject = savedSubject) }
        }
        viewModelScope.launch {
            analyticsSummary.collect { summary ->
                insightsStore.updateLongestStreakIfHigher(summary.currentStreakDays)
            }
        }
    }

    private fun <T> Flow<T>.toUiState(errorFallback: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, errorFallback, root)
                emit(UiState.Error(root.message ?: errorFallback))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun selectTheme(theme: AppThemeOption) {
        viewModelScope.launch {
            preferences.saveTheme(theme, resetMix = true)
            repository.updateUserTheme(theme)
        }
    }

    fun toggleMixTheme(theme: AppThemeOption) {
        viewModelScope.launch {
            val current = atmosphereConfig.value
            val currentActive = current.normalizedActiveThemes
            var newPrimary = current.primaryTheme
            val newActive = if (theme in currentActive) {
                if (currentActive.size <= 1) {
                    currentActive
                } else {
                    val remaining = currentActive.filterNot { it == theme }
                    if (theme == current.primaryTheme) {
                        newPrimary = remaining.first()
                    }
                    remaining
                }
            } else {
                val trimmed = if (currentActive.size >= 4) {
                    listOf(current.primaryTheme) + currentActive.drop(2)
                } else {
                    currentActive
                }
                trimmed + theme
            }
            preferences.saveAtmosphereMix(newPrimary, newActive)
            if (newPrimary != current.primaryTheme) {
                repository.updateUserTheme(newPrimary)
            }
        }
    }

    fun setPrimaryAtmosphere(theme: AppThemeOption) {
        viewModelScope.launch {
            val current = atmosphereConfig.value
            val newActive = (listOf(theme) + current.normalizedActiveThemes.filterNot { it == theme }).take(4)
            preferences.saveAtmosphereMix(theme, newActive)
            repository.updateUserTheme(theme)
        }
    }

    fun clearAtmosphereMix() {
        viewModelScope.launch {
            val primary = atmosphereConfig.value.primaryTheme
            preferences.saveAtmosphereMix(primary, listOf(primary))
        }
    }

    fun setAtmosphereIntensity(intensity: AtmosphereIntensity) {
        viewModelScope.launch {
            preferences.saveAtmosphereIntensity(intensity)
        }
    }

    fun updateProfile(displayName: String, studyStream: String, dailyGoalHours: Long, theme: AppThemeOption) {
        viewModelScope.launch {
            preferences.saveTheme(theme, resetMix = false)
            val res = repository.updateProfile(displayName, studyStream, dailyGoalHours, theme)
            _actionMessage.value = if (res.isSuccess) "Profile updated" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateDailyGoalHours(hours: Long) {
        val current = (userProfile.value as? UiState.Success)?.data
        val name = current?.displayName ?: "Rainy Scholar"
        val stream = current?.studyStream ?: "A/L Combined Maths, Physics, ICT"
        val theme = current?.selectedTheme?.let { AppThemeOption.fromId(it) } ?: localTheme.value
        updateProfile(name, stream, hours.coerceIn(1L, 24L), theme)
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        viewModelScope.launch {
            preferences.saveKeepScreenAwake(enabled)
        }
    }

    fun setCelestialBodyMode(mode: CelestialBodyMode) {
        viewModelScope.launch {
            preferences.saveCelestialBodyMode(mode.id)
        }
    }

    fun toggleCelestialBodyMode() {
        val next = if (celestialBodyMode.value == CelestialBodyMode.SUN) {
            CelestialBodyMode.MOON
        } else {
            CelestialBodyMode.SUN
        }
        setCelestialBodyMode(next)
    }

    // --- Exam Countdown & Syllabus Checklist ---

    fun saveExamCountdown(title: String, targetEpochMillis: Long) {
        viewModelScope.launch {
            insightsStore.saveExamCountdown(title, targetEpochMillis)
            _actionMessage.value = "Exam countdown updated"
        }
    }

    fun addSyllabusTopic(subject: String, title: String) {
        viewModelScope.launch {
            insightsStore.addSyllabusTopic(subject, title)
        }
    }

    fun toggleSyllabusTopic(topicId: String) {
        viewModelScope.launch {
            insightsStore.toggleSyllabusTopic(topicId)
        }
    }

    fun deleteSyllabusTopic(topicId: String) {
        viewModelScope.launch {
            insightsStore.deleteSyllabusTopic(topicId)
        }
    }

    // --- Pomodoro Timer Controls ---

    fun selectTimerMode(mode: TimerMode, customMinutes: Int? = null) {
        timerJob?.cancel()
        val minutes = (customMinutes ?: mode.defaultMinutes).coerceIn(1, 180)
        val seconds = minutes * 60
        _timerState.update {
            it.copy(
                mode = mode,
                totalSeconds = seconds,
                remainingSeconds = seconds,
                isRunning = false,
                completedBannerMessage = null,
            )
        }
    }

    fun setActiveSubject(subject: String) {
        val clean = subject.trim().take(60).ifBlank { "General Study" }
        _timerState.update { it.copy(activeSubject = clean) }
        viewModelScope.launch {
            preferences.saveActiveSubject(clean)
        }
    }

    fun toggleDistractionFree(enabled: Boolean) {
        _timerState.update { it.copy(distractionFree = enabled) }
    }

    fun dismissCompletedBanner() {
        _timerState.update { it.copy(completedBannerMessage = null) }
    }

    fun startOrResumeTimer() {
        if (_timerState.value.isRunning) return
        if (_timerState.value.remainingSeconds <= 0) {
            resetTimer()
        }
        _timerState.update { it.copy(isRunning = true, completedBannerMessage = null) }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _timerState.value.isRunning && _timerState.value.remainingSeconds > 0) {
                delay(1000L)
                val current = _timerState.value
                if (!current.isRunning) break
                val next = current.remainingSeconds - 1
                if (next <= 0) {
                    onTimerCompleted(current)
                    break
                } else {
                    _timerState.update { it.copy(remainingSeconds = next) }
                }
            }
        }
    }

    fun pauseTimer() {
        timerJob?.cancel()
        _timerState.update { it.copy(isRunning = false) }
    }

    fun resetTimer() {
        timerJob?.cancel()
        val total = _timerState.value.totalSeconds
        _timerState.update {
            it.copy(
                remainingSeconds = total,
                isRunning = false,
                completedBannerMessage = null,
            )
        }
    }

    fun skipToNextPhase() {
        timerJob?.cancel()
        val nextMode = when (_timerState.value.mode) {
            TimerMode.FOCUS, TimerMode.DEEP_FOCUS, TimerMode.CUSTOM -> TimerMode.SHORT_BREAK
            TimerMode.SHORT_BREAK, TimerMode.LONG_BREAK -> TimerMode.FOCUS
        }
        selectTimerMode(nextMode)
    }

    private fun onTimerCompleted(finished: PomodoroTimerState) {
        audioEngine.playCompletionChime()
        val minutes = (finished.totalSeconds / 60).coerceAtLeast(1).toLong()
        val nextBanner = if (finished.mode.isBreak) {
            "Break complete — ready for another calm focus block."
        } else {
            "Completed $minutes min of ${finished.activeSubject}!"
        }
        _timerState.update {
            it.copy(
                remainingSeconds = 0,
                isRunning = false,
                completedBannerMessage = nextBanner,
            )
        }
        viewModelScope.launch {
            repository.recordFocusSession(
                subject = finished.activeSubject,
                durationMinutes = minutes,
                mode = finished.mode,
            )
        }
    }

    // --- Flashcards ---

    fun createDeck(title: String, subject: String) {
        viewModelScope.launch {
            val res = repository.createDeck(title, subject)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to create deck"
            }
        }
    }

    fun saveGeneratedDeck(title: String, subject: String, cards: List<GeneratedCardDraft>, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveGeneratedDeck(title, subject, cards)
            res.onSuccess { deckId ->
                _actionMessage.value = "Saved AI deck \"$title\" (${cards.size} cards)"
                onSaved(deckId)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save AI deck"
            }
        }
    }

    fun updateDeck(deckId: String, title: String, subject: String) {
        viewModelScope.launch {
            val res = repository.updateDeck(deckId, title, subject)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update deck"
            }
        }
    }

    fun deleteDeck(deckId: String) {
        viewModelScope.launch {
            val cardsInDeck = (flashcards.value as? UiState.Success)?.data
                ?.filter { it.deckId == deckId }
                ?.map { it.id }
                .orEmpty()
            val res = repository.deleteDeck(deckId, cardsInDeck)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete deck"
            }
        }
    }

    fun addFlashcard(deckId: String, front: String, back: String) {
        viewModelScope.launch {
            val res = repository.addFlashcard(deckId, front, back)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to add card"
            }
        }
    }

    fun updateFlashcard(cardId: String, front: String, back: String) {
        viewModelScope.launch {
            val res = repository.updateFlashcard(cardId, front, back)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update card"
            }
        }
    }

    fun deleteFlashcard(card: Flashcard) {
        viewModelScope.launch {
            val res = repository.deleteFlashcard(card)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to delete card"
            }
        }
    }

    fun rateFlashcard(card: Flashcard, newMastery: Long) {
        viewModelScope.launch {
            val allCards = (flashcards.value as? UiState.Success)?.data.orEmpty()
            val masteredCount = allCards
                .filter { it.deckId == card.deckId }
                .count { item ->
                    val level = if (item.id == card.id) newMastery else item.masteryLevel
                    level >= 3L
                }.toLong()
            val res = repository.rateFlashcard(card, newMastery, masteredCount)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save rating"
            }
        }
    }

    // --- Timetable ---

    fun saveStudyBlock(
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
        viewModelScope.launch {
            val res = repository.saveStudyBlock(
                existingId, title, subject, dayOfWeek, startTime, endTime, priority, completed, notes
            )
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save study block"
            }
        }
    }

    fun toggleStudyBlock(block: StudyBlock) {
        viewModelScope.launch {
            repository.toggleStudyBlockCompleted(block.id, !block.completed)
        }
    }

    fun deleteStudyBlock(blockId: String) {
        viewModelScope.launch {
            repository.deleteStudyBlock(blockId)
        }
    }

    // --- Study Files ---

    fun addStudyFile(
        name: String,
        category: StudyFileCategory,
        folderName: String,
        mimeType: String,
        uriString: String,
        sizeBytes: Long,
        notes: String?,
    ) {
        viewModelScope.launch {
            val res = repository.addStudyFile(name, category, folderName, mimeType, uriString, sizeBytes, notes)
            _actionMessage.value = if (res.isSuccess) "Saved \"$name\"" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun updateStudyFile(
        fileId: String,
        name: String,
        category: StudyFileCategory,
        folderName: String,
        starred: Boolean,
        notes: String?,
    ) {
        viewModelScope.launch {
            val res = repository.updateStudyFile(fileId, name, category, folderName, starred, notes)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to update file"
            }
        }
    }

    fun toggleFileStar(file: StudyFileItem) {
        viewModelScope.launch {
            repository.updateStudyFile(
                fileId = file.id,
                name = file.name,
                category = StudyFileCategory.fromName(file.category),
                folderName = file.folderName,
                starred = !file.starred,
                notes = file.notes,
            )
        }
    }

    fun deleteStudyFile(fileId: String) {
        viewModelScope.launch {
            repository.deleteStudyFile(fileId)
        }
    }

    // --- Local Backup Export & Import ---

    fun buildBackupJson(selectedTheme: AppThemeOption): String {
        return BackupService.buildBackupJson(
            profile = (userProfile.value as? UiState.Success)?.data,
            activeSubject = _timerState.value.activeSubject,
            selectedTheme = selectedTheme,
            keepScreenAwake = keepScreenAwake.value,
            longestStreakDays = analyticsSummary.value.longestStreakDays,
            examCountdown = examCountdown.value,
            syllabusTopics = syllabusTopics.value,
            focusLogs = (focusLogs.value as? UiState.Success)?.data.orEmpty(),
            decks = (decks.value as? UiState.Success)?.data.orEmpty(),
            flashcards = (flashcards.value as? UiState.Success)?.data.orEmpty(),
            studyBlocks = (studyBlocks.value as? UiState.Success)?.data.orEmpty(),
            studyFiles = (studyFiles.value as? UiState.Success)?.data.orEmpty(),
        )
    }

    fun restoreFromBackupJson(rawJson: String) {
        viewModelScope.launch {
            val parsed = BackupService.parseBackupJson(rawJson)
            if (parsed.isFailure) {
                _actionMessage.value = parsed.exceptionOrNull()?.localizedMessage ?: "Invalid backup file."
                return@launch
            }
            val backup = parsed.getOrThrow()
            val themeOpt = AppThemeOption.fromId(backup.selectedTheme)
            preferences.saveTheme(themeOpt)
            preferences.saveActiveSubject(backup.activeSubject)
            preferences.saveKeepScreenAwake(backup.keepScreenAwake)
            _timerState.update { it.copy(activeSubject = backup.activeSubject) }
            insightsStore.replaceFromBackup(
                countdown = backup.examCountdown,
                topics = backup.syllabusTopics,
                longestStreak = maxOf(backup.longestStreakDays, backup.streakDays),
            )
            val res = repository.restoreBackupData(backup)
            _actionMessage.value = if (res.isSuccess) {
                "Restored ${backup.decks.size} decks, ${backup.studyBlocks.size} schedule blocks & ${backup.syllabusTopics.size} syllabus chapters."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to restore backup."
            }
        }
    }

    fun notifyBackupMessage(msg: String) {
        _actionMessage.value = msg
    }

    private fun computeAnalytics(
        logs: List<FocusSessionLog>,
        profile: UserProfile?,
        storedLongest: Long,
    ): StudyAnalyticsSummary {
        val studyLogs = logs.filter { !TimerMode.fromName(it.mode).isBreak }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortFmt = SimpleDateFormat("EEE", Locale.getDefault())

        val cal = Calendar.getInstance()
        val todayKey = dayFmt.format(cal.time)

        val minutesByDayKey = mutableMapOf<String, Long>()
        val minutesBySubject = mutableMapOf<String, Long>()

        studyLogs.forEach { log ->
            val tsMillis = (log.completedAt?.seconds ?: (System.currentTimeMillis() / 1000L)) * 1000L
            cal.timeInMillis = tsMillis
            val key = dayFmt.format(cal.time)
            minutesByDayKey[key] = (minutesByDayKey[key] ?: 0L) + log.durationMinutes
            val subj = log.subject.ifBlank { "General Study" }
            minutesBySubject[subj] = (minutesBySubject[subj] ?: 0L) + log.durationMinutes
        }

        val todayMinutes = minutesByDayKey[todayKey] ?: 0L
        val weeklyPoints = mutableListOf<DailyStudyPoint>()
        var weeklyMinutes = 0L

        for (offset in 6 downTo 0) {
            val dayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = dayFmt.format(dayCal.time)
            val mins = minutesByDayKey[key] ?: 0L
            weeklyMinutes += mins
            val label = if (offset == 0) "Today" else shortFmt.format(dayCal.time)
            weeklyPoints.add(DailyStudyPoint(dayLabel = label, hours = mins / 60f, isToday = offset == 0))
        }

        val totalSubjMins = minutesBySubject.values.sum().coerceAtLeast(1L)
        val breakdown = minutesBySubject.entries
            .sortedByDescending { it.value }
            .take(6)
            .map { (subj, mins) ->
                SubjectStudySlice(
                    subject = subj,
                    minutes = mins,
                    fraction = (mins.toFloat() / totalSubjMins.toFloat()).coerceIn(0f, 1f),
                )
            }

        // 28-day consistency heatmap (4 weeks x 7 days)
        val heatmapCells = mutableListOf<HeatmapDayCell>()
        for (offset in 27 downTo 0) {
            val dayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = dayFmt.format(dayCal.time)
            val mins = minutesByDayKey[key] ?: 0L
            val level = when {
                mins <= 0L -> 0
                mins <= 25L -> 1
                mins <= 60L -> 2
                mins <= 120L -> 3
                else -> 4
            }
            heatmapCells.add(
                HeatmapDayCell(
                    dateKey = key,
                    shortLabel = shortFmt.format(dayCal.time),
                    minutes = mins,
                    level = level,
                    isToday = offset == 0,
                )
            )
        }

        // Streak calculation from completed study days
        var streak = 0L
        val cursor = Calendar.getInstance()
        if ((minutesByDayKey[dayFmt.format(cursor.time)] ?: 0L) == 0L) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        while ((minutesByDayKey[dayFmt.format(cursor.time)] ?: 0L) > 0L) {
            streak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        val effectiveStreak = maxOf(streak, profile?.streakDays ?: 1L)
        val longest = maxOf(storedLongest, effectiveStreak)

        return StudyAnalyticsSummary(
            todayMinutes = todayMinutes,
            dailyGoalHours = profile?.dailyGoalHours ?: 4L,
            weeklyHours = weeklyPoints,
            totalWeeklyMinutes = weeklyMinutes,
            subjectBreakdown = breakdown,
            heatmapDays = heatmapCells,
            currentStreakDays = effectiveStreak,
            longestStreakDays = longest,
        )
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }

    private companion object {
        const val TAG = "RainyFocusVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
