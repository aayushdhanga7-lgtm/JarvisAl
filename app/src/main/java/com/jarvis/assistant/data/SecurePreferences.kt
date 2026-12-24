package com.jarvis.assistant.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.jarvis.assistant.ui.orb.OrbModelStyle
import com.jarvis.assistant.ui.theme.JarvisThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class JarvisVoice(val apiName: String, val subtitle: String, val tone: String) {
    KORE("Kore", "Calm & crisp", "Balanced precision"),
    AOEDE("Aoede", "Warm & clear", "Natural cadence"),
    CHARON("Charon", "Deep & steady", "Measured authority"),
    FENRIR("Fenrir", "Bold & sharp", "Direct energy"),
    PUCK("Puck", "Bright & agile", "Quick conversational"),
    LEDA("Leda", "Soft & articulate", "Gentle clarity"),
    ORUS("Orus", "Composed & firm", "Executive focus"),
    ZEPHYR("Zephyr", "Airy & fluid", "Smooth bilingual");

    companion object {
        fun fromApiName(name: String): JarvisVoice =
            entries.firstOrNull { it.apiName.equals(name, ignoreCase = true) } ?: CHARON
    }
}

enum class PreferredLanguage(val label: String, val instruction: String) {
    AUTO("Auto (HI/EN/Hinglish)", "Automatically detect Hindi, English, or Hinglish and reply naturally in the same style the user used."),
    ENGLISH("English", "Respond clearly in professional, concise English unless asked to switch."),
    HINDI("हिन्दी (Hindi)", "उत्तर स्पष्ट और स्वाभाविक हिन्दी (Devanagari) में दें, तकनीकी शब्द अंग्रेज़ी में रख सकते हैं।"),
    HINGLISH("Hinglish", "Reply naturally in conversational Hinglish (Roman Hindi + English), crisp and helpful.")
}

