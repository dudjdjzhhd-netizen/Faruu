package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Date
import java.util.UUID

data class GuestSession(
    val guestId: String,
    val displayName: String
)

/**
 * Fully local on-device persistence for Guest ID mode.
 * Never touches Firebase Auth anonymous sign-in or Firestore, keeping cloud security intact
 * while letting users enjoy AI Chat, SMS Mode, Sweet Girl Voice, Image Gen, Docs, and Memories locally.
 */
class GuestLocalStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val conversationsFlow = MutableStateFlow<List<Conversation>>(emptyList())
    private val messagesFlow = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val memoriesFlow = MutableStateFlow<List<MemoryItem>>(emptyList())
    private val documentsFlow = MutableStateFlow<List<DocumentRecord>>(emptyList())
    private val imagesFlow = MutableStateFlow<List<GeneratedImageRecord>>(emptyList())

    private var loadedUserId: String? = null

    fun getLastGuestId(): String {
        return prefs.getString(KEY_LAST_GUEST_ID, null)?.takeIf { it.isNotBlank() }
            ?: generateGuestId().also { prefs.edit().putString(KEY_LAST_GUEST_ID, it).apply() }
    }

    fun getLastDisplayName(): String =
        prefs.getString(KEY_LAST_GUEST_NAME, "Guest").orEmpty().ifBlank { "Guest" }

    fun getActiveSession(): GuestSession? {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val id = prefs.getString(KEY_ACTIVE_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_ACTIVE_NAME, "Guest").orEmpty().ifBlank { "Guest" }
        return GuestSession(guestId = id, displayName = name)
    }

    fun startSession(rawGuestId: String, rawDisplayName: String): GuestSession {
        val cleanId = sanitizeGuestId(rawGuestId).ifBlank { generateGuestId() }
        val cleanName = rawDisplayName.trim().ifBlank { "Guest" }.take(40)
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putString(KEY_ACTIVE_ID, cleanId)
            .putString(KEY_ACTIVE_NAME, cleanName)
            .putString(KEY_LAST_GUEST_ID, cleanId)
            .putString(KEY_LAST_GUEST_NAME, cleanName)
            .apply()
        ensureLoaded(cleanId)
        return GuestSession(guestId = cleanId, displayName = cleanName)
    }

    fun clearActiveSession() {
        prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
    }

    private fun sanitizeGuestId(raw: String): String {
        val cleaned = raw.uppercase().replace(Regex("[^A-Z0-9-]"), "").take(24)
        return if (cleaned.length >= 4) cleaned else ""
    }

    private fun storageKey(userId: String, bucket: String) = "guest_${userId}_$bucket"

    private fun ensureLoaded(userId: String) {
        synchronized(lock) {
            if (loadedUserId == userId) return
            loadedUserId = userId
            profileFlow.value = readProfile(userId)
            conversationsFlow.value = readConversations(userId)
            messagesFlow.value = readMessagesMap(userId)
            memoriesFlow.value = readMemories(userId)
            documentsFlow.value = readDocuments(userId)
            imagesFlow.value = readImages(userId)
        }
    }

    // ---- Profile ----

    fun observeProfile(userId: String): Flow<UserProfile?> {
        ensureLoaded(userId)
        return profileFlow
    }

    fun ensureUserProfile(userId: String, displayName: String) {
        ensureLoaded(userId)
        synchronized(lock) {
            if (profileFlow.value == null) {
                val now = Timestamp.now()
                val profile = UserProfile(
                    id = userId,
                    userId = userId,
                    displayName = displayName.trim().ifBlank { "Guest" }.take(80),
                    email = null,
                    photoUrl = null,
                    nickname = null,
                    preferredStyle = ConversationStyle.SWEET.name,
                    preferredLanguage = LanguagePreference.BANGLISH.name,
                    voiceEnabled = true,
                    voiceSpeed = 1.0,
                    voicePitch = 1.12,
                    voiceVolume = 0.95,
                    selectedVoiceName = GeminiGirlVoice.LEDA.storageKey,
                    createdAt = now,
                    updatedAt = now
                )
                profileFlow.value = profile
                saveProfile(userId, profile)
            }
        }
    }

    fun updatePreferences(
        userId: String,
        nickname: String? = null,
        preferredStyle: ConversationStyle? = null,
        preferredLanguage: LanguagePreference? = null,
        voiceEnabled: Boolean? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        voiceVolume: Double? = null,
        selectedVoiceName: String? = null
    ) {
        ensureLoaded(userId)
        synchronized(lock) {
            val base = profileFlow.value ?: UserProfile(id = userId, userId = userId, displayName = "Guest")
            val updated = base.copy(
                nickname = nickname?.trim()?.take(40) ?: base.nickname,
                preferredStyle = preferredStyle?.name ?: base.preferredStyle,
                preferredLanguage = preferredLanguage?.name ?: base.preferredLanguage,
                voiceEnabled = voiceEnabled ?: base.voiceEnabled,
                voiceSpeed = voiceSpeed?.coerceIn(0.5, 2.0) ?: base.voiceSpeed,
                voicePitch = voicePitch?.coerceIn(0.5, 2.0) ?: base.voicePitch,
                voiceVolume = voiceVolume?.coerceIn(0.0, 1.0) ?: base.voiceVolume,
                selectedVoiceName = selectedVoiceName?.take(150) ?: base.selectedVoiceName,
                updatedAt = Timestamp.now()
            )
            profileFlow.value = updated
            saveProfile(userId, updated)
        }
    }

    // ---- Conversations & Messages ----

    fun observeConversations(userId: String): Flow<List<Conversation>> {
        ensureLoaded(userId)
        return conversationsFlow.map { list ->
            list.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        }
    }

    fun createConversation(userId: String, title: String, style: ConversationStyle): String {
        ensureLoaded(userId)
        val id = "c_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = Timestamp.now()
        val conv = Conversation(
            id = id,
            userId = userId,
            title = title.trim().ifBlank { "New Chat" }.take(120),
            lastMessagePreview = "",
            style = style.name,
            messageCount = 0L,
            createdAt = now,
            updatedAt = now
        )
        synchronized(lock) {
            val next = listOf(conv) + conversationsFlow.value
            conversationsFlow.value = next
            saveConversations(userId, next)
        }
        return id
    }

    fun updateConversationMeta(
        userId: String,
        conversationId: String,
        title: String? = null,
        lastMessagePreview: String? = null,
        style: ConversationStyle? = null,
        incrementCountBy: Long = 0L
    ) {
        ensureLoaded(userId)
        synchronized(lock) {
            val next = conversationsFlow.value.map { conv ->
                if (conv.id != conversationId) conv
                else conv.copy(
                    title = title?.trim()?.ifBlank { "Chat" }?.take(120) ?: conv.title,
                    lastMessagePreview = lastMessagePreview?.replace('\n', ' ')?.trim()?.take(200)
                        ?: conv.lastMessagePreview,
                    style = style?.name ?: conv.style,
                    messageCount = conv.messageCount + incrementCountBy.coerceAtLeast(0L),
                    updatedAt = Timestamp.now()
                )
            }
            conversationsFlow.value = next
            saveConversations(userId, next)
        }
    }

    fun deleteConversation(userId: String, conversationId: String) {
        ensureLoaded(userId)
        synchronized(lock) {
            val nextConvs = conversationsFlow.value.filterNot { it.id == conversationId }
            val nextMsgs = messagesFlow.value.toMutableMap().apply { remove(conversationId) }
            conversationsFlow.value = nextConvs
            messagesFlow.value = nextMsgs
            saveConversations(userId, nextConvs)
            saveMessagesMap(userId, nextMsgs)
        }
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> {
        ensureLoaded(userId)
        return messagesFlow.map { map ->
            map[conversationId].orEmpty().sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    fun addMessage(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        voiceMessage: Boolean = false,
        emotionTag: String? = null,
        localImagePath: String? = null
    ): String {
        ensureLoaded(userId)
        val id = "m_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val msg = ChatMessage(
            id = id,
            userId = userId,
            role = role,
            text = text.take(12000),
            voiceMessage = voiceMessage,
            emotionTag = emotionTag?.take(40)?.takeIf { it.isNotBlank() },
            hasImage = !localImagePath.isNullOrBlank(),
            localImagePath = localImagePath?.take(300)?.takeIf { it.isNotBlank() },
            createdAt = Timestamp.now()
        )
        synchronized(lock) {
            val nextMap = messagesFlow.value.toMutableMap()
            val list = nextMap[conversationId].orEmpty() + msg
            // Cap per-conversation local history reasonably so SharedPreferences stays fast.
            nextMap[conversationId] = list.takeLast(120)
            messagesFlow.value = nextMap
            saveMessagesMap(userId, nextMap)
        }
        return id
    }

    // ---- Memories ----

    fun observeMemories(userId: String): Flow<List<MemoryItem>> {
        ensureLoaded(userId)
        return memoriesFlow.map { list ->
            list.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        }
    }

    fun addMemory(
        userId: String,
        title: String,
        content: String,
        category: MemoryCategory,
        pinned: Boolean
    ) {
        ensureLoaded(userId)
        val now = Timestamp.now()
        val item = MemoryItem(
            id = "mem_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            userId = userId,
            title = title.trim().take(100),
            content = content.trim().take(600),
            category = category.name,
            pinned = pinned,
            createdAt = now,
            updatedAt = now
        )
        synchronized(lock) {
            val next = listOf(item) + memoriesFlow.value
            memoriesFlow.value = next
            saveMemories(userId, next)
        }
    }

    fun updateMemory(
        userId: String,
        memoryId: String,
        title: String? = null,
        content: String? = null,
        category: MemoryCategory? = null,
        pinned: Boolean? = null
    ) {
        ensureLoaded(userId)
        synchronized(lock) {
            val next = memoriesFlow.value.map { item ->
                if (item.id != memoryId) item
                else item.copy(
                    title = title?.trim()?.take(100)?.ifBlank { item.title } ?: item.title,
                    content = content?.trim()?.take(600)?.ifBlank { item.content } ?: item.content,
                    category = category?.name ?: item.category,
                    pinned = pinned ?: item.pinned,
                    updatedAt = Timestamp.now()
                )
            }
            memoriesFlow.value = next
            saveMemories(userId, next)
        }
    }

    fun deleteMemory(userId: String, memoryId: String) {
        ensureLoaded(userId)
        synchronized(lock) {
            val next = memoriesFlow.value.filterNot { it.id == memoryId }
            memoriesFlow.value = next
            saveMemories(userId, next)
        }
    }

    // ---- Documents ----

    fun observeDocuments(userId: String): Flow<List<DocumentRecord>> {
        ensureLoaded(userId)
        return documentsFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    fun saveDocumentRecord(userId: String, fileName: String, mimeType: String, summary: String) {
        ensureLoaded(userId)
        val rec = DocumentRecord(
            id = "doc_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            userId = userId,
            fileName = fileName.trim().ifBlank { "Document" }.take(160),
            mimeType = mimeType.ifBlank { "application/octet-stream" }.take(100),
            summary = summary.trim().take(12000),
            createdAt = Timestamp.now()
        )
        synchronized(lock) {
            val next = (listOf(rec) + documentsFlow.value).take(50)
            documentsFlow.value = next
            saveDocuments(userId, next)
        }
    }

    fun deleteDocumentRecord(userId: String, docId: String) {
        ensureLoaded(userId)
        synchronized(lock) {
            val next = documentsFlow.value.filterNot { it.id == docId }
            documentsFlow.value = next
            saveDocuments(userId, next)
        }
    }

    // ---- Generated Images ----

    fun observeGeneratedImages(userId: String): Flow<List<GeneratedImageRecord>> {
        ensureLoaded(userId)
        return imagesFlow.map { list ->
            list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    fun saveGeneratedImageRecord(
        userId: String,
        prompt: String,
        aspectRatio: ImageAspectRatioOption,
        localFileName: String
    ) {
        ensureLoaded(userId)
        val rec = GeneratedImageRecord(
            id = "img_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            userId = userId,
            prompt = prompt.trim().take(1000),
            aspectRatio = aspectRatio.name,
            localFileName = localFileName.take(160),
            createdAt = Timestamp.now()
        )
        synchronized(lock) {
            val next = (listOf(rec) + imagesFlow.value).take(50)
            imagesFlow.value = next
            saveImages(userId, next)
        }
    }

    fun deleteGeneratedImageRecord(userId: String, imageId: String) {
        ensureLoaded(userId)
        synchronized(lock) {
            val next = imagesFlow.value.filterNot { it.id == imageId }
            imagesFlow.value = next
            saveImages(userId, next)
        }
    }

    // ---- JSON Serialization Helpers ----

    private fun saveProfile(userId: String, p: UserProfile) {
        val obj = JSONObject().apply {
            put("id", p.id)
            put("userId", p.userId)
            put("displayName", p.displayName)
            put("nickname", p.nickname ?: JSONObject.NULL)
            put("preferredStyle", p.preferredStyle)
            put("preferredLanguage", p.preferredLanguage)
            put("voiceEnabled", p.voiceEnabled)
            put("voiceSpeed", p.voiceSpeed)
            put("voicePitch", p.voicePitch)
            put("voiceVolume", p.voiceVolume)
            put("selectedVoiceName", p.selectedVoiceName ?: JSONObject.NULL)
            put("createdAt", p.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            put("updatedAt", p.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
        }
        prefs.edit().putString(storageKey(userId, "profile"), obj.toString()).apply()
    }

    private fun readProfile(userId: String): UserProfile? {
        val raw = prefs.getString(storageKey(userId, "profile"), null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            UserProfile(
                id = o.optString("id", userId),
                userId = o.optString("userId", userId),
                displayName = o.optString("displayName", "Guest"),
                nickname = o.optString("nickname").takeIf { it.isNotBlank() && it != "null" },
                preferredStyle = o.optString("preferredStyle", ConversationStyle.SWEET.name),
                preferredLanguage = o.optString("preferredLanguage", LanguagePreference.BANGLISH.name),
                voiceEnabled = o.optBoolean("voiceEnabled", true),
                voiceSpeed = o.optDouble("voiceSpeed", 1.0),
                voicePitch = o.optDouble("voicePitch", 1.12),
                voiceVolume = o.optDouble("voiceVolume", 0.95),
                selectedVoiceName = o.optString("selectedVoiceName").takeIf { it.isNotBlank() && it != "null" },
                createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis()))),
                updatedAt = Timestamp(Date(o.optLong("updatedAt", System.currentTimeMillis())))
            )
        }.getOrNull()
    }

    private fun saveConversations(userId: String, list: List<Conversation>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("userId", c.userId)
                put("title", c.title)
                put("lastMessagePreview", c.lastMessagePreview)
                put("style", c.style)
                put("messageCount", c.messageCount)
                put("createdAt", c.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                put("updatedAt", c.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(storageKey(userId, "conversations"), arr.toString()).apply()
    }

    private fun readConversations(userId: String): List<Conversation> {
        val raw = prefs.getString(storageKey(userId, "conversations"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Conversation(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    title = o.optString("title", "New Chat"),
                    lastMessagePreview = o.optString("lastMessagePreview"),
                    style = o.optString("style", ConversationStyle.SWEET.name),
                    messageCount = o.optLong("messageCount", 0L),
                    createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis()))),
                    updatedAt = Timestamp(Date(o.optLong("updatedAt", System.currentTimeMillis())))
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMessagesMap(userId: String, map: Map<String, List<ChatMessage>>) {
        val root = JSONObject()
        map.forEach { (convId, msgs) ->
            val arr = JSONArray()
            msgs.forEach { m ->
                arr.put(JSONObject().apply {
                    put("id", m.id)
                    put("userId", m.userId)
                    put("role", m.role)
                    put("text", m.text)
                    put("voiceMessage", m.voiceMessage)
                    put("emotionTag", m.emotionTag ?: JSONObject.NULL)
                    put("hasImage", m.hasImage)
                    put("localImagePath", m.localImagePath ?: JSONObject.NULL)
                    put("createdAt", m.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                })
            }
            root.put(convId, arr)
        }
        prefs.edit().putString(storageKey(userId, "messages"), root.toString()).apply()
    }

    private fun readMessagesMap(userId: String): Map<String, List<ChatMessage>> {
        val raw = prefs.getString(storageKey(userId, "messages"), null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, List<ChatMessage>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val convId = keys.next()
                val arr = root.getJSONArray(convId)
                result[convId] = List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    ChatMessage(
                        id = o.optString("id"),
                        userId = o.optString("userId", userId),
                        role = o.optString("role", "USER"),
                        text = o.optString("text"),
                        voiceMessage = o.optBoolean("voiceMessage", false),
                        emotionTag = o.optString("emotionTag").takeIf { it.isNotBlank() && it != "null" },
                        hasImage = o.optBoolean("hasImage", false),
                        localImagePath = o.optString("localImagePath").takeIf { it.isNotBlank() && it != "null" },
                        createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis())))
                    )
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun saveMemories(userId: String, list: List<MemoryItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("userId", m.userId)
                put("title", m.title)
                put("content", m.content)
                put("category", m.category)
                put("pinned", m.pinned)
                put("createdAt", m.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                put("updatedAt", m.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(storageKey(userId, "memories"), arr.toString()).apply()
    }

    private fun readMemories(userId: String): List<MemoryItem> {
        val raw = prefs.getString(storageKey(userId, "memories"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                MemoryItem(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    title = o.optString("title"),
                    content = o.optString("content"),
                    category = o.optString("category", MemoryCategory.PERSONAL.name),
                    pinned = o.optBoolean("pinned", false),
                    createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis()))),
                    updatedAt = Timestamp(Date(o.optLong("updatedAt", System.currentTimeMillis())))
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveDocuments(userId: String, list: List<DocumentRecord>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("userId", d.userId)
                put("fileName", d.fileName)
                put("mimeType", d.mimeType)
                put("summary", d.summary)
                put("createdAt", d.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(storageKey(userId, "documents"), arr.toString()).apply()
    }

    private fun readDocuments(userId: String): List<DocumentRecord> {
        val raw = prefs.getString(storageKey(userId, "documents"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                DocumentRecord(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    fileName = o.optString("fileName"),
                    mimeType = o.optString("mimeType"),
                    summary = o.optString("summary"),
                    createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis())))
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveImages(userId: String, list: List<GeneratedImageRecord>) {
        val arr = JSONArray()
        list.forEach { img ->
            arr.put(JSONObject().apply {
                put("id", img.id)
                put("userId", img.userId)
                put("prompt", img.prompt)
                put("aspectRatio", img.aspectRatio)
                put("localFileName", img.localFileName)
                put("createdAt", img.createdAt?.toDate()?.time ?: System.currentTimeMillis())
            })
        }
        prefs.edit().putString(storageKey(userId, "images"), arr.toString()).apply()
    }

    private fun readImages(userId: String): List<GeneratedImageRecord> {
        val raw = prefs.getString(storageKey(userId, "images"), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                GeneratedImageRecord(
                    id = o.optString("id"),
                    userId = o.optString("userId", userId),
                    prompt = o.optString("prompt"),
                    aspectRatio = o.optString("aspectRatio", ImageAspectRatioOption.SQUARE_1_1.name),
                    localFileName = o.optString("localFileName"),
                    createdAt = Timestamp(Date(o.optLong("createdAt", System.currentTimeMillis())))
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "faru_guest_local_store"
        private const val KEY_ACTIVE = "guest_active"
        private const val KEY_ACTIVE_ID = "guest_active_id"
        private const val KEY_ACTIVE_NAME = "guest_active_name"
        private const val KEY_LAST_GUEST_ID = "guest_last_id"
        private const val KEY_LAST_GUEST_NAME = "guest_last_name"
        private const val ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun generateGuestId(): String {
            val suffix = buildString(6) {
                repeat(6) {
                    append(ID_CHARS[random.nextInt(ID_CHARS.length)])
                }
            }
            return "FARU-$suffix"
        }
    }
}
