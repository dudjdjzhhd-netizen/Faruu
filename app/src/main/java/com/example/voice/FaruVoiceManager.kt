package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.ConversationStyle
import com.example.data.GeminiGirlVoice
import com.example.data.GeneratedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class FaruVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isBengali: Boolean,
    val isLikelyFemale: Boolean
)

/**
 * Dual-engine voice manager:
 * 1) Primary: Natural sweet girl AI voice via Gemini 3.1 Flash TTS, sniffing audio magic bytes
 *    and wrapping raw PCM into a standard RIFF/WAVE file for reliable MediaPlayer playback.
 * 2) Automatic fallback: On-device Android TextToSpeech (prioritizing Bengali female voices).
 * Also handles inline SpeechRecognizer dictation plus system RecognizerIntent fallback.
 */
class FaruVoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null
    private var ttsInitFailed = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingSpeakText: String? = null
    private var pendingGeminiReason: String? = null

    @Volatile
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeTempFile: File? = null
    private var speechJob: Job? = null
    private val voiceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var aiSpeechProvider: (suspend (text: String, voiceId: String, style: ConversationStyle) -> GeneratedAudio?)? = null

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _isSynthesizing = MutableStateFlow(false)
    val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<FaruVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<FaruVoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow<String?>(GeminiGirlVoice.LEDA.storageKey)
    val selectedVoiceName: StateFlow<String?> = _selectedVoiceName.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _hasBengaliVoice = MutableStateFlow(false)
    val hasBengaliVoice: StateFlow<Boolean> = _hasBengaliVoice.asStateFlow()

    private val _isDeviceMuted = MutableStateFlow(false)
    val isDeviceMuted: StateFlow<Boolean> = _isDeviceMuted.asStateFlow()

    private var speechSpeed: Float = 1.0f
    private var speechPitch: Float = 1.12f
    private var speechVolume: Float = 0.95f

    init {
        refreshMuteStatus()
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            ttsInitFailed = true
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun refreshMuteStatus() {
        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1
        _isDeviceMuted.value = currentVol <= 0
    }

    fun setAiSpeechProvider(
        provider: suspend (text: String, voiceId: String, style: ConversationStyle) -> GeneratedAudio?
    ) {
        aiSpeechProvider = provider
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsInitFailed = true
            _ttsReady.value = false
            pendingSpeakText?.let {
                pendingSpeakText = null
                _voiceError.value = pendingGeminiReason
                    ?: "On-device voice engine is unavailable. Check your internet for Sweet Girl AI Voice."
                pendingGeminiReason = null
            }
            return
        }
        val engine = tts ?: return
        ttsInitFailed = false
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                abandonAudioFocus()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                abandonAudioFocus()
                _voiceError.value = "Could not play voice on this device."
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
                abandonAudioFocus()
                Log.w(TAG, "Device TTS error code=$errorCode")
                _voiceError.value = when (errorCode) {
                    TextToSpeech.ERROR_NETWORK, TextToSpeech.ERROR_NETWORK_TIMEOUT ->
                        "Voice network error. Check your connection and try again."
                    TextToSpeech.ERROR_NOT_INSTALLED_YET ->
                        "Bengali voice pack is not downloaded yet. Tap Install above."
                    else -> "Device speech playback failed (code $errorCode)."
                }
            }
        })

        refreshVoices()
        _ttsReady.value = true
        pendingSpeakText?.let { queued ->
            val reason = pendingGeminiReason
            pendingSpeakText = null
            pendingGeminiReason = null
            speakWithDeviceTts(queued, reason)
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = try {
            engine.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }

        val mapped = voices
            .filter { !it.isNetworkConnectionRequired || it.locale.language == "bn" || it.locale.language == "en" }
            .map { voice ->
                val tag = voice.locale.toLanguageTag()
                val lower = voice.name.lowercase(Locale.ROOT)
                val isBn = voice.locale.language.equals("bn", ignoreCase = true)
                val likelyFemale = lower.contains("female") ||
                    lower.contains("bgc") ||
                    lower.contains("bgb") ||
                    lower.contains("sfg") ||
                    lower.contains("tpf") ||
                    lower.contains("enc") ||
                    lower.contains("end") ||
                    lower.contains("bn-bd-x-ban") ||
                    lower.contains("bn-in-x-bnf") ||
                    lower.contains("bn-in-x-bnd") ||
                    (!lower.contains("male") && !lower.contains("-m-"))
                val friendlyLang = when {
                    tag.startsWith("bn-BD", true) -> "Bengali (BD)"
                    tag.startsWith("bn-IN", true) -> "Bengali (IN)"
                    isBn -> "Bengali"
                    tag.startsWith("en-IN", true) -> "English (IN)"
                    tag.startsWith("en-GB", true) -> "English (UK)"
                    tag.startsWith("en-US", true) -> "English (US)"
                    else -> voice.locale.displayName
                }
                val suffix = voice.name.substringAfterLast("-").take(8).uppercase(Locale.ROOT)
                FaruVoiceOption(
                    name = voice.name,
                    displayLabel = "$friendlyLang · $suffix",
                    localeTag = tag,
                    isBengali = isBn,
                    isLikelyFemale = likelyFemale
                )
            }
            .sortedWith(
                compareByDescending<FaruVoiceOption> { it.isBengali }
                    .thenByDescending { it.localeTag.startsWith("en-IN", true) }
                    .thenByDescending { it.isLikelyFemale }
                    .thenBy { it.displayLabel }
            )
            .distinctBy { it.name }
            .take(24)

        _availableVoices.value = mapped
        _hasBengaliVoice.value = mapped.any { it.isBengali }

        val targetName = _selectedVoiceName.value
        val deviceVoice = if (!targetName.isNullOrBlank() && !targetName.startsWith("gemini:")) {
            voices.firstOrNull { it.name == targetName }
        } else {
            val bestOption = mapped.firstOrNull { it.isBengali && it.isLikelyFemale }
                ?: mapped.firstOrNull { it.isBengali }
                ?: mapped.firstOrNull { it.localeTag.startsWith("en-IN", true) }
                ?: mapped.firstOrNull()
            bestOption?.let { opt -> voices.firstOrNull { it.name == opt.name } }
        }
        if (deviceVoice != null) {
            applyDeviceVoiceObject(engine, deviceVoice)
        } else {
            val res = engine.setLanguage(Locale("bn", "BD"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale("en", "IN"))
            }
        }
    }

    fun selectVoice(voiceName: String) {
        _selectedVoiceName.value = voiceName
        if (!voiceName.startsWith("gemini:")) {
            val engine = tts ?: return
            val match = try {
                engine.voices?.firstOrNull { it.name == voiceName }
            } catch (_: Exception) {
                null
            }
            if (match != null) {
                applyDeviceVoiceObject(engine, match)
            }
        }
    }

    private fun applyDeviceVoiceObject(engine: TextToSpeech, voice: Voice) {
        try {
            engine.voice = voice
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply voice ${voice.name}", e)
        }
    }

    fun updateSettings(speed: Float, pitch: Float, volume: Float, voiceName: String? = null) {
        speechSpeed = speed.coerceIn(0.5f, 2.0f)
        speechPitch = pitch.coerceIn(0.5f, 2.0f)
        speechVolume = volume.coerceIn(0.0f, 1.0f)
        try {
            activeMediaPlayer?.setVolume(speechVolume, speechVolume)
        } catch (_: Exception) {
        }
        if (!voiceName.isNullOrBlank() && voiceName != _selectedVoiceName.value) {
            selectVoice(voiceName)
        }
    }

    /**
     * Speaks aloud using the selected Sweet Girl AI Voice (Gemini TTS) with automatic
     * fallback to on-device Android TTS if offline or unavailable.
     */
    fun speak(rawText: String, style: ConversationStyle = ConversationStyle.SWEET) {
        val clean = sanitizeForSpeech(rawText)
        if (clean.isBlank()) return
        stopSpeaking()
        refreshMuteStatus()
        _voiceError.value = null

        val chosen = _selectedVoiceName.value ?: GeminiGirlVoice.LEDA.storageKey
        val geminiVoice = GeminiGirlVoice.fromStorageKey(chosen)
        val provider = aiSpeechProvider

        if (geminiVoice != null && provider != null && chosen.startsWith("gemini:")) {
            speechJob = voiceScope.launch {
                _isSynthesizing.value = true
                try {
                    val audio = provider(clean.take(800), geminiVoice.voiceId, style)
                    _isSynthesizing.value = false
                    if (audio != null && audio.bytes.isNotEmpty()) {
                        playGeneratedAudio(audio)
                    } else {
                        Log.w(TAG, "Gemini TTS returned empty audio; falling back to device TTS")
                        speakWithDeviceTts(clean, "AI voice returned empty audio. Using device voice.")
                    }
                } catch (e: CancellationException) {
                    _isSynthesizing.value = false
                    throw e
                } catch (e: Exception) {
                    _isSynthesizing.value = false
                    val reason = formatTtsError(e)
                    Log.w(TAG, "Gemini TTS failed ($reason); falling back to device TTS", e)
                    speakWithDeviceTts(clean, reason)
                }
            }
        } else {
            speakWithDeviceTts(clean)
        }
    }

    private fun formatTtsError(e: Exception): String {
        val msg = e.localizedMessage.orEmpty()
        val lower = msg.lowercase(Locale.ROOT)
        return when {
            "403" in lower || "app check" in lower ->
                "AI voice blocked (HTTP 403 / App Check). Using device voice."
            "429" in lower || "quota" in lower ->
                "AI voice rate limit reached. Using device voice for now."
            "timeout" in lower || "deadline" in lower ->
                "AI voice timed out. Using device voice."
            else -> "AI voice unavailable right now. Using device voice."
        }
    }

    private suspend fun playGeneratedAudio(audio: GeneratedAudio) {
        val sniffedExt = detectAudioExtension(audio.bytes, audio.mimeType)
        val fileToPlay = withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "faru_tts_${System.currentTimeMillis()}.$sniffedExt")
            val payload = if (sniffedExt == "wav" && !hasRiffHeader(audio.bytes)) {
                val sampleRate = Regex("rate=(\\d+)").find(audio.mimeType.lowercase(Locale.ROOT))
                    ?.groupValues?.get(1)?.toIntOrNull() ?: 24_000
                wrapPcm16MonoAsWav(audio.bytes, sampleRate)
            } else {
                audio.bytes
            }
            FileOutputStream(file).use { it.write(payload) }
            file
        }

        val started = playMediaFile(fileToPlay)
        if (!started) {
            fileToPlay.delete()
            _voiceError.value = "Could not decode AI audio on this device."
        }
    }

    private fun playMediaFile(file: File): Boolean {
        requestAudioFocus()
        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setVolume(speechVolume, speechVolume)
                setOnCompletionListener { mp ->
                    releasePlayerIfMatches(mp, file)
                }
                setOnErrorListener { mp, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    releasePlayerIfMatches(mp, file)
                    _voiceError.value = "Audio playback interrupted (error $what)."
                    true
                }
            }
            activeMediaPlayer = player
            activeTempFile = file
            _isSpeaking.value = true
            player.start()
            if (abs(speechSpeed - 1.0f) > 0.05f) {
                try {
                    player.playbackParams = PlaybackParams()
                        .setSpeed(speechSpeed.coerceIn(0.6f, 1.8f))
                        .setPitch(1.0f)
                } catch (e: Exception) {
                    Log.w(TAG, "PlaybackParams speed unsupported on device", e)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error playing TTS media file", e)
            try {
                player?.release()
            } catch (_: Exception) {
            }
            if (activeMediaPlayer === player) {
                activeMediaPlayer = null
                activeTempFile = null
            }
            _isSpeaking.value = false
            abandonAudioFocus()
            false
        }
    }

    private fun releasePlayerIfMatches(mp: MediaPlayer, file: File) {
        synchronized(this) {
            try {
                mp.release()
            } catch (_: Exception) {
            }
            try {
                file.delete()
            } catch (_: Exception) {
            }
            if (activeMediaPlayer === mp) {
                activeMediaPlayer = null
                activeTempFile = null
                _isSpeaking.value = false
                abandonAudioFocus()
            }
        }
    }

    private fun detectAudioExtension(bytes: ByteArray, mimeType: String): String {
        if (hasRiffHeader(bytes)) return "wav"
        if (bytes.size >= 4 &&
            bytes[0] == 'O'.code.toByte() &&
            bytes[1] == 'g'.code.toByte() &&
            bytes[2] == 'g'.code.toByte() &&
            bytes[3] == 'S'.code.toByte()
        ) return "ogg"
        if (bytes.size >= 3 &&
            bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte()
        ) return "mp3"
        if (bytes.size >= 2 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            ((bytes[1].toInt() and 0xE0) == 0xE0)
        ) return "mp3"
        if (bytes.size >= 8 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) return "m4a"

        val mime = mimeType.lowercase(Locale.ROOT)
        return when {
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("ogg") || mime.contains("opus") -> "ogg"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "m4a"
            // Raw PCM (L16) and WAV both map cleanly to a playable WAV file.
            else -> "wav"
        }
    }

    private fun hasRiffHeader(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()

    private fun wrapPcm16MonoAsWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcmData.size
        val totalSize = 36 + dataSize

        val out = ByteArrayOutputStream(44 + dataSize)
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(totalSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM chunk size
        writeShortLE(1) // AudioFormat = PCM
        writeShortLE(channels)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(blockAlign)
        writeShortLE(bitsPerSample)
        writeAscii("data")
        writeIntLE(dataSize)
        out.write(pcmData)
        return out.toByteArray()
    }

    private fun containsBengaliScript(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }

    private fun speakWithDeviceTts(clean: String, fallbackReason: String? = null) {
        val engine = tts
        if (engine == null || ttsInitFailed) {
            _voiceError.value = fallbackReason
                ?: "Voice engine is unavailable on this device. Check internet for Sweet Girl AI Voice."
            return
        }
        if (!_ttsReady.value) {
            pendingSpeakText = clean
            pendingGeminiReason = fallbackReason
            return
        }
        if (containsBengaliScript(clean) && !_hasBengaliVoice.value) {
            _voiceError.value = buildString {
                if (!fallbackReason.isNullOrBlank()) append("$fallbackReason ")
                append("No Bengali offline voice pack installed yet — tap Install above or stay online for Faru's Sweet Girl AI Voice.")
            }
        } else if (!fallbackReason.isNullOrBlank()) {
            _voiceError.value = fallbackReason
        }

        requestAudioFocus()
        engine.setSpeechRate(speechSpeed)
        engine.setPitch(speechPitch)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume)
        }
        val utteranceId = "faru_${UUID.randomUUID()}"
        val result = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result == TextToSpeech.ERROR) {
            _isSpeaking.value = false
            abandonAudioFocus()
            _voiceError.value = fallbackReason ?: "Failed to start device speech playback."
        }
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun stopSpeaking() {
        speechJob?.cancel()
        speechJob = null
        pendingSpeakText = null
        pendingGeminiReason = null
        _isSynthesizing.value = false
        synchronized(this) {
            activeMediaPlayer?.let { player ->
                activeMediaPlayer = null
                try {
                    if (player.isPlaying) player.stop()
                } catch (_: Exception) {
                }
                try {
                    player.release()
                } catch (_: Exception) {
                }
            }
            activeTempFile?.let { file ->
                activeTempFile = null
                try {
                    file.delete()
                } catch (_: Exception) {
                }
            }
        }
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        abandonAudioFocus()
        _isSpeaking.value = false
    }

    fun buildSystemSpeechIntent(languageTag: String = "bn-BD"): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to FARU AI...")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    fun startListening(
        languageTag: String = "bn-BD",
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onNeedSystemFallback: ((Intent) -> Unit)? = null
    ) {
        mainHandler.post {
            stopSpeaking()
            _voiceError.value = null
            _partialTranscript.value = ""

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                if (onNeedSystemFallback != null) {
                    onNeedSystemFallback(buildSystemSpeechIntent(languageTag))
                } else {
                    val msg = "Voice recognition is not available on this device. You can type below instead."
                    _voiceError.value = msg
                    onError(msg)
                }
                return@post
            }

            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        val isLanguageError = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                            )
                        val shouldTrySystemDialog = error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            isLanguageError

                        if (shouldTrySystemDialog && onNeedSystemFallback != null) {
                            onNeedSystemFallback(buildSystemSpeechIntent(languageTag))
                            return
                        }

                        val msg = if (isLanguageError) {
                            "This language pack isn't ready on-device. Switch to English or type below."
                        } else {
                            when (error) {
                                SpeechRecognizer.ERROR_AUDIO ->
                                    "Microphone recording failed. Check your mic or type below."
                                SpeechRecognizer.ERROR_NO_MATCH ->
                                    "Couldn't catch that clearly. Speak closer and try again."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                    "No speech heard. Tap the mic and speak right away."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                    "Microphone permission is required."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                    "Internet issue while listening. Try again."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                                    "Voice engine is busy. Wait a second and tap again."
                                SpeechRecognizer.ERROR_SERVER ->
                                    "Speech server error. Try again or type below."
                                else ->
                                    "Voice recognition failed (code $error). Try again or type below."
                            }
                        }
                        _voiceError.value = msg
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                            .trim()
                        _partialTranscript.value = ""
                        if (text.isNotBlank()) {
                            onResult(text)
                        } else {
                            val msg = "I didn't hear any words. Try again."
                            _voiceError.value = msg
                            onError(msg)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        _partialTranscript.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                if (onNeedSystemFallback != null) {
                    onNeedSystemFallback(buildSystemSpeechIntent(languageTag))
                } else {
                    val msg = e.localizedMessage ?: "Failed to start voice recognition."
                    _voiceError.value = msg
                    onError(msg)
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
        }
    }

    fun openTtsSettings() {
        try {
            val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open TTS settings", e)
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun setError(message: String) {
        _voiceError.value = message
    }

    fun release() {
        stopSpeaking()
        voiceScope.cancel()
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {
        }
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }

    private fun sanitizeForSpeech(input: String): String {
        return input
            .replace("|||", " ")
            .replace(Regex("[*_`#~>]"), "")
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "")
            .replace(Regex("[\\u2600-\\u27BF]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        private const val TAG = "FaruVoiceManager"
    }
}
