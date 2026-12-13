package com.example.services

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import com.example.models.AmbientTrackType
import com.example.models.SoundTrackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class CalmSoundPreset(
    val id: String,
    val label: String,
    val channels: Map<AmbientTrackType, Float>,
) {
    RAINY_STUDY(
        id = "rainy_study",
        label = "Rainy Study",
        channels = mapOf(
            AmbientTrackType.GENTLE_RAIN to 0.68f,
            AmbientTrackType.SOFT_LOFI to 0.38f,
        ),
    ),
    MIDNIGHT_STORM(
        id = "midnight_storm",
        label = "Soft Storm",
        channels = mapOf(
            AmbientTrackType.GENTLE_RAIN to 0.58f,
            AmbientTrackType.THUNDERSTORM to 0.48f,
            AmbientTrackType.FOREST_BREEZE to 0.25f,
        ),
    ),
    FOREST_ZEN(
        id = "forest_zen",
        label = "Forest Zen",
        channels = mapOf(
            AmbientTrackType.FOREST_BREEZE to 0.55f,
            AmbientTrackType.ZEN_CHIME to 0.42f,
        ),
    ),
    OCEAN_LOFI(
        id = "ocean_lofi",
        label = "Ocean Lo-Fi",
        channels = mapOf(
            AmbientTrackType.OCEAN_WAVES to 0.55f,
            AmbientTrackType.SOFT_LOFI to 0.48f,
        ),
    ),
}

/**
 * Resilient Calm Audio & Soundscape engine (`CalmAudioService`).
 *
 * - Checks optional bundled local assets (`assets/audio/<track_id>.(mp3|ogg|wav)`) and plays them
 *   via MediaPlayer with smooth fades when present.
 * - Seamlessly falls back to a built-in real-time procedural PCM synthesizer (filtered pink/brown
 *   rain noise, distant thunder swell, breeze LFO, ocean surf, click-free Lo-Fi warm chords,
 *   and 432 Hz singing bowl chimes) so audio works reliably offline even with zero audio files.
 * - Supports smooth master and per-channel fade-in/fade-out, mute toggle, live energy telemetry,
 *   and clear recoverable error reporting.
 */
