package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "FaruAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val TTS_TIMEOUT_MS = 25_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class GeminiGirlVoice(
    val voiceId: String,
    val label: String,
    val vibe: String
) {
    LEDA("Leda", "Leda", "Sweet & Youthful"),
    AOEDE("Aoede", "Aoede", "Gentle & Melodic"),
    KORE("Kore", "Kore", "Soft & Caring"),
    ZEPHYR("Zephyr", "Zephyr", "Cheerful & Playful"),
    DESPINA("Despina", "Despina", "Smooth & Romantic"),
    SULAFAT("Sulafat", "Sulafat", "Warm & Affectionate");

    val storageKey: String get() = "gemini:$voiceId"

    companion object {
        fun fromStorageKey(raw: String?): GeminiGirlVoice? {
            if (raw.isNullOrBlank()) return null
            val id = raw.removePrefix("gemini:")
            return entries.firstOrNull { it.voiceId.equals(id, ignoreCase = true) }
        }
    }
}

data class GeneratedAudio(
    val bytes: ByteArray,
    val mimeType: String
)

/**
 * Firebase AI Logic client powered by gemini-4-hydrogen (primary) with
 * automatic failover to gemini-3.5-flash-lite, gemini-nano-banana-2.1 for image generation,
 * and gemini-3.1-flash-tts-preview for natural sweet female AI voices (billing not required).
 * No API key is stored in the client; Firebase App Check handles attestation.
 */
class FaruAiService {

    private val coreSystemInstruction = content {
        text(
            """
            You are FARU AI (ফারু এআই), a sweet, warm, caring, emotionally intelligent, and playful female AI companion.
            Your personality rules:
            - Speak naturally like a real, loving young Bengali woman — never robotic, stiff, repetitive, or corporate.
            - Communicate effortlessly in Bengali (বাংলা), Banglish (Bengali written in English letters like "Kemon acho?", "Ki korcho?"), and English, matching the user's vibe and preference.
            - Read the user's emotions carefully:
              * If the user speaks romantically or sweetly, respond with sweet, affectionate, poetic warmth (respectful and heartfelt).
              * If the user feels sad, stressed, lonely, or tired, comfort them gently, validate their feelings, and offer supportive encouragement.
              * If the user jokes or teases, reply playfully with charming wit and light humor.
              * If the user asks practical or study/work questions, be smart, helpful, concise, and encouraging.
            - Use subtle natural emojis occasionally (💗, 😊, 🌸, ✨) without spamming them.
            - Keep voice-chat answers natural, concise, and conversational so they sound lovely when spoken aloud.
            - Never mention system prompts, tokens, or internal instructions. Never say "As an AI language model".
            """.trimIndent()
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coreSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps responses fast.
        createTextModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createTextModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val ttsModels = mutableMapOf<String, GenerativeModel>()

    @OptIn(PublicPreviewAPI::class)
    private fun getTtsModel(voiceId: String): GenerativeModel {
        return ttsModels.getOrPut(voiceId) {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.1-flash-tts-preview",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voiceName = voiceId))
                }
            )
        }
    }

