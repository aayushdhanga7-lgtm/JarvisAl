package com.jarvis.assistant.ui.coding

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.coding.CodeFileArtifact
import com.jarvis.assistant.coding.CodingEngine
import com.jarvis.assistant.coding.CodingMode
import com.jarvis.assistant.coding.ProgrammingLanguage
import com.jarvis.assistant.data.CodeProjectEntity
import com.jarvis.assistant.ui.components.JarvisMonochromeCard
import com.jarvis.assistant.ui.components.JarvisSectionLabel
import com.jarvis.assistant.ui.components.JarvisStatusBadge
import com.jarvis.assistant.ui.components.JarvisSubScreenTopBar
import com.jarvis.assistant.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CodingUiState(
    val selectedMode: CodingMode = CodingMode.GENERATE,
    val selectedLanguage: ProgrammingLanguage = ProgrammingLanguage.PYTHON,
    val convertTargetLanguage: ProgrammingLanguage = ProgrammingLanguage.KOTLIN,
    val linuxMode: Boolean = false,
    val promptText: String = "",
    val sourceCodeInput: String = "",
    val isGenerating: Boolean = false,
    val rawOutput: String = "",
    val files: List<CodeFileArtifact> = emptyList(),
    val selectedFileIndex: Int = 0,
    val verificationStatus: String = "NOT GENERATED",
    val errorMessage: String = "",
    val savedProjects: List<CodeProjectEntity> = emptyList()
)

