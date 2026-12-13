package com.example.services

import com.example.models.AiAttachment
import com.example.models.AiTutorLanguage
import com.example.models.GeneratedCardDraft
import com.example.models.GeneratedFlashcardDeck
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.io.IOException
import java.util.concurrent.TimeUnit

typealias GeminiAiService = GeminiApiService

@JsonClass(generateAdapter = true)
data class GeminiInlineData(
    @Json(name = "mime_type") val mimeType: String,
    val data: String,
)

@JsonClass(generateAdapter = true)
data class GeminiPart(
    val text: String? = null,
    @Json(name = "inline_data") val inlineData: GeminiInlineData? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    val temperature: Double = 0.6,
    val maxOutputTokens: Int = 4096,
)

@JsonClass(generateAdapter = true)
data class GeminiJsonGenerationConfig(
    val temperature: Double = 0.4,
    val maxOutputTokens: Int = 2048,
    val responseMimeType: String = "application/json",
)

@JsonClass(generateAdapter = true)
data class GeminiGenerateRequest(
    val contents: List<GeminiContent>,
    val systemInstruction: GeminiContent? = null,
    val generationConfig: GeminiGenerationConfig = GeminiGenerationConfig(),
)

@JsonClass(generateAdapter = true)
data class GeminiJsonGenerateRequest(
    val contents: List<GeminiContent>,
    val systemInstruction: GeminiContent? = null,
    val generationConfig: GeminiJsonGenerationConfig = GeminiJsonGenerationConfig(),
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    val content: GeminiContent? = null,
    val finishReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGenerateResponse(
    val candidates: List<GeminiCandidate>? = null,
)

interface GeminiRestApi {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body body: GeminiGenerateRequest,
    ): GeminiGenerateResponse

    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateJsonContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body body: GeminiJsonGenerateRequest,
    ): GeminiGenerateResponse
}

