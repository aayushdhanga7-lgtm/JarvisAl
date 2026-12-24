package com.jarvis.assistant.live

import android.util.Base64
import com.jarvis.assistant.audio.AudioStreamEngine
import com.jarvis.assistant.audio.MicOwner
import com.jarvis.assistant.audio.MicrophoneCoordinator
import com.jarvis.assistant.data.JarvisVoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class LiveConnectionState {
    DISCONNECTED,
    CONNECTING,
    READY,
    RECONNECTING,
    ERROR
}

sealed interface LiveEvent {
    data class UserTranscript(val text: String) : LiveEvent
    data class AssistantTranscript(val text: String) : LiveEvent
    data object TurnComplete : LiveEvent
    data object Interrupted : LiveEvent
    data object TimeoutDisconnect : LiveEvent
    data class Error(val message: String) : LiveEvent
    data class StatusNote(val message: String) : LiveEvent
}

data class LiveSessionConfig(
    val apiKey: String,
    val model: String,
    val voice: JarvisVoice,
    val systemInstruction: String,
    val inactivityTimeoutSeconds: Int = 10,
    val previewPrompt: String? = null
)

/**
 * OkHttp WebSocket client for Gemini Live API (BidiGenerateContent).
 * Supports real-time audio streaming, interruption/barge-in, automatic reconnection,
 * configurable model/voice, and 10-second inactivity timeout.
 * Never logs API keys or URL query parameters.
 */
