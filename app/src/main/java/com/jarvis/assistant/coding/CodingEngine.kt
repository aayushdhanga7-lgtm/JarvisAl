package com.jarvis.assistant.coding

import com.jarvis.assistant.data.JarvisRepository
import com.jarvis.assistant.data.CodeProjectEntity
import com.jarvis.assistant.live.GeminiRestClient
import com.jarvis.assistant.live.GeminiTextResult
import org.json.JSONArray
import org.json.JSONObject

enum class CodingMode(val label: String, val instruction: String) {
    GENERATE("Generate", "Generate complete, working, production-ready source code matching the user's requirements. Include project structure, setup, and run steps."),
    PROJECT("Full Project", "Architect and generate a multi-file project with clear directory tree, all essential source files, dependency manifest, README, and run instructions."),
    EXPLAIN("Explain", "Explain the supplied code clearly line by line in simple language. Highlight architecture, complexity, and edge cases."),
    DEBUG("Debug & Fix", "Identify all bugs, logic flaws, and compiler/interpreter errors in the code. Explain root causes and provide the complete corrected version."),
    OPTIMIZE("Optimize", "Refactor and optimize the code for readability, maintainability, and performance while preserving behavior."),
    CONVERT("Convert", "Convert the supplied code faithfully to the target programming language using idiomatic patterns and dependencies."),
    TESTS("Unit Tests", "Generate thorough unit tests covering normal cases, edge cases, and failure paths, plus instructions to run them."),
    DOCS("Docs / README", "Generate concise technical documentation and a clean README with prerequisites, installation, usage, and architecture notes.")
}

enum class ProgrammingLanguage(val label: String, val extension: String, val linuxCompatible: Boolean = true) {
    PYTHON("Python", "py"),
    KOTLIN("Kotlin", "kt"),
    JAVA("Java", "java"),
    JAVASCRIPT("JavaScript", "js"),
    TYPESCRIPT("TypeScript", "ts"),
    C("C", "c"),
    CPP("C++", "cpp"),
    CSHARP("C#", "cs"),
    BASH("Bash", "sh"),
    SQL("SQL", "sql"),
    HTML("HTML", "html"),
    CSS("CSS", "css"),
    DART("Dart", "dart"),
    FLUTTER("Flutter", "dart"),
    REACT("React", "tsx"),
    ANDROID("Android", "kt", linuxCompatible = false),
    WEB("Web App", "html"),
    LINUX_APP("Linux App", "py"),
    DATABASE("Database", "sql")
}

data class CodeFileArtifact(
    val path: String,
    val language: String,
    val content: String
)

data class CodingResponse(
    val rawOutput: String,
    val files: List<CodeFileArtifact>,
    val verificationStatus: String = "GENERATED — NOT EXECUTED",
    val linuxMode: Boolean
)

/**
 * Advanced AI Coding Intelligence & Linux/Kali Linux general software development module.
 * Never executes generated code automatically and never claims unverified execution.
 */