class CalmAudioService(
    context: Context? = null,
) {
    private val appContext = context?.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private val assetPlayers = mutableMapOf<AmbientTrackType, MediaPlayer>()
    private val assetFadeGains = FloatArray(AmbientTrackType.entries.size)

    private val _tracks = MutableStateFlow(
        AmbientTrackType.entries.map {
            SoundTrackState(
                type = it,
                enabled = it == AmbientTrackType.GENTLE_RAIN,
                volume = it.defaultVolume,
                usingAsset = false,
            )
        }
    )
    val tracks: StateFlow<List<SoundTrackState>> = _tracks.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _masterVolume = MutableStateFlow(0.82f)
    val masterVolume: StateFlow<Float> = _masterVolume.asStateFlow()

    private val _visualEnergy = MutableStateFlow(0f)
    val visualEnergy: StateFlow<Float> = _visualEnergy.asStateFlow()

    private val _audioError = MutableStateFlow<String?>(null)
    val audioError: StateFlow<String?> = _audioError.asStateFlow()

    private val _sourceLabel = MutableStateFlow("Built-in Calm Synth")
    val sourceLabel: StateFlow<String> = _sourceLabel.asStateFlow()

    @Volatile
    private var targetMasterGain = 0f

    @Volatile
    private var currentMasterGain = 0f

    fun clearError() {
        _audioError.value = null
    }

    fun toggleMasterPlayback() {
        if (_isPlaying.value) {
            pauseAll()
        } else {
            if (_tracks.value.none { it.enabled }) {
                setTrackEnabled(AmbientTrackType.GENTLE_RAIN, true)
            }
            if (_isMuted.value) {
                _isMuted.value = false
            }
            startPlayback()
        }
    }

    fun toggleMute() {
        val nextMuted = !_isMuted.value
        _isMuted.value = nextMuted
        targetMasterGain = if (_isPlaying.value && !nextMuted) _masterVolume.value else 0f
    }

    fun retryPlayback() {
        _audioError.value = null
        startPlayback()
    }

    fun applyPreset(preset: CalmSoundPreset) {
        _tracks.update { list ->
            list.map { item ->
                val vol = preset.channels[item.type]
                if (vol != null) {
                    item.copy(enabled = true, volume = vol.coerceIn(0f, 1f))
                } else {
                    item.copy(enabled = false)
                }
            }
        }
        if (_isMuted.value) {
            _isMuted.value = false
        }
        if (!_isPlaying.value) {
            startPlayback()
        } else {
            syncAssetPlayers()
        }
    }

    fun startPlayback() {
        _audioError.value = null
        _isPlaying.value = true
        targetMasterGain = if (_isMuted.value) 0f else _masterVolume.value
        syncAssetPlayers()

        if (playbackJob?.isActive == true) return

        playbackJob = scope.launch {
            val synthStart = createBestAudioTrack()
            if (synthStart == null) {
                Log.w(TAG, "Unable to initialize AudioTrack on this device")
                if (assetPlayers.isEmpty()) {
                    _isPlaying.value = false
                    targetMasterGain = 0f
                    currentMasterGain = 0f
                    _visualEnergy.value = 0f
                    _audioError.value = "Audio output is busy or unavailable on this device. Tap Retry."
                }
                return@launch
            }

            val (track, sampleRate) = synthStart
            audioTrack = track
            val played = runCatching { track.play() }.isSuccess
            if (!played) {
                runCatching { track.release() }
                audioTrack = null
                _isPlaying.value = false
                targetMasterGain = 0f
                currentMasterGain = 0f
                _audioError.value = "Couldn't start audio stream. Tap Retry to resume."
                return@launch
            }

            val bufferSamples = 2048
            val pcm = ShortArray(bufferSamples)
            val random = Random(System.currentTimeMillis())

            // Per-channel smoothed gains for click-free fade-in/out when toggling channels
            val channelCount = AmbientTrackType.entries.size
            val channelGains = FloatArray(channelCount)

            // Rich multi-stage DSP filter state variables
            var pinkB0 = 0f
            var pinkB1 = 0f
            var pinkB2 = 0f
            var rainBrown = 0f
            var dropletEnv = 0f
            var dropletPhase = 0f
            var dropletFreq = 1100f

            var thunderLp = 0f
            var thunderRumble = 0f
            var thunderEnvelope = 0f

            var forestLp = 0f
            var forestHp = 0f
            var oceanLp = 0f
            var oceanWarm = 0f
            var sampleClock = 0L

            // Warm Lo-Fi chord progression (Cmaj9 -> Am9 -> Fmaj9 -> G6)
            val chords = arrayOf(
                floatArrayOf(261.63f, 329.63f, 392.00f, 493.88f),
                floatArrayOf(220.00f, 261.63f, 329.63f, 392.00f),
                floatArrayOf(174.61f, 220.00f, 261.63f, 329.63f),
                floatArrayOf(196.00f, 246.94f, 293.66f, 329.63f),
            )

            val masterStep = 14f / sampleRate.toFloat() // ~200ms smooth master fade
            val channelStep = 22f / sampleRate.toFloat() // ~120ms smooth channel crossfade

            try {
                while (isActive && (_isPlaying.value || currentMasterGain > 0.002f)) {
                    val snapshot = _tracks.value
                    val targets = FloatArray(channelCount)
                    snapshot.forEach { state ->
                        val activeForSynth = state.enabled && !state.usingAsset
                        targets[state.type.ordinal] = if (activeForSynth) state.volume else 0f
                    }

                    var energyAccum = 0f

                    for (i in 0 until bufferSamples) {
                        currentMasterGain += (targetMasterGain - currentMasterGain) * masterStep
                        for (c in 0 until channelCount) {
                            channelGains[c] += (targets[c] - channelGains[c]) * channelStep
                        }

                        val rainVol = channelGains[AmbientTrackType.GENTLE_RAIN.ordinal]
                        val thunderVol = channelGains[AmbientTrackType.THUNDERSTORM.ordinal]
                        val forestVol = channelGains[AmbientTrackType.FOREST_BREEZE.ordinal]
                        val oceanVol = channelGains[AmbientTrackType.OCEAN_WAVES.ordinal]
                        val lofiVol = channelGains[AmbientTrackType.SOFT_LOFI.ordinal]
                        val zenVol = channelGains[AmbientTrackType.ZEN_CHIME.ordinal]

                        val white = random.nextFloat() * 2f - 1f
                        // 3-pole pink noise approximation for natural acoustic warmth
                        pinkB0 = 0.997f * pinkB0 + white * 0.029f
                        pinkB1 = 0.985f * pinkB1 + white * 0.032f
                        pinkB2 = 0.950f * pinkB2 + white * 0.048f
                        val pink = (pinkB0 + pinkB1 + pinkB2 + white * 0.09f) * 1.45f

                        val tSec = sampleClock.toDouble() / sampleRate.toDouble()
                        var mix = 0f

                        if (rainVol > 0.003f) {
                            rainBrown = rainBrown * 0.92f + pink * 0.08f
                            if (dropletEnv < 0.01f && random.nextFloat() < 0.00018f) {
                                dropletEnv = 0.25f + random.nextFloat() * 0.35f
                                dropletFreq = 820f + random.nextFloat() * 750f
                                dropletPhase = 0f
                            }
                            var droplet = 0f
                            if (dropletEnv > 0.002f) {
                                dropletPhase += (2.0 * PI * dropletFreq / sampleRate).toFloat()
                                droplet = sin(dropletPhase) * dropletEnv * 0.16f
                                dropletEnv *= 0.9965f
                            }
                            mix += (rainBrown * 0.42f + pink * 0.22f + droplet) * rainVol
                        }

                        if (thunderVol > 0.003f) {
                            thunderLp = thunderLp * 0.90f + pink * 0.10f
                            if (random.nextFloat() < 0.000011f && thunderEnvelope < 0.04f) {
                                thunderEnvelope = 0.95f
                            }
                            thunderEnvelope *= 0.99996f
                            thunderRumble = thunderRumble * 0.994f + white * 0.06f
                            val subSwirl = sin(2.0 * PI * 54.0 * tSec).toFloat() * 0.12f * thunderEnvelope
                            val roll = (thunderRumble * 2.6f + subSwirl) * thunderEnvelope
                            mix += (thunderLp * 0.34f + roll) * thunderVol
                        }

                        if (forestVol > 0.003f) {
                            val breezeSlow = 0.55f + 0.45f * sin(2.0 * PI * 0.11 * tSec).toFloat()
                            val breezeGust = 0.75f + 0.25f * sin(2.0 * PI * 0.043 * tSec + 1.2).toFloat()
                            forestLp = forestLp * 0.89f + pink * 0.11f
                            forestHp = forestLp - (forestHp * 0.96f + forestLp * 0.04f)
                            val canopy = (forestLp * 0.65f + forestHp * 0.35f) * breezeSlow * breezeGust
                            mix += canopy * 0.44f * forestVol
                        }

                        if (oceanVol > 0.003f) {
                            val swellPhase = ((sin(2.0 * PI * 0.105 * tSec) + 1.0) * 0.5).pow(1.6).toFloat()
                            val swell = 0.22f + 0.78f * swellPhase
                            oceanLp = oceanLp * 0.91f + pink * 0.09f
                            oceanWarm = oceanWarm * 0.985f + oceanLp * 0.015f
                            mix += (oceanLp * 0.48f + oceanWarm * 0.55f) * swell * 0.52f * oceanVol
                        }

                        if (lofiVol > 0.003f) {
                            val chordLenSec = 4.5
                            val chordIdx = ((tSec / chordLenSec).toInt()) % chords.size
                            val chordProgress = (tSec % chordLenSec) / chordLenSec
                            // Raised cosine window ensures zero clicks at chord transitions
                            val chordEnv = (0.5 - 0.5 * cos(2.0 * PI * chordProgress)).toFloat()
                            var chordSample = 0f
                            for (freq in chords[chordIdx]) {
                                chordSample += sin(2.0 * PI * freq * tSec).toFloat() * 0.20f
                                chordSample += sin(2.0 * PI * (freq * 2.0) * tSec).toFloat() * 0.03f
                            }
                            val warmTapeHum = sin(2.0 * PI * 65.41 * tSec).toFloat() * 0.08f
                            mix += ((chordSample * chordEnv * 0.36f) + warmTapeHum) * lofiVol
                        }

                        if (zenVol > 0.003f) {
                            val bowlCycle = tSec % 8.0
                            val attack = (bowlCycle * 18.0).coerceIn(0.0, 1.0)
                            val bowlEnv = (exp(-bowlCycle * 0.52) * attack).toFloat()
                            val fundamental = sin(2.0 * PI * 216.0 * tSec).toFloat() * 0.52f
                            val harmonic1 = sin(2.0 * PI * 432.0 * tSec).toFloat() * 0.32f
                            val harmonic2 = sin(2.0 * PI * 648.0 * tSec).toFloat() * 0.12f
                            val shimmer = sin(2.0 * PI * 864.0 * tSec).toFloat() * 0.04f
                            mix += (fundamental + harmonic1 + harmonic2 + shimmer) * bowlEnv * 0.40f * zenVol
                        }

                        // Soft limiter with tanh prevents clipping across all 6 channels
                        val out = tanh((mix * currentMasterGain * 1.15f).toDouble()).toFloat().coerceIn(-0.95f, 0.95f)
                        energyAccum += abs(out)
                        pcm[i] = (out * 32767f).toInt().toShort()
                        sampleClock++
                    }

                    // Combine synthesized PCM energy with active asset gain energy
                    val assetEnergy = snapshot
                        .filter { it.enabled && it.usingAsset }
                        .sumOf { (it.volume * currentMasterGain).toDouble() }
                        .toFloat() * 0.35f
                    _visualEnergy.value = ((energyAccum / bufferSamples * 4.2f) + assetEnergy).coerceIn(0f, 1f)

                    val written = runCatching { track.write(pcm, 0, pcm.size) }.getOrElse { -1 }
                    if (written < 0) {
                        Log.w(TAG, "AudioTrack write error ($written); stopping gracefully")
                        _audioError.value = "Audio stream was interrupted. Tap Retry to resume."
                        _isPlaying.value = false
                        targetMasterGain = 0f
                        break
                    }
                    stepAssetFades()
                }
            } finally {
                _visualEnergy.value = 0f
                pauseAllAssetPlayers()
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }
    }

    private fun createBestAudioTrack(): Pair<AudioTrack, Int>? {
        for (rate in intArrayOf(44100, 22050)) {
            val minBuf = AudioTrack.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val candidate = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf.coerceAtLeast(4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (candidate != null && candidate.state == AudioTrack.STATE_INITIALIZED) {
                return candidate to rate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    private fun syncAssetPlayers() {
        val ctx = appContext ?: return
        var anyAsset = false
        _tracks.update { list ->
            list.map { state ->
                if (!state.enabled || !_isPlaying.value) {
                    assetPlayers.remove(state.type)?.let { player ->
                        runCatching {
                            if (player.isPlaying) player.pause()
                            player.release()
                        }
                    }
                    state.copy(usingAsset = false)
                } else {
                    val existing = assetPlayers[state.type]
                    if (existing != null) {
                        anyAsset = true
                        state.copy(usingAsset = true)
                    } else {
                        val loaded = tryCreateAssetPlayer(ctx, state.type)
                        if (loaded != null) {
                            assetPlayers[state.type] = loaded
                            assetFadeGains[state.type.ordinal] = 0f
                            loaded.setVolume(0f, 0f)
                            runCatching { loaded.start() }
                            anyAsset = true
                            state.copy(usingAsset = true)
                        } else {
                            state.copy(usingAsset = false)
                        }
                    }
                }
            }
        }
        _sourceLabel.value = if (anyAsset) "Hybrid Asset + Synth" else "Built-in Calm Synth"
    }

    private fun stepAssetFades() {
        if (assetPlayers.isEmpty()) return
        val snapshot = _tracks.value
        val master = if (_isPlaying.value && !_isMuted.value) _masterVolume.value else 0f
        snapshot.forEach { state ->
            val player = assetPlayers[state.type] ?: return@forEach
            val idx = state.type.ordinal
            val target = if (state.enabled && _isPlaying.value) state.volume * master else 0f
            assetFadeGains[idx] += (target - assetFadeGains[idx]) * 0.18f
            val vol = assetFadeGains[idx].coerceIn(0f, 1f)
            runCatching { player.setVolume(vol, vol) }
        }
    }

    private fun pauseAllAssetPlayers() {
        assetPlayers.values.forEach { player ->
            runCatching {
                if (player.isPlaying) player.pause()
                player.release()
            }
        }
        assetPlayers.clear()
        assetFadeGains.fill(0f)
    }

    private fun tryCreateAssetPlayer(context: Context, type: AmbientTrackType): MediaPlayer? {
        val extensions = arrayOf("mp3", "ogg", "wav", "m4a")
        for (ext in extensions) {
            val assetPath = "audio/${type.id}.$ext"
            val afd = runCatching { context.assets.openFd(assetPath) }.getOrNull() ?: continue
            val player = MediaPlayer()
            val prepared = runCatching {
                afd.use { fd ->
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    player.isLooping = true
                    player.setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "Asset MediaPlayer error ($what/$extra) for ${type.id}; falling back to synth")
                        assetPlayers.remove(type)
                        _tracks.update { items ->
                            items.map { if (it.type == type) it.copy(usingAsset = false) else it }
                        }
                        false
                    }
                    player.prepare()
                    true
                }
            }.getOrDefault(false)
            if (prepared) return player
            runCatching { player.release() }
        }
        return null
    }

    fun pauseAll() {
        _isPlaying.value = false
        targetMasterGain = 0f
    }

    fun setTrackEnabled(type: AmbientTrackType, enabled: Boolean) {
        _tracks.update { list ->
            list.map { if (it.type == type) it.copy(enabled = enabled) else it }
        }
        if (enabled && !_isPlaying.value) {
            if (_isMuted.value) _isMuted.value = false
            startPlayback()
        } else if (_tracks.value.none { it.enabled }) {
            pauseAll()
        } else {
            syncAssetPlayers()
        }
    }

    fun setTrackVolume(type: AmbientTrackType, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _tracks.update { list ->
            list.map {
                if (it.type == type) {
                    it.copy(volume = clamped, enabled = if (clamped > 0.02f) it.enabled else false)
                } else {
                    it
                }
            }
        }
        if (_tracks.value.none { it.enabled }) {
            pauseAll()
        }
    }

    fun applySavedVolumes(saved: Map<AmbientTrackType, Float>) {
        _tracks.update { list ->
            list.map { state ->
                val v = saved[state.type] ?: state.volume
                state.copy(volume = v.coerceIn(0f, 1f))
            }
        }
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _masterVolume.value = clamped
        if (_isMuted.value && clamped > 0.02f) {
            _isMuted.value = false
        }
        if (_isPlaying.value && !_isMuted.value) {
            targetMasterGain = clamped
        }
    }

    /**
     * Gentle Zen chime played upon Pomodoro session completion.
     */
    fun playCompletionChime() {
        scope.launch {
            val sampleRate = 44100
            val durationSec = 2.0
            val totalSamples = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(totalSamples)
            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * 2.1).toFloat() * (t * 25.0).coerceAtMost(1.0).toFloat()
                val tone = (sin(2.0 * PI * 528.0 * t) * 0.55 +
                    sin(2.0 * PI * 792.0 * t) * 0.25 +
                    sin(2.0 * PI * 1056.0 * t) * 0.12).toFloat()
                pcm[i] = (tone * env * 0.45f * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            }
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(pcm.size * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull() ?: return@launch

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track.release() }
                return@launch
            }

            runCatching {
                track.write(pcm, 0, pcm.size)
                track.play()
                delay(2100)
                track.stop()
                track.release()
            }
        }
    }

    fun release() {
        pauseAll()
        pauseAllAssetPlayers()
        playbackJob?.cancel()
        scope.cancel()
    }

    private companion object {
        const val TAG = "CalmAudioService"
    }
}
