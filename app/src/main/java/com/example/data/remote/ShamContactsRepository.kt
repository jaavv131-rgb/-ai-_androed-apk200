package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.ShamDao
import com.example.data.local.SyncedContactEntity
import com.example.utils.DeviceContactsHelper
import com.example.utils.SearchRateLimiter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class ShamSearchMode(val labelAr: String) {
    AUTO("الكل"),
    NAME("الاسم"),
    EMAIL("البريد"),
    PHONE("الهاتف")
}

class ShamContactsRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val searchRateLimiter = SearchRateLimiter(maxCalls = 15, windowMillis = 30_000L)

    private fun requireUid(): String = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        ?: throw IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "id_${System.currentTimeMillis()}" }

    fun emailHash(email: String): String =
        DeviceContactsHelper.sha256Hex(email.trim().lowercase())

    suspend fun ensureProfileAndDirectoryBootstrapped(
        displayNameOverride: String? = null,
        bioOverride: String? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("تسجيل الدخول مطلوب.")
            val uid = user.uid
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val existingUser = userRef.get().await()

            val name = (displayNameOverride
                ?: existingUser.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: user.displayName
                ?: user.email?.substringBefore("@")
                ?: "مستخدم شام")
                .trim().take(80).ifBlank { "مستخدم شام" }
            val email = user.email?.trim()?.lowercase()?.take(120)?.takeIf { it.isNotBlank() }
            val authPhone = user.phoneNumber?.trim()?.take(24)?.takeIf { it.length >= 6 }
            val photoUrl = user.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }

            if (!existingUser.exists()) {
                val userPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", name)
                    if (email != null) put("email", email)
                    if (email != null && !user.isEmailVerified) put("emailVerified", false)
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    if (authPhone != null) {
                        put("phoneNumber", authPhone)
                        put("phoneVerified", true)
                    } else {
                        put("phoneVerified", false)
                    }
                    put("hideNotificationPreview", false)
                    put("fontFamilyKey", "THULUTH")
                    put("fontScale", 1.0)
                    put("fontWeightLevel", 400L)
                    put("preferredModel", "SHAM")
                    put("merchantModeEnabled", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.set(userPayload).await()
            } else {
                val userUpdates = buildMap<String, Any> {
                    put("displayName", name)
                    if (email != null) put("email", email)
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    if (authPhone != null && existingUser.getString("phoneNumber").isNullOrBlank()) {
                        put("phoneNumber", authPhone)
                        put("phoneVerified", true)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.update(userUpdates).await()
            }

            // 2. Ensure /chat_directory/{uid} exists WITHOUT raw email or raw phone PII
            val dirRef = db.collection("chat_directory").document(uid)
            path = dirRef.path
            val existingDir = dirRef.get().await()
            val searchableByEmail = existingDir.getBoolean("searchableByEmail") ?: (email != null)
            val searchableByPhone = existingDir.getBoolean("searchableByPhone") ?: false
            val searchableByName = existingDir.getBoolean("searchableByName") ?: true
            val whoCanFindMe = existingDir.getString("whoCanFindMe") ?: "all"
            val nameLower = DeviceContactsHelper.normalizeArabicSearchText(name).take(80)
            val tokens = if (searchableByName && whoCanFindMe != "nobody") {
                DeviceContactsHelper.buildNameSearchTokens(name)
            } else {
                emptyList()
            }

            if (!existingDir.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", name)
                    put("displayNameLower", nameLower)
                    put("searchTokens", tokens)
                    if (!bioOverride.isNullOrBlank()) put("bio", bioOverride.trim().take(200))
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    put("lastSeenVisibility", "all")
                    put("photoVisibility", "all")
                    put("statusVisibility", "all")
                    put("whoCanMessage", "all")
                    put("whoCanAddToGroups", "all")
                    put("whoCanFindMe", "all")
                    put("searchableByName", true)
                    put("searchableByPhone", false)
                    put("searchableByEmail", true)
                    put("lastSeenAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                dirRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", name)
                    put("displayNameLower", nameLower)
                    put("searchTokens", tokens)
                    if (bioOverride != null) put("bio", bioOverride.trim().take(200))
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    put("lastSeenVisibility", existingDir.getString("lastSeenVisibility") ?: "all")
                    put("photoVisibility", existingDir.getString("photoVisibility") ?: "all")
                    put("statusVisibility", existingDir.getString("statusVisibility") ?: "all")
                    put("whoCanMessage", existingDir.getString("whoCanMessage") ?: "all")
                    put("whoCanAddToGroups", existingDir.getString("whoCanAddToGroups") ?: "all")
                    put("whoCanFindMe", whoCanFindMe)
                    put("searchableByName", searchableByName)
                    put("searchableByPhone", searchableByPhone)
                    put("searchableByEmail", searchableByEmail)
                    if (existingDir.contains("email")) {
                        put("email", FieldValue.delete())
                    }
                    put("lastSeenAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                dirRef.update(updates).await()
            }

            // 3. Reconcile email_lookup/{emailHash}
            if (email != null) {
                val eHash = emailHash(email)
                val emailRef = db.collection("email_lookup").document(eHash)
                if (searchableByEmail) {
                    emailRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    runCatching { emailRef.delete().await() }
                }
            }

            // 4. Reconcile phone_lookup/{phoneHash} if user entered an optional phone number
            val currentPhone = existingUser.getString("phoneNumber")?.takeIf { it.isNotBlank() }
            if (currentPhone != null) {
                val pHash = DeviceContactsHelper.sha256Hex(currentPhone)
                val phoneRef = db.collection("phone_lookup").document(pHash)
                if (searchableByPhone) {
                    phoneRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    runCatching { phoneRef.delete().await() }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayNameAndBio(displayName: String, bio: String): Result<Unit> {
        val cleanName = displayName.trim().take(80)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("أدخل اسماً من حرفين على الأقل."))
        }
        return ensureProfileAndDirectoryBootstrapped(
            displayNameOverride = cleanName,
            bioOverride = bio.trim().take(200)
        )
    }

    suspend fun saveMyPhoneNumber(
        countryCode: String,
        rawLocalPhone: String,
        searchableByPhone: Boolean
    ): Result<String> {
        val normalized = DeviceContactsHelper.normalizePhoneNumber(rawLocalPhone, countryCode)
            ?: return Result.failure(IllegalArgumentException("أدخل رقم هاتف صحيحاً (8 إلى 15 رقماً بعد رمز الدولة)."))
        var path = "users"
        return try {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val existingUser = userRef.get().await()
            if (!existingUser.exists()) {
                ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }
            val refreshedUser = userRef.get().await()
            val newHash = DeviceContactsHelper.sha256Hex(normalized)
            val phoneLookupRef = db.collection("phone_lookup").document(newHash)
            val existingPhoneOwner = runCatching { phoneLookupRef.get().await().getString("userId") }.getOrNull()
            if (!existingPhoneOwner.isNullOrBlank() && existingPhoneOwner != uid) {
                return Result.failure(IllegalStateException("رقم الهاتف هذا مستخدم بالفعل في حساب آخر."))
            }

            val oldPhone = refreshedUser.getString("phoneNumber")?.takeIf { it.isNotBlank() }
            if (oldPhone != null && oldPhone != normalized) {
                val oldHash = DeviceContactsHelper.sha256Hex(oldPhone)
                runCatching { db.collection("phone_lookup").document(oldHash).delete().await() }
            }

            userRef.update(
                mapOf(
                    "phoneCountryCode" to countryCode.trim().take(8),
                    "phoneNumber" to normalized,
                    "phoneVerified" to false, // Strictly informational & unverified
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val dirRef = db.collection("chat_directory").document(uid)
            if (dirRef.get().await().exists()) {
                dirRef.update(
                    mapOf(
                        "searchableByPhone" to searchableByPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val displayName = (refreshedUser.getString("displayName")
                ?: auth.currentUser?.displayName
                ?: "مستخدم شام").take(80)
            if (searchableByPhone) {
                phoneLookupRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                runCatching { phoneLookupRef.delete().await() }
            }

            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyPhoneNumber(): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val existing = userRef.get().await()
            val oldPhone = existing.getString("phoneNumber")?.takeIf { it.isNotBlank() }
            if (oldPhone != null) {
                val oldHash = DeviceContactsHelper.sha256Hex(oldPhone)
                runCatching { db.collection("phone_lookup").document(oldHash).delete().await() }
            }
            if (existing.exists()) {
                userRef.update(
                    mapOf(
                        "phoneCountryCode" to FieldValue.delete(),
                        "phoneNumber" to FieldValue.delete(),
                        "phoneVerified" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val dirRef = db.collection("chat_directory").document(uid)
            if (dirRef.get().await().exists()) {
                dirRef.update(
                    mapOf(
                        "searchableByPhone" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        lastSeenVisibility: String,
        photoVisibility: String,
        statusVisibility: String,
        whoCanMessage: String,
        whoCanAddToGroups: String,
        whoCanFindMe: String,
        searchableByName: Boolean,
        searchableByPhone: Boolean,
        searchableByEmail: Boolean,
        hideNotificationPreview: Boolean
    ): Result<Unit> {
        var path = "chat_directory"
        return try {
            val uid = requireUid()
            val dirRef = db.collection("chat_directory").document(uid)
            path = dirRef.path
            if (!dirRef.get().await().exists()) {
                ensureProfileAndDirectoryBootstrapped().getOrThrow()
            }

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val name = (userSnap.getString("displayName") ?: auth.currentUser?.displayName ?: "مستخدم شام").take(80)
            val tokens = if (searchableByName && whoCanFindMe != "nobody") {
                DeviceContactsHelper.buildNameSearchTokens(name)
            } else {
                emptyList()
            }

            dirRef.update(
                mapOf(
                    "lastSeenVisibility" to lastSeenVisibility,
                    "photoVisibility" to photoVisibility,
                    "statusVisibility" to statusVisibility,
                    "whoCanMessage" to whoCanMessage,
                    "whoCanAddToGroups" to whoCanAddToGroups,
                    "whoCanFindMe" to whoCanFindMe,
                    "searchableByName" to searchableByName,
                    "searchableByPhone" to searchableByPhone,
                    "searchableByEmail" to searchableByEmail,
                    "searchTokens" to tokens,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "hideNotificationPreview" to hideNotificationPreview,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val email = auth.currentUser?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            if (email != null) {
                val eRef = db.collection("email_lookup").document(emailHash(email))
                if (searchableByEmail) {
                    eRef.set(mapOf("userId" to uid, "displayName" to name, "updatedAt" to FieldValue.serverTimestamp())).await()
                } else {
                    runCatching { eRef.delete().await() }
                }
            }

            val phone = userSnap.getString("phoneNumber")?.takeIf { it.isNotBlank() }
            if (phone != null) {
                val pRef = db.collection("phone_lookup").document(DeviceContactsHelper.sha256Hex(phone))
                if (searchableByPhone) {
                    pRef.set(mapOf("userId" to uid, "displayName" to name, "updatedAt" to FieldValue.serverTimestamp())).await()
                } else {
                    runCatching { pRef.delete().await() }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun searchShamUsers(
        rawQuery: String,
        mode: ShamSearchMode,
        savedContactUids: Set<String>,
        blockedUids: Set<String>,
        defaultCountryCode: String = "+963"
    ): Result<List<ChatDirectoryProfileDto>> {
        val query = rawQuery.trim()
        if (query.length < 2) {
            return Result.success(emptyList())
        }
        if (!searchRateLimiter.tryAcquire()) {
            return Result.failure(
                IllegalStateException("تم الوصول للحد المؤقت لطلبات البحث. انتظر ${searchRateLimiter.remainingWaitSeconds()} ثوانٍ.")
            )
        }

        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val effectiveMode = if (mode != ShamSearchMode.AUTO) {
            mode
        } else {
            val digitsCount = DeviceContactsHelper.convertArabicDigitsToLatin(query).count { it.isDigit() }
            when {
                query.contains("@") -> ShamSearchMode.EMAIL
                digitsCount >= 6 && (query.startsWith("+") || query.startsWith("0") || query.all { it.isDigit() || it == ' ' || it == '-' || it == '+' }) ->
                    ShamSearchMode.PHONE
                else -> ShamSearchMode.NAME
            }
        }

        fun filterVisible(peer: ChatDirectoryProfileDto, matchKind: ShamSearchMode): ChatDirectoryProfileDto? {
            if (peer.userId.isBlank() || peer.userId == uid || peer.userId in blockedUids) return null
            when (peer.whoCanFindMe) {
                "nobody" -> return null
                "contacts" -> if (peer.userId !in savedContactUids) return null
            }
            val allowedByChannel = when (matchKind) {
                ShamSearchMode.NAME -> peer.searchableByName
                ShamSearchMode.EMAIL -> peer.searchableByEmail
                ShamSearchMode.PHONE -> peer.searchableByPhone
                ShamSearchMode.AUTO -> true
            }
            if (!allowedByChannel) return null

            val hidePhoto = peer.photoVisibility == "nobody" ||
                (peer.photoVisibility == "contacts" && peer.userId !in savedContactUids)
            return if (hidePhoto) peer.copy(photoUrl = null, avatarBase64 = null) else peer
        }

        return try {
            val results = when (effectiveMode) {
                ShamSearchMode.EMAIL -> {
                    val cleanEmail = query.lowercase()
                    if (!cleanEmail.contains("@")) return Result.success(emptyList())
                    val lookup = db.collection("email_lookup").document(emailHash(cleanEmail)).get().await()
                    val targetUid = lookup.getString("userId")?.takeIf { it.isNotBlank() } ?: return Result.success(emptyList())
                    val profile = db.collection("chat_directory").document(sanitizeId(targetUid)).get().await()
                        .toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    listOfNotNull(profile?.let { filterVisible(it, ShamSearchMode.EMAIL) })
                }

                ShamSearchMode.PHONE -> {
                    val normalizedPhone = DeviceContactsHelper.normalizePhoneNumber(query, defaultCountryCode)
                        ?: return Result.success(emptyList())
                    val pHash = DeviceContactsHelper.sha256Hex(normalizedPhone)
                    val lookup = db.collection("phone_lookup").document(pHash).get().await()
                    val targetUid = lookup.getString("userId")?.takeIf { it.isNotBlank() } ?: return Result.success(emptyList())
                    val profile = db.collection("chat_directory").document(sanitizeId(targetUid)).get().await()
                        .toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    listOfNotNull(profile?.let { filterVisible(it, ShamSearchMode.PHONE) })
                }

                ShamSearchMode.NAME, ShamSearchMode.AUTO -> {
                    val normalizedQuery = DeviceContactsHelper.normalizeArabicSearchText(query)
                    val firstWord = normalizedQuery.split(" ").firstOrNull { it.length >= 2 }
                        ?: return Result.success(emptyList())
                    val token = firstWord.take(8)
                    val snap = db.collection("chat_directory")
                        .whereArrayContains("searchTokens", token)
                        .limit(15)
                        .get()
                        .await()
                    snap.toObjects(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter {
                            DeviceContactsHelper.normalizeArabicSearchText(it.displayName).contains(normalizedQuery)
                        }
                        .mapNotNull { filterVisible(it, ShamSearchMode.NAME) }
                }
            }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "chat_directory")
            Result.failure(e)
        }
    }

    fun observeMySavedContacts(): Flow<List<UserContactDto>> = flow {
        val uid = requireUid()
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserContactDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, path)
                    emit(emptyList())
                }
        )
    }

    suspend fun addSavedContact(peer: ChatDirectoryProfileDto, source: String = "search"): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUid()
            if (peer.userId.isBlank() || peer.userId == uid) error("لا يمكن إضافة حسابك نفسه.")
            val contactId = sanitizeId(peer.userId)
            val ref = db.collection("users").document(uid).collection("contacts").document(contactId)
            path = ref.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("contactUid", peer.userId)
                put("displayName", peer.displayName.trim().take(80).ifBlank { "مستخدم شام" })
                if (!peer.photoUrl.isNullOrBlank()) put("photoUrl", peer.photoUrl.take(500))
                put("source", source)
                put("createdAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeSavedContact(contactUid: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUid()
            val ref = db.collection("users").document(uid).collection("contacts").document(sanitizeId(contactUid))
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncDeviceContacts(defaultCountryCode: String, dao: ShamDao): Result<Int> {
        var path = "phone_lookup"
        return try {
            val uid = requireUid()
            val deviceContacts = withContext(Dispatchers.IO) {
                DeviceContactsHelper.readDeviceContacts(context, defaultCountryCode)
            }
            val now = System.currentTimeMillis()
            val matchedEntities = mutableListOf<SyncedContactEntity>()
            var matchedCount = 0

            // Query phone_lookup hashes in bounded concurrent chunks of 10
            val chunks = deviceContacts.chunked(10)
            for (chunk in chunks) {
                val results = coroutineScope {
                    chunk.map { dc ->
                        async {
                            val snap = runCatching {
                                db.collection("phone_lookup").document(dc.phoneHash).get().await()
                            }.getOrNull()
                            dc to snap
                        }
                    }.awaitAll()
                }
                for ((dc, snap) in results) {
                    val mUid = snap?.getString("userId")?.takeIf { it.isNotBlank() && it != uid }
                    var mName: String? = snap?.getString("displayName")
                    var photoUrl: String? = null
                    var resolvedUid: String? = null
                    if (mUid != null) {
                        val peer = runCatching {
                            db.collection("chat_directory").document(sanitizeId(mUid)).get().await()
                                .toObject(ChatDirectoryProfileDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                        if (peer != null && peer.searchableByPhone && peer.whoCanFindMe != "nobody") {
                            resolvedUid = peer.userId
                            mName = peer.displayName
                            photoUrl = peer.photoUrl
                            matchedCount++
                            // Also save directly into user's Sham Chat contacts
                            addSavedContact(peer, source = "contacts_sync")
                        }
                    }
                    matchedEntities.add(
                        SyncedContactEntity(
                            id = dc.phoneHash,
                            displayName = dc.displayName,
                            rawPhone = dc.rawPhone,
                            normalizedPhone = dc.normalizedPhone,
                            phoneHash = dc.phoneHash,
                            matchedUid = resolvedUid,
                            matchedDisplayName = if (resolvedUid != null) mName else null,
                            updatedAt = now
                        )
                    )
                    // Store only SHA-256 hash + display name in owner's cloud synced_contacts (no raw third-party phones)
                    val cloudSyncRef = db.collection("users").document(uid)
                        .collection("synced_contacts").document(sanitizeId(dc.phoneHash))
                    path = cloudSyncRef.path
                    val cloudPayload = buildMap<String, Any> {
                        put("userId", uid)
                        put("displayName", dc.displayName.take(80))
                        put("phoneHash", dc.phoneHash)
                        if (resolvedUid != null) put("matchedUid", resolvedUid)
                        if (resolvedUid != null && !mName.isNullOrBlank()) put("matchedDisplayName", mName.take(80))
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    cloudSyncRef.set(cloudPayload).await()
                }
            }

            dao.clearSyncedContacts()
            if (matchedEntities.isNotEmpty()) {
                dao.upsertSyncedContacts(matchedEntities)
            }
            Result.success(matchedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun disableContactsSyncAndDelete(dao: ShamDao): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUid()
            dao.clearSyncedContacts()
            val colRef = db.collection("users").document(uid).collection("synced_contacts")
            path = colRef.path
            val snap = colRef.get().await()
            snap.documents.chunked(200).forEach { docs ->
                val batch = db.batch()
                docs.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