class CodingEngine(
    private val restClient: GeminiRestClient,
    private val repository: JarvisRepository
) {
    suspend fun runCodingTask(
        mode: CodingMode,
        language: ProgrammingLanguage,
        linuxMode: Boolean,
        userRequest: String,
        existingCode: String = "",
        targetLanguageForConvert: ProgrammingLanguage? = null
    ): Result<CodingResponse> {
        val settings = repository.settings.value
        val apiKey = repository.securePreferences.getApiKey()

        val linuxBlock = if (linuxMode) {
            """
            LINUX & KALI LINUX GENERAL SOFTWARE DEVELOPMENT MODE:
            - Produce clean, POSIX/Debian/Kali-compatible code and standard dev tooling steps (apt, python3-venv, gcc/g++, javac, node/npm, git).
            - Support file-processing, desktop GUI/CLI utilities, build systems, debugging, and dependency management.
            - SAFETY BOUNDARY: Keep strictly to legitimate general software development. Refuse hacking, credential theft, vulnerability exploitation, network attacks, bypasses, or unauthorized access functionality.
            """.trimIndent()
        } else {
            "Standard cross-platform software development mode."
        }

        val systemInstruction = """
            You are JARVIS, a senior software architect and programming mentor.
            Understand Hindi, English, and Hinglish instructions naturally. Reply in the user's preferred language style for explanations while keeping code clean and idiomatic.
            Primary Language/Stack: ${language.label}
            Mode: ${mode.label} — ${mode.instruction}
            $linuxBlock
            CRITICAL INTEGRITY RULES:
            - NEVER claim you compiled, executed, or tested the code unless real execution output was supplied.
            - Explicitly label output as generated/unexecuted when providing run instructions.
            - When generating multiple files, delimit each file clearly using:
              ### FILE: path/to/filename.ext
              ```language
              <complete file content>
              ```
            - Include installation & execution steps after the files.
        """.trimIndent()

        val promptBuilder = StringBuilder()
        promptBuilder.append("Task: ").append(userRequest.trim()).append("\n")
        if (mode == CodingMode.CONVERT && targetLanguageForConvert != null) {
            promptBuilder.append("Convert from ${language.label} to ${targetLanguageForConvert.label}.\n")
        }
        if (existingCode.isNotBlank()) {
            promptBuilder.append("\nExisting source code:\n```\n").append(existingCode.trim()).append("\n```\n")
        }

        return when (
            val result = restClient.generate(
                apiKey = apiKey,
                model = settings.textModel,
                systemInstruction = systemInstruction,
                userPrompt = promptBuilder.toString(),
                temperature = 0.25
            )
        ) {
            is GeminiTextResult.Success -> {
                val files = parseCodeFiles(result.text, language.extension)
                Result.success(
                    CodingResponse(
                        rawOutput = result.text,
                        files = files,
                        verificationStatus = "GENERATED — NOT EXECUTED",
                        linuxMode = linuxMode
                    )
                )
            }
            is GeminiTextResult.Error -> Result.failure(IllegalStateException(result.message))
        }
    }

    suspend fun saveProject(
        title: String,
        language: ProgrammingLanguage,
        linuxMode: Boolean,
        promptSummary: String,
        files: List<CodeFileArtifact>,
        verificationStatus: String = "GENERATED",
        notes: String = ""
    ): Long {
        val arr = JSONArray()
        files.forEach { f ->
            arr.put(
                JSONObject()
                    .put("path", f.path)
                    .put("language", f.language)
                    .put("content", f.content)
            )
        }
        return repository.saveCodeProject(
            CodeProjectEntity(
                title = title.trim().ifBlank { "${language.label} Project" },
                language = language.label,
                linuxMode = linuxMode,
                promptSummary = promptSummary.take(240),
                filesJson = arr.toString(),
                verificationStatus = verificationStatus,
                notes = notes
            )
        )
    }

    companion object {
        fun parseCodeFiles(markdown: String, fallbackExt: String): List<CodeFileArtifact> {
            val files = mutableListOf<CodeFileArtifact>()
            val headerRegex = Regex(
                """###\s*FILE:\s*([^\n]+)\s*\n```([a-zA-Z0-9_+#-]*)\n([\s\S]*?)```""",
                RegexOption.MULTILINE
            )
            headerRegex.findAll(markdown).forEach { m ->
                val path = m.groupValues[1].trim().trim('`', '*', ' ')
                val lang = m.groupValues[2].trim().ifEmpty { fallbackExt }
                val code = m.groupValues[3].trimEnd()
                if (path.isNotEmpty() && code.isNotEmpty()) {
                    files.add(CodeFileArtifact(path, lang, code))
                }
            }
            if (files.isEmpty()) {
                val blockRegex = Regex("""```([a-zA-Z0-9_+#-]*)\n([\s\S]*?)```""", RegexOption.MULTILINE)
                blockRegex.findAll(markdown).forEachIndexed { idx, m ->
                    val lang = m.groupValues[1].trim().ifEmpty { fallbackExt }
                    val code = m.groupValues[2].trimEnd()
                    if (code.isNotEmpty()) {
                        val ext = extensionForFence(lang, fallbackExt)
                        val name = if (idx == 0) "main.$ext" else "module_${idx + 1}.$ext"
                        files.add(CodeFileArtifact(name, lang, code))
                    }
                }
            }
            return files
        }

        fun deserializeFiles(filesJson: String): List<CodeFileArtifact> {
            return try {
                val arr = JSONArray(filesJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            CodeFileArtifact(
                                path = obj.optString("path", "file_${i + 1}.txt"),
                                language = obj.optString("language", "txt"),
                                content = obj.optString("content", "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun extensionForFence(fence: String, fallback: String): String {
            return when (fence.lowercase()) {
                "python", "py" -> "py"
                "kotlin", "kt" -> "kt"
                "java" -> "java"
                "javascript", "js" -> "js"
                "typescript", "ts" -> "ts"
                "tsx" -> "tsx"
                "c" -> "c"
                "cpp", "c++" -> "cpp"
                "cs", "csharp" -> "cs"
                "bash", "sh", "shell" -> "sh"
                "sql" -> "sql"
                "html" -> "html"
                "css" -> "css"
                "dart" -> "dart"
                "json" -> "json"
                "xml" -> "xml"
                "yaml", "yml" -> "yml"
                "md", "markdown" -> "md"
                else -> fallback
            }
        }
    }
}