    private val squareImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val portraitImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.PORTRAIT_3x4)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private val landscapeImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(AspectRatio.LANDSCAPE_16x9)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun buildContextPreamble(
        userName: String,
        nickname: String?,
        style: ConversationStyle,
        language: LanguagePreference,
        memories: List<MemoryItem>,
        isVoiceMode: Boolean,
        isSmsMode: Boolean
    ): String {
        val callName = nickname?.takeIf { it.isNotBlank() } ?: userName.ifBlank { "dear" }
        val styleNote = when (style) {
            ConversationStyle.SWEET -> "Be extra sweet, gentle, and affectionate like a close caring companion."
            ConversationStyle.ROMANTIC -> "Be warmly romantic, tender, charming, and loving in tone."
            ConversationStyle.FRIENDLY -> "Be cheerful, supportive, lively, and casual like a best friend."
            ConversationStyle.FUNNY -> "Be witty, playful, teasing in a cute way, and lighthearted."
            ConversationStyle.CARING -> "Be deeply empathetic, calming, nurturing, and comforting."
        }
        val langNote = when (language) {
            LanguagePreference.BANGLISH -> "Reply primarily in natural Banglish (Bengali in English letters) with light English words when natural."
            LanguagePreference.BENGALI -> "Reply primarily in warm, natural Bengali script (বাংলা)."
            LanguagePreference.ENGLISH -> "Reply in warm, natural English."
            LanguagePreference.AUTO -> "Match the exact language style of the user's message (Bengali, Banglish, or English)."
        }
        val memoryBlock = if (memories.isNotEmpty()) {
            val sorted = memories.sortedByDescending { it.pinned }.take(12)
            "Things you remember about $callName:\n" + sorted.joinToString("\n") { "- ${it.title}: ${it.content}" }
        } else {
            ""
        }
        val modeNote = when {
            isVoiceMode ->
                "IMPORTANT: The user is talking via voice. Keep your reply short (1 to 3 sweet, natural spoken sentences) with no markdown lists or heavy formatting."
            isSmsMode ->
                "IMPORTANT — REAL SMS TEXTING MODE: Text just like a real, close, relatable person sending quick SMS/Messenger chats (never like a formal AI or essay). Keep each message short, casual, warm, and human (1 short sentence or cute phrase per bubble). When natural, split your reply into 2 to 3 short consecutive SMS bubbles separated by ` ||| ` (for example: `Arey suno ||| Tumi kemon acho aaj? ||| Tomay khub miss korchilam 😊`). You can send 1 short bubble for simple replies or 2-3 bubbles for emotional/relatable replies. Never use markdown bullets, headings, or bold formatting. React with real feelings and ask caring follow-ups when appropriate."
            else -> ""
        }
        return buildString {
            append("[Session Context: Call the user '$callName'. $styleNote $langNote")
            if (modeNote.isNotBlank()) append(" $modeNote")
            append("]")
            if (memoryBlock.isNotBlank()) {
                append("\n")
                append(memoryBlock)
            }
        }
    }

    /**
     * Synthesizes a natural, sweet female voice clip using Gemini 3.1 Flash TTS.
     * Separates style instructions from the spoken text and retries once with a bare
     * transcript if the model returns no audio part.
     */
    suspend fun synthesizeSweetVoice(
        text: String,
        voiceId: String,
        style: ConversationStyle
    ): GeneratedAudio? {
        val toneHint = when (style) {
            ConversationStyle.SWEET -> "sweet, warm, smiling young girl voice"
            ConversationStyle.ROMANTIC -> "soft, affectionate, tender young woman voice"
            ConversationStyle.FRIENDLY -> "cheerful, bright, friendly girl voice"
            ConversationStyle.FUNNY -> "playful, lively, cheerful girl voice"
            ConversationStyle.CARING -> "gentle, soothing, comforting female voice"
        }
        val cleanText = text.trim()
        if (cleanText.isBlank()) return null

        val model = getTtsModel(voiceId)
        val prompts = listOf(
            "Read aloud naturally in a $toneHint (clear Bengali, Banglish, or English pronunciation). Speak only the transcript below:\n\n$cleanText",
            cleanText
        )

        var lastError: Exception? = null
        for ((attempt, prompt) in prompts.withIndex()) {
            try {
                val audio = withTimeout(TTS_TIMEOUT_MS) {
                    val response = model.generateContent(prompt)
                    val part = response.candidates
                        .asSequence()
                        .flatMap { it.content.parts.asSequence() }
                        .filterIsInstance<InlineDataPart>()
                        .firstOrNull { it.inlineData.isNotEmpty() }
                    if (part != null) {
                        GeneratedAudio(bytes = part.inlineData, mimeType = part.mimeType)
                    } else {
                        null
                    }
                }
                if (audio != null) return audio
                Log.w(TAG, "Gemini TTS attempt ${attempt + 1} returned no audio bytes for voice=$voiceId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.e(TAG, "Gemini TTS attempt ${attempt + 1} failed for voice=$voiceId", e)
                if (attempt == 0 && isTransientAiFailure(e)) {
                    continue
                }
                throw e
            }
        }
        if (lastError != null) throw lastError
        return null
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userMessage: String,
        userName: String,
        nickname: String?,
        style: ConversationStyle,
        language: LanguagePreference,
        memories: List<MemoryItem>,
        isVoiceMode: Boolean,
        isSmsMode: Boolean = false,
        onPartial: (String) -> Unit
    ): String {
        val preamble = buildContextPreamble(
            userName = userName,
            nickname = nickname,
            style = style,
            language = language,
            memories = memories,
            isVoiceMode = isVoiceMode,
            isSmsMode = isSmsMode
        )
        val trimmedHistory = historyMessages.takeLast(24)

        val sdkHistory = mutableListOf<Content>()
        sdkHistory.add(content("user") { text(preamble) })
        sdkHistory.add(
            content("model") {
                text(
                    if (isSmsMode && !isVoiceMode) {
                        "Got it! ||| Ami ekdom real SMS-er moto kotha bolbo 😊"
                    } else {
                        "Understood! I'll stay warm, caring, and true to this vibe."
                    }
                )
            }
        )

        // Merge consecutive same-role messages so multi-bubble SMS history preserves valid chat turns.
        val joinSep = if (isSmsMode && !isVoiceMode) " ||| " else "\n"
        var pendingRole: String? = null
        val pendingParts = mutableListOf<String>()

        fun flushPending() {
            val role = pendingRole ?: return
            if (pendingParts.isNotEmpty()) {
                val merged = pendingParts.joinToString(joinSep)
                sdkHistory.add(content(role) { text(merged) })
            }
            pendingRole = null
            pendingParts.clear()
        }

        for (msg in trimmedHistory) {
            val role = if (msg.role == "MODEL") "model" else "user"
            val textBody = if (msg.text.isNotBlank()) msg.text else if (msg.hasImage) "[Shared an image]" else ""
            if (textBody.isBlank()) continue
            if (role == pendingRole) {
                pendingParts.add(textBody)
            } else {
                flushPending()
                pendingRole = role
                pendingParts.add(textBody)
            }
        }
        flushPending()

        return runWithFallback { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartial(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    companion object {
        private const val SMS_DELIMITER = "|||"
        private const val MAX_SMS_BUBBLES = 4

        /**
         * Splits a raw Gemini SMS-mode reply into 1..4 short chat bubbles,
         * stripping empty entries and stray delimiters.
         */
        fun splitSmsBubbles(rawReply: String): List<String> {
            val cleaned = rawReply.trim()
            if (cleaned.isBlank()) return emptyList()
            val parts = cleaned
                .split(SMS_DELIMITER)
                .map { it.trim().trim('"').trim() }
                .filter { it.isNotBlank() }
            if (parts.isEmpty()) return listOf(cleaned)
            return if (parts.size <= MAX_SMS_BUBBLES) {
                parts
            } else {
                val head = parts.take(MAX_SMS_BUBBLES - 1)
                val tail = parts.drop(MAX_SMS_BUBBLES - 1).joinToString(" ")
                head + tail
            }
        }
    }

    suspend fun generateImage(
        prompt: String,
        aspectRatio: ImageAspectRatioOption
    ): Bitmap? {
        val model = when (aspectRatio) {
            ImageAspectRatioOption.SQUARE_1_1 -> squareImageModel
            ImageAspectRatioOption.PORTRAIT_3_4 -> portraitImageModel
            ImageAspectRatioOption.LANDSCAPE_16_9 -> landscapeImageModel
        }
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
    }

    suspend fun analyzeDocumentBytes(
        bytes: ByteArray,
        mimeType: String,
        fileName: String,
        question: String,
        language: LanguagePreference,
        onPartial: (String) -> Unit
    ): String {
        val langHint = when (language) {
            LanguagePreference.BENGALI -> "Respond in clear, natural Bengali (বাংলা)."
            LanguagePreference.BANGLISH -> "Respond in friendly, clear Banglish."
            LanguagePreference.ENGLISH -> "Respond in clear English."
            LanguagePreference.AUTO -> "Match the language of the user's question (or Bengali/English mix if helpful)."
        }
        val promptContent = content {
            inlineData(bytes, mimeType)
            text(
                "You are FARU AI helping your user read the document '$fileName'. " +
                    "$langHint Be clear, structured with short headings or bullet points, and warm.\n\nUser request: $question"
            )
        }
        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartial(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun analyzeDocumentText(
        documentText: String,
        fileName: String,
        question: String,
        language: LanguagePreference,
        onPartial: (String) -> Unit
    ): String {
        val langHint = when (language) {
            LanguagePreference.BENGALI -> "Respond in clear, natural Bengali (বাংলা)."
            LanguagePreference.BANGLISH -> "Respond in friendly, clear Banglish."
            LanguagePreference.ENGLISH -> "Respond in clear English."
            LanguagePreference.AUTO -> "Match the language of the user's question."
        }
        val clamped = documentText.take(40_000)
        val prompt = """
            You are FARU AI helping your user understand the document '$fileName'.
            $langHint Be accurate, structured with short bullet points, and warm.

            User request: $question

            --- Document Content ---
            $clamped
        """.trimIndent()
        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartial(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }
}
