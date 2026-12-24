package com.jarvis.assistant

import android.app.Application
import android.content.Intent
import com.example.MainActivity
import com.jarvis.assistant.audio.AudioStreamEngine
import com.jarvis.assistant.audio.MicrophoneCoordinator
import com.jarvis.assistant.coding.CodingEngine
import com.jarvis.assistant.data.JarvisDatabase
import com.jarvis.assistant.data.JarvisRepository
import com.jarvis.assistant.data.SecurePreferences
import com.jarvis.assistant.live.GeminiLiveClient
import com.jarvis.assistant.live.GeminiRestClient
import com.jarvis.assistant.memory.MemoryManager
import com.jarvis.assistant.promptengine.PromptEngine
import com.jarvis.assistant.service.JarvisWakeService
import com.jarvis.assistant.tools.PhoneController
import com.jarvis.assistant.wake.VoskWakeWordManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class JarvisApplication : Application() {

    lateinit var securePreferences: SecurePreferences
        private set
    lateinit var database: JarvisDatabase
        private set
    lateinit var repository: JarvisRepository
        private set
    lateinit var audioEngine: AudioStreamEngine
        private set
    lateinit var liveClient: GeminiLiveClient
        private set
    lateinit var restClient: GeminiRestClient
        private set
    lateinit var memoryManager: MemoryManager
        private set
    lateinit var codingEngine: CodingEngine
        private set
    lateinit var promptEngine: PromptEngine
        private set
    lateinit var phoneController: PhoneController
        private set
    lateinit var wakeWordManager: VoskWakeWordManager
        private set

    private val _wakeTriggers = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeTriggers: SharedFlow<String> = _wakeTriggers.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        securePreferences = SecurePreferences(this)
        database = JarvisDatabase.getInstance(this)
        repository = JarvisRepository(database.jarvisDao(), securePreferences)
        audioEngine = AudioStreamEngine()
        liveClient = GeminiLiveClient(audioEngine)
        restClient = GeminiRestClient()
        memoryManager = MemoryManager(repository)
        codingEngine = CodingEngine(restClient, repository)
        promptEngine = PromptEngine(restClient, repository)
        phoneController = PhoneController(this, repository)

        wakeWordManager = VoskWakeWordManager(this) { phrase ->
            _wakeTriggers.tryEmit(phrase)
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(JarvisWakeService.EXTRA_WAKE_TRIGGERED, true)
            }
            startActivity(launch)
        }

        MicrophoneCoordinator.registerWakeCallbacks(
            onPreempt = {
                wakeWordManager.pauseForLiveSession()
            },
            onResume = {
                if (repository.settings.value.wakeWordEnabled) {
                    val resumeIntent = Intent(this, JarvisWakeService::class.java).apply {
                        action = JarvisWakeService.ACTION_RESUME
                    }
                    try {
                        startService(resumeIntent)
                    } catch (_: Exception) { }
                }
            }
        )
    }
}
