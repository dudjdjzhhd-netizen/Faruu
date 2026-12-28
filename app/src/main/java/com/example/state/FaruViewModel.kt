package com.example.state

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.ConversationStyle
import com.example.data.DocumentRecord
import com.example.data.FaruAiService
import com.example.data.FaruRepository
import com.example.data.GeminiGirlVoice
import com.example.data.GeneratedImageRecord
import com.example.data.ImageAspectRatioOption
import com.example.data.LanguagePreference
import com.example.data.LocalImageStore
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.voice.FaruVoiceManager
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "FaruViewModel"
private const val STOP_TIMEOUT_MS = 5_000L
private const val MAX_DOCUMENT_BYTES = 18 * 1024 * 1024

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String, val localFileName: String) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

sealed interface DocReaderUiState {
    data object Idle : DocReaderUiState
    data class Loading(val fileName: String) : DocReaderUiState
    data class Streaming(val fileName: String, val partialSummary: String) : DocReaderUiState
    data class Success(val fileName: String, val mimeType: String, val summary: String) : DocReaderUiState
    data class Error(val message: String) : DocReaderUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class FaruViewModel(
    private val repository: FaruRepository,
    private val aiService: FaruAiService,
    val imageStore: LocalImageStore,
    val voiceManager: FaruVoiceManager,
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String?,
    private val initialPhotoUrl: String?
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiState("profile")

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId).toUiState("conversations")

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId).toUiState("memories")

    val documentsState: StateFlow<UiState<List<DocumentRecord>>> =
        repository.observeDocuments(currentUserId).toUiState("documents")

    val generatedImagesState: StateFlow<UiState<List<GeneratedImageRecord>>> =
        repository.observeGeneratedImages(currentUserId).toUiState("generated images")

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) flowOf(emptyList())
                else repository.observeMessages(currentUserId, convId)
            }
            .toUiState("messages")

    private val _isChatGenerating = MutableStateFlow(false)
    val isChatGenerating: StateFlow<Boolean> = _isChatGenerating.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _activeChatStyle = MutableStateFlow(ConversationStyle.SWEET)
    val activeChatStyle: StateFlow<ConversationStyle> = _activeChatStyle.asStateFlow()

    private val _smsModeEnabled = MutableStateFlow(true)
    val smsModeEnabled: StateFlow<Boolean> = _smsModeEnabled.asStateFlow()

    private val _autoSpeakEnabled = MutableStateFlow(true)
    val autoSpeakEnabled: StateFlow<Boolean> = _autoSpeakEnabled.asStateFlow()

    fun toggleSmsMode() {
        _smsModeEnabled.value = !_smsModeEnabled.value
    }

    fun setAutoSpeakEnabled(enabled: Boolean) {
        _autoSpeakEnabled.value = enabled
        if (!enabled) {
            voiceManager.stopSpeaking()
        }
        updatePreferences(voiceEnabled = enabled)
        _toastMessage.tryEmit(if (enabled) "Text Voice ON" else "Text Voice OFF")
    }

    fun toggleAutoSpeak() {
        setAutoSpeakEnabled(!_autoSpeakEnabled.value)
    }

    private val _voiceConversationReply = MutableStateFlow("")
    val voiceConversationReply: StateFlow<String> = _voiceConversationReply.asStateFlow()

    private val _voiceLastHeard = MutableStateFlow("")
    val voiceLastHeard: StateFlow<String> = _voiceLastHeard.asStateFlow()

    private val _isVoiceThinking = MutableStateFlow(false)
    val isVoiceThinking: StateFlow<Boolean> = _isVoiceThinking.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _docReaderState = MutableStateFlow<DocReaderUiState>(DocReaderUiState.Idle)
    val docReaderState: StateFlow<DocReaderUiState> = _docReaderState.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    init {
        voiceManager.setAiSpeechProvider { text, voiceId, style ->
            aiService.synthesizeSweetVoice(text = text, voiceId = voiceId, style = style)
        }
        viewModelScope.launch {
            repository.ensureUserProfile(
                userId = currentUserId,
                displayName = initialDisplayName,
                email = initialEmail,
                photoUrl = initialPhotoUrl
            ).onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "Could not sync user profile.")
            }
        }
        viewModelScope.launch {
            profileState.collect { state ->
                val profile = (state as? UiState.Success)?.data ?: return@collect
                _activeChatStyle.value = ConversationStyle.fromRaw(profile.preferredStyle)
                _autoSpeakEnabled.value = profile.voiceEnabled
                voiceManager.updateSettings(
                    speed = profile.voiceSpeed.toFloat(),
                    pitch = profile.voicePitch.toFloat(),
                    volume = profile.voiceVolume.toFloat(),
                    voiceName = profile.selectedVoiceName
                )
            }
        }
    }

    private fun currentProfile(): UserProfile? =
        (profileState.value as? UiState.Success)?.data

    private fun currentMemories(): List<MemoryItem> =
        (memoriesState.value as? UiState.Success)?.data.orEmpty()

    private fun currentMessages(): List<ChatMessage> =
        (activeMessagesState.value as? UiState.Success)?.data.orEmpty()

    fun setActiveChatStyle(style: ConversationStyle) {
        _activeChatStyle.value = style
        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateConversationMeta(currentUserId, convId, style = style)
            }
        }
    }

    fun startNewChat() {
        _activeConversationId.value = null
        _streamingReply.value = ""
        _chatError.value = null
    }

    fun openConversation(conversation: Conversation) {
        _activeConversationId.value = conversation.id
        _activeChatStyle.value = ConversationStyle.fromRaw(conversation.style)
        _streamingReply.value = ""
        _chatError.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(currentUserId, conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                    _toastMessage.tryEmit("Chat deleted.")
                }
                .onFailure {
                    _toastMessage.tryEmit(it.localizedMessage ?: "Failed to delete chat.")
                }
        }
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun sendChatMessage(
        rawText: String,
        isVoiceMessage: Boolean = false,
        autoSpeakIfEnabled: Boolean = true
    ) {
        val text = rawText.trim()
        if (text.isBlank() || _isChatGenerating.value) return

        val profile = currentProfile()
        val language = LanguagePreference.fromRaw(profile?.preferredLanguage)
        val style = _activeChatStyle.value
        val displayName = profile?.displayName ?: initialDisplayName
        val nickname = profile?.nickname
        val historySnapshot = currentMessages()
        val memoriesSnapshot = currentMemories()

        _chatError.value = null
        _isChatGenerating.value = true
        _streamingReply.value = ""

        viewModelScope.launch {
            try {
                val convId = _activeConversationId.value ?: run {
                    val created = repository.createConversation(
                        userId = currentUserId,
                        title = text.take(42),
                        style = style
                    )
                    val newId = created.getOrElse { err ->
                        _chatError.value = err.localizedMessage ?: "Failed to create chat thread."
                        return@launch
                    }
                    _activeConversationId.value = newId
                    newId
                }

                repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "USER",
                    text = text,
                    voiceMessage = isVoiceMessage,
                    emotionTag = style.name
                )
                repository.updateConversationMeta(
                    userId = currentUserId,
                    conversationId = convId,
                    lastMessagePreview = text,
                    style = style,
                    incrementCountBy = 1L
                )

                val useSmsMode = _smsModeEnabled.value && !isVoiceMessage
                val reply = aiService.streamChatReply(
                    historyMessages = historySnapshot,
                    userMessage = text,
                    userName = displayName,
                    nickname = nickname,
                    style = style,
                    language = language,
                    memories = memoriesSnapshot,
                    isVoiceMode = isVoiceMessage,
                    isSmsMode = useSmsMode,
                    onPartial = { partial ->
                        if (!useSmsMode) {
                            _streamingReply.value = partial
                        }
                    }
                )

                if (reply.isNotBlank()) {
                    if (useSmsMode) {
                        val bubbles = FaruAiService.splitSmsBubbles(reply)
                        if (bubbles.isEmpty()) {
                            _chatError.value = "FARU AI returned an empty reply. Please try again."
                        } else {
                            bubbles.forEachIndexed { index, bubble ->
                                if (index > 0) {
                                    _streamingReply.value = ""
                                    delay((380L + bubble.length * 14L).coerceAtMost(950L))
                                }
                                repository.addMessage(
                                    userId = currentUserId,
                                    conversationId = convId,
                                    role = "MODEL",
                                    text = bubble,
                                    voiceMessage = false,
                                    emotionTag = style.name
                                )
                            }
                            repository.updateConversationMeta(
                                userId = currentUserId,
                                conversationId = convId,
                                lastMessagePreview = bubbles.last(),
                                incrementCountBy = bubbles.size.toLong()
                            )
                            if (autoSpeakIfEnabled && _autoSpeakEnabled.value) {
                                voiceManager.speak(bubbles.joinToString(" "), style)
                            }
                        }
                    } else {
                        repository.addMessage(
                            userId = currentUserId,
                            conversationId = convId,
                            role = "MODEL",
                            text = reply,
                            voiceMessage = isVoiceMessage,
                            emotionTag = style.name
                        )
                        repository.updateConversationMeta(
                            userId = currentUserId,
                            conversationId = convId,
                            lastMessagePreview = reply,
                            incrementCountBy = 1L
                        )
                        if (autoSpeakIfEnabled && _autoSpeakEnabled.value) {
                            voiceManager.speak(reply, style)
                        }
                    }
                } else {
                    _chatError.value = "FARU AI returned an empty reply. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _chatError.value = "Response timed out. Please check your connection and try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _chatError.value = formatAiError(e)
            } finally {
                _streamingReply.value = ""
                _isChatGenerating.value = false
            }
        }
    }

    fun generateImageInsideChat(promptText: String) {
        val prompt = promptText.trim()
        if (prompt.isBlank() || _isChatGenerating.value) return
        val style = _activeChatStyle.value
        _chatError.value = null
        _isChatGenerating.value = true
        _streamingReply.value = "Creating your magical image..."

        viewModelScope.launch {
            try {
                val convId = _activeConversationId.value ?: run {
                    val created = repository.createConversation(
                        userId = currentUserId,
                        title = "Art: ${prompt.take(30)}",
                        style = style
                    )
                    val newId = created.getOrElse { err ->
                        _chatError.value = err.localizedMessage ?: "Failed to create chat thread."
                        return@launch
                    }
                    _activeConversationId.value = newId
                    newId
                }
                repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "USER",
                    text = "Create image: $prompt"
                )
                val bitmap = aiService.generateImage(prompt, ImageAspectRatioOption.SQUARE_1_1)
                if (bitmap != null) {
                    val localName = imageStore.saveBitmapLocally(bitmap)
                    repository.saveGeneratedImageRecord(
                        userId = currentUserId,
                        prompt = prompt,
                        aspectRatio = ImageAspectRatioOption.SQUARE_1_1,
                        localFileName = localName
                    )
                    repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "MODEL",
                        text = "Here you go! Created for you with love",
                        localImagePath = localName
                    )
                    repository.updateConversationMeta(
                        userId = currentUserId,
                        conversationId = convId,
                        lastMessagePreview = "Image: $prompt",
                        incrementCountBy = 2L
                    )
                } else {
                    _chatError.value = "Image model returned no image. Try a clearer description."
                }
            } catch (e: TimeoutCancellationException) {
                _chatError.value = "Image generation timed out after 60 seconds. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat image generation failed", e)
                _chatError.value = formatImageAiError(e)
            } finally {
                _streamingReply.value = ""
                _isChatGenerating.value = false
            }
        }
    }

    fun sendVoiceTurn(spokenText: String) {
        val text = spokenText.trim()
        if (text.isBlank() || _isVoiceThinking.value) return
        voiceManager.clearError()
        _voiceLastHeard.value = text
        _voiceConversationReply.value = ""
        _isVoiceThinking.value = true

        val profile = currentProfile()
        val language = LanguagePreference.fromRaw(profile?.preferredLanguage)
        val style = ConversationStyle.fromRaw(profile?.preferredStyle)
        val displayName = profile?.displayName ?: initialDisplayName
        val nickname = profile?.nickname

        viewModelScope.launch {
            try {
                val reply = aiService.streamChatReply(
                    historyMessages = currentMessages().takeLast(6),
                    userMessage = text,
                    userName = displayName,
                    nickname = nickname,
                    style = style,
                    language = language,
                    memories = currentMemories(),
                    isVoiceMode = true,
                    onPartial = { partial -> _voiceConversationReply.value = partial }
                )
                if (reply.isNotBlank()) {
                    _voiceConversationReply.value = reply
                    if (_autoSpeakEnabled.value) {
                        voiceManager.speak(reply, style)
                    }
                    // Persist voice exchange into active or new conversation
                    val convId = _activeConversationId.value ?: repository.createConversation(
                        userId = currentUserId,
                        title = "Voice: ${text.take(30)}",
                        style = style
                    ).getOrNull()?.also { _activeConversationId.value = it }
                    if (convId != null) {
                        repository.addMessage(currentUserId, convId, "USER", text, voiceMessage = true)
                        repository.addMessage(currentUserId, convId, "MODEL", reply, voiceMessage = true)
                        repository.updateConversationMeta(
                            userId = currentUserId,
                            conversationId = convId,
                            lastMessagePreview = reply,
                            incrementCountBy = 2L
                        )
                    }
                } else {
                    _voiceConversationReply.value = "I didn't get a response. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                _voiceConversationReply.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice turn failed", e)
                _voiceConversationReply.value = formatAiError(e)
            } finally {
                _isVoiceThinking.value = false
            }
        }
    }

    // ---- AI Image Generator ----

    fun generateStandaloneImage(promptText: String, aspectRatio: ImageAspectRatioOption) {
        val prompt = promptText.trim()
        if (prompt.isBlank()) {
            _imageGenState.value = ImageGenUiState.Error("Please enter an image prompt first.")
            return
        }
        _imageGenState.value = ImageGenUiState.Loading
        viewModelScope.launch {
            try {
                val bitmap = aiService.generateImage(prompt, aspectRatio)
                if (bitmap != null) {
                    val fileName = imageStore.saveBitmapLocally(bitmap)
                    repository.saveGeneratedImageRecord(
                        userId = currentUserId,
                        prompt = prompt,
                        aspectRatio = aspectRatio,
                        localFileName = fileName
                    )
                    _imageGenState.value = ImageGenUiState.Success(bitmap, prompt, fileName)
                } else {
                    _imageGenState.value = ImageGenUiState.Error("No image was returned by the model.")
                }
            } catch (e: TimeoutCancellationException) {
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds.")
            } catch (e: QuotaExceededException) {
                _imageGenState.value = ImageGenUiState.Error("Rate limit or quota exceeded. Please try again later.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenUiState.Error(formatImageAiError(e))
            }
        }
    }

    fun deleteGeneratedImage(record: GeneratedImageRecord) {
        viewModelScope.launch {
            imageStore.deleteLocalFile(record.localFileName)
            repository.deleteGeneratedImageRecord(currentUserId, record.id)
                .onSuccess { _toastMessage.tryEmit("Image removed.") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun saveBitmapToGallery(bitmap: Bitmap) {
        viewModelScope.launch {
            imageStore.saveToGallery(bitmap)
                .onSuccess { _toastMessage.tryEmit("Saved to Pictures/FaruAI!") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Failed to save image.") }
        }
    }

    fun shareBitmap(bitmap: Bitmap, caption: String) {
        viewModelScope.launch {
            imageStore.shareBitmap(bitmap, caption)
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Failed to share image.") }
        }
    }

    // ---- Document Reader ----

    fun analyzeDocument(
        resolver: ContentResolver,
        uri: Uri,
        question: String
    ) {
        val cleanQuestion = question.trim().ifBlank { "Summarize the key points clearly and warmly." }
        viewModelScope.launch {
            var fileName = "document"
            try {
                val (resolvedName, resolvedMime) = withContext(Dispatchers.IO) {
                    var name = "document"
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) name = cursor.getString(idx) ?: name
                        }
                    }
                    val mime = resolver.getType(uri) ?: "application/octet-stream"
                    name to mime
                }
                fileName = resolvedName
                _docReaderState.value = DocReaderUiState.Loading(fileName)

                val bytes = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes()
                    } ?: error("Could not read selected file.")
                }

                if (bytes.size > MAX_DOCUMENT_BYTES) {
                    _docReaderState.value = DocReaderUiState.Error("File is too large (max 18 MB).")
                    return@launch
                }

                val language = LanguagePreference.fromRaw(currentProfile()?.preferredLanguage)
                val isPlainText = resolvedMime.startsWith("text/") ||
                    fileName.endsWith(".txt", true) ||
                    fileName.endsWith(".md", true) ||
                    fileName.endsWith(".csv", true) ||
                    fileName.endsWith(".json", true)

                val summary = if (isPlainText) {
                    val decodedText = bytes.toString(Charsets.UTF_8)
                    aiService.analyzeDocumentText(
                        documentText = decodedText,
                        fileName = fileName,
                        question = cleanQuestion,
                        language = language,
                        onPartial = { partial ->
                            _docReaderState.value = DocReaderUiState.Streaming(fileName, partial)
                        }
                    )
                } else {
                    aiService.analyzeDocumentBytes(
                        bytes = bytes,
                        mimeType = resolvedMime,
                        fileName = fileName,
                        question = cleanQuestion,
                        language = language,
                        onPartial = { partial ->
                            _docReaderState.value = DocReaderUiState.Streaming(fileName, partial)
                        }
                    )
                }

                if (summary.isNotBlank()) {
                    _docReaderState.value = DocReaderUiState.Success(fileName, resolvedMime, summary)
                    repository.saveDocumentRecord(
                        userId = currentUserId,
                        fileName = fileName,
                        mimeType = resolvedMime,
                        summary = summary
                    )
                } else {
                    _docReaderState.value = DocReaderUiState.Error("No summary returned for $fileName.")
                }
            } catch (e: TimeoutCancellationException) {
                _docReaderState.value = DocReaderUiState.Error("Document analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis failed for $fileName", e)
                _docReaderState.value = DocReaderUiState.Error(formatAiError(e))
            }
        }
    }

    fun deleteDocumentRecord(docId: String) {
        viewModelScope.launch {
            repository.deleteDocumentRecord(currentUserId, docId)
                .onSuccess { _toastMessage.tryEmit("Document summary deleted.") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    // ---- Personal Memory ----

    fun addMemory(title: String, content: String, category: MemoryCategory, pinned: Boolean) {
        viewModelScope.launch {
            repository.addMemory(currentUserId, title, content, category, pinned)
                .onSuccess { _toastMessage.tryEmit("Saved to FARU's memory!") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Could not save memory.") }
        }
    }

    fun updateMemory(
        memoryId: String,
        title: String,
        content: String,
        category: MemoryCategory,
        pinned: Boolean
    ) {
        viewModelScope.launch {
            repository.updateMemory(currentUserId, memoryId, title, content, category, pinned)
                .onSuccess { _toastMessage.tryEmit("Memory updated.") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun toggleMemoryPinned(item: MemoryItem) {
        viewModelScope.launch {
            repository.updateMemory(currentUserId, item.id, pinned = !item.pinned)
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Could not update memory.") }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryId)
                .onSuccess { _toastMessage.tryEmit("Memory deleted.") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "Delete failed.") }
        }
    }

    // ---- Settings & Voice Preferences ----

    fun updatePreferences(
        nickname: String? = null,
        preferredStyle: ConversationStyle? = null,
        preferredLanguage: LanguagePreference? = null,
        voiceEnabled: Boolean? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        voiceVolume: Double? = null,
        selectedVoiceName: String? = null
    ) {
        viewModelScope.launch {
            repository.updatePreferences(
                userId = currentUserId,
                nickname = nickname,
                preferredStyle = preferredStyle,
                preferredLanguage = preferredLanguage,
                voiceEnabled = voiceEnabled,
                voiceSpeed = voiceSpeed,
                voicePitch = voicePitch,
                voiceVolume = voiceVolume,
                selectedVoiceName = selectedVoiceName
            ).onFailure {
                _toastMessage.tryEmit(it.localizedMessage ?: "Could not save preference.")
            }
        }
    }

    fun selectSweetGirlVoice(voice: GeminiGirlVoice, playPreview: Boolean = true) {
        voiceManager.selectVoice(voice.storageKey)
        updatePreferences(selectedVoiceName = voice.storageKey)
        if (playPreview) {
            val style = _activeChatStyle.value
            voiceManager.speak(
                "হ্যালো! আমি ফারু এআই। কেমন আছো আজকে? তোমার সাথে কথা বলতে আমার খুব ভালো লাগছে!",
                style = style
            )
        }
    }

    fun notifyMessage(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    private fun formatAiError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            "app check" in raw.lowercase() || "403" in raw ->
                "Firebase AI Logic App Check attestation failed (HTTP 403). Please verify Firebase setup."
            "quota" in raw.lowercase() || "429" in raw ->
                "AI rate limit reached. Please wait a moment and try again."
            else -> raw.ifBlank { "Something went wrong while connecting to FARU AI." }
        }
    }

    private fun formatImageAiError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            "billing" in raw.lowercase() || "blaze" in raw.lowercase() ->
                "Image generation requires a Firebase Blaze billing plan enabled on the project."
            else -> formatAiError(e)
        }
    }

    companion object {
        fun provideFactory(
            repository: FaruRepository,
            aiService: FaruAiService,
            imageStore: LocalImageStore,
            voiceManager: FaruVoiceManager,
            currentUserId: String,
            displayName: String,
            email: String?,
            photoUrl: String?
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FaruViewModel(
                    repository = repository,
                    aiService = aiService,
                    imageStore = imageStore,
                    voiceManager = voiceManager,
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    initialEmail = email,
                    initialPhotoUrl = photoUrl
                )
            }
        }
    }
}
