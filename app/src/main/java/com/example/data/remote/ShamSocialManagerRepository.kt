package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.ai.ShamAiRepository
import com.example.ai.ShamModelTier
import com.example.data.local.AuditLogEntity
import com.example.data.local.ShamDao
import com.example.data.local.ShamDatabase
import com.example.data.local.SocialConnectionEntity
import com.example.data.local.SocialPostEntity
import com.example.security.KeystoreCrypto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SocialPlatformSpec(
    val id: String,
    val displayName: String,
    val authMethodLabel: String,
    val capabilitySummary: String,
    val oauthConfigured: Boolean,
    val scopes: String,
    val supportsBotToken: Boolean = false
)

data class PendingSocialConfirmation(
    val actionType: String, // publish | schedule | delete | send_telegram
    val platformId: String,
    val platformName: String,
    val caption: String,
    val targetChatOrAccount: String,
    val mediaUri: String = "",
    val scheduledAtMillis: Long = 0L,
    val postIdToDelete: String? = null
)

class ShamSocialManagerRepository(
    private val context: Context,
    private val dao: ShamDao,
    private val aiRepository: ShamAiRepository
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun isConfiguredClientId(value: String): Boolean =
        value.isNotBlank() && !value.startsWith("YOUR_", ignoreCase = true)

    val supportedPlatforms: List<SocialPlatformSpec> by lazy {
        listOf(
            SocialPlatformSpec(
                id = "instagram",
                displayName = "Instagram",
                authMethodLabel = "Meta OAuth 2.0",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.META_APP_ID)) {
                    "OAuth مهيأ للنشر وإحصاءات الحساب الاحترافي."
                } else {
                    "يتطلب META_APP_ID في Secrets للمزامنة المباشرة؛ يتوفر التحضير بالذكاء الاصطناعي والمشاركة الرسمية الآمنة."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.META_APP_ID),
                scopes = "instagram_basic,instagram_content_publish"
            ),
            SocialPlatformSpec(
                id = "facebook",
                displayName = "Facebook",
                authMethodLabel = "Meta OAuth 2.0",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.META_APP_ID)) {
                    "OAuth مهيأ لإدارة الصفحات ونشر المنشورات."
                } else {
                    "يتطلب META_APP_ID في Secrets؛ يدعم تحضير المنشورات والجدولة والمشاركة عبر التطبيق الرسمي."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.META_APP_ID),
                scopes = "pages_manage_posts,pages_read_engagement"
            ),
            SocialPlatformSpec(
                id = "whatsapp_business",
                displayName = "WhatsApp Business",
                authMethodLabel = "Meta Cloud API / Deep Link",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.META_APP_ID)) {
                    "مرتبط بواجهة Meta Cloud API."
                } else {
                    "يدعم تجهيز الرسائل وفتح WhatsApp Business مباشرة دون طلب أي كلمة مرور."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.META_APP_ID),
                scopes = "whatsapp_business_messaging"
            ),
            SocialPlatformSpec(
                id = "telegram",
                displayName = "Telegram",
                authMethodLabel = "Bot Token مشفر (رسمي)",
                capabilitySummary = "اتصال مباشر بواجهة Telegram Bot API لنشر الرسائل إلى القنوات والمجموعات وقراءة التحديثات.",
                oauthConfigured = true,
                scopes = "bot_api",
                supportsBotToken = true
            ),
            SocialPlatformSpec(
                id = "youtube",
                displayName = "YouTube",
                authMethodLabel = "Google OAuth 2.0",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.YOUTUBE_OAUTH_CLIENT_ID)) {
                    "OAuth مهيأ لإدارة القناة والتعليقات."
                } else {
                    "يتطلب YOUTUBE_OAUTH_CLIENT_ID في Secrets؛ يدعم صياغة العناوين والأوصاف والمشاركة عبر YouTube."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.YOUTUBE_OAUTH_CLIENT_ID),
                scopes = "https://www.googleapis.com/auth/youtube.readonly"
            ),
            SocialPlatformSpec(
                id = "x",
                displayName = "X",
                authMethodLabel = "OAuth 2.0 PKCE",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.X_CLIENT_ID)) {
                    "OAuth مهيأ لنشر التغريدات ومتابعة الردود."
                } else {
                    "يتطلب X_CLIENT_ID في Secrets؛ يدعم صياغة التغريدات والمشاركة الرسمية عبر تطبيق X."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.X_CLIENT_ID),
                scopes = "tweet.read,tweet.write,users.read"
            ),
            SocialPlatformSpec(
                id = "tiktok",
                displayName = "TikTok",
                authMethodLabel = "TikTok Login Kit",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.TIKTOK_CLIENT_KEY)) {
                    "Login Kit مهيأ لرفع المسودات."
                } else {
                    "يتطلب TIKTOK_CLIENT_KEY ومراجعة TikTok؛ يدعم إعداد الأوصاف والوسوم والمشاركة الرسمية."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.TIKTOK_CLIENT_KEY),
                scopes = "user.info.basic,video.upload"
            ),
            SocialPlatformSpec(
                id = "snapchat",
                displayName = "Snapchat",
                authMethodLabel = "Snap Kit OAuth",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.SNAPCHAT_CLIENT_ID)) {
                    "Snap Kit مهيأ للمشاركة الإبداعية."
                } else {
                    "يتطلب SNAPCHAT_CLIENT_ID وموافقة Snap؛ يدعم التحضير والمشاركة عبر Creative Kit."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.SNAPCHAT_CLIENT_ID),
                scopes = "snapchat.kit"
            ),
            SocialPlatformSpec(
                id = "linkedin",
                displayName = "LinkedIn",
                authMethodLabel = "LinkedIn OAuth 2.0",
                capabilitySummary = if (isConfiguredClientId(BuildConfig.LINKEDIN_CLIENT_ID)) {
                    "OAuth مهيأ لنشر المقالات المهنية."
                } else {
                    "يتطلب LINKEDIN_CLIENT_ID في Secrets؛ يدعم صياغة المحتوى المهني والمشاركة عبر التطبيق الرسمي."
                },
                oauthConfigured = isConfiguredClientId(BuildConfig.LINKEDIN_CLIENT_ID),
                scopes = "openid,profile,w_member_social"
            ),
            SocialPlatformSpec(
                id = "gmail",
                displayName = "Gmail",
                authMethodLabel = "مشاركة رسمية آمنة",
                capabilitySummary = "تحضير البريد بالذكاء الاصطناعي وفتحه في تطبيق البريد الرسمي للتأكيد قبل الإرسال.",
                oauthConfigured = false,
                scopes = "mailto"
            )
        )
    }

    suspend fun ensureSeededPlatforms() {
        supportedPlatforms.forEach { spec ->
            val existing = dao.getSocialConnectionOnce(spec.id)
            if (existing == null) {
                dao.upsertSocialConnection(
                    SocialConnectionEntity(
                        platformId = spec.id,
                        platformName = spec.displayName,
                        oauthStatus = if (spec.oauthConfigured && !spec.supportsBotToken) "oauth_ready" else "disconnected",
                        scopes = spec.scopes
                    )
                )
            }
        }
    }

    fun buildOAuthAuthorizationUrl(platformId: String): String? {
        val redirect = Uri.encode("shamai://oauth/callback?platform=$platformId")
        return when (platformId) {
            "instagram", "facebook", "whatsapp_business" -> {
                if (!isConfiguredClientId(BuildConfig.META_APP_ID)) null
                else "https://www.facebook.com/v19.0/dialog/oauth?client_id=${BuildConfig.META_APP_ID}&redirect_uri=$redirect&response_type=token&scope=public_profile"
            }
            "x" -> {
                if (!isConfiguredClientId(BuildConfig.X_CLIENT_ID)) null
                else "https://twitter.com/i/oauth2/authorize?response_type=code&client_id=${BuildConfig.X_CLIENT_ID}&redirect_uri=$redirect&scope=tweet.read%20tweet.write%20users.read&state=$platformId&code_challenge=shamai_pkce&code_challenge_method=plain"
            }
            "youtube" -> {
                if (!isConfiguredClientId(BuildConfig.YOUTUBE_OAUTH_CLIENT_ID)) null
                else "https://accounts.google.com/o/oauth2/v2/auth?client_id=${BuildConfig.YOUTUBE_OAUTH_CLIENT_ID}&redirect_uri=$redirect&response_type=token&scope=https://www.googleapis.com/auth/youtube.readonly"
            }
            "linkedin" -> {
                if (!isConfiguredClientId(BuildConfig.LINKEDIN_CLIENT_ID)) null
                else "https://www.linkedin.com/oauth/v2/authorization?response_type=code&client_id=${BuildConfig.LINKEDIN_CLIENT_ID}&redirect_uri=$redirect&state=$platformId&scope=openid%20profile%20w_member_social"
            }
            "tiktok" -> {
                if (!isConfiguredClientId(BuildConfig.TIKTOK_CLIENT_KEY)) null
                else "https://www.tiktok.com/v2/auth/authorize/?client_key=${BuildConfig.TIKTOK_CLIENT_KEY}&scope=user.info.basic&response_type=code&redirect_uri=$redirect&state=$platformId"
            }
            "snapchat" -> {
                if (!isConfiguredClientId(BuildConfig.SNAPCHAT_CLIENT_ID)) null
                else "https://accounts.snapchat.com/accounts/oauth2/auth?client_id=${BuildConfig.SNAPCHAT_CLIENT_ID}&redirect_uri=$redirect&response_type=code&scope=user.display_name"
            }
            else -> null
        }
    }

    fun launchOfficialOAuth(activityContext: Context, platformId: String): Result<Unit> {
        val url = buildOAuthAuthorizationUrl(platformId)
            ?: return Result.failure(
                IllegalStateException("معرف عميل OAuth غير مضبوط في Secrets لهذه المنصة بعد. يمكنك ربط اسم الحساب واستخدام المشاركة الرسمية الآمنة.")
            )
        return try {
            val intent = CustomTabsIntent.Builder().setShowTitle(true).build()
            intent.launchUrl(activityContext, Uri.parse(url))
            Result.success(Unit)
        } catch (e: Exception) {
            runCatching {
                activityContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    suspend fun handleOAuthCallback(uri: Uri): Result<String> {
        val platformId = uri.getQueryParameter("platform")
            ?: uri.getQueryParameter("state")
            ?: return Result.failure(IllegalArgumentException("استجابة ربط غير مكتملة."))
        val fragmentParams = uri.fragment.orEmpty().split("&").mapNotNull {
            val parts = it.split("=", limit = 2)
            if (parts.size == 2) parts[0] to Uri.decode(parts[1]) else null
        }.toMap()
        val token = uri.getQueryParameter("access_token")
            ?: fragmentParams["access_token"]
            ?: uri.getQueryParameter("code")
            ?: return Result.failure(IllegalArgumentException("لم يتم استلام رمز تفويض OAuth."))

        val existing = dao.getSocialConnectionOnce(platformId)
            ?: SocialConnectionEntity(platformId, platformId)
        val encrypted = KeystoreCrypto.encrypt(token)
        dao.upsertSocialConnection(
            existing.copy(
                connected = true,
                encryptedAccessToken = encrypted,
                oauthStatus = "token_active",
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.insertAuditLog(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                category = "social",
                actionTitle = "ربط OAuth الرسمي: ${existing.platformName}",
                details = "تم حفظ رمز التفويض مشفراً عبر Android Keystore."
            )
        )
        return Result.success(existing.platformName)
    }

    suspend fun connectTelegramBot(botToken: String, targetChannelOrChatId: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanToken = botToken.trim()
        val cleanChat = targetChannelOrChatId.trim()
        if (!cleanToken.contains(":") || cleanChat.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("أدخل Bot Token صحيحاً ومعرف القناة أو المحادثة (مثل @channel أو Chat ID)."))
        }
        try {
            val req = Request.Builder().url("https://api.telegram.org/bot$cleanToken/getMe").get().build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("تعذر التحقق من Telegram Bot (HTTP ${resp.code})."))
                }
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) {
                    return@withContext Result.failure(IllegalStateException("رمز Bot Token غير صالح."))
                }
                val botUsername = json.optJSONObject("result")?.optString("username") ?: "bot"
                val existing = dao.getSocialConnectionOnce("telegram") ?: SocialConnectionEntity("telegram", "Telegram")
                dao.upsertSocialConnection(
                    existing.copy(
                        connected = true,
                        connectedAccount = cleanChat,
                        encryptedAccessToken = KeystoreCrypto.encrypt(cleanToken),
                        oauthStatus = "token_active",
                        scopes = "bot:@$botUsername",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                Result.success("@$botUsername")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun disconnectPlatform(platformId: String) {
        val existing = dao.getSocialConnectionOnce(platformId) ?: return
        dao.upsertSocialConnection(
            existing.copy(
                connected = false,
                encryptedAccessToken = "",
                oauthStatus = "disconnected",
                tokenExpiresAt = 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun generateAiAssist(task: String, platformName: String, topicOrDraft: String): Result<String> {
        val prompt = when (task) {
            "hashtags" -> "اقترح 8 وسوم (Hashtags) عربية وإنجليزية مناسبة لمنصة $platformName حول:\n$topicOrDraft"
            "caption" -> "حسّن هذا النص واجعله جذاباً واحترافياً لمنصة $platformName بالعربية:\n$topicOrDraft"
            "summarize" -> "لخّص الرسائل أو التعليقات التالية واقترح رداً مهذباً بالعربية:\n$topicOrDraft"
            else -> "اكتب منشوراً احترافياً متكاملاً لمنصة $platformName بالعربية حول الموضوع التالي، دون مبالغة ومع دعوة واضحة للتفاعل:\n$topicOrDraft"
        }
        return aiRepository.generateSingleShot(ShamModelTier.SHAM_PRO, prompt)
    }

    suspend fun executeConfirmedPublish(
        platformId: String,
        caption: String,
        mediaUri: String = ""
    ): Result<SocialPostEntity> = withContext(Dispatchers.IO) {
        val conn = dao.getSocialConnectionOnce(platformId)
            ?: SocialConnectionEntity(platformId, platformId)
        val postId = UUID.randomUUID().toString()

        if (platformId == "telegram" && conn.encryptedAccessToken.isNotBlank() && conn.connectedAccount.isNotBlank()) {
            val token = runCatching { KeystoreCrypto.decrypt(conn.encryptedAccessToken) }.getOrDefault("")
            if (token.isNotBlank()) {
                return@withContext sendTelegramMessage(token, conn.connectedAccount, caption).map { remoteId ->
                    val entity = SocialPostEntity(
                        id = postId,
                        platformId = platformId,
                        platformName = conn.platformName,
                        caption = caption,
                        mediaUri = mediaUri,
                        status = "published",
                        remotePostId = remoteId
                    )
                    dao.upsertSocialPost(entity)
                    entity
                }
            }
        }

        // Official Android Intent fallback when direct platform API review/token is absent
        val entity = SocialPostEntity(
            id = postId,
            platformId = platformId,
            platformName = conn.platformName,
            caption = caption,
            mediaUri = mediaUri,
            status = "external_share"
        )
        dao.upsertSocialPost(entity)
        dao.insertAuditLog(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                category = "social",
                actionTitle = "تأكيد نشر على ${conn.platformName}",
                details = caption.take(120)
            )
        )
        Result.success(entity)
    }

    private fun sendTelegramMessage(botToken: String, chatId: String, text: String): Result<String> {
        return try {
            val body = FormBody.Builder()
                .add("chat_id", chatId)
                .add("text", text)
                .build()
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$botToken/sendMessage")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("فشل الإرسال إلى Telegram (HTTP ${resp.code})."))
                }
                val msgId = runCatching {
                    JSONObject(raw).optJSONObject("result")?.optLong("message_id")?.toString().orEmpty()
                }.getOrDefault("")
                Result.success(msgId)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun scheduleSocialPost(
        platformId: String,
        platformName: String,
        caption: String,
        mediaUri: String,
        delayMinutes: Long
    ): Result<SocialPostEntity> {
        val postId = UUID.randomUUID().toString()
        val triggerMs = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1L) * 60_000L
        val post = SocialPostEntity(
            id = postId,
            platformId = platformId,
            platformName = platformName,
            caption = caption,
            mediaUri = mediaUri,
            status = "scheduled",
            scheduledAtMillis = triggerMs
        )
        dao.upsertSocialPost(post)

        val work = OneTimeWorkRequestBuilder<ShamSocialPublishWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString("post_id", postId).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "social_post_$postId",
            ExistingWorkPolicy.REPLACE,
            work
        )
        return Result.success(post)
    }

    fun launchOfficialShareIntent(activityContext: Context, platformId: String, account: String, caption: String) {
        val intent = if (platformId == "gmail") {
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$account")).apply {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
        } else {
            val targetPackage = when (platformId) {
                "instagram" -> "com.instagram.android"
                "facebook" -> "com.facebook.katana"
                "whatsapp_business" -> "com.whatsapp.w4b"
                "telegram" -> "org.telegram.messenger"
                "x" -> "com.twitter.android"
                "tiktok" -> "com.zhiliaoapp.musically"
                "youtube" -> "com.google.android.youtube"
                "snapchat" -> "com.snapchat.android"
                "linkedin" -> "com.linkedin.android"
                else -> null
            }
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, caption)
                if (targetPackage != null) {
                    val pm = activityContext.packageManager
                    val installed = runCatching { pm.getPackageInfo(targetPackage, 0) }.isSuccess
                    if (installed) setPackage(targetPackage)
                }
            }
        }
        val chooser = Intent.createChooser(intent, "مشاركة عبر التطبيق الرسمي").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activityContext.startActivity(chooser)
    }
}

class ShamSocialPublishWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val postId = inputData.getString("post_id") ?: return Result.success()
        val dao = ShamDatabase.getInstance(applicationContext).shamDao()
        val post = dao.getSocialPostOnce(postId) ?: return Result.success()
        if (post.status != "scheduled") return Result.success()
        // If Telegram bot token is active, execute directly; otherwise mark ready and notify user for explicit approval
        val conn = dao.getSocialConnectionOnce(post.platformId)
        if (post.platformId == "telegram" && conn != null && conn.encryptedAccessToken.isNotBlank()) {
            val token = runCatching { KeystoreCrypto.decrypt(conn.encryptedAccessToken) }.getOrDefault("")
            if (token.isNotBlank() && conn.connectedAccount.isNotBlank()) {
                val client = OkHttpClient()
                val body = FormBody.Builder()
                    .add("chat_id", conn.connectedAccount)
                    .add("text", post.caption)
                    .build()
                val ok = runCatching {
                    client.newCall(
                        Request.Builder().url("https://api.telegram.org/bot$token/sendMessage").post(body).build()
                    ).execute().use { it.isSuccessful }
                }.getOrDefault(false)
                dao.upsertSocialPost(
                    post.copy(
                        status = if (ok) "published" else "failed",
                        errorMessage = if (ok) "" else "تعذر الإرسال التلقائي إلى Telegram",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return Result.success()
            }
        }
        dao.upsertSocialPost(post.copy(status = "draft", updatedAt = System.currentTimeMillis()))
        return Result.success()
    }
}
