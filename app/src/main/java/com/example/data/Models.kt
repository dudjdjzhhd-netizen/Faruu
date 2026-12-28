package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ConversationStyle(val label: String, val badge: String) {
    SWEET("Sweet", "Sweet & Warm"),
    ROMANTIC("Romantic", "Affectionate"),
    FRIENDLY("Friendly", "Bestie Vibe"),
    FUNNY("Funny", "Playful & Witty"),
    CARING("Caring", "Comforting");

    companion object {
        fun fromRaw(raw: String?): ConversationStyle =
            entries.firstOrNull { it.name == raw } ?: SWEET
    }
}

enum class LanguagePreference(val label: String, val hint: String) {
    BANGLISH("Banglish", "Roman Bengali + English mix"),
    BENGALI("বাংলা", "Natural Bengali script"),
    ENGLISH("English", "Warm, natural English"),
    AUTO("Auto Match", "Matches your message language");

    companion object {
        fun fromRaw(raw: String?): LanguagePreference =
            entries.firstOrNull { it.name == raw } ?: BANGLISH
    }
}

enum class MemoryCategory(val label: String) {
    PERSONAL("Personal"),
    PREFERENCE("Preference"),
    IMPORTANT_DATE("Important Date"),
    GOAL("Goal"),
    FAVORITE("Favorite");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class ImageAspectRatioOption(val label: String) {
    SQUARE_1_1("1:1 Square"),
    PORTRAIT_3_4("3:4 Portrait"),
    LANDSCAPE_16_9("16:9 Wide");

    companion object {
        fun fromRaw(raw: String?): ImageAspectRatioOption =
            entries.firstOrNull { it.name == raw } ?: SQUARE_1_1
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Friend",
    val email: String? = null,
    val photoUrl: String? = null,
    val nickname: String? = null,
    val preferredStyle: String = ConversationStyle.SWEET.name,
    val preferredLanguage: String = LanguagePreference.BANGLISH.name,
    val voiceEnabled: Boolean = true,
    val voiceSpeed: Double = 1.0,
    val voicePitch: Double = 1.12,
    val voiceVolume: Double = 0.95,
    val selectedVoiceName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val lastMessagePreview: String = "",
    val style: String = ConversationStyle.SWEET.name,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val text: String = "",
    val voiceMessage: Boolean = false,
    val emotionTag: String? = null,
    val hasImage: Boolean = false,
    val localImagePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = MemoryCategory.PERSONAL.name,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DocumentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeneratedImageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val aspectRatio: String = ImageAspectRatioOption.SQUARE_1_1.name,
    val localFileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
