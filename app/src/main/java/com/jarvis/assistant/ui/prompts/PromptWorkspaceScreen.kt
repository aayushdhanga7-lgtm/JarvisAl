package com.jarvis.assistant.ui.prompts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.data.PromptArtifactEntity
import com.jarvis.assistant.promptengine.PromptCategory
import com.jarvis.assistant.promptengine.PromptOutputLanguage
import com.jarvis.assistant.ui.components.JarvisMonochromeCard
import com.jarvis.assistant.ui.components.JarvisSectionLabel
import com.jarvis.assistant.ui.components.JarvisSubScreenTopBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PromptUiState(
    val selectedCategory: PromptCategory = PromptCategory.MASTER_PROMPT,
    val selectedLanguage: PromptOutputLanguage = PromptOutputLanguage.ENGLISH,
    val ideaText: String = "",
    val existingPromptText: String = "",
    val extraFeaturesText: String = "",
    val isGenerating: Boolean = false,
    val generatedTitle: String = "",
    val generatedOutput: String = "",
    val negativePrompt: String = "",
    val clarifyingQuestions: List<String> = emptyList(),
    val errorMessage: String = "",
    val savedPrompts: List<PromptArtifactEntity> = emptyList()
)

@Composable
fun PromptWorkspaceScreen(
    uiState: PromptUiState,
    onBack: () -> Unit,
    onCategorySelected: (PromptCategory) -> Unit,
    onLanguageSelected: (PromptOutputLanguage) -> Unit,
    onIdeaChanged: (String) -> Unit,
    onExistingPromptChanged: (String) -> Unit,
    onExtraFeaturesChanged: (String) -> Unit,
    onGeneratedOutputEdited: (String) -> Unit,
    onGenerate: () -> Unit,
    onSavePrompt: () -> Unit,
    onLoadSavedPrompt: (PromptArtifactEntity) -> Unit,
    onDeleteSavedPrompt: (Long) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            JarvisSubScreenTopBar(
                title = "Prompt Studio",
                subtitle = uiState.selectedCategory.label,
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
                    text = { Text("ENGINEER", style = MaterialTheme.typography.labelLarge) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("SAVED (${uiState.savedPrompts.size})", style = MaterialTheme.typography.labelLarge) }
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
                    item {
                        JarvisSectionLabel("Category")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PromptCategory.entries) { cat ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = { onCategorySelected(cat) },
                                    label = { Text(cat.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }

                    item {
                        JarvisSectionLabel("Output Language")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PromptOutputLanguage.entries.forEach { lang ->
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

                    item {
                        OutlinedTextField(
                            value = uiState.ideaText,
                            onValueChange = onIdeaChanged,
                            label = { Text("Your Idea / Goal") },
                            placeholder = { Text("e.g., Mere liye ek AI fitness Android app ka master prompt likho") },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prompt_idea_input")
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = uiState.existingPromptText,
                            onValueChange = onExistingPromptChanged,
                            label = { Text("Existing Prompt to Improve (Optional)") },
                            minLines = 2,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = uiState.extraFeaturesText,
                            onValueChange = onExtraFeaturesChanged,
                            label = { Text("Extra Features / Constraints (Optional)") },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Button(
                            onClick = onGenerate,
                            enabled = !uiState.isGenerating &&
                                (uiState.ideaText.isNotBlank() || uiState.existingPromptText.isNotBlank()),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("prompt_generate_button")
                        ) {
                            if (uiState.isGenerating) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("ENGINEERING PROMPT...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Text("GENERATE MASTER PROMPT", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (uiState.errorMessage.isNotBlank()) {
                        item {
                            JarvisMonochromeCard {
                                Text("ERROR", style = MaterialTheme.typography.labelLarge)
                                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    if (uiState.clarifyingQuestions.isNotEmpty()) {
                        item {
                            JarvisMonochromeCard {
                                Text("MISSING INFO CHECK", style = MaterialTheme.typography.labelLarge)
                                uiState.clarifyingQuestions.forEach { q ->
                                    Text(
                                        "• $q",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.generatedOutput.isNotBlank()) {
                        item {
                            JarvisMonochromeCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        uiState.generatedTitle.ifBlank { "Master Prompt" },
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Jarvis Prompt", uiState.generatedOutput))
                                            Toast.makeText(context, "Prompt copied", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("prompt_copy_button")
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy prompt", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = onSavePrompt,
                                        modifier = Modifier.testTag("prompt_save_button")
                                    ) {
                                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Save prompt", modifier = Modifier.size(18.dp))
                                    }
                                }
                                OutlinedTextField(
                                    value = uiState.generatedOutput,
                                    onValueChange = onGeneratedOutputEdited,
                                    label = { Text("Editable Master Prompt") },
                                    minLines = 8,
                                    maxLines = 24,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (uiState.negativePrompt.isNotBlank()) {
                            item {
                                JarvisMonochromeCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "NEGATIVE PROMPT",
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Negative Prompt", uiState.negativePrompt))
                                                Toast.makeText(context, "Negative prompt copied", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy negative prompt", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    SelectionContainer {
                                        Text(
                                            uiState.negativePrompt,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            } else {
                if (uiState.savedPrompts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No saved prompts yet.\nGenerate a master prompt and tap Bookmark.",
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
                        items(uiState.savedPrompts, key = { it.id }) { item ->
                            val dateStr = remember(item.updatedAt) {
                                SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(item.updatedAt))
                            }
                            Surface(
                                onClick = {
                                    onLoadSavedPrompt(item)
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
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${item.category} · ${item.language} · $dateStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSavedPrompt(item.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete prompt", modifier = Modifier.size(20.dp))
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
