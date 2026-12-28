package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Dual-mode repository:
 * - Cloud mode (Google Sign-In): Authenticated Firestore using the provisioned custom database ID.
 * - Guest ID mode (local): Delegates exclusively to GuestLocalStore on-device with zero Firestore calls.
 */
class FaruRepository(
    private val db: FirebaseFirestore? = null,
    private val auth: FirebaseAuth = Firebase.auth,
    private val guestStore: GuestLocalStore? = null
) {
    val isGuestMode: Boolean get() = guestStore != null

    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firestore instance unavailable in guest mode.")

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = requireDb().collection("users").document(uid)

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operation, path)
            }
            throw error
        }

    // ---- User Profile & Preferences ----

    fun observeProfile(userId: String): Flow<UserProfile?> {
        guestStore?.let { return it.observeProfile(userId) }
        return flow {
            val path = "users/$userId"
            emitAll(
                userDoc(userId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .logFirestoreErrors(userId, OperationType.GET, path)
            )
        }
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<Unit> {
        guestStore?.let {
            return runCatching { it.ensureUserProfile(userId, displayName) }
        }
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snap = userDoc(uid).get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Friend" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.take(160)?.takeIf { it.isNotBlank() },
                    "photoUrl" to photoUrl?.take(500)?.takeIf { it.isNotBlank() },
                    "preferredStyle" to ConversationStyle.SWEET.name,
                    "preferredLanguage" to LanguagePreference.BANGLISH.name,
                    "voiceEnabled" to true,
                    "voiceSpeed" to 1.0,
                    "voicePitch" to 1.12,
                    "voiceVolume" to 0.95,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userDoc(uid).set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        userId: String,
        nickname: String? = null,
        preferredStyle: ConversationStyle? = null,
        preferredLanguage: LanguagePreference? = null,
        voiceEnabled: Boolean? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        voiceVolume: Double? = null,
        selectedVoiceName: String? = null
    ): Result<Unit> {
        guestStore?.let {
            return runCatching {
                it.updatePreferences(
                    userId = userId,
                    nickname = nickname,
                    preferredStyle = preferredStyle,
                    preferredLanguage = preferredLanguage,
                    voiceEnabled = voiceEnabled,
                    voiceSpeed = voiceSpeed,
                    voicePitch = voicePitch,
                    voiceVolume = voiceVolume,
                    selectedVoiceName = selectedVoiceName
                )
            }
        }
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            nickname?.let { updates["nickname"] = it.trim().take(40) }
            preferredStyle?.let { updates["preferredStyle"] = it.name }
            preferredLanguage?.let { updates["preferredLanguage"] = it.name }
            voiceEnabled?.let { updates["voiceEnabled"] = it }
            voiceSpeed?.let { updates["voiceSpeed"] = it.coerceIn(0.5, 2.0) }
            voicePitch?.let { updates["voicePitch"] = it.coerceIn(0.5, 2.0) }
            voiceVolume?.let { updates["voiceVolume"] = it.coerceIn(0.0, 1.0) }
            selectedVoiceName?.let { updates["selectedVoiceName"] = it.take(150) }
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---- Conversations & Messages ----

    fun observeConversations(userId: String): Flow<List<Conversation>> {
        guestStore?.let { return it.observeConversations(userId) }
        return flow {
            val path = "users/$userId/conversations"
            emitAll(
                userDoc(userId).collection("conversations")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .logFirestoreErrors(userId, OperationType.LIST, path)
            )
        }
    }

    suspend fun createConversation(
        userId: String,
        title: String,
        style: ConversationStyle
    ): Result<String> {
        guestStore?.let {
            return runCatching { it.createConversation(userId, title, style) }
        }
        var path = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = userDoc(uid).collection("conversations").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "New Chat" }.take(120),
                "lastMessagePreview" to "",
                "style" to style.name,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMeta(
        userId: String,
        conversationId: String,
        title: String? = null,
        lastMessagePreview: String? = null,
        style: ConversationStyle? = null,
        incrementCountBy: Long = 0L
    ): Result<Unit> {
        guestStore?.let {
            return runCatching {
                it.updateConversationMeta(userId, conversationId, title, lastMessagePreview, style, incrementCountBy)
            }
        }
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            title?.let { updates["title"] = it.trim().ifBlank { "Chat" }.take(120) }
            lastMessagePreview?.let { updates["lastMessagePreview"] = it.replace('\n', ' ').trim().take(200) }
            style?.let { updates["style"] = it.name }
            if (incrementCountBy > 0L) {
                updates["messageCount"] = FieldValue.increment(incrementCountBy)
            }
            userDoc(uid).collection("conversations").document(conversationId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        guestStore?.let {
            return runCatching { it.deleteConversation(userId, conversationId) }
        }
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val convRef = userDoc(uid).collection("conversations").document(conversationId)
            val messages = convRef.collection("messages").get().await()
            for (doc in messages.documents) {
                doc.reference.delete().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> {
        guestStore?.let { return it.observeMessages(userId, conversationId) }
        return flow {
            val path = "users/$userId/conversations/$conversationId/messages"
            emitAll(
                userDoc(userId).collection("conversations").document(conversationId)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .logFirestoreErrors(userId, OperationType.LIST, path)
            )
        }
    }

    suspend fun addMessage(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        voiceMessage: Boolean = false,
        emotionTag: String? = null,
        localImagePath: String? = null
    ): Result<String> {
        guestStore?.let {
            return runCatching {
                it.addMessage(userId, conversationId, role, text, voiceMessage, emotionTag, localImagePath)
            }
        }
        var path = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val msgRef = userDoc(uid).collection("conversations").document(conversationId)
                .collection("messages").document()
            path = msgRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to role,
                "text" to text.take(12000),
                "voiceMessage" to voiceMessage,
                "emotionTag" to emotionTag?.take(40)?.takeIf { it.isNotBlank() },
                "hasImage" to !localImagePath.isNullOrBlank(),
                "localImagePath" to localImagePath?.take(300)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            msgRef.set(payload).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- Personal Memory ----

    fun observeMemories(userId: String): Flow<List<MemoryItem>> {
        guestStore?.let { return it.observeMemories(userId) }
        return flow {
            val path = "users/$userId/memories"
            emitAll(
                userDoc(userId).collection("memories")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .logFirestoreErrors(userId, OperationType.LIST, path)
            )
        }
    }

    suspend fun addMemory(
        userId: String,
        title: String,
        content: String,
        category: MemoryCategory,
        pinned: Boolean
    ): Result<Unit> {
        guestStore?.let {
            return runCatching {
                val cleanTitle = title.trim().take(100)
                val cleanContent = content.trim().take(600)
                require(cleanTitle.isNotEmpty() && cleanContent.isNotEmpty()) { "Title and memory content are required." }
                it.addMemory(userId, cleanTitle, cleanContent, category, pinned)
            }
        }
        var path = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = title.trim().take(100)
            val cleanContent = content.trim().take(600)
            require(cleanTitle.isNotEmpty() && cleanContent.isNotEmpty()) { "Title and memory content are required." }
            val ref = userDoc(uid).collection("memories").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to cleanContent,
                "category" to category.name,
                "pinned" to pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        userId: String,
        memoryId: String,
        title: String? = null,
        content: String? = null,
        category: MemoryCategory? = null,
        pinned: Boolean? = null
    ): Result<Unit> {
        guestStore?.let {
            return runCatching { it.updateMemory(userId, memoryId, title, content, category, pinned) }
        }
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            title?.let {
                val cleaned = it.trim().take(100)
                require(cleaned.isNotEmpty()) { "Title cannot be empty." }
                updates["title"] = cleaned
            }
            content?.let {
                val cleaned = it.trim().take(600)
                require(cleaned.isNotEmpty()) { "Content cannot be empty." }
                updates["content"] = cleaned
            }
            category?.let { updates["category"] = it.name }
            pinned?.let { updates["pinned"] = it }
            userDoc(uid).collection("memories").document(memoryId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        guestStore?.let {
            return runCatching { it.deleteMemory(userId, memoryId) }
        }
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("memories").document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Documents ----

    fun observeDocuments(userId: String): Flow<List<DocumentRecord>> {
        guestStore?.let { return it.observeDocuments(userId) }
        return flow {
            val path = "users/$userId/documents"
            emitAll(
                userDoc(userId).collection("documents")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(DocumentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .logFirestoreErrors(userId, OperationType.LIST, path)
            )
        }
    }

    suspend fun saveDocumentRecord(
        userId: String,
        fileName: String,
        mimeType: String,
        summary: String
    ): Result<Unit> {
        guestStore?.let {
            return runCatching { it.saveDocumentRecord(userId, fileName, mimeType, summary) }
        }
        var path = "users/$userId/documents"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = userDoc(uid).collection("documents").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "fileName" to fileName.trim().ifBlank { "Document" }.take(160),
                "mimeType" to mimeType.ifBlank { "application/octet-stream" }.take(100),
                "summary" to summary.trim().take(12000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocumentRecord(userId: String, docId: String): Result<Unit> {
        guestStore?.let {
            return runCatching { it.deleteDocumentRecord(userId, docId) }
        }
        val path = "users/$userId/documents/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("documents").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- Generated Images ----

    fun observeGeneratedImages(userId: String): Flow<List<GeneratedImageRecord>> {
        guestStore?.let { return it.observeGeneratedImages(userId) }
        return flow {
            val path = "users/$userId/generatedImages"
            emitAll(
                userDoc(userId).collection("generatedImages")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(GeneratedImageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .logFirestoreErrors(userId, OperationType.LIST, path)
            )
        }
    }

    suspend fun saveGeneratedImageRecord(
        userId: String,
        prompt: String,
        aspectRatio: ImageAspectRatioOption,
        localFileName: String
    ): Result<Unit> {
        guestStore?.let {
            return runCatching { it.saveGeneratedImageRecord(userId, prompt, aspectRatio, localFileName) }
        }
        var path = "users/$userId/generatedImages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = userDoc(uid).collection("generatedImages").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "prompt" to prompt.trim().take(1000),
                "aspectRatio" to aspectRatio.name,
                "localFileName" to localFileName.take(160),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGeneratedImageRecord(userId: String, imageId: String): Result<Unit> {
        guestStore?.let {
            return runCatching { it.deleteGeneratedImageRecord(userId, imageId) }
        }
        val path = "users/$userId/generatedImages/$imageId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            userDoc(uid).collection("generatedImages").document(imageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