class GeminiLiveClient(
    private val audioEngine: AudioStreamEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var currentConfig: LiveSessionConfig? = null
    private var userRequestedStop = false
    private var reconnectAttempt = 0
    private var inactivityJob: Job? = null
    private var reconnectJob: Job? = null
    private var decayJob: Job? = null
    private var lastActivityMs = 0L

    private val _connectionState = MutableStateFlow(LiveConnectionState.DISCONNECTED)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _events = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<LiveEvent> = _events.asSharedFlow()

    private val userTranscriptBuffer = StringBuilder()
    private val modelTranscriptBuffer = StringBuilder()

    fun startSession(config: LiveSessionConfig) {
        if (config.apiKey.isBlank()) {
            _connectionState.value = LiveConnectionState.ERROR
            _events.tryEmit(LiveEvent.Error("Gemini API key is missing. Add your key in Settings."))
            return
        }
        userRequestedStop = false
        reconnectAttempt = 0
        currentConfig = config
        openSocket(config)
    }

    fun startVoicePreview(config: LiveSessionConfig, sampleText: String) {
        stopSession()
        startSession(config.copy(previewPrompt = sampleText))
    }

    private fun openSocket(config: LiveSessionConfig) {
        reconnectJob?.cancel()
        webSocket?.cancel()
        _connectionState.value = if (reconnectAttempt == 0) {
            LiveConnectionState.CONNECTING
        } else {
            LiveConnectionState.RECONNECTING
        }

        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${config.apiKey}"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                sendSetupPayload(webSocket, config)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerJson(text, config)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                audioEngine.stopRecording()
                _isSpeaking.value = false
                if (!userRequestedStop && config.previewPrompt == null && code != 1000) {
                    scheduleReconnect(config)
                } else {
                    _connectionState.value = LiveConnectionState.DISCONNECTED
                    scope.launch { MicrophoneCoordinator.release(MicOwner.LIVE_SESSION) }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                audioEngine.stopRecording()
                _isSpeaking.value = false
                val statusCode = response?.code
                if (statusCode == 400 || statusCode == 401 || statusCode == 403 || statusCode == 404) {
                    _connectionState.value = LiveConnectionState.ERROR
                    _events.tryEmit(
                        LiveEvent.Error(
                            "Live API rejected request (HTTP $statusCode). Verify your API key and model ID in Settings."
                        )
                    )
                    scope.launch { MicrophoneCoordinator.release(MicOwner.LIVE_SESSION) }
                    return
                }
                if (!userRequestedStop && config.previewPrompt == null && reconnectAttempt < MAX_RECONNECTS) {
                    scheduleReconnect(config)
                } else {
                    _connectionState.value = LiveConnectionState.ERROR
                    _events.tryEmit(
                        LiveEvent.Error(
                            "Connection failed: ${t.localizedMessage ?: "network unreachable"}"
                        )
                    )
                    scope.launch { MicrophoneCoordinator.release(MicOwner.LIVE_SESSION) }
                }
            }
        })
    }

    private fun sendSetupPayload(ws: WebSocket, config: LiveSessionConfig) {
        val modelName = if (config.model.startsWith("models/")) config.model else "models/${config.model}"
        val setupJson = JSONObject().apply {
            put(
                "setup",
                JSONObject().apply {
                    put("model", modelName)
                    put(
                        "generationConfig",
                        JSONObject().apply {
                            put("responseModalities", JSONArray().put("AUDIO"))
                            put(
                                "speechConfig",
                                JSONObject().apply {
                                    put(
                                        "voiceConfig",
                                        JSONObject().apply {
                                            put(
                                                "prebuiltVoiceConfig",
                                                JSONObject().put("voiceName", config.voice.apiName)
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    )
                    put("inputAudioTranscription", JSONObject())
                    put("outputAudioTranscription", JSONObject())
                    put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", config.systemInstruction))
                        )
                    )
                }
            )
        }
        ws.send(setupJson.toString())
    }

    private fun handleServerJson(raw: String, config: LiveSessionConfig) {
        val json = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return
        }

        if (json.has("setupComplete")) {
            _connectionState.value = LiveConnectionState.READY
            touchActivity()
            startDecayLoop()

            val preview = config.previewPrompt
            if (preview != null) {
                sendTextTurn(preview)
                _events.tryEmit(LiveEvent.StatusNote("Playing live preview for voice ${config.voice.apiName}"))
            } else {
                startMicrophoneStreaming()
                startInactivityMonitor(config.inactivityTimeoutSeconds)
                _events.tryEmit(LiveEvent.StatusNote("Live session connected (${config.voice.apiName})"))
            }
            return
        }

        val serverContent = json.optJSONObject("serverContent") ?: return

        if (serverContent.optBoolean("interrupted", false)) {
            audioEngine.flushPlayback()
            _isSpeaking.value = false
            _events.tryEmit(LiveEvent.Interrupted)
        }

        val inputTrans = serverContent.optJSONObject("inputTranscription")?.optString("text").orEmpty()
        if (inputTrans.isNotEmpty()) {
            touchActivity()
            userTranscriptBuffer.append(inputTrans)
            _events.tryEmit(LiveEvent.UserTranscript(userTranscriptBuffer.toString().trim()))
        }

        val outputTrans = serverContent.optJSONObject("outputTranscription")?.optString("text").orEmpty()
        if (outputTrans.isNotEmpty()) {
            touchActivity()
            modelTranscriptBuffer.append(outputTrans)
            _events.tryEmit(LiveEvent.AssistantTranscript(modelTranscriptBuffer.toString().trim()))
        }

        val modelTurn = serverContent.optJSONObject("modelTurn")
        if (modelTurn != null) {
            val parts = modelTurn.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inlineData = part.optJSONObject("inlineData")
                    if (inlineData != null) {
                        val mime = inlineData.optString("mimeType")
                        val b64 = inlineData.optString("data")
                        if (mime.startsWith("audio/") && b64.isNotEmpty()) {
                            touchActivity()
                            _isSpeaking.value = true
                            val pcm = Base64.decode(b64, Base64.DEFAULT)
                            audioEngine.playPcm24k(pcm)
                        }
                    }
                    val partText = part.optString("text")
                    if (partText.isNotEmpty()) {
                        touchActivity()
                        modelTranscriptBuffer.append(partText)
                        _events.tryEmit(LiveEvent.AssistantTranscript(modelTranscriptBuffer.toString().trim()))
                    }
                }
            }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
            _isSpeaking.value = false
            userTranscriptBuffer.clear()
            modelTranscriptBuffer.clear()
            _events.tryEmit(LiveEvent.TurnComplete)
            if (config.previewPrompt != null) {
                scope.launch {
                    delay(1200)
                    stopSession()
                }
            }
        }
    }

    private fun startMicrophoneStreaming() {
        scope.launch {
            val acquired = MicrophoneCoordinator.acquire(MicOwner.LIVE_SESSION)
            if (!acquired) {
                _events.tryEmit(LiveEvent.Error("Microphone is currently busy with another component."))
                return@launch
            }
            audioEngine.startRecording(
                scope = scope,
                onPcmChunk = { pcmChunk, rms ->
                    if (rms > SPEECH_ACTIVITY_THRESHOLD) {
                        touchActivity()
                        if (_isSpeaking.value && rms > BARGE_IN_THRESHOLD) {
                            audioEngine.flushPlayback()
                            _isSpeaking.value = false
                            _events.tryEmit(LiveEvent.Interrupted)
                        }
                    }
                    sendAudioChunk(pcmChunk)
                },
                onError = { err ->
                    _events.tryEmit(LiveEvent.Error(err))
                }
            )
        }
    }

    private fun sendAudioChunk(pcm16k: ByteArray) {
        val ws = webSocket ?: return
        val b64 = Base64.encodeToString(pcm16k, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", b64)
                )
            )
        )
        ws.send(payload.toString())
    }

    fun sendTextTurn(text: String) {
        val ws = webSocket ?: return
        touchActivity()
        userTranscriptBuffer.clear()
        modelTranscriptBuffer.clear()
        val payload = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", text)))
                    )
                )
                .put("turnComplete", true)
        )
        ws.send(payload.toString())
    }

    fun interruptSpeaking() {
        audioEngine.flushPlayback()
        _isSpeaking.value = false
        _events.tryEmit(LiveEvent.Interrupted)
    }

    private fun touchActivity() {
        lastActivityMs = System.currentTimeMillis()
    }

    private fun startInactivityMonitor(timeoutSeconds: Int) {
        inactivityJob?.cancel()
        val timeoutMs = timeoutSeconds.coerceAtLeast(5) * 1000L
        inactivityJob = scope.launch {
            while (isActive) {
                delay(1000)
                if (!_isSpeaking.value &&
                    _connectionState.value == LiveConnectionState.READY &&
                    System.currentTimeMillis() - lastActivityMs > timeoutMs
                ) {
                    _events.tryEmit(LiveEvent.TimeoutDisconnect)
                    stopSession()
                    break
                }
            }
        }
    }

    private fun startDecayLoop() {
        decayJob?.cancel()
        decayJob = scope.launch {
            while (isActive) {
                delay(60)
                audioEngine.decayOutputLevel()
            }
        }
    }

    private fun scheduleReconnect(config: LiveSessionConfig) {
        reconnectAttempt += 1
        val delayMs = (1000L * (1L shl (reconnectAttempt - 1))).coerceAtMost(6000L)
        _connectionState.value = LiveConnectionState.RECONNECTING
        _events.tryEmit(LiveEvent.StatusNote("Reconnecting (attempt $reconnectAttempt/$MAX_RECONNECTS)..."))
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!userRequestedStop) {
                openSocket(config)
            }
        }
    }

    fun stopSession() {
        userRequestedStop = true
        inactivityJob?.cancel()
        reconnectJob?.cancel()
        decayJob?.cancel()
        audioEngine.stopRecording()
        audioEngine.flushPlayback()
        _isSpeaking.value = false
        try {
            webSocket?.close(1000, "User stopped session")
        } catch (_: Exception) { }
        webSocket = null
        _connectionState.value = LiveConnectionState.DISCONNECTED
        userTranscriptBuffer.clear()
        modelTranscriptBuffer.clear()
        scope.launch {
            MicrophoneCoordinator.release(MicOwner.LIVE_SESSION)
        }
    }

    companion object {
        private const val MAX_RECONNECTS = 3
        private const val SPEECH_ACTIVITY_THRESHOLD = 0.08f
        private const val BARGE_IN_THRESHOLD = 0.24f
    }
}
