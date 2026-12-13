package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ChatDirectoryProfileDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val usernameLower: String? = null,
    val displayNameLower: String = "",
    val searchTokens: List<String> = emptyList(),
    val bio: String? = null,
    val photoUrl: String? = null,
    val avatarBase64: String? = null,
    val lastSeenVisibility: String = "all", // all | contacts | nobody
    val photoVisibility: String = "all",
    val statusVisibility: String = "all",
    val whoCanMessage: String = "all",
    val whoCanAddToGroups: String = "all",
    val whoCanFindMe: String = "all", // all | contacts | nobody
    val searchableByName: Boolean = true,
    val searchableByPhone: Boolean = false,
    val searchableByEmail: Boolean = true,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserContactDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactUid: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val source: String = "search", // search | contacts_sync | chat
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedContactRecordDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val phoneHash: String = "",
    val matchedUid: String? = null,
    val matchedDisplayName: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockRecordDto(
    @DocumentId val id: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShamChatThreadDto(
    @DocumentId val id: String = "",
    val chatType: String = "direct", // direct | group
    val title: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val adminIds: List<String> = emptyList(),
    val directUserA: String? = null,
    val directUserB: String? = null,
    val pinnedBy: List<String> = emptyList(),
    val archivedBy: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastSenderId: String? = null,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShamChatMessageDto(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val messageType: String = "text", // text | image | video_preview | file
    val text: String = "",
    val mediaData: String? = null,
    val mediaName: String? = null,
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val forwardedFrom: String? = null,
    val reactions: Map<String, String> = emptyMap(), // userId -> emoji
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val edited: Boolean = false,
    val deletedForEveryone: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShamStatusDto(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val statusType: String = "text", // text | image | video_preview
    val caption: String = "",
    val backgroundHex: String? = "#102A24",
    val mediaData: String? = null,
    val audienceMode: String = "all", // all | contacts | only_with | except
    val allowedViewerIds: List<String> = emptyList(),
    val excludedViewerIds: List<String> = emptyList(),
    val viewerIds: List<String> = emptyList(),
    val viewerNames: Map<String, String> = emptyMap(),
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserReportDto(
    @DocumentId val id: String = "",
    val trackingCode: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val targetType: String = "user", // user | chat | message | status | media | app_bug
    val targetId: String = "",
    val category: String = "abuse",
    val description: String = "",
    val screenshotData: String? = null,
    val status: String = "pending", // pending | in_review | resolved | dismissed
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicketDto(
    @DocumentId val id: String = "",
    val trackingCode: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String? = null,
    val category: String = "technical",
    val subject: String = "",
    val description: String = "",
    val screenshotData: String? = null,
    val status: String = "open", // open | answered | closed
    val lastReplyPreview: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportReplyDto(
    @DocumentId val id: String = "",
    val ticketId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val fromAdmin: Boolean = false,
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppAnnouncementDto(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val kind: String = "announcement", // announcement | update
    val versionName: String? = null,
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val authorId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BannedUserDto(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val reason: String = "",
    val bannedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
