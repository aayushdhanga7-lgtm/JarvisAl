package com.jarvis.assistant.wake

import android.content.Context
import android.net.Uri
import com.jarvis.assistant.audio.MicOwner
import com.jarvis.assistant.audio.MicrophoneCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

enum class VoskWakeStatus(val label: String) {
    MODEL_MISSING("MODEL NOT INSTALLED"),
    LOADING("LOADING MODEL"),
    STOPPED("WAKE OFF"),
    LISTENING("WAKE ARMED"),
    PAUSED_FOR_LIVE("PAUSED (LIVE ACTIVE)"),
    ERROR("WAKE ERROR")
}

/**
 * Offline wake-word detector powered by Vosk.
 * Detects "Hey Jarvis", "OK Jarvis", and "Jarvis" strictly on-device with zero cloud audio upload.
 */
class VoskWakeWordManager(
    private val context: Context,
    private val onWakeDetected: (String) -> Unit
) {
    private var model: Model? = null
    private var speechService: SpeechService? = null

    private val _status = MutableStateFlow(VoskWakeStatus.STOPPED)
    val status: StateFlow<VoskWakeStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _modelReady = MutableStateFlow(false)
    val modelReady: StateFlow<Boolean> = _modelReady.asStateFlow()

    fun defaultModelDir(): File = File(context.filesDir, "vosk-model")

    fun resolveInstalledModelDir(customPath: String): File? {
        if (customPath.isNotBlank()) {
            val candidate = File(customPath)
            if (isValidVoskModelDir(candidate)) return candidate
            candidate.listFiles()?.firstOrNull { isValidVoskModelDir(it) }?.let { return it }
        }
        val def = defaultModelDir()
        if (isValidVoskModelDir(def)) return def
        def.listFiles()?.firstOrNull { isValidVoskModelDir(it) }?.let { return it }
        return null
    }

    private fun isValidVoskModelDir(dir: File): Boolean {
        return dir.exists() && dir.isDirectory &&
            (File(dir, "am").exists() || File(dir, "conf").exists())
    }

    /**
     * Safely imports a user-selected Vosk model ZIP (e.g. vosk-model-small-en-us-0.15.zip)
     * into app-private filesDir/vosk-model using SAF Uri with path-traversal protection.
     */
    suspend fun importModelZip(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val targetRoot = defaultModelDir()
            if (targetRoot.exists()) targetRoot.deleteRecursively()
            targetRoot.mkdirs()
            val canonicalRoot = targetRoot.canonicalPath + File.separator

            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(targetRoot, entry.name)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalRoot) && canonicalOut != targetRoot.canonicalPath) {
                            throw SecurityException("Blocked unsafe archive entry path.")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected archive."))

            val resolved = resolveInstalledModelDir(targetRoot.absolutePath)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Archive does not look like a valid Vosk acoustic model folder (missing am/ or conf/).")
                )
            _modelReady.value = true
            _lastError.value = null
            Result.success(resolved.absolutePath)
        } catch (e: Exception) {
            _lastError.value = e.localizedMessage ?: "Failed to import Vosk model."
            Result.failure(e)
        }
    }

    suspend fun startListening(customPath: String): Boolean = withContext(Dispatchers.IO) {
        val modelDir = resolveInstalledModelDir(customPath)
        if (modelDir == null) {
            _modelReady.value = false
            _status.value = VoskWakeStatus.MODEL_MISSING
            _lastError.value = "Import an offline Vosk model ZIP (e.g. vosk-model-small-en-us-0.15.zip) in Settings to arm wake word."
            return@withContext false
        }
        _modelReady.value = true

        val acquired = MicrophoneCoordinator.acquire(MicOwner.WAKE_WORD)
        if (!acquired) {
            _status.value = VoskWakeStatus.PAUSED_FOR_LIVE
            return@withContext false
        }

        try {
            if (model == null) {
                _status.value = VoskWakeStatus.LOADING
                model = Model(modelDir.absolutePath)
            }
            stopServiceOnly()
            val recognizer = Recognizer(model, SAMPLE_RATE, WAKE_GRAMMAR_JSON)
            val service = SpeechService(recognizer, SAMPLE_RATE)
            service.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    checkHypothesis(hypothesis, "partial")
                }

                override fun onResult(hypothesis: String?) {
                    checkHypothesis(hypothesis, "text")
                }

                override fun onFinalResult(hypothesis: String?) {
                    checkHypothesis(hypothesis, "text")
                }

                override fun onError(exception: Exception?) {
                    _lastError.value = exception?.localizedMessage ?: "Vosk recognition error."
                    _status.value = VoskWakeStatus.ERROR
                }

                override fun onTimeout() {
                    // Restart continuously for hands-free wake spotting
                }
            })
            speechService = service
            _lastError.value = null
            _status.value = VoskWakeStatus.LISTENING
            true
        } catch (e: Exception) {
            MicrophoneCoordinator.release(MicOwner.WAKE_WORD)
            _lastError.value = "Vosk init failed: ${e.localizedMessage ?: "unknown error"}"
            _status.value = VoskWakeStatus.ERROR
            false
        }
    }

    private fun checkHypothesis(rawJson: String?, key: String) {
        if (rawJson.isNullOrBlank()) return
        val text = try {
            JSONObject(rawJson).optString(key).lowercase().trim()
        } catch (_: Exception) {
            return
        }
        if (text.contains("hey jarvis") || text.contains("ok jarvis") || text == "jarvis" || text.contains(" jarvis")) {
            pauseForLiveSession()
            onWakeDetected(text)
        }
    }

    fun pauseForLiveSession() {
        stopServiceOnly()
        _status.value = VoskWakeStatus.PAUSED_FOR_LIVE
    }

    private fun stopServiceOnly() {
        try {
            speechService?.stop()
            speechService?.shutdown()
        } catch (_: Exception) { }
        speechService = null
    }

    suspend fun stopAll() = withContext(Dispatchers.IO) {
        stopServiceOnly()
        try {
            model?.close()
        } catch (_: Exception) { }
        model = null
        MicrophoneCoordinator.release(MicOwner.WAKE_WORD)
        _status.value = VoskWakeStatus.STOPPED
    }

    companion object {
        private const val SAMPLE_RATE = 16000.0f
        private const val WAKE_GRAMMAR_JSON = "[\"hey jarvis\", \"ok jarvis\", \"jarvis\", \"[unk]\"]"
    }
}
