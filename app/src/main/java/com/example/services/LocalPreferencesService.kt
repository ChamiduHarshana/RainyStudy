package com.example.services

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.models.AiTutorLanguage
import com.example.models.AmbientTrackType
import com.example.ui.theme.AppThemeOption
import com.example.ui.theme.AtmosphereConfiguration
import com.example.ui.theme.AtmosphereIntensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.rainyDataStore: DataStore<Preferences> by preferencesDataStore(name = "rainy_focus_prefs")

class LocalPreferencesService(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore = appContext.rainyDataStore

    private object Keys {
        val THEME = stringPreferencesKey("selected_theme")
        val MIXED_THEMES = stringPreferencesKey("mixed_atmosphere_ids")
        val ATMOSPHERE_INTENSITY = stringPreferencesKey("atmosphere_intensity")
        val CELESTIAL_BODY_MODE = stringPreferencesKey("celestial_body_mode")
        val GUEST_SESSION_ACTIVE = booleanPreferencesKey("guest_session_active")
        val ENCRYPTED_GEMINI_KEY = stringPreferencesKey("encrypted_gemini_api_key")
        val GEMINI_KEY_IV = stringPreferencesKey("encrypted_gemini_api_key_iv")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model_id")
        val STUDY_SUBJECT_TAG = stringPreferencesKey("active_study_subject")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake_focus")
        val AI_TUTOR_LANGUAGE = stringPreferencesKey("ai_tutor_language")
        val SOUND_VOLUME_PREFIX = "sound_volume_"
    }

    val selectedThemeFlow: Flow<AppThemeOption> = dataStore.data.map { prefs ->
        AppThemeOption.fromId(prefs[Keys.THEME])
    }

    val atmosphereConfigFlow: Flow<AtmosphereConfiguration> = dataStore.data.map { prefs ->
        val primary = AppThemeOption.fromId(prefs[Keys.THEME])
        val rawMixed = prefs[Keys.MIXED_THEMES].orEmpty()
        val parsedMixed = rawMixed
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { AppThemeOption.fromId(it) }
            .distinct()
        val active = (listOf(primary) + parsedMixed).distinct().take(4)
        val intensity = AtmosphereIntensity.fromId(prefs[Keys.ATMOSPHERE_INTENSITY])
        AtmosphereConfiguration(
            primaryTheme = primary,
            activeThemes = active,
            intensity = intensity,
        )
    }

    val celestialBodyModeFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.CELESTIAL_BODY_MODE] ?: "SUN"
    }

    val guestSessionFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.GUEST_SESSION_ACTIVE] ?: false
    }

    val keepScreenAwakeFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.KEEP_SCREEN_AWAKE] ?: true
    }

    val geminiApiKeyFlow: Flow<String> = dataStore.data.map { prefs ->
        val cipherB64 = prefs[Keys.ENCRYPTED_GEMINI_KEY]
        val ivB64 = prefs[Keys.GEMINI_KEY_IV]
        if (cipherB64.isNullOrBlank() || ivB64.isNullOrBlank()) {
            ""
        } else {
            decryptSecret(cipherB64, ivB64)
        }
    }

    val geminiModelFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.GEMINI_MODEL] ?: DEFAULT_GEMINI_MODEL
    }

    val aiTutorLanguageFlow: Flow<AiTutorLanguage> = dataStore.data.map { prefs ->
        AiTutorLanguage.fromName(prefs[Keys.AI_TUTOR_LANGUAGE])
    }

    val activeSubjectFlow: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.STUDY_SUBJECT_TAG] ?: "Combined Maths"
    }

    val trackVolumesFlow: Flow<Map<AmbientTrackType, Float>> = dataStore.data.map { prefs ->
        AmbientTrackType.entries.associateWith { track ->
            prefs[floatPreferencesKey("${Keys.SOUND_VOLUME_PREFIX}${track.id}")] ?: track.defaultVolume
        }
    }

    suspend fun saveTheme(theme: AppThemeOption, resetMix: Boolean = true) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME] = theme.id
            if (resetMix) {
                prefs[Keys.MIXED_THEMES] = theme.id
            }
        }
    }

    suspend fun saveAtmosphereMix(primary: AppThemeOption, activeThemes: List<AppThemeOption>) {
        val clean = (listOf(primary) + activeThemes).distinct().take(4)
        dataStore.edit { prefs ->
            prefs[Keys.THEME] = primary.id
            prefs[Keys.MIXED_THEMES] = clean.joinToString(",") { it.id }
        }
    }

    suspend fun saveAtmosphereIntensity(intensity: AtmosphereIntensity) {
        dataStore.edit { prefs ->
            prefs[Keys.ATMOSPHERE_INTENSITY] = intensity.id
        }
    }

    suspend fun saveCelestialBodyMode(modeId: String) {
        dataStore.edit { prefs ->
            prefs[Keys.CELESTIAL_BODY_MODE] = modeId
        }
    }

    suspend fun setGuestSessionActive(active: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.GUEST_SESSION_ACTIVE] = active
        }
    }

    suspend fun saveKeepScreenAwake(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_AWAKE] = enabled
        }
    }

    suspend fun saveActiveSubject(subject: String) {
        dataStore.edit { prefs ->
            prefs[Keys.STUDY_SUBJECT_TAG] = subject.trim().ifEmpty { "General Study" }
        }
    }

    suspend fun saveGeminiModel(model: String) {
        dataStore.edit { prefs ->
            prefs[Keys.GEMINI_MODEL] = model
        }
    }

    suspend fun saveAiTutorLanguage(language: AiTutorLanguage) {
        dataStore.edit { prefs ->
            prefs[Keys.AI_TUTOR_LANGUAGE] = language.name
        }
    }

    suspend fun saveGeminiApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        val (cipherB64, ivB64) = encryptSecret(trimmed)
        dataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_GEMINI_KEY] = cipherB64
            prefs[Keys.GEMINI_KEY_IV] = ivB64
        }
    }

    suspend fun clearGeminiApiKey() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_GEMINI_KEY)
            prefs.remove(Keys.GEMINI_KEY_IV)
        }
    }

    suspend fun saveTrackVolume(track: AmbientTrackType, volume: Float) {
        dataStore.edit { prefs ->
            prefs[floatPreferencesKey("${Keys.SOUND_VOLUME_PREFIX}${track.id}")] =
                volume.coerceIn(0f, 1f)
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptSecret(plainText: String): Pair<String, String> {
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val cipherB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            cipherB64 to ivB64
        } catch (_: Exception) {
            // Fallback for Robolectric/emulators without Keystore hardware backing
            val encoded = Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            encoded to FALLBACK_IV_MARKER
        }
    }

    private fun decryptSecret(cipherB64: String, ivB64: String): String {
        return try {
            if (ivB64 == FALLBACK_IV_MARKER) {
                return String(Base64.decode(cipherB64, Base64.NO_WRAP), Charsets.UTF_8)
            }
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val encrypted = Base64.decode(cipherB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "rainy_focus_gemini_key_aes"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FALLBACK_IV_MARKER = "FALLBACK_LOCAL"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
    }
}
