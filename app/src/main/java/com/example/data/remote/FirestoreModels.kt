package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String? = null,
    val usernameLower: String? = null,
    val email: String? = null,
    val emailVerified: Boolean = false,
    val photoUrl: String? = null,
    val avatarBase64: String = "",
    val bio: String = "",
    val links: List<String> = emptyList(),
    val phoneCountryCode: String? = null,
    val phoneNumber: String? = null,
    val phoneVerified: Boolean = false,
    val minSessionEpoch: Long = 0L,
    val hideNotificationPreview: Boolean = false,
    val fontFamilyKey: String = "THULUTH",
    val fontScale: Double = 1.0,
    val fontWeightLevel: Long = 400L,
    val preferredModel: String = "SHAM",
    val merchantModeEnabled: Boolean = false,
    val verified: Boolean = false,
    val verifiedMethod: String? = null,
    val verifiedAt: Timestamp? = null,
    val accountDisabled: Boolean = false,
    val disabledReason: String? = null,
    val privateAccount: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val prioritySupport: Boolean = false,
    val platformOwner: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedConversationDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val modelTier: String = "SHAM",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedMessageDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val modelUsed: String = "SHAM",
    val hasAttachment: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedNoteDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "عام",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedMerchantRecordDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recordType: String = "product",
    val title: String = "",
    val amount: Double = 0.0,
    val quantity: Long = 0L,
    val barcode: String? = null,
    val category: String? = null,
    val settled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