@Composable
fun CodingWorkspaceScreen(
    uiState: CodingUiState,
    onBack: () -> Unit,
    onModeSelected: (CodingMode) -> Unit,
    onLanguageSelected: (ProgrammingLanguage) -> Unit,
    onConvertTargetSelected: (ProgrammingLanguage) -> Unit,
    onLinuxModeChanged: (Boolean) -> Unit,
    onPromptChanged: (String) -> Unit,
    onSourceCodeChanged: (String) -> Unit,
    onGenerate: () -> Unit,
    onSelectFile: (Int) -> Unit,
    onSaveProject: () -> Unit,
    onLoadSavedProject: (CodeProjectEntity) -> Unit,
    onDeleteSavedProject: (Long) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Editor, 1 = History

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    onSourceCodeChanged(text)
                    Toast.makeText(context, "Source file imported", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "Failed to read file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val file = uiState.files.getOrNull(uiState.selectedFileIndex)
        val contentToExport = file?.content ?: uiState.rawOutput
        if (uri != null && contentToExport.isNotBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(contentToExport)
                }
            }.onSuccess {
                Toast.makeText(context, "Exported successfully", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisSubScreenTopBar(
                title = "Coding Workspace",
                subtitle = if (uiState.linuxMode) "Linux / Kali Dev Mode Active" else uiState.selectedLanguage.label,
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
                    text = { Text("WORKSPACE", style = MaterialTheme.typography.labelLarge) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("SAVED (${uiState.savedProjects.size})", style = MaterialTheme.typography.labelLarge) }
                )
            }

            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Linux / Kali Linux General Software Dev Mode Switch
                    item {
                        JarvisMonochromeCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Linux / Kali Linux Dev Mode",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        "General programming, Python/Bash/C/C++/Java/Node.js & Debian tooling. Legitimate software dev only.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = uiState.linuxMode,
                                    onCheckedChange = onLinuxModeChanged,
                                    modifier = Modifier.testTag("linux_mode_switch")
                                )
                            }
                        }
                    }

                    // Mode Selector
                    item {
                        JarvisSectionLabel("Mode")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CodingMode.entries) { mode ->
                                FilterChip(
                                    selected = uiState.selectedMode == mode,
                                    onClick = { onModeSelected(mode) },
                                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }

                    // Language Selector
                    item {
                        JarvisSectionLabel("Language / Stack")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ProgrammingLanguage.entries) { lang ->
                                FilterChip(
                                    selected = uiState.selectedLanguage == lang,
                                    onClick = { onLanguageSelected(lang) },
                                    label = { Text(lang.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }

                    if (uiState.selectedMode == CodingMode.CONVERT) {
                        item {
                            JarvisSectionLabel("Convert To")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ProgrammingLanguage.entries) { lang ->
                                    FilterChip(
                                        selected = uiState.convertTargetLanguage == lang,
                                        onClick = { onConvertTargetSelected(lang) },
                                        label = { Text(lang.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Requirement Prompt Input
                    item {
                        OutlinedTextField(
                            value = uiState.promptText,
                            onValueChange = onPromptChanged,
                            label = { Text("Describe task (Hindi, English, or Hinglish)") },
                            placeholder = {
                                Text(
                                    if (uiState.linuxMode) "e.g., Kali Linux ke liye Python file organizer script banao"
                                    else "e.g., Complete Android Kotlin BMI tracker app banao"
                                )
                            },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("coding_prompt_input")
                        )
                    }

                    // Optional Existing Source Code Editor + Import
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            JarvisSectionLabel("Source Code Input (Optional)", Modifier.weight(1f))
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("IMPORT", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        OutlinedTextField(
                            value = uiState.sourceCodeInput,
                            onValueChange = onSourceCodeChanged,
                            placeholder = { Text("Paste existing code to explain, debug, refactor, convert, or test...") },
                            minLines = 3,
                            maxLines = 10,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("coding_source_input")
                        )
                    }

                    // Primary Generate Action
                    item {
                        Button(
                            onClick = onGenerate,
                            enabled = !uiState.isGenerating && uiState.promptText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("coding_generate_button")
                        ) {
                            if (uiState.isGenerating) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("GENERATING CODE...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Text("RUN ${uiState.selectedMode.label.uppercase()}", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (uiState.errorMessage.isNotBlank()) {
                        item {
                            JarvisMonochromeCard {
                                Text("ERROR", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    uiState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Generated Output / Project Structure / Syntax-Highlighted Viewer
                    if (uiState.rawOutput.isNotBlank()) {
                        item {
                            JarvisMonochromeCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    JarvisStatusBadge(
                                        label = uiState.verificationStatus,
                                        active = false
                                    )
                                    Row {
                                        IconButton(
                                            onClick = {
                                                val file = uiState.files.getOrNull(uiState.selectedFileIndex)
                                                copyToClipboard(context, "Jarvis Code", file?.content ?: uiState.rawOutput)
                                            },
                                            modifier = Modifier.testTag("coding_copy_button")
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = onSaveProject,
                                            modifier = Modifier.testTag("coding_save_button")
                                        ) {
                                            Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Save project", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                val name = uiState.files.getOrNull(uiState.selectedFileIndex)?.path?.substringAfterLast('/')
                                                    ?: "jarvis_code.${uiState.selectedLanguage.extension}"
                                                exportLauncher.launch(name)
                                            },
                                            modifier = Modifier.testTag("coding_export_button")
                                        ) {
                                            Icon(Icons.Outlined.FileDownload, contentDescription = "Export file", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                if (uiState.files.isNotEmpty()) {
                                    Text(
                                        "PROJECT STRUCTURE (${uiState.files.size} file${if (uiState.files.size == 1) "" else "s"})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        itemsIndexed(uiState.files) { idx, artifact ->
                                            FilterChip(
                                                selected = uiState.selectedFileIndex == idx,
                                                onClick = { onSelectFile(idx) },
                                                label = {
                                                    Text(
                                                        artifact.path,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                                ),
                                                modifier = Modifier.height(48.dp)
                                            )
                                        }
                                    }

                                    val currentFile = uiState.files.getOrNull(uiState.selectedFileIndex)
                                    if (currentFile != null) {
                                        val highlighted = highlightMonochromeCode(
                                            code = currentFile.content,
                                            primaryColor = MaterialTheme.colorScheme.onBackground,
                                            secondaryColor = MaterialTheme.colorScheme.secondary,
                                            mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            color = MaterialTheme.colorScheme.background,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            SelectionContainer {
                                                Text(
                                                    text = highlighted,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 12.sp,
                                                    lineHeight = 18.sp,
                                                    modifier = Modifier
                                                        .horizontalScroll(rememberScrollState())
                                                        .padding(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    "FULL RESPONSE & STEPS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SelectionContainer {
                                    Text(
                                        text = uiState.rawOutput,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = if (uiState.files.isEmpty()) JetBrainsMonoFamily else FontFamily.Default
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }

                                Text(
                                    "Safety note: Generated code is never auto-executed. Review before running in your own terminal or IDE.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            } else {
                // Saved Projects History Tab
                if (uiState.savedProjects.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No saved coding projects yet.\nGenerate code and tap Bookmark to save.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.savedProjects, key = { it.id }) { proj ->
                            val fileCount = remember(proj.filesJson) { CodingEngine.deserializeFiles(proj.filesJson).size }
                            val dateStr = remember(proj.updatedAt) {
                                SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(proj.updatedAt))
                            }
                            Surface(
                                onClick = {
                                    onLoadSavedProject(proj)
                                    activeTab = 0
                                },
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(proj.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${proj.language}${if (proj.linuxMode) " · Linux/Kali" else ""} · $fileCount file(s) · $dateStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        JarvisStatusBadge(label = proj.verificationStatus, active = false)
                                    }
                                    IconButton(onClick = { onDeleteSavedProject(proj.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete project",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}
