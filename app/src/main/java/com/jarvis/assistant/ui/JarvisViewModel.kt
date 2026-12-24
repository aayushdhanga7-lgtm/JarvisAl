package com.jarvis.assistant.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.assistant.JarvisApplication
import com.jarvis.assistant.coding.CodingEngine
import com.jarvis.assistant.coding.CodingMode
import com.jarvis.assistant.coding.ProgrammingLanguage
import com.jarvis.assistant.data.CodeProjectEntity
import com.jarvis.assistant.data.ConversationMessage
import com.jarvis.assistant.data.ConversationSession
import com.jarvis.assistant.data.JarvisRepository
import com.jarvis.assistant.data.JarvisSettings
import com.jarvis.assistant.data.JarvisVoice
import com.jarvis.assistant.data.MemoryItem
import com.jarvis.assistant.data.PhoneActionLogEntity
import com.jarvis.assistant.data.PreferredLanguage
import com.jarvis.assistant.data.PromptArtifactEntity
import com.jarvis.assistant.live.GeminiLiveClient
import com.jarvis.assistant.live.GeminiTextResult
import com.jarvis.assistant.live.LiveConnectionState
import com.jarvis.assistant.live.LiveEvent
import com.jarvis.assistant.live.LiveSessionConfig
import com.jarvis.assistant.memory.HistoryDeleteScope
import com.jarvis.assistant.memory.MemoryCommandResult
import com.jarvis.assistant.promptengine.PromptCategory
import com.jarvis.assistant.promptengine.PromptOutputLanguage
import com.jarvis.assistant.service.JarvisWakeService
import com.jarvis.assistant.tools.PendingPhoneAction
import com.jarvis.assistant.tools.PhoneController
import com.jarvis.assistant.ui.coding.CodingUiState
import com.jarvis.assistant.ui.home.HomeUiState
import com.jarvis.assistant.ui.orb.OrbVisualState
import com.jarvis.assistant.ui.prompts.PromptUiState
import com.jarvis.assistant.ui.theme.JarvisThemeMode
import com.jarvis.assistant.wake.VoskWakeStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val app: JarvisApplication = application as JarvisApplication
    private val repo: JarvisRepository = app.repository
    private val liveClient: GeminiLiveClient = app.liveClient
    private val audioEngine = app.audioEngine
    private val memoryManager = app.memoryManager
    private val codingEngine = app.codingEngine
    private val promptEngine = app.promptEngine
    private val phoneController = app.phoneController
    private val wakeManager = app.wakeWordManager

    val settings: StateFlow<JarvisSettings> = repo.settings
    val wakeStatus: StateFlow<VoskWakeStatus> = wakeManager.status
    val voskError: StateFlow<String?> = wakeManager.lastError

    private val _liveCaption = MutableStateFlow("")
    private val _statusNotice = MutableStateFlow("")
    private val _isThinking = MutableStateFlow(false)
    private val _pendingDeleteScope = MutableStateFlow<HistoryDeleteScope?>(null)
    private val _pendingDeletePrompt = MutableStateFlow("")
    private val _pendingCleanupCount = MutableStateFlow(0)
    private val _pendingDialAction = MutableStateFlow<PendingPhoneAction.DialContact?>(null)
    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()
    private val _phoneResultMessage = MutableStateFlow("")
    val phoneResultMessage: StateFlow<String> = _phoneResultMessage.asStateFlow()
    private val _historyVerificationBanner = MutableStateFlow("")
    val historyVerificationBanner: StateFlow<String> = _historyVerificationBanner.asStateFlow()

    private val _pendingNavigateRoute = MutableStateFlow<String?>(null)
    val pendingNavigateRoute: StateFlow<String?> = _pendingNavigateRoute.asStateFlow()

    private var activeVoiceSessionId: Long? = null

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    val filteredSessions: StateFlow<List<ConversationSession>> = _historySearchQuery
        .flatMapLatest { q -> repo.searchSessions(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryItem>> = repo.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeDetailSessionId = MutableStateFlow<Long?>(null)
    val activeDetailSessionId: StateFlow<Long?> = _activeDetailSessionId.asStateFlow()

    val activeSessionMessages: StateFlow<List<ConversationMessage>> = _activeDetailSessionId
        .flatMapLatest { id -> if (id != null) repo.observeMessages(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val phoneLogs: StateFlow<List<PhoneActionLogEntity>> = repo.phoneLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _codingState = MutableStateFlow(CodingUiState())
    val codingUiState: StateFlow<CodingUiState> = combine(
        _codingState,
        repo.codeProjects
    ) { state, projects ->
        state.copy(savedProjects = projects)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CodingUiState())

    private val _promptState = MutableStateFlow(PromptUiState())
    val promptUiState: StateFlow<PromptUiState> = combine(
        _promptState,
        repo.promptArtifacts
    ) { state, saved ->
        state.copy(savedPrompts = saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PromptUiState())

    val homeUiState: StateFlow<HomeUiState> = combine(
        combine(
            liveClient.connectionState,
            liveClient.isSpeaking,
            audioEngine.inputLevel,
            audioEngine.outputLevel,
            _isThinking
        ) { conn, speaking, inLevel, outLevel, thinking ->
            LiveTelemetry(conn, speaking, inLevel, outLevel, thinking)
        },
        combine(
            _liveCaption,
            _statusNotice,
            settings,
            wakeStatus
        ) { caption, notice, s, wake ->
            UiStringsBundle(caption, notice, s, wake)
        },
        combine(
            _pendingDeleteScope,
            _pendingDeletePrompt,
            _pendingCleanupCount,
            _pendingDialAction
        ) { scope, prompt, count, dial ->
            ConfirmBundle(scope, prompt, count, dial)
        }
    ) { live, strings, confirm ->
        val orbState = when {
            live.conn == LiveConnectionState.RECONNECTING -> OrbVisualState.RECONNECTING
            live.conn == LiveConnectionState.ERROR -> OrbVisualState.ERROR
            live.speaking -> OrbVisualState.SPEAKING
            live.thinking || live.conn == LiveConnectionState.CONNECTING -> OrbVisualState.THINKING
            live.conn == LiveConnectionState.READY -> OrbVisualState.LISTENING
            strings.wake == VoskWakeStatus.LISTENING -> OrbVisualState.WAKE_ARMED
            else -> OrbVisualState.STANDBY
        }

        val audioLevel = when (orbState) {
            OrbVisualState.SPEAKING -> live.outLevel.coerceAtLeast(0.12f)
            OrbVisualState.LISTENING -> live.inLevel
            else -> 0f
        }

        val isLiveActive = live.conn == LiveConnectionState.READY ||
            live.conn == LiveConnectionState.CONNECTING ||
            live.conn == LiveConnectionState.RECONNECTING

        val wakeLabel = if (strings.wake == VoskWakeStatus.LISTENING) {
            "Listening offline for \"Hey Jarvis\""
        } else ""

        HomeUiState(
            orbState = orbState,
            audioLevel = audioLevel,
            liveCaption = strings.caption,
            statusNotice = strings.notice,
            isLiveActive = isLiveActive,
            wakeStatusLabel = wakeLabel,
            settings = strings.settings,
            pendingDeleteScope = confirm.scope,
            pendingDeletePrompt = confirm.prompt,
            pendingCleanupCount = confirm.count,
            pendingDialAction = confirm.dial
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        observeLiveEvents()
        observeWakeTriggers()
        checkCleanupReminder()
    }

    private fun observeLiveEvents() {
        viewModelScope.launch {
            liveClient.events.collect { event ->
                when (event) {
                    is LiveEvent.UserTranscript -> {
                        _liveCaption.value = event.text
                    }
                    is LiveEvent.AssistantTranscript -> {
                        _liveCaption.value = event.text
                    }
                    LiveEvent.TurnComplete -> {
                        val lastText = _liveCaption.value
                        val sid = activeVoiceSessionId
                        if (sid != null && lastText.isNotBlank()) {
                            repo.recordMessage(sid, "JARVIS", lastText)
                        }
                    }
                    LiveEvent.Interrupted -> {
                        _statusNotice.value = "Interrupted — listening"
                    }
                    LiveEvent.TimeoutDisconnect -> {
                        _statusNotice.value = "Paused after 10s of silence"
                        _liveCaption.value = ""
                    }
                    is LiveEvent.Error -> {
                        _statusNotice.value = event.message
                    }
                    is LiveEvent.StatusNote -> {
                        _statusNotice.value = event.message
                    }
                }
            }
        }
    }

    private fun observeWakeTriggers() {
        viewModelScope.launch {
            app.wakeTriggers.collect { phrase ->
                _statusNotice.value = "Wake detected: \"$phrase\""
                if (settings.value.hasApiKey) {
                    startLiveVoice()
                }
            }
        }
    }

    private fun checkCleanupReminder() {
        viewModelScope.launch {
            val s = settings.value
            if (s.cleanupReminderDays <= 0) return@launch
            val now = System.currentTimeMillis()
            val minGapMs = s.cleanupReminderDays * JarvisRepository.DAY_MS
            if (s.lastCleanupPromptMs > 0L && now - s.lastCleanupPromptMs < minGapMs) return@launch
            val oldSessions = repo.getOldSessionsPendingCleanup(s.cleanupReminderDays)
            if (oldSessions.isNotEmpty()) {
                _pendingCleanupCount.value = oldSessions.size
                _pendingDeleteScope.value = HistoryDeleteScope.OLDER
                _pendingDeletePrompt.value =
                    "Sir, aapki purani conversation history (${oldSessions.size} chat(s), ${s.cleanupReminderDays}+ din purani) delete karni hai kya?"
                repo.securePreferences.markCleanupPromptShown(now)
            }
        }
    }

    fun consumePendingRoute() {
        _pendingNavigateRoute.value = null
    }

    fun startLiveVoice() {
        val apiKey = repo.securePreferences.getApiKey()
        if (apiKey.isBlank()) {
            _statusNotice.value = "Add your Gemini API key in Settings first."
            return
        }
        viewModelScope.launch {
            val s = settings.value
            if (s.historySavingEnabled) {
                activeVoiceSessionId = repo.createSession("Voice Session", s.preferredLanguage.name)
            }
            val sysInst = memoryManager.buildSystemInstruction(s.preferredLanguage, s.linuxCodingModeDefault)
            _liveCaption.value = ""
            _statusNotice.value = "Connecting live voice..."
            liveClient.startSession(
                LiveSessionConfig(
                    apiKey = apiKey,
                    model = s.liveModel,
                    voice = s.voice,
                    systemInstruction = sysInst,
                    inactivityTimeoutSeconds = s.inactivityTimeoutSeconds
                )
            )
        }
    }

    fun stopLiveOrAudio() {
        liveClient.stopSession()
        _isThinking.value = false
        _statusNotice.value = "Stopped"
    }

    fun previewVoice(voice: JarvisVoice) {
        val apiKey = repo.securePreferences.getApiKey()
        if (apiKey.isBlank()) {
            _statusNotice.value = "Add your Gemini API key in Settings to preview voices."
            return
        }
        viewModelScope.launch {
            val s = settings.value
            val sample = when (s.preferredLanguage) {
                PreferredLanguage.HINDI -> "नमस्ते, मैं जार्विस हूँ। यह ${voice.apiName} आवाज़ का लाइव प्रीव्यू है।"
                PreferredLanguage.HINGLISH -> "Hello Sir, main Jarvis hoon. Ye ${voice.apiName} voice ka live preview hai."
                else -> "Hello Sir, I am Jarvis. This is a live preview of the ${voice.apiName} voice."
            }
            liveClient.startVoicePreview(
                config = LiveSessionConfig(
                    apiKey = apiKey,
                    model = s.liveModel,
                    voice = voice,
                    systemInstruction = "Read the user's greeting naturally once and stop."
                ),
                sampleText = sample
            )
        }
    }

    fun sendTypedCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return

        viewModelScope.launch {
            val s = settings.value
            val sessionId = if (s.historySavingEnabled) {
                activeVoiceSessionId ?: repo.createSession(cmd.take(40), s.preferredLanguage.name).also {
                    activeVoiceSessionId = it
                }
            } else null
            if (sessionId != null) repo.recordMessage(sessionId, "USER", cmd)

            // 1. Check history & memory voice commands
            when (val memRes = memoryManager.parseAndHandleCommand(cmd)) {
                is MemoryCommandResult.ShowHistory -> {
                    _statusNotice.value = memRes.message
                    _pendingNavigateRoute.value = "history"
                    return@launch
                }
                is MemoryCommandResult.ConfirmDeleteScope -> {
                    _pendingDeleteScope.value = memRes.scope
                    _pendingDeletePrompt.value = memRes.prompt
                    return@launch
                }
                is MemoryCommandResult.DisabledHistorySaving -> {
                    _liveCaption.value = memRes.message
                    return@launch
                }
                is MemoryCommandResult.SavedMemory -> {
                    _liveCaption.value = memRes.reply
                    if (sessionId != null) repo.recordMessage(sessionId, "JARVIS", memRes.reply, "Verified memory write")
                    return@launch
                }
                is MemoryCommandResult.ForgotMemory -> {
                    _liveCaption.value = memRes.reply
                    if (sessionId != null) repo.recordMessage(sessionId, "JARVIS", memRes.reply, "Verified memory update")
                    return@launch
                }
                MemoryCommandResult.NotAMemoryCommand -> Unit
            }

            // 2. Check direct workspace routing commands
            val lower = cmd.lowercase()
            if (lower.contains("master prompt") || lower.contains("prompt banao") || lower.contains("prompt likho")) {
                _promptState.update { it.copy(ideaText = cmd) }
                _pendingNavigateRoute.value = "prompts"
                return@launch
            }
            if (lower.contains("kali linux") || lower.contains("linux coding") || lower.contains("bash script")) {
                _codingState.update {
                    it.copy(
                        linuxMode = true,
                        selectedLanguage = if (lower.contains("bash")) ProgrammingLanguage.BASH else ProgrammingLanguage.PYTHON,
                        promptText = cmd
                    )
                }
                _pendingNavigateRoute.value = "coding"
                return@launch
            }
            if (lower.contains("code likho") || lower.contains("error fix") || lower.contains("android app ka code")) {
                _codingState.update {
                    it.copy(
                        selectedMode = if (lower.contains("error fix")) CodingMode.DEBUG else CodingMode.GENERATE,
                        promptText = cmd
                    )
                }
                _pendingNavigateRoute.value = "coding"
                return@launch
            }

            // 3. Check quick native phone commands
            if (lower.contains("flashlight on") || lower.contains("torch on")) {
                val r = phoneController.setFlashlight(true)
                _torchEnabled.value = phoneController.isTorchEnabled()
                _liveCaption.value = r.message
                return@launch
            }
            if (lower.contains("flashlight off") || lower.contains("torch off")) {
                val r = phoneController.setFlashlight(false)
                _torchEnabled.value = phoneController.isTorchEnabled()
                _liveCaption.value = r.message
                return@launch
            }
            if (lower.startsWith("open ")) {
                val target = cmd.removePrefix("open ").removePrefix("Open ").trim()
                val res = if (target.contains(".") && !target.contains(" ")) {
                    phoneController.openWebsite(target)
                } else {
                    phoneController.openAppByName(target)
                }
                _liveCaption.value = res.message
                return@launch
            }

            // 4. Send to active live WebSocket or REST Gemini fallback
            if (liveClient.connectionState.value == LiveConnectionState.READY) {
                liveClient.sendTextTurn(cmd)
                _liveCaption.value = cmd
                return@launch
            }

            val apiKey = repo.securePreferences.getApiKey()
            if (apiKey.isBlank()) {
                _statusNotice.value = "Add your Gemini API key in Settings to get AI responses."
                return@launch
            }
            _isThinking.value = true
            _liveCaption.value = ""
            val sysInst = memoryManager.buildSystemInstruction(s.preferredLanguage, s.linuxCodingModeDefault)
            when (val res = app.restClient.generate(apiKey, s.textModel, sysInst, cmd)) {
                is GeminiTextResult.Success -> {
                    _liveCaption.value = res.text
                    if (sessionId != null) repo.recordMessage(sessionId, "JARVIS", res.text)
                }
                is GeminiTextResult.Error -> {
                    _statusNotice.value = res.message
                }
            }
            _isThinking.value = false
        }
    }

    // --- Theme & Settings ---
    fun toggleTheme() {
        val next = if (settings.value.themeMode == JarvisThemeMode.BLACK) {
            JarvisThemeMode.WHITE
        } else {
            JarvisThemeMode.BLACK
        }
        repo.securePreferences.setThemeMode(next)
    }

    fun setThemeMode(mode: JarvisThemeMode) = repo.securePreferences.setThemeMode(mode)
    fun setOrbModelStyle(style: com.jarvis.assistant.ui.orb.OrbModelStyle) =
        repo.securePreferences.setOrbModelStyle(style)
    fun cycleOrbModelStyle() =
        repo.securePreferences.setOrbModelStyle(settings.value.orbModelStyle.next())
    fun saveApiKey(key: String): Boolean = repo.securePreferences.saveApiKey(key)
    fun clearApiKey() = repo.securePreferences.clearApiKey()
    fun setLiveModel(model: String) = repo.securePreferences.setLiveModel(model)
    fun setTextModel(model: String) = repo.securePreferences.setTextModel(model)
    fun setVoice(voice: JarvisVoice) = repo.securePreferences.setVoice(voice)
    fun setPreferredLanguage(lang: PreferredLanguage) = repo.securePreferences.setPreferredLanguage(lang)
    fun setHistorySavingEnabled(enabled: Boolean) = repo.securePreferences.setHistorySavingEnabled(enabled)
    fun setCleanupReminderDays(days: Int) = repo.securePreferences.setCleanupReminderDays(days)

    fun toggleWakeWord(enabled: Boolean) {
        repo.securePreferences.setWakeWordEnabled(enabled)
        if (enabled) {
            JarvisWakeService.start(app)
        } else {
            JarvisWakeService.stop(app)
        }
    }

    fun importVoskModelZip(uri: Uri) {
        viewModelScope.launch {
            _statusNotice.value = "Importing offline Vosk model..."
            val res = wakeManager.importModelZip(uri)
            res.onSuccess { path ->
                repo.securePreferences.setVoskModelPath(path)
                _statusNotice.value = "Vosk model installed. Ready for wake word."
                if (settings.value.wakeWordEnabled) {
                    JarvisWakeService.start(app)
                }
            }.onFailure { err ->
                _statusNotice.value = err.localizedMessage ?: "Vosk import failed."
            }
        }
    }

    // --- Coding Workspace Actions ---
    fun updateCodingMode(mode: CodingMode) = _codingState.update { it.copy(selectedMode = mode) }
    fun updateCodingLanguage(lang: ProgrammingLanguage) = _codingState.update { it.copy(selectedLanguage = lang) }
    fun updateConvertTarget(lang: ProgrammingLanguage) = _codingState.update { it.copy(convertTargetLanguage = lang) }
    fun updateLinuxMode(enabled: Boolean) {
        _codingState.update { it.copy(linuxMode = enabled) }
        repo.securePreferences.setLinuxCodingModeDefault(enabled)
    }
    fun updateCodingPrompt(text: String) = _codingState.update { it.copy(promptText = text) }
    fun updateCodingSource(text: String) = _codingState.update { it.copy(sourceCodeInput = text) }
    fun selectCodingFile(idx: Int) = _codingState.update { it.copy(selectedFileIndex = idx) }

    fun runCodingTask() {
        val current = _codingState.value
        if (current.promptText.isBlank()) return
        viewModelScope.launch {
            _codingState.update { it.copy(isGenerating = true, errorMessage = "") }
            val result = codingEngine.runCodingTask(
                mode = current.selectedMode,
                language = current.selectedLanguage,
                linuxMode = current.linuxMode,
                userRequest = current.promptText,
                existingCode = current.sourceCodeInput,
                targetLanguageForConvert = if (current.selectedMode == CodingMode.CONVERT) current.convertTargetLanguage else null
            )
            result.onSuccess { resp ->
                _codingState.update {
                    it.copy(
                        isGenerating = false,
                        rawOutput = resp.rawOutput,
                        files = resp.files,
                        selectedFileIndex = 0,
                        verificationStatus = resp.verificationStatus,
                        errorMessage = ""
                    )
                }
            }.onFailure { err ->
                _codingState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = err.localizedMessage ?: "Code generation failed."
                    )
                }
            }
        }
    }

    fun saveCurrentCodeProject() {
        val st = _codingState.value
        if (st.rawOutput.isBlank()) return
        viewModelScope.launch {
            codingEngine.saveProject(
                title = st.promptText.take(48).ifBlank { "${st.selectedLanguage.label} Project" },
                language = st.selectedLanguage,
                linuxMode = st.linuxMode,
                promptSummary = st.promptText,
                files = st.files,
                verificationStatus = st.verificationStatus,
                notes = st.rawOutput.take(300)
            )
        }
    }

    fun loadCodeProject(project: CodeProjectEntity) {
        val files = CodingEngine.deserializeFiles(project.filesJson)
        val lang = ProgrammingLanguage.entries.firstOrNull { it.label.equals(project.language, true) }
            ?: ProgrammingLanguage.PYTHON
        _codingState.update {
            it.copy(
                selectedLanguage = lang,
                linuxMode = project.linuxMode,
                promptText = project.promptSummary,
                files = files,
                selectedFileIndex = 0,
                rawOutput = files.joinToString("\n\n") { f -> "### FILE: ${f.path}\n```${f.language}\n${f.content}\n```" }
                    .ifBlank { project.notes },
                verificationStatus = project.verificationStatus,
                errorMessage = ""
            )
        }
    }

    fun deleteCodeProject(id: Long) {
        viewModelScope.launch { repo.deleteCodeProject(id) }
    }

    // --- Prompt Studio Actions ---
    fun updatePromptCategory(cat: PromptCategory) = _promptState.update { it.copy(selectedCategory = cat) }
    fun updatePromptLanguage(lang: PromptOutputLanguage) = _promptState.update { it.copy(selectedLanguage = lang) }
    fun updatePromptIdea(text: String) = _promptState.update { it.copy(ideaText = text) }
    fun updateExistingPrompt(text: String) = _promptState.update { it.copy(existingPromptText = text) }
    fun updateExtraFeatures(text: String) = _promptState.update { it.copy(extraFeaturesText = text) }
    fun updateGeneratedPromptText(text: String) = _promptState.update { it.copy(generatedOutput = text) }

    fun generateMasterPrompt() {
        val st = _promptState.value
        if (st.ideaText.isBlank() && st.existingPromptText.isBlank()) return
        viewModelScope.launch {
            _promptState.update { it.copy(isGenerating = true, errorMessage = "") }
            val result = promptEngine.generatePrompt(
                category = st.selectedCategory,
                language = st.selectedLanguage,
                userIdea = st.ideaText,
                existingPromptToImprove = st.existingPromptText,
                extraFeatures = st.extraFeaturesText
            )
            result.onSuccess { out ->
                _promptState.update {
                    it.copy(
                        isGenerating = false,
                        generatedTitle = out.title,
                        generatedOutput = out.fullStructuredPrompt,
                        negativePrompt = out.negativePrompt,
                        clarifyingQuestions = out.missingInfoQuestions,
                        errorMessage = ""
                    )
                }
            }.onFailure { err ->
                _promptState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = err.localizedMessage ?: "Prompt generation failed."
                    )
                }
            }
        }
    }

    fun saveCurrentPrompt() {
        val st = _promptState.value
        if (st.generatedOutput.isBlank()) return
        viewModelScope.launch {
            promptEngine.saveArtifact(
                title = st.generatedTitle.ifBlank { "${st.selectedCategory.label} Prompt" },
                category = st.selectedCategory,
                language = st.selectedLanguage,
                rawRequest = st.ideaText,
                structuredPrompt = st.generatedOutput,
                negativePrompt = st.negativePrompt
            )
        }
    }

    fun loadPromptArtifact(artifact: PromptArtifactEntity) {
        val cat = PromptCategory.entries.firstOrNull { it.label.equals(artifact.category, true) }
            ?: PromptCategory.MASTER_PROMPT
        val lang = PromptOutputLanguage.entries.firstOrNull { it.label.equals(artifact.language, true) }
            ?: PromptOutputLanguage.ENGLISH
        _promptState.update {
            it.copy(
                selectedCategory = cat,
                selectedLanguage = lang,
                ideaText = artifact.rawRequest,
                generatedTitle = artifact.title,
                generatedOutput = artifact.structuredPrompt,
                negativePrompt = artifact.negativePrompt,
                errorMessage = ""
            )
        }
    }

    fun deletePromptArtifact(id: Long) {
        viewModelScope.launch { repo.deletePromptArtifact(id) }
    }

    // --- History & Memory Actions (Verified Deletion!) ---
    fun updateHistorySearch(query: String) { _historySearchQuery.value = query }
    fun openSessionDetail(id: Long) { _activeDetailSessionId.value = id }
    fun closeSessionDetail() { _activeDetailSessionId.value = null }

    fun confirmPendingHistoryDelete() {
        val scope = _pendingDeleteScope.value ?: return
        _pendingDeleteScope.value = null
        viewModelScope.launch {
            val res = when (scope) {
                HistoryDeleteScope.TODAY -> repo.deleteTodaySessionsVerified()
                HistoryDeleteScope.OLDER -> repo.deleteOlderThanVerified(settings.value.cleanupReminderDays.coerceAtLeast(1))
                HistoryDeleteScope.ALL -> repo.deleteAllSessionsVerified()
            }
            val msg = if (res.success) {
                "Verified: Deleted ${res.deletedCount} item(s) (${res.scopeDescription}). Remaining matching: ${res.verifiedRemaining}. Memories intact."
            } else {
                "Deletion verification incomplete. ${res.verifiedRemaining} item(s) still remain."
            }
            _historyVerificationBanner.value = msg
            _statusNotice.value = msg
        }
    }

    fun dismissPendingHistoryDelete() {
        _pendingDeleteScope.value = null
        _statusNotice.value = "History kept safely. Jarvis will remind you later."
    }

    fun deleteSessionsConfirmed(ids: List<Long>) {
        viewModelScope.launch {
            val res = repo.deleteSessionsVerified(ids)
            _activeDetailSessionId.value = null
            _historyVerificationBanner.value =
                if (res.success) "Verified: Deleted ${res.deletedCount} conversation(s). Remaining selected: 0."
                else "Partial deletion: ${res.verifiedRemaining} still present."
        }
    }

    fun deleteTodayConfirmed() {
        viewModelScope.launch {
            val res = repo.deleteTodaySessionsVerified()
            _historyVerificationBanner.value =
                if (res.success) "Verified: Cleared ${res.deletedCount} conversation(s) from today."
                else "Incomplete cleanup: ${res.verifiedRemaining} remain."
        }
    }

    fun deleteAllHistoryConfirmed() {
        viewModelScope.launch {
            val res = repo.deleteAllSessionsVerified()
            _activeDetailSessionId.value = null
            _historyVerificationBanner.value =
                if (res.success) "Verified: All conversation history deleted (${res.deletedCount}). Saved memories untouched."
                else "Incomplete cleanup: ${res.verifiedRemaining} remain."
        }
    }

    fun addMemory(label: String, value: String, category: String) {
        viewModelScope.launch { repo.saveMemory(label, value, category) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repo.deleteMemoryVerified(id) }
    }

    // --- Phone Control Actions ---
    fun toggleFlashlight(enable: Boolean) {
        viewModelScope.launch {
            val res = phoneController.setFlashlight(enable)
            _torchEnabled.value = phoneController.isTorchEnabled()
            _phoneResultMessage.value = res.message
        }
    }

    fun adjustVolume(deltaPercent: Int) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.adjustVolume(deltaPercent).message
        }
    }

    fun triggerMediaAction(action: PhoneController.MediaControlAction) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.mediaControl(action).message
        }
    }

    fun openApp(name: String) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.openAppByName(name).message
        }
    }

    fun openWebsite(url: String) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.openWebsite(url).message
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.setAlarm(hour, minute, label).message
        }
    }

    fun setTimer(seconds: Int) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.setTimer(seconds).message
        }
    }

    fun requestCallContact(name: String) {
        viewModelScope.launch {
            val res = phoneController.prepareCallContact(name)
            _phoneResultMessage.value = res.message
            val action = res.pendingAction
            if (res.requiresConfirmation && action is PendingPhoneAction.DialContact) {
                _pendingDialAction.value = action
            }
        }
    }

    fun confirmDialContact() {
        val action = _pendingDialAction.value ?: return
        _pendingDialAction.value = null
        viewModelScope.launch {
            val res = phoneController.executeConfirmedDial(action)
            _phoneResultMessage.value = res.message
            _statusNotice.value = res.message
        }
    }

    fun dismissDialContact() {
        _pendingDialAction.value = null
        _phoneResultMessage.value = "Call cancelled."
    }

    fun a11yScroll(forward: Boolean) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.accessibilityScroll(forward).message
        }
    }

    fun a11yTap(label: String) {
        viewModelScope.launch {
            _phoneResultMessage.value = phoneController.accessibilityTap(label).message
        }
    }

    fun clearPhoneLogs() {
        viewModelScope.launch { repo.clearPhoneLogs() }
    }

    fun openAccessibilitySettings() = phoneController.openAccessibilitySettings()
    fun openBatteryOptimizationSettings() = phoneController.openBatteryOptimizationSettings()

    override fun onCleared() {
        liveClient.stopSession()
        super.onCleared()
    }

    private data class LiveTelemetry(
        val conn: LiveConnectionState,
        val speaking: Boolean,
        val inLevel: Float,
        val outLevel: Float,
        val thinking: Boolean
    )

    private data class UiStringsBundle(
        val caption: String,
        val notice: String,
        val settings: JarvisSettings,
        val wake: VoskWakeStatus
    )

    private data class ConfirmBundle(
        val scope: HistoryDeleteScope?,
        val prompt: String,
        val count: Int,
        val dial: PendingPhoneAction.DialContact?
    )
}
