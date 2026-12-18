package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class PostVisibility(val key: String, val labelAr: String) {
    PUBLIC("public", "عام"),
    FOLLOWERS("followers", "المتابعون فقط"),
    PRIVATE("private", "خاص");

    companion object {
        fun fromKey(key: String?): PostVisibility =
            entries.firstOrNull { it.key == key } ?: PUBLIC
    }
}

@Keep
@IgnoreExtraProperties
data class SocialPostDto(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarBase64: String = "",
    val authorVerified: Boolean = false,
    val authorBadge: String = "",
    val text: String = "",
    val mediaBase64List: List<String> = emptyList(),
    val mediaType: String = "none",
    val mediaLayout: String = "stack",
    val visibility: String = PostVisibility.PUBLIC.key,
    val scheduledAt: Timestamp? = null,
    val pinned: Boolean = false,
    val editHistory: List<String> = emptyList(),
    val styleKey: String = "default",
    val linkUrl: String = "",
    val contactLabel: String = "",
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val videoLocalUri: String = "",
    val durationMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialCommentDto(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorVerified: Boolean = false,
    val text: String = "",
    val parentCommentId: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowRecordDto(
    @DocumentId val id: String = "",
    val followerUid: String = "",
    val followerName: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val status: String = "accepted", // "accepted" | "pending"
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun docId(followerUid: String, targetUid: String): String = "${followerUid}__${targetUid}"
    }
}

@Keep
@IgnoreExtraProperties
data class InAppNotificationDto(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val type: String = "system",
    val title: String = "",
    val body: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerifiedProfileConfigDto(
    @DocumentId val id: String = "config",
    val backgroundPreset: String = "emerald_night",
    val coverPreset: String = "damascus_sky",
    val avatarFrame: String = "none",
    val nameColorKey: String = "default",
    val nameFontKey: String = "default",
    val nameEffectKey: String = "none",
    val sectionOrder: String = "posts,media,about",
    val extendedBio: String = "",
    val links: List<String> = emptyList(),
    val contactButtonLabel: String = "",
    val contactButtonTarget: String = "",
    val themePreset: String = "default",
    val welcomeMessage: String = "",
    val customStatus: String = "",
    val selectedMedal: String = "",
    val postsPageLayout: String = "cards",
    val extraInfoSpecialty: String = "",
    val privateCommunityEnabled: Boolean = false,
    val showVisitCounter: Boolean = true,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialStoryDto(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarBase64: String = "",
    val authorVerified: Boolean = false,
    val caption: String = "",
    val mediaBase64: String = "",
    val backgroundHex: Long = 0xFF064E3BL,
    val musicLabel: String = "",
    val stickers: List<String> = emptyList(),
    val visibility: String = PostVisibility.PUBLIC.key,
    val viewerIds: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = expiresAt?.toDate()?.time ?: return false
        return exp <= nowMs
    }
}

@Keep
@IgnoreExtraProperties
data class ProfileHighlightDto(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val coverBase64: String = "",
    val coverEmoji: String = "✦",
    val accentHex: Long = 0xFF10B981L,
    val storyIds: List<String> = emptyList(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialReelDto(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarBase64: String = "",
    val authorVerified: Boolean = false,
    val caption: String = "",
    val thumbnailBase64: String = "",
    val videoLocalUri: String = "",
    val durationMs: Long = 0L,
    val musicLabel: String = "",
    val effectLabel: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val visibility: String = PostVisibility.PUBLIC.key,
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class SocialAnalyticsSummary(
    val totalPosts: Int = 0,
    val totalReels: Int = 0,
    val totalStories: Int = 0,
    val totalViews: Long = 0L,
    val totalLikes: Long = 0L,
    val totalComments: Long = 0L,
    val followersCount: Int = 0,
    val followingCount: Int = 0
)

object SocialTextParser {
    private val hashtagRegex = Regex("#([\\p{L}\\p{N}_]{1,40})")
    private val mentionRegex = Regex("@([\\p{L}\\p{N}._]{2,30})")

    fun extractHashtags(text: String): List<String> =
        hashtagRegex.findAll(text)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(15)
            .toList()

    fun extractMentions(text: String): List<String> =
        mentionRegex.findAll(text)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(15)
            .toList()
}
