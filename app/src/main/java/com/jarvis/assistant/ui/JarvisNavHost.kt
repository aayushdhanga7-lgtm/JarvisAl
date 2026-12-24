package com.jarvis.assistant.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jarvis.assistant.ui.coding.CodingWorkspaceScreen
import com.jarvis.assistant.ui.history.HistoryMemoryScreen
import com.jarvis.assistant.ui.home.HomeScreen
import com.jarvis.assistant.ui.phonecontrol.PhoneControlScreen
import com.jarvis.assistant.ui.prompts.PromptWorkspaceScreen
import com.jarvis.assistant.ui.settings.SettingsScreen

object JarvisRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val CODING = "coding"
    const val PROMPTS = "prompts"
    const val HISTORY = "history"
    const val PHONE_CONTROL = "phone_control"
}

@Composable
fun JarvisNavHost(viewModel: JarvisViewModel) {
    val navController = rememberNavController()
    val pendingRoute by viewModel.pendingNavigateRoute.collectAsStateWithLifecycle()

    LaunchedEffect(pendingRoute) {
        val route = pendingRoute
        if (!route.isNullOrBlank()) {
            navController.navigate(route) {
                launchSingleTop = true
            }
            viewModel.consumePendingRoute()
        }
    }

    NavHost(navController = navController, startDestination = JarvisRoutes.HOME) {
        composable(JarvisRoutes.HOME) {
            val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
            HomeScreen(
                uiState = homeState,
                onToggleLiveVoice = { viewModel.startLiveVoice() },
                onStopAll = { viewModel.stopLiveOrAudio() },
                onSendTypedCommand = { viewModel.sendTypedCommand(it) },
                onToggleTheme = { viewModel.toggleTheme() },
                onCycleOrbModel = { viewModel.cycleOrbModelStyle() },
                onOpenSettings = { navController.navigate(JarvisRoutes.SETTINGS) },
                onOpenCoding = { navController.navigate(JarvisRoutes.CODING) },
                onOpenPrompts = { navController.navigate(JarvisRoutes.PROMPTS) },
                onOpenHistory = { navController.navigate(JarvisRoutes.HISTORY) },
                onOpenPhoneControl = { navController.navigate(JarvisRoutes.PHONE_CONTROL) },
                onConfirmDeleteHistory = { viewModel.confirmPendingHistoryDelete() },
                onDismissDeleteHistory = { viewModel.dismissPendingHistoryDelete() },
                onConfirmDialContact = { viewModel.confirmDialContact() },
                onDismissDialContact = { viewModel.dismissDialContact() },
                onDismissStatusNotice = {}
            )
        }

        composable(JarvisRoutes.SETTINGS) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val wakeStatus by viewModel.wakeStatus.collectAsStateWithLifecycle()
            val voskError by viewModel.voskError.collectAsStateWithLifecycle()
            SettingsScreen(
                settings = settings,
                wakeStatus = wakeStatus,
                voskError = voskError,
                onBack = { navController.popBackStack() },
                onSaveApiKey = { viewModel.saveApiKey(it) },
                onClearApiKey = { viewModel.clearApiKey() },
                onSaveLiveModel = { viewModel.setLiveModel(it) },
                onSaveTextModel = { viewModel.setTextModel(it) },
                onSelectVoice = { viewModel.setVoice(it) },
                onPreviewVoice = { viewModel.previewVoice(it) },
                onSelectLanguage = { viewModel.setPreferredLanguage(it) },
                onSetThemeMode = { viewModel.setThemeMode(it) },
                onSelectOrbModel = { viewModel.setOrbModelStyle(it) },
                onToggleWakeWord = { viewModel.toggleWakeWord(it) },
                onImportVoskZip = { viewModel.importVoskModelZip(it) },
                onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                onToggleHistorySaving = { viewModel.setHistorySavingEnabled(it) },
                onSetCleanupIntervalDays = { viewModel.setCleanupReminderDays(it) },
                onOpenHistory = { navController.navigate(JarvisRoutes.HISTORY) },
                onOpenCoding = { navController.navigate(JarvisRoutes.CODING) },
                onOpenPrompts = { navController.navigate(JarvisRoutes.PROMPTS) },
                onOpenPhoneControl = { navController.navigate(JarvisRoutes.PHONE_CONTROL) }
            )
        }

        composable(JarvisRoutes.CODING) {
            val codingState by viewModel.codingUiState.collectAsStateWithLifecycle()
            CodingWorkspaceScreen(
                uiState = codingState,
                onBack = { navController.popBackStack() },
                onModeSelected = { viewModel.updateCodingMode(it) },
                onLanguageSelected = { viewModel.updateCodingLanguage(it) },
                onConvertTargetSelected = { viewModel.updateConvertTarget(it) },
                onLinuxModeChanged = { viewModel.updateLinuxMode(it) },
                onPromptChanged = { viewModel.updateCodingPrompt(it) },
                onSourceCodeChanged = { viewModel.updateCodingSource(it) },
                onGenerate = { viewModel.runCodingTask() },
                onSelectFile = { viewModel.selectCodingFile(it) },
                onSaveProject = { viewModel.saveCurrentCodeProject() },
                onLoadSavedProject = { viewModel.loadCodeProject(it) },
                onDeleteSavedProject = { viewModel.deleteCodeProject(it) }
            )
        }

        composable(JarvisRoutes.PROMPTS) {
            val promptState by viewModel.promptUiState.collectAsStateWithLifecycle()
            PromptWorkspaceScreen(
                uiState = promptState,
                onBack = { navController.popBackStack() },
                onCategorySelected = { viewModel.updatePromptCategory(it) },
                onLanguageSelected = { viewModel.updatePromptLanguage(it) },
                onIdeaChanged = { viewModel.updatePromptIdea(it) },
                onExistingPromptChanged = { viewModel.updateExistingPrompt(it) },
                onExtraFeaturesChanged = { viewModel.updateExtraFeatures(it) },
                onGeneratedOutputEdited = { viewModel.updateGeneratedPromptText(it) },
                onGenerate = { viewModel.generateMasterPrompt() },
                onSavePrompt = { viewModel.saveCurrentPrompt() },
                onLoadSavedPrompt = { viewModel.loadPromptArtifact(it) },
                onDeleteSavedPrompt = { viewModel.deletePromptArtifact(it) }
            )
        }

        composable(JarvisRoutes.HISTORY) {
            val sessions by viewModel.filteredSessions.collectAsStateWithLifecycle()
            val memories by viewModel.memories.collectAsStateWithLifecycle()
            val messages by viewModel.activeSessionMessages.collectAsStateWithLifecycle()
            val activeId by viewModel.activeDetailSessionId.collectAsStateWithLifecycle()
            val search by viewModel.historySearchQuery.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val banner by viewModel.historyVerificationBanner.collectAsStateWithLifecycle()

            HistoryMemoryScreen(
                sessions = sessions,
                memories = memories,
                selectedSessionMessages = messages,
                activeSessionId = activeId,
                searchQuery = search,
                historySavingEnabled = settings.historySavingEnabled,
                lastVerificationBanner = banner,
                onBack = { navController.popBackStack() },
                onSearchChanged = { viewModel.updateHistorySearch(it) },
                onOpenSession = { viewModel.openSessionDetail(it) },
                onCloseSessionDetail = { viewModel.closeSessionDetail() },
                onDeleteSessionsConfirmed = { viewModel.deleteSessionsConfirmed(it) },
                onDeleteTodayConfirmed = { viewModel.deleteTodayConfirmed() },
                onDeleteAllConfirmed = { viewModel.deleteAllHistoryConfirmed() },
                onAddMemory = { l, v, c -> viewModel.addMemory(l, v, c) },
                onDeleteMemory = { viewModel.deleteMemory(it) }
            )
        }

        composable(JarvisRoutes.PHONE_CONTROL) {
            val logs by viewModel.phoneLogs.collectAsStateWithLifecycle()
            val torch by viewModel.torchEnabled.collectAsStateWithLifecycle()
            val msg by viewModel.phoneResultMessage.collectAsStateWithLifecycle()
            PhoneControlScreen(
                logs = logs,
                torchEnabled = torch,
                lastResultMessage = msg,
                onBack = { navController.popBackStack() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                onToggleFlashlight = { viewModel.toggleFlashlight(it) },
                onAdjustVolume = { viewModel.adjustVolume(it) },
                onMediaAction = { viewModel.triggerMediaAction(it) },
                onOpenApp = { viewModel.openApp(it) },
                onOpenWebsite = { viewModel.openWebsite(it) },
                onSetAlarm = { h, m, l -> viewModel.setAlarm(h, m, l) },
                onSetTimer = { viewModel.setTimer(it) },
                onCallContact = { viewModel.requestCallContact(it) },
                onAccessibilityScroll = { viewModel.a11yScroll(it) },
                onAccessibilityTap = { viewModel.a11yTap(it) },
                onClearLogs = { viewModel.clearPhoneLogs() }
            )
        }
    }
}
