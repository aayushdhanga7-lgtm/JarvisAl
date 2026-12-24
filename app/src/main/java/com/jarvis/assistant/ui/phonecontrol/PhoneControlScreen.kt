package com.jarvis.assistant.ui.phonecontrol

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Launch
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VolumeDown
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jarvis.assistant.data.PhoneActionLogEntity
import com.jarvis.assistant.service.JarvisAccessibilityService
import com.jarvis.assistant.tools.PhoneController
import com.jarvis.assistant.ui.components.JarvisMonochromeCard
import com.jarvis.assistant.ui.components.JarvisSectionLabel
import com.jarvis.assistant.ui.components.JarvisStatusBadge
import com.jarvis.assistant.ui.components.JarvisSubScreenTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhoneControlScreen(
    logs: List<PhoneActionLogEntity>,
    torchEnabled: Boolean,
    lastResultMessage: String,
    onBack: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleFlashlight: (Boolean) -> Unit,
    onAdjustVolume: (Int) -> Unit,
    onMediaAction: (PhoneController.MediaControlAction) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenWebsite: (String) -> Unit,
    onSetAlarm: (Int, Int, String) -> Unit,
    onSetTimer: (Int) -> Unit,
    onCallContact: (String) -> Unit,
    onAccessibilityScroll: (Boolean) -> Unit,
    onAccessibilityTap: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val a11yEnabled = JarvisAccessibilityService.isConnected()

    var appQuery by remember { mutableStateOf("") }
    var websiteQuery by remember { mutableStateOf("") }
    var contactQuery by remember { mutableStateOf("") }
    var tapLabel by remember { mutableStateOf("") }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && contactQuery.isNotBlank()) onCallContact(contactQuery)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisSubScreenTopBar(
                title = "Phone Control",
                subtitle = if (a11yEnabled) "Accessibility Connected" else "Native APIs Ready",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (lastResultMessage.isNotBlank()) {
                    item {
                        JarvisMonochromeCard {
                            Text("VERIFIED RESULT", style = MaterialTheme.typography.labelSmall)
                            Text(lastResultMessage, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // Security Shield Notice
                item {
                    JarvisMonochromeCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Protected Apps Strictly Blocked", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Banking, UPI, payment, wallet, authenticator, and password manager apps can never be opened or automated.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Quick Native Hardware Controls
                item {
                    JarvisSectionLabel("Direct Native Controls")
                    JarvisMonochromeCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onToggleFlashlight(!torchEnabled) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (torchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = if (torchEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("control_flashlight")
                            ) {
                                Icon(Icons.Outlined.FlashlightOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (torchEnabled) "TORCH ON" else "TORCH OFF", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onAdjustVolume(-15) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.VolumeDown, contentDescription = "Volume down", modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { onAdjustVolume(15) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.VolumeUp, contentDescription = "Volume up", modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onMediaAction(PhoneController.MediaControlAction.PREVIOUS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous track", modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { onMediaAction(PhoneController.MediaControlAction.PLAY_PAUSE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = "Play or pause", modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { onMediaAction(PhoneController.MediaControlAction.NEXT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.SkipNext, contentDescription = "Next track", modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onSetAlarm(7, 0, "Jarvis Wake Alarm") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ALARM 07:00", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onSetTimer(300) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("TIMER 5M", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Launch App / Website / Call Contact (with confirmation)
                item {
                    JarvisSectionLabel("Launch & Communicate")
                    JarvisMonochromeCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = appQuery,
                                onValueChange = { appQuery = it },
                                label = { Text("App Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { if (appQuery.isNotBlank()) onOpenApp(appQuery) },
                                modifier = Modifier.height(52.dp)
                            ) {
                                Icon(Icons.Outlined.Launch, contentDescription = "Open app", modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = websiteQuery,
                                onValueChange = { websiteQuery = it },
                                label = { Text("Website (https://)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { if (websiteQuery.isNotBlank()) onOpenWebsite(websiteQuery) },
                                modifier = Modifier.height(52.dp)
                            ) {
                                Icon(Icons.Outlined.Language, contentDescription = "Open website", modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = contactQuery,
                                onValueChange = { contactQuery = it },
                                label = { Text("Call Contact (Confirm)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    if (contactQuery.isNotBlank()) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.READ_CONTACTS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onCallContact(contactQuery)
                                        else contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                modifier = Modifier.height(52.dp)
                            ) {
                                Icon(Icons.Outlined.Call, contentDescription = "Call contact", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Accessibility Service Section
                item {
                    JarvisSectionLabel("Screen Automation (AccessibilityService)")
                    JarvisMonochromeCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            JarvisStatusBadge(
                                label = if (a11yEnabled) "CONNECTED" else "NOT ENABLED",
                                active = a11yEnabled
                            )
                            OutlinedButton(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("SETTINGS", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onAccessibilityScroll(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("SCROLL UP", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { onAccessibilityScroll(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("SCROLL DOWN", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tapLabel,
                                onValueChange = { tapLabel = it },
                                label = { Text("Tap Visible Label") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { if (tapLabel.isNotBlank()) onAccessibilityTap(tapLabel) },
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text("TAP", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Audit Log
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        JarvisSectionLabel("Action Audit Log (${logs.size})")
                        if (logs.isNotEmpty()) {
                            TextButton(onClick = onClearLogs) {
                                Text("CLEAR", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (logs.isEmpty()) {
                    item {
                        Text(
                            "No phone control actions recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(logs, key = { it.id }) { log ->
                        val t = remember(log.timestamp) {
                            SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.command, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "$t · ${log.toolName}${if (log.details.isNotBlank()) " · ${log.details}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                JarvisStatusBadge(label = log.status, active = log.status == "VERIFIED")
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