data class JarvisSettings(
    val hasApiKey: Boolean = false,
    val maskedApiKey: String = "",
    val liveModel: String = DEFAULT_LIVE_MODEL,
    val textModel: String = DEFAULT_TEXT_MODEL,
    val voice: JarvisVoice = JarvisVoice.CHARON,
    val themeMode: JarvisThemeMode = JarvisThemeMode.BLACK,
    val orbModelStyle: OrbModelStyle = OrbModelStyle.ARC_SPHERE,
    val wakeWordEnabled: Boolean = false,
    val historySavingEnabled: Boolean = true,
    val cleanupReminderDays: Int = 7,
    val lastCleanupPromptMs: Long = 0L,
    val preferredLanguage: PreferredLanguage = PreferredLanguage.AUTO,
    val linuxCodingModeDefault: Boolean = false,
    val voskModelPath: String = "",
    val inactivityTimeoutSeconds: Int = 10,
) {
    companion object {
        const val DEFAULT_LIVE_MODEL = "models/gemini-2.5-flash-native-audio-preview-09-2025"
        const val DEFAULT_TEXT_MODEL = "gemini-2.5-flash"

        val LIVE_MODEL_PRESETS = listOf(
            "models/gemini-2.5-flash-native-audio-preview-09-2025",
            "models/gemini-2.0-flash-live-001",
            "models/gemini-live-1",
            "models/gemini-live-duplex-1",
        )

        val TEXT_MODEL_PRESETS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
        )

        val CLEANUP_INTERVAL_OPTIONS = listOf(
            0 to "Off",
            1 to "Daily",
            3 to "3 Days",
            7 to "7 Days",
            14 to "14 Days",
            30 to "30 Days",
        )
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted preferences store.
 * Sensitive values (Gemini API key) are encrypted at rest and never logged.
 */
class SecurePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<JarvisSettings> = _settings.asStateFlow()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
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

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decrypt(payload: String): String? {
        return try {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun getApiKey(): String {
        val raw = prefs.getString(KEY_API_KEY_ENC, null) ?: return ""
        return decrypt(raw).orEmpty().trim()
    }

    fun saveApiKey(rawKey: String): Boolean {
        val cleaned = rawKey.trim()
        return if (cleaned.isEmpty()) {
            clearApiKey()
            true
        } else {
            try {
                val enc = encrypt(cleaned)
                prefs.edit().putString(KEY_API_KEY_ENC, enc).apply()
                refresh()
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_API_KEY_ENC).apply()
        refresh()
    }

    private fun maskKey(key: String): String {
        if (key.isEmpty()) return ""
        if (key.length <= 8) return "•".repeat(key.length)
        return "${key.take(4)}••••••••${key.takeLast(4)}"
    }

    fun setLiveModel(model: String) {
        val cleaned = model.trim().ifEmpty { JarvisSettings.DEFAULT_LIVE_MODEL }
        val normalized = if (cleaned.startsWith("models/")) cleaned else "models/$cleaned"
        prefs.edit().putString(KEY_LIVE_MODEL, normalized).apply()
        refresh()
    }

    fun setTextModel(model: String) {
        val cleaned = model.trim().ifEmpty { JarvisSettings.DEFAULT_TEXT_MODEL }
            .removePrefix("models/")
        prefs.edit().putString(KEY_TEXT_MODEL, cleaned).apply()
        refresh()
    }

    fun setVoice(voice: JarvisVoice) {
        prefs.edit().putString(KEY_VOICE, voice.apiName).apply()
        refresh()
    }

    fun setThemeMode(mode: JarvisThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        refresh()
    }

    fun setOrbModelStyle(style: OrbModelStyle) {
        prefs.edit().putString(KEY_ORB_MODEL, style.name).apply()
        refresh()
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()
        refresh()
    }

    fun setHistorySavingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HISTORY_SAVING, enabled).apply()
        refresh()
    }

    fun setCleanupReminderDays(days: Int) {
        prefs.edit().putInt(KEY_CLEANUP_DAYS, days.coerceAtLeast(0)).apply()
        refresh()
    }

    fun markCleanupPromptShown(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_CLEANUP_MS, nowMs).apply()
        refresh()
    }

    fun setPreferredLanguage(language: PreferredLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
        refresh()
    }

    fun setLinuxCodingModeDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LINUX_MODE, enabled).apply()
        refresh()
    }

    fun setVoskModelPath(path: String) {
        prefs.edit().putString(KEY_VOSK_MODEL_PATH, path.trim()).apply()
        refresh()
    }

    private fun refresh() {
        _settings.value = loadSettings()
    }

    private fun loadSettings(): JarvisSettings {
        val key = getApiKey()
        val themeName = prefs.getString(KEY_THEME, JarvisThemeMode.BLACK.name)
        val langName = prefs.getString(KEY_LANGUAGE, PreferredLanguage.AUTO.name)
        val orbStyleName = prefs.getString(KEY_ORB_MODEL, OrbModelStyle.ARC_SPHERE.name)
        return JarvisSettings(
            hasApiKey = key.isNotEmpty(),
            maskedApiKey = maskKey(key),
            liveModel = prefs.getString(KEY_LIVE_MODEL, JarvisSettings.DEFAULT_LIVE_MODEL)
                ?: JarvisSettings.DEFAULT_LIVE_MODEL,
            textModel = prefs.getString(KEY_TEXT_MODEL, JarvisSettings.DEFAULT_TEXT_MODEL)
                ?: JarvisSettings.DEFAULT_TEXT_MODEL,
            voice = JarvisVoice.fromApiName(
                prefs.getString(KEY_VOICE, JarvisVoice.CHARON.apiName) ?: JarvisVoice.CHARON.apiName
            ),
            themeMode = runCatching { JarvisThemeMode.valueOf(themeName ?: "BLACK") }
                .getOrDefault(JarvisThemeMode.BLACK),
            orbModelStyle = runCatching { OrbModelStyle.valueOf(orbStyleName ?: "ARC_SPHERE") }
                .getOrDefault(OrbModelStyle.ARC_SPHERE),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
            historySavingEnabled = prefs.getBoolean(KEY_HISTORY_SAVING, true),
            cleanupReminderDays = prefs.getInt(KEY_CLEANUP_DAYS, 7),
            lastCleanupPromptMs = prefs.getLong(KEY_LAST_CLEANUP_MS, 0L),
            preferredLanguage = runCatching { PreferredLanguage.valueOf(langName ?: "AUTO") }
                .getOrDefault(PreferredLanguage.AUTO),
            linuxCodingModeDefault = prefs.getBoolean(KEY_LINUX_MODE, false),
            voskModelPath = prefs.getString(KEY_VOSK_MODEL_PATH, "") ?: "",
        )
    }

    companion object {
        private const val PREFS_NAME = "jarvis_secure_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_master_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_API_KEY_ENC = "api_key_enc"
        private const val KEY_LIVE_MODEL = "live_model"
        private const val KEY_TEXT_MODEL = "text_model"
        private const val KEY_VOICE = "voice"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ORB_MODEL = "orb_model_style"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_HISTORY_SAVING = "history_saving_enabled"
        private const val KEY_CLEANUP_DAYS = "cleanup_reminder_days"
        private const val KEY_LAST_CLEANUP_MS = "last_cleanup_prompt_ms"
        private const val KEY_LANGUAGE = "preferred_language"
        private const val KEY_LINUX_MODE = "linux_coding_mode_default"
        private const val KEY_VOSK_MODEL_PATH = "vosk_model_path"
    }
}
