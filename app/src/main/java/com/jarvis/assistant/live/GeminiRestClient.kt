package com.jarvis.assistant.live

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class GeminiTextResult {
    data class Success(val text: String) : GeminiTextResult()
    data class Error(val message: String) : GeminiTextResult()
}

/**
 * OkHttp REST client for structured text, code generation, Linux engineering,
 * and Master Prompt generation using the user's encrypted Gemini API key via header.
 */
class GeminiRestClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun generate(
        apiKey: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double = 0.35
    ): GeminiTextResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext GeminiTextResult.Error(
                "Gemini API key not configured. Enter your key in Settings -> API Key."
            )
        }
        val cleanModel = model.trim().removePrefix("models/").ifEmpty { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val bodyJson = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", userPrompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().put("temperature", temperature)
            )
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = try {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) {
                        ""
                    }
                    return@withContext GeminiTextResult.Error(
                        "Gemini API error (${response.code}): ${detail.ifBlank { "Check your API key, quota, or model ID." }}"
                    )
                }
                val parsed = JSONObject(rawBody)
                val candidates = parsed.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val sb = StringBuilder()
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotEmpty()) sb.append(t)
                    }
                }
                val output = sb.toString().trim()
                if (output.isEmpty()) {
                    GeminiTextResult.Error("Gemini returned an empty response. Try refining your request.")
                } else {
                    GeminiTextResult.Success(output)
                }
            }
        } catch (e: Exception) {
            GeminiTextResult.Error("Network request failed: ${e.localizedMessage ?: "check internet connection"}")
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