class GeminiApiService {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    private val api: GeminiRestApi = Retrofit.Builder()
        .baseUrl("https://generativelanguage.googleapis.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GeminiRestApi::class.java)

    suspend fun sendStudyPrompt(
        apiKey: String,
        preferredModel: String,
        studyStream: String,
        language: AiTutorLanguage = AiTutorLanguage.AUTO,
        history: List<Pair<String, String>>,
        userPrompt: String,
        attachments: List<AiAttachment> = emptyList(),
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Missing Google Gemini API key. Tap \"Add Key\" above to save your personal API key.")
            )
        }

        val totalInlineBytes = attachments
            .filter { !it.base64Data.isNullOrBlank() }
            .sumOf { it.sizeBytes }
        if (totalInlineBytes > MAX_TOTAL_INLINE_BYTES) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Attached files exceed the 15 MB inline limit. Remove a large PDF or snap photos of specific pages."
                )
            )
        }

        val languageInstruction = when (language) {
            AiTutorLanguage.AUTO ->
                "Multilingual Mode (Sinhala / Singlish / English): Fluently understand Sinhala Unicode (සිංහල), " +
                    "English, and Singlish (Sinhala typed in English letters, e.g., 'meke answer eka step by step kiyala denna'). " +
                    "Automatically match the student's language style: reply in clear Sinhala if asked in Sinhala, " +
                    "natural easy-to-read Singlish or gentle Sinhala/English if asked in Singlish, and clear English if asked in English. " +
                    "Always keep mathematical formulas, symbols, units, and scientific terms accurate."
            AiTutorLanguage.SINHALA ->
                "Language Preference — Sinhala (සිංහල): Understand prompts and materials in Sinhala, Singlish, or English, " +
                    "and respond primarily in clear, natural Sinhala (සිංහල) while keeping math equations, formulas, and standard scientific terms accurate."
            AiTutorLanguage.ENGLISH ->
                "Language Preference — English: Understand prompts and materials in English, Sinhala, or Singlish, " +
                    "and respond in clear, well-structured English while keeping math equations and scientific terms accurate."
        }

        val systemPrompt = GeminiContent(
            parts = listOf(
                GeminiPart(
                    text = "You are RainyFocus AI Tutor, a calm, encouraging, step-by-step study assistant. " +
                        "The student's study focus is: $studyStream. " +
                        "$languageInstruction " +
                        "When photos of textbook problems, handwritten notes, diagrams, or attached study files (Past Papers, Model Papers, Tutes) are provided: " +
                        "carefully read all visible Sinhala or English text, math equations, and physics/chemistry diagrams, " +
                        "ground your answer directly in the attached study material, and walk through clear numbered steps. " +
                        "When asked for flashcards, format each card clearly as 'Q: ...' and 'A: ...'."
                )
            )
        )

        val userParts = buildList {
            val noteBlocks = mutableListOf<String>()
            attachments.forEach { attachment ->
                if (!attachment.base64Data.isNullOrBlank()) {
                    add(
                        GeminiPart(
                            text = "Attached study material (${attachment.sourceLabel}): ${attachment.name} [${attachment.mimeType}]"
                        )
                    )
                    add(
                        GeminiPart(
                            inlineData = GeminiInlineData(
                                mimeType = attachment.mimeType,
                                data = attachment.base64Data,
                            )
                        )
                    )
                } else if (!attachment.textContent.isNullOrBlank()) {
                    noteBlocks.add(
                        "--- Study File: ${attachment.name} (${attachment.sourceLabel}) ---\n" +
                            attachment.textContent.take(MAX_TEXT_ATTACHMENT_CHARS) +
                            "\n--- End of ${attachment.name} ---"
                    )
                }
            }

            val promptBody = userPrompt.trim().ifBlank {
                "Please examine the attached study material or photo and explain or solve it step-by-step."
            }
            val finalPromptText = if (noteBlocks.isNotEmpty()) {
                noteBlocks.joinToString("\n\n") + "\n\nStudent Question:\n$promptBody"
            } else {
                promptBody
            }
            add(GeminiPart(text = finalPromptText))
        }

        val contents = buildList {
            history.takeLast(8).forEach { (role, msg) ->
                add(GeminiContent(role = role, parts = listOf(GeminiPart(text = msg))))
            }
            add(GeminiContent(role = "user", parts = userParts))
        }

        val request = GeminiGenerateRequest(
            contents = contents,
            systemInstruction = systemPrompt,
        )

        val modelsToTry = listOf(preferredModel.ifBlank { "gemini-2.5-flash" }, "gemini-2.5-flash", "gemini-2.5-flash-lite").distinct()
        var lastError: Throwable? = null

        for (modelId in modelsToTry) {
            try {
                val response = api.generateContent(
                    model = modelId,
                    apiKey = cleanKey,
                    body = request,
                )
                val text = response.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.mapNotNull { it.text }
                    ?.joinToString("\n")
                    ?.trim()
                    .orEmpty()

                if (text.isNotEmpty()) {
                    return@withContext Result.success(text)
                } else {
                    lastError = IllegalStateException("Gemini returned an empty response. Try rephrasing or attaching a clearer photo.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                val friendly = mapHttpError(e, modelId)
                lastError = IllegalStateException(friendly, e)
                if (e.code() in listOf(400, 401, 403, 413)) break
            } catch (e: IOException) {
                lastError = IllegalStateException("Network connection error. Check your internet connection and try again.", e)
                break
            } catch (e: Exception) {
                lastError = IllegalStateException(e.localizedMessage ?: "Unexpected AI error.", e)
            }
        }

        Result.failure(lastError ?: IllegalStateException("Unable to reach Gemini API."))
    }

    suspend fun generateFlashcardDeck(
        apiKey: String,
        preferredModel: String,
        studyStream: String,
        sourceNotesOrTopic: String,
        cardCount: Int = 6,
    ): Result<GeneratedFlashcardDeck> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Missing Google Gemini API key. Save your personal key in Profile or AI Tutor first.")
            )
        }
        val cleanNotes = sourceNotesOrTopic.trim()
        if (cleanNotes.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter study notes or a topic first."))
        }

        val clampedCount = cardCount.coerceIn(3, 15)
        val systemPrompt = GeminiContent(
            parts = listOf(
                GeminiPart(
                    text = "You generate high-yield active-recall flashcards for students ($studyStream). " +
                        "Support Sinhala, English, or Singlish topics accurately. " +
                        "Return ONLY valid JSON matching this schema: " +
                        """{"deckTitle":"short title","subject":"subject name","cards":[{"front":"concise question or prompt","back":"clear accurate answer"}]}"""
                )
            )
        )
        val userContent = GeminiContent(
            role = "user",
            parts = listOf(
                GeminiPart(
                    text = "Create exactly $clampedCount concise, exam-ready flashcards from the following notes or topic:\n\n$cleanNotes"
                )
            )
        )
        val request = GeminiJsonGenerateRequest(
            contents = listOf(userContent),
            systemInstruction = systemPrompt,
        )

        val modelsToTry = listOf(preferredModel.ifBlank { "gemini-2.5-flash" }, "gemini-2.5-flash-lite").distinct()
        var lastError: Throwable? = null

        for (modelId in modelsToTry) {
            try {
                val response = api.generateJsonContent(
                    model = modelId,
                    apiKey = cleanKey,
                    body = request,
                )
                val rawText = response.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.mapNotNull { it.text }
                    ?.joinToString("\n")
                    ?.trim()
                    .orEmpty()

                val parsed = parseDeckJson(rawText)
                if (parsed.isSuccess) return@withContext parsed
                lastError = parsed.exceptionOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                val friendly = mapHttpError(e, modelId)
                lastError = IllegalStateException(friendly, e)
                if (e.code() in listOf(400, 401, 403)) break
            } catch (e: IOException) {
                lastError = IllegalStateException("Network connection error. Check internet access and try again.", e)
                break
            } catch (e: Exception) {
                lastError = IllegalStateException(e.localizedMessage ?: "Failed to generate flashcard deck.", e)
            }
        }

        Result.failure(lastError ?: IllegalStateException("Unable to generate flashcards right now."))
    }

    private fun parseDeckJson(rawText: String): Result<GeneratedFlashcardDeck> {
        return try {
            val cleaned = rawText
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val startIdx = cleaned.indexOf('{')
            val endIdx = cleaned.lastIndexOf('}')
            val jsonStr = if (startIdx >= 0 && endIdx > startIdx) {
                cleaned.substring(startIdx, endIdx + 1)
            } else cleaned

            val root = JSONObject(jsonStr)
            val title = root.optString("deckTitle").trim().take(80).ifBlank { "AI Study Deck" }
            val subject = root.optString("subject").trim().take(60).ifBlank { "General Study" }
            val cardsArr = root.optJSONArray("cards")
                ?: return Result.failure(IllegalStateException("AI response did not include any flashcards."))

            val drafts = mutableListOf<GeneratedCardDraft>()
            for (i in 0 until cardsArr.length()) {
                val obj = cardsArr.optJSONObject(i) ?: continue
                val front = obj.optString("front").trim().take(500)
                val back = obj.optString("back").trim().take(1500)
                if (front.isNotEmpty() && back.isNotEmpty()) {
                    drafts.add(GeneratedCardDraft(front = front, back = back))
                }
            }
            if (drafts.isEmpty()) {
                Result.failure(IllegalStateException("No valid question/answer pairs were generated."))
            } else {
                Result.success(GeneratedFlashcardDeck(title = title, subject = subject, cards = drafts))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not parse AI flashcard deck JSON.", e))
        }
    }

    private fun mapHttpError(e: HttpException, modelId: String): String {
        val code = e.code()
        val errBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
        return when (code) {
            401, 403 -> "Invalid or unauthorized Gemini API key ($code). Please verify your personal Google AI Studio API key."
            400 -> if (errBody.contains("API_KEY", ignoreCase = true) || errBody.contains("API key", ignoreCase = true)) {
                "Your Gemini API key appears invalid. Tap Key Active / Add Key to check it."
            } else {
                "Gemini could not process this request (400). Try a smaller PDF or clearer photo."
            }
            413 -> "Attached file or photo is too large for Gemini inline upload. Try snapping photos of specific pages."
            429 -> "Rate limit or quota exceeded for your Gemini API key (429). Please wait a moment and try again."
            404 -> "Selected Gemini model ($modelId) was not found."
            else -> "Gemini API error ($code): ${errBody.take(180).ifBlank { e.message() }}"
        }
    }

    companion object {
        const val MAX_INLINE_FILE_BYTES = 12L * 1024L * 1024L // 12 MB raw per PDF/file
        const val MAX_TOTAL_INLINE_BYTES = 15L * 1024L * 1024L // 15 MB combined inline data
        const val MAX_TEXT_ATTACHMENT_CHARS = 50_000
    }
}
