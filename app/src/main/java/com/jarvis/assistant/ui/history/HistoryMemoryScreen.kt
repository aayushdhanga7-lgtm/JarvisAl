package com.jarvis.assistant.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.data.ConversationMessage
import com.jarvis.assistant.data.ConversationSession
import com.jarvis.assistant.data.MemoryItem
import com.jarvis.assistant.ui.components.JarvisMonochromeCard
import com.jarvis.assistant.ui.components.JarvisStatusBadge
import com.jarvis.assistant.ui.components.JarvisSubScreenTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryMemoryScreen(
    sessions: List<ConversationSession>,
    memories: List<MemoryItem>,
    selectedSessionMessages: List<ConversationMessage>,
    activeSessionId: Long?,
    searchQuery: String,
    historySavingEnabled: Boolean,
    lastVerificationBanner: String,
    onBack: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenSession: (Long) -> Unit,
    onCloseSessionDetail: () -> Unit,
    onDeleteSessionsConfirmed: (List<Long>) -> Unit,
    onDeleteTodayConfirmed: () -> Unit,
    onDeleteAllConfirmed: () -> Unit,
    onAddMemory: (label: String, value: String, category: String) -> Unit,
    onDeleteMemory: (Long) -> Unit
) {
    BackHandler {
        if (activeSessionId != null) onCloseSessionDetail() else onBack()
    }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = History, 1 = Long-Term Memory
    val selectedIds = remember { mutableStateListOf<Long>() }
    var pendingConfirmDialog by remember { mutableStateOf<DeleteConfirmKind?>(null) }

    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var memLabel by remember { mutableStateOf("") }
    var memValue by remember { mutableStateOf("") }
    var memCategory by remember { mutableStateOf("PREFERENCE") }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (activeSessionId != null) {
                val activeSession = sessions.firstOrNull { it.id == activeSessionId }
                JarvisSubScreenTopBar(
                    title = activeSession?.title ?: "Conversation",
                    subtitle = "${selectedSessionMessages.size} message(s)",
                    onBack = onCloseSessionDetail,
                    trailing = {
                        IconButton(onClick = { pendingConfirmDialog = DeleteConfirmKind.Single(activeSessionId) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete conversation")
                        }
                    }
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(selectedSessionMessages, key = { it.id }) { msg ->
                        JarvisMonochromeCard {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                JarvisStatusBadge(label = msg.role, active = msg.role == "USER")
                                Text(
                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(msg.text, style = MaterialTheme.typography.bodyLarge)
                            if (msg.verifiedNote.isNotBlank()) {
                                Text(
                                    msg.verifiedNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                JarvisSubScreenTopBar(
                    title = "History & Memory",
                    subtitle = if (historySavingEnabled) "Encrypted local saving ON" else "History saving PAUSED",
                    onBack = onBack
                )

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.widthIn(max = 820.dp)
                ) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        text = { Text("HISTORY (${sessions.size})", style = MaterialTheme.typography.labelLarge) }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("MEMORY (${memories.size})", style = MaterialTheme.typography.labelLarge) }
                    )
                }

                if (lastVerificationBanner.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 820.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            lastVerificationBanner,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (activeTab == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChanged,
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            placeholder = { Text("Search conversations...") },
                            singleLine = true,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_search_input")
                        )

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedIds.isNotEmpty()) {
                                Button(
                                    onClick = { pendingConfirmDialog = DeleteConfirmKind.Selected(selectedIds.toList()) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("DELETE (${selectedIds.size})", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { pendingConfirmDialog = DeleteConfirmKind.Today },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("CLEAR TODAY", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { pendingConfirmDialog = DeleteConfirmKind.All },
                                    enabled = sessions.isNotEmpty(),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("DELETE ALL", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (sessions.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "No conversation history found.\nYour voice and typed chats appear here when saving is enabled.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(sessions, key = { it.id }) { session ->
                                    val isChecked = session.id in selectedIds
                                    val dateStr = remember(session.updatedAt) {
                                        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(session.updatedAt))
                                    }
                                    Surface(
                                        onClick = { onOpenSession(session.id) },
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    if (checked) selectedIds.add(session.id) else selectedIds.remove(session.id)
                                                }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(session.title, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "$dateStr · ${session.messageCount} msg(s) · ${session.language}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { pendingConfirmDialog = DeleteConfirmKind.Single(session.id) }
                                            ) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete conversation", modifier = Modifier.size(19.dp))
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(24.dp)) }
                            }
                        }
                    }
                } else {
                    // Long-Term User-Approved Memory (Separate from history!)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                            .padding(16.dp)
                    ) {
                        JarvisMonochromeCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Saved Long-Term Memory", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Stored separately from temporary chat history. Clearing history never deletes your approved memories.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { showAddMemoryDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_memory_button")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ADD", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        if (memories.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "No saved memories yet.\nSay \"Jarvis, ye baat yaad rakho...\" or tap ADD.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(memories, key = { it.id }) { mem ->
                                    JarvisMonochromeCard {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                JarvisStatusBadge(label = mem.category, active = false)
                                                Text(mem.label, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    mem.value,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Forget memory", modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                                item { Spacer(Modifier.height(24.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit Confirmation Dialog before ANY history deletion
    val confirm = pendingConfirmDialog
    if (confirm != null) {
        val description = when (confirm) {
            is DeleteConfirmKind.Single -> "Permanently delete this conversation? Saved memories remain untouched."
            is DeleteConfirmKind.Selected -> "Permanently delete ${confirm.ids.size} selected conversation(s)? Saved memories remain untouched."
            DeleteConfirmKind.Today -> "Permanently delete today's conversation history? Saved memories remain untouched."
            DeleteConfirmKind.All -> "Permanently delete ALL conversation history? Saved memories will NOT be deleted."
        }
        AlertDialog(
            onDismissRequest = { pendingConfirmDialog = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Confirm Deletion", style = MaterialTheme.typography.titleLarge) },
            text = { Text(description, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = {
                        when (confirm) {
                            is DeleteConfirmKind.Single -> onDeleteSessionsConfirmed(listOf(confirm.id))
                            is DeleteConfirmKind.Selected -> {
                                onDeleteSessionsConfirmed(confirm.ids)
                                selectedIds.clear()
                            }
                            DeleteConfirmKind.Today -> onDeleteTodayConfirmed()
                            DeleteConfirmKind.All -> {
                                onDeleteAllConfirmed()
                                selectedIds.clear()
                            }
                        }
                        pendingConfirmDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("CONFIRM DELETE")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmDialog = null }) {
                    Text("KEEP", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        )
    }

    if (showAddMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Add Long-Term Memory", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PREFERENCE", "FACT", "WORKFLOW").forEach { cat ->
                            FilterChip(
                                selected = memCategory == cat,
                                onClick = { memCategory = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = memLabel,
                        onValueChange = { memLabel = it },
                        label = { Text("Short Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = memValue,
                        onValueChange = { memValue = it },
                        label = { Text("What Jarvis should remember") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (memValue.isNotBlank()) {
                            onAddMemory(
                                memLabel.ifBlank { memValue.take(28) },
                                memValue,
                                memCategory
                            )
                            memLabel = ""
                            memValue = ""
                            showAddMemoryDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("SAVE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) {
                    Text("CANCEL", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        )
    }
}

private sealed interface DeleteConfirmKind {
    data class Single(val id: Long) : DeleteConfirmKind
    data class Selected(val ids: List<Long>) : DeleteConfirmKind
    data object Today : DeleteConfirmKind
    data object All : DeleteConfirmKind
}
