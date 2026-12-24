package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.assistant.service.JarvisWakeService
import com.jarvis.assistant.ui.JarvisNavHost
import com.jarvis.assistant.ui.JarvisViewModel
import com.jarvis.assistant.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWakeIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            JarvisTheme(themeMode = settings.themeMode) {
                JarvisNavHost(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(JarvisWakeService.EXTRA_WAKE_TRIGGERED, false) == true) {
            intent.removeExtra(JarvisWakeService.EXTRA_WAKE_TRIGGERED)
            viewModel.startLiveVoice()
        }
    }
}
