package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.models.AmbientTrackType
import com.example.models.SoundTrackState
import com.example.services.CalmAudioService
import com.example.services.CalmSoundPreset
import com.example.services.LocalPreferencesService
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SoundscapeViewModel(
    private val audioEngine: CalmAudioService,
    private val preferences: LocalPreferencesService,
) : ViewModel() {

    val tracks: StateFlow<List<SoundTrackState>> = audioEngine.tracks
    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val isMuted: StateFlow<Boolean> = audioEngine.isMuted
    val masterVolume: StateFlow<Float> = audioEngine.masterVolume
    val visualEnergy: StateFlow<Float> = audioEngine.visualEnergy
    val audioError: StateFlow<String?> = audioEngine.audioError
    val sourceLabel: StateFlow<String> = audioEngine.sourceLabel

    init {
        viewModelScope.launch {
            val saved = preferences.trackVolumesFlow.first()
            audioEngine.applySavedVolumes(saved)
        }
    }

    fun toggleMaster() {
        audioEngine.toggleMasterPlayback()
    }

    fun toggleMute() {
        audioEngine.toggleMute()
    }

    fun retryPlayback() {
        audioEngine.retryPlayback()
    }

    fun clearError() {
        audioEngine.clearError()
    }

    fun applyPreset(preset: CalmSoundPreset) {
        audioEngine.applyPreset(preset)
        viewModelScope.launch {
            preset.channels.forEach { (type, vol) ->
                preferences.saveTrackVolume(type, vol)
            }
        }
    }

    fun setTrackEnabled(type: AmbientTrackType, enabled: Boolean) {
        audioEngine.setTrackEnabled(type, enabled)
    }

    fun setTrackVolume(type: AmbientTrackType, volume: Float) {
        audioEngine.setTrackVolume(type, volume)
        viewModelScope.launch {
            preferences.saveTrackVolume(type, volume)
        }
    }

    fun setMasterVolume(volume: Float) {
        audioEngine.setMasterVolume(volume)
    }
}
