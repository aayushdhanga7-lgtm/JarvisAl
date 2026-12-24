package com.jarvis.assistant.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.content.ContextCompat
import com.jarvis.assistant.data.JarvisSettings
import com.jarvis.assistant.memory.HistoryDeleteScope
import com.jarvis.assistant.tools.PendingPhoneAction
import com.jarvis.assistant.ui.orb.FibonacciOrb
import com.jarvis.assistant.ui.orb.OrbVisualState

data class HomeUiState(
    val orbState: OrbVisualState = OrbVisualState.STANDBY,
    val audioLevel: Float = 0f,
    val liveCaption: String = "",
    val statusNotice: String = "",
    val isLiveActive: Boolean = false,
    val wakeStatusLabel: String = "",
    val settings: JarvisSettings = JarvisSettings(),
    val pendingDeleteScope: HistoryDeleteScope? = null,
    val pendingDeletePrompt: String = "",
    val pendingCleanupCount: Int = 0,
    val pendingDialAction: PendingPhoneAction.DialContact? = null
)

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onToggleLiveVoice: () -> Unit,
    onStopAll: () -> Unit,
    onSendTypedCommand: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onCycleOrbModel: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCoding: () -> Unit,
    onOpenPrompts: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPhoneControl: () -> Unit,
    onConfirmDeleteHistory: () -> Unit,
    onDismissDeleteHistory: () -> Unit,
    onConfirmDialContact: () -> Unit,
    onDismissDialContact: () -> Unit,
    onDismissStatusNotice: () -> Unit
) {
    val context = LocalContext.current
    var showCommandInput by remember { mutableStateOf(false) }
    var commandText by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleLiveVoice()
        }
    }

    val handleOrbTap = {
        if (uiState.isLiveActive) {
            onStopAll()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) onToggleLiveVoice()
            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Minimal monochrome header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.settings.hasApiKey) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                    )
                    Text(
                        text = "JARVIS",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Contrast,
                        contentDescription = "Switch black and white theme",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Centered 3D Fibonacci Particle Orb Stage
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                val orbSize = min(maxWidth, maxHeight * 0.72f).coerceIn(220.dp, 380.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    FibonacciOrb(
                        state = uiState.orbState,
                        audioLevel = uiState.audioLevel,
                        particleColor = MaterialTheme.colorScheme.onBackground,
                        mutedParticleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modelStyle = uiState.settings.orbModelStyle,
                        onClick = handleOrbTap,
                        modifier = Modifier
                            .size(orbSize)
                            .testTag("jarvis_orb")
                    )

                    Spacer(Modifier.height(14.dp))

                    // Current Assistant Status (Minimal Typography)
                    Text(
                        text = uiState.orbState.displayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("orb_status_label")
                    )

                    Spacer(Modifier.height(6.dp))

                    // Subtle tactile pill to cycle the 3D holographic core model (M3 Surface reserves 48dp target)
                    Surface(
                        onClick = onCycleOrbModel,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.testTag("cycle_orb_model_chip")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "${uiState.settings.orbModelStyle.label}  ·  3D",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val subtitle = when {
                        uiState.liveCaption.isNotBlank() -> uiState.liveCaption
                        uiState.statusNotice.isNotBlank() -> uiState.statusNotice
                        !uiState.settings.hasApiKey -> "Add your Gemini API key in Settings to activate live voice"
                        uiState.wakeStatusLabel.isNotBlank() -> uiState.wakeStatusLabel
                        else -> "Tap orb to speak  ·  ${uiState.settings.voice.apiName}"
                    }

                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .padding(horizontal = 12.dp)
                    )

                    Spacer(Modifier.height(16.dp))

                    // Single clean action button when live or offline-key-missing
                    AnimatedVisibility(
                        visible = uiState.isLiveActive,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        OutlinedButton(
                            onClick = onStopAll,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("STOP", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (!uiState.isLiveActive && !uiState.settings.hasApiKey) {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("configure_key_button")
                        ) {
                            Text("CONFIGURE KEY", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Optional expandable typed command bar (Hindi/English/Hinglish/Phone/Memory commands)
            AnimatedVisibility(visible = showCommandInput) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        placeholder = {
                            Text(
                                "Ask Jarvis or command...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank()) {
                                    onSendTypedCommand(commandText)
                                    commandText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_command_input")
                    )
                    Surface(
                        onClick = {
                            if (commandText.isNotBlank()) {
                                onSendTypedCommand(commandText)
                                commandText = ""
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_command_send")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send command",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Subtle monochrome bottom utility dock
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HomeDockIcon(
                        icon = Icons.Outlined.Code,
                        label = "Code",
                        onClick = onOpenCoding,
                        tag = "dock_coding"
                    )
                    HomeDockIcon(
                        icon = Icons.Outlined.AutoAwesome,
                        label = "Prompts",
                        onClick = onOpenPrompts,
                        tag = "dock_prompts"
                    )
                    HomeDockIcon(
                        icon = if (uiState.isLiveActive) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        label = if (uiState.isLiveActive) "Mute" else "Voice",
                        onClick = handleOrbTap,
                        highlighted = uiState.isLiveActive,
                        tag = "dock_voice"
                    )
                    HomeDockIcon(
                        icon = Icons.Outlined.History,
                        label = "History",
                        onClick = onOpenHistory,
                        tag = "dock_history"
                    )
                    HomeDockIcon(
                        icon = Icons.Outlined.PhoneAndroid,
                        label = "Control",
                        onClick = onOpenPhoneControl,
                        tag = "dock_control"
                    )
                    HomeDockIcon(
                        icon = Icons.Outlined.Keyboard,
                        label = "Type",
                        onClick = { showCommandInput = !showCommandInput },
                        highlighted = showCommandInput,
                        tag = "dock_type"
                    )
                }
            }
        }
    }

    // Confirmation-gated History Deletion Reminder / Voice Command Dialog
    if (uiState.pendingDeleteScope != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteHistory,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    "Confirm History Cleanup",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Text(
                    text = uiState.pendingDeletePrompt.ifBlank {
                        "Sir, aapki purani conversation history delete karni hai kya? Saved long-term memories will NOT be deleted."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDeleteHistory,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("confirm_delete_history_btn")
                ) {
                    Text("DELETE")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteHistory,
                    modifier = Modifier.testTag("cancel_delete_history_btn")
                ) {
                    Text("KEEP", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        )
    }

    // Confirmation-gated Dial Contact Dialog
    val dial = uiState.pendingDialAction
    if (dial != null) {
        AlertDialog(
            onDismissRequest = onDismissDialContact,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    "Confirm Call",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Text(
                    "Open dialer to call ${dial.displayName} (${dial.phoneNumber})?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDialContact,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("OPEN DIALER")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDialContact) {
                    Text("CANCEL", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        )
    }
}

@Composable
private fun HomeDockIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        modifier = Modifier
            .height(48.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
