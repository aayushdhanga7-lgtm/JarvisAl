package com.jarvis.assistant.promptengine

import com.jarvis.assistant.data.JarvisRepository
import com.jarvis.assistant.data.PromptArtifactEntity
import com.jarvis.assistant.live.GeminiRestClient
import com.jarvis.assistant.live.GeminiTextResult

enum class PromptCategory(val label: String, val supportsNegativePrompt: Boolean = false) {
    MASTER_PROMPT("Master Prompt"),
    AI_ASSISTANT("AI Assistant"),
    ANDROID_APP("Android App"),
    WEBSITE("Website"),
    SOFTWARE_DEV("Software Dev"),
    CODING_PROJECT("Coding Project"),
    IMAGE_GEN("AI Image Gen", supportsNegativePrompt = true),
    VIDEO_GEN("AI Video Gen", supportsNegativePrompt = true),
    UI_UX("UI / UX Design"),
    SYSTEM_INSTRUCTION("System Instruction"),
    AUTOMATION("Automation Flow"),
    EDUCATION("Education Project"),
    BUSINESS("Business Project"),
    GAME_DEV("Game Dev")
}

enum class PromptOutputLanguage(val label: String) {
    ENGLISH("English"),
    HINGLISH("Hinglish"),
    HINDI("Hindi")
}

data class GeneratedMasterPrompt(
    val title: String,
    val fullStructuredPrompt: String,
    val negativePrompt: String,
    val missingInfoQuestions: List<String>
)

/**
 * Professional AI Prompt Engineering Engine generating structured, production-grade prompts
 * with optional refinement, negative prompts, safety rules, and testing plans.
 */
class PromptEngine(
    private val restClient: GeminiRestClient,
    private val repository: JarvisRepository
) {
    suspend fun generatePrompt(
        category: PromptCategory,
        language: PromptOutputLanguage,
        userIdea: String,
        existingPromptToImprove: String = "",
        extraFeatures: String = ""
    ): Result<GeneratedMasterPrompt> {
        val settings = repository.settings.value
        val apiKey = repository.securePreferences.getApiKey()

        val negativeSectionRule = if (category.supportsNegativePrompt) {
            "Include a dedicated `## NEGATIVE PROMPT` section listing artifacts, styles, and defects to avoid."
        } else {
            "Include a dedicated `## NEGATIVE PROMPT / CONSTRAINTS TO AVOID` section only where relevant."
        }

        val systemInstruction = """
            You are JARVIS Prompt Engineering Studio, an elite prompt architect.
            Output Language: ${language.label} (keep technical labels crisp and understandable).
            Category: ${category.label}
            Your job is to transform the user's goal (or improve an existing prompt) into a complete, structured, high-leverage Master Prompt ready to paste into an AI system.

            Include these structured sections:
            1. `## TITLE` — Short crisp title
            2. `## ROLE & OBJECTIVE` — Precise mission and success criteria
            3. `## CLARIFYING QUESTIONS` — 2 to 4 short questions for essential missing details (if already fully specified, state "None needed")
            4. `## TECHNICAL SPECIFICATIONS` — Architecture, stack, constraints, formats
            5. `## FEATURE REQUIREMENTS` — Numbered actionable requirements
            6. `## DESIGN & UX INSTRUCTIONS` — Visual style, ergonomics, tone
            7. `## SAFETY & PRIVACY REQUIREMENTS` — Validation, security, guardrails
            8. `## EXPECTED OUTPUT FORMAT` — Exact deliverables and schema
            9. `## IMPLEMENTATION STEPS` — Ordered build roadmap
            10. `## TESTING & VERIFICATION` — Concrete acceptance criteria
            11. $negativeSectionRule

            Never invent fake benchmarks or violate safety principles (no hacking/exploit prompts).
        """.trimIndent()

        val userBlock = buildString {
            append("Category: ${category.label}\n")
            append("Request: ${userIdea.trim()}\n")
            if (existingPromptToImprove.isNotBlank()) {
                append("\nExisting prompt to refine/upgrade:\n${existingPromptToImprove.trim()}\n")
            }
            if (extraFeatures.isNotBlank()) {
                append("\nAdditional features to integrate:\n${extraFeatures.trim()}\n")
            }
        }

        return when (
            val res = restClient.generate(
                apiKey = apiKey,
                model = settings.textModel,
                systemInstruction = systemInstruction,
                userPrompt = userBlock,
                temperature = 0.45
            )
        ) {
            is GeminiTextResult.Success -> {
                val parsed = parseStructuredPrompt(res.text, category.label)
                Result.success(parsed)
            }
            is GeminiTextResult.Error -> Result.failure(IllegalStateException(res.message))
        }
    }

    suspend fun saveArtifact(
        title: String,
        category: PromptCategory,
        language: PromptOutputLanguage,
        rawRequest: String,
        structuredPrompt: String,
        negativePrompt: String
    ): Long {
        return repository.savePromptArtifact(
            PromptArtifactEntity(
                title = title.trim().ifBlank { "${category.label} Prompt" },
                category = category.label,
                language = language.label,
                rawRequest = rawRequest.take(400),
                structuredPrompt = structuredPrompt,
                negativePrompt = negativePrompt
            )
        )
    }

    private fun parseStructuredPrompt(raw: String, fallbackCategory: String): GeneratedMasterPrompt {
        val titleMatch = Regex("""##\s*TITLE\s*\n+([^\n#]+)""").find(raw)
        val title = titleMatch?.groupValues?.get(1)?.trim()?.trim('*', '`')
            ?.take(60)
            ?.ifEmpty { "$fallbackCategory Master Prompt" }
            ?: "$fallbackCategory Master Prompt"

        val negMatch = Regex(
            """##\s*NEGATIVE PROMPT[^\n]*\n+([\s\S]*?)(?=\n##\s|$)""",
            RegexOption.IGNORE_CASE
        ).find(raw)
        val negative = negMatch?.groupValues?.get(1)?.trim().orEmpty()

        val qMatch = Regex(
            """##\s*CLARIFYING QUESTIONS[^\n]*\n+([\s\S]*?)(?=\n##\s|$)""",
            RegexOption.IGNORE_CASE
        ).find(raw)
        val questions = qMatch?.groupValues?.get(1)
            ?.lines()
            ?.map { it.trim().trimStart('-', '*', '•', ' ', '1', '2', '3', '4', '.') }
            ?.filter { it.length > 6 && !it.equals("None needed", ignoreCase = true) }
            ?.take(4)
            ?: emptyList()

        return GeneratedMasterPrompt(
            title = title,
            fullStructuredPrompt = raw,
            negativePrompt = negative,
            missingInfoQuestions = questions
        )
    }
}
