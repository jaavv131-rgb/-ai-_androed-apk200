package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.remote.COLLECTION_LOGIN_REQUESTS
import com.example.data.remote.LoginApprovalStatus
import com.example.data.remote.isPlatformOwnerEmail
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

object ShamNotificationHelper {
    const val CHANNEL_CHAT = "sham_chat_messages"
    const val CHANNEL_SUPPORT = "sham_support_updates"
    const val CHANNEL_LOGIN_APPROVALS = "sham_login_approvals"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val chatChannel = NotificationChannel(
            CHANNEL_CHAT,
            context.getString(R.string.sham_chat_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات رسائل Sham Chat الجديدة"
        }

        val supportChannel = NotificationChannel(
            CHANNEL_SUPPORT,
            context.getString(R.string.support_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات ردود الدعم الفني والبلاغات"
        }

        val loginApprovalsChannel = NotificationChannel(
            CHANNEL_LOGIN_APPROVALS,
            context.getString(R.string.login_approvals_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات المطوّر عند وصول طلب تسجيل دخول جديد"
        }

        nm.createNotificationChannel(chatChannel)
        nm.createNotificationChannel(supportChannel)
        nm.createNotificationChannel(loginApprovalsChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        targetRoute: String = "sham_chat",
        adminTab: String? = null
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("sham_target_route", targetRoute)
            if (!adminTab.isNullOrBlank()) {
                putExtra("sham_admin_tab", adminTab)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (se: SecurityException) {
            Log.w("ShamNotify", "Missing notification permission: ${se.message}")
        }
    }

    suspend fun syncFcmTokenIfSignedIn(context: Context) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isNotBlank()) {
                val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                val userRef = db.collection("users").document(uid)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ShamNotify", "FCM token sync skipped: ${e.message}")
        }
    }

    fun scheduleBackgroundSync(context: Context) {
        val req = PeriodicWorkRequestBuilder<ShamNotificationSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "sham_community_notification_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    fun isNotificationPreviewHidden(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences("sham_notify_prefs", Context.MODE_PRIVATE)
            .getBoolean("hide_preview_global", false)
    }

    fun formatChatNotificationContent(
        rawTitle: String,
        rawBody: String,
        hidePreview: Boolean
    ): Pair<String, String> {
        return if (hidePreview) {
            "رسالة جديدة في Sham Chat" to "تم إخفاء محتوى الرسالة للخصوصية"
        } else {
            rawTitle to rawBody
        }
    }

    /**
     * Posts a local high-priority notification for each unseen pending login request (developer only).
     * Each tuple is (uid, displayName, email). Deduplicated via SharedPreferences.
     */
    fun notifyNewPendingLoginRequests(
        context: Context,
        ownerUid: String,
        pendingRequests: List<Triple<String, String, String>>
    ) {
        if (ownerUid.isBlank()) return
        val prefs = context.applicationContext
            .getSharedPreferences("sham_notify_prefs", Context.MODE_PRIVATE)
        val key = "notified_login_reqs_$ownerUid"
        val seen = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        val activeIds = pendingRequests.map { it.first }.filter { it.isNotBlank() }.toSet()
        val newlyArrived = pendingRequests.filter { it.first.isNotBlank() && it.first !in seen }

        newlyArrived.forEach { (reqUid, displayName, email) ->
            val label = displayName.ifBlank { email.ifBlank { "مستخدم جديد" } }
            val body = if (email.isNotBlank() && !label.equals(email, ignoreCase = true)) {
                "يرغب $label ($email) في تسجيل الدخول إلى Sham AI."
            } else {
                "يرغب $label في تسجيل الدخول إلى Sham AI."
            }
            showNotification(
                context = context,
                channelId = CHANNEL_LOGIN_APPROVALS,
                notificationId = ("login_req_$reqUid").hashCode(),
                title = "طلب تسجيل دخول جديد",
                body = body,
                targetRoute = "admin_panel",
                adminTab = "login_requests"
            )
            seen.add(reqUid)
        }
        // Keep only still-pending UIDs so preferences remain compact (requests cannot re-enter pending).
        seen.retainAll(activeIds)
        prefs.edit().putStringSet(key, seen).apply()
    }
}

class ShamMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val uid = Firebase.auth.currentUser?.uid ?: return
        serviceScope.launch {
            try {
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                val ref = db.collection("users").document(uid)
                if (ref.get().await().exists()) {
                    ref.update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ShamFCM", "Failed to save refreshed FCM token: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val kind = data["kind"] ?: "chat"
        val rawTitle = message.notification?.title ?: data["title"] ?: "Sham AI"
        val rawBody = message.notification?.body ?: data["body"] ?: "لديك إشعار جديد"
        val channel = when (kind) {
            "login_request" -> ShamNotificationHelper.CHANNEL_LOGIN_APPROVALS
            "support", "report" -> ShamNotificationHelper.CHANNEL_SUPPORT
            else -> ShamNotificationHelper.CHANNEL_CHAT
        }
        val (title, body) = if (channel == ShamNotificationHelper.CHANNEL_CHAT) {
            ShamNotificationHelper.formatChatNotificationContent(
                rawTitle = rawTitle,
                rawBody = rawBody,
                hidePreview = ShamNotificationHelper.isNotificationPreviewHidden(applicationContext)
            )
        } else {
            rawTitle to rawBody
        }
        val route = when (kind) {
            "login_request" -> "admin_panel"
            "support" -> "support_center"
            "report" -> "reports"
            else -> "sham_chat"
        }
        val adminTab = if (kind == "login_request") "login_requests" else null
        ShamNotificationHelper.showNotification(
            context = applicationContext,
            channelId = channel,
            notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            title = title,
            body = body,
            targetRoute = route,
            adminTab = adminTab
        )
    }
}

class ShamNotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val user = Firebase.auth.currentUser ?: return Result.success()
        val uid = user.uid
        val isOwner = isPlatformOwnerEmail(user.email, user.isEmailVerified)
        val prefs = applicationContext.getSharedPreferences("sham_notify_prefs", Context.MODE_PRIVATE)
        val lastCheckMs = prefs.getLong("last_sync_ms_$uid", 0L)
        val hidePreview = ShamNotificationHelper.isNotificationPreviewHidden(applicationContext)
        val nowMs = System.currentTimeMillis()
        return try {
            val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))

            // Enforce approval gate before querying any protected collections
            if (!isOwner) {
                val approvalSnap = db.collection(COLLECTION_LOGIN_REQUESTS).document(uid).get().await()
                if (!approvalSnap.exists() || approvalSnap.getString("status") != LoginApprovalStatus.APPROVED.key) {
                    return Result.success()
                }
            } else {
                // 0. Check new pending login approval requests for primary developer
                val pendingSnap = db.collection(COLLECTION_LOGIN_REQUESTS)
                    .whereEqualTo("status", LoginApprovalStatus.PENDING.key)
                    .limit(50)
                    .get()
                    .await()
                val pendingTriples = pendingSnap.documents.map { doc ->
                    Triple(
                        doc.getString("userId") ?: doc.id,
                        doc.getString("displayName").orEmpty(),
                        doc.getString("email").orEmpty()
                    )
                }
                ShamNotificationHelper.notifyNewPendingLoginRequests(applicationContext, uid, pendingTriples)
            }

            // 1. Check new Sham Chat activity from other users
            val chats = db.collection("sham_chats")
                .whereArrayContains("participantIds", uid)
                .get()
                .await()
            val newestChat = chats.documents
                .filter { doc ->
                    val sender = doc.getString("lastSenderId")
                    val updated = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    sender != null && sender != uid && updated > lastCheckMs
                }
                .maxByOrNull { it.getTimestamp("updatedAt")?.toDate()?.time ?: 0L }

            if (newestChat != null) {
                val rawTitle = newestChat.getString("title") ?: "رسالة جديدة في Sham Chat"
                val rawPreview = newestChat.getString("lastMessageText") ?: "لديك رسالة جديدة"
                val (title, preview) = ShamNotificationHelper.formatChatNotificationContent(
                    rawTitle = rawTitle,
                    rawBody = rawPreview,
                    hidePreview = hidePreview
                )
                ShamNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = ShamNotificationHelper.CHANNEL_CHAT,
                    notificationId = newestChat.id.hashCode(),
                    title = title,
                    body = preview,
                    targetRoute = "sham_chat"
                )
            }

            // 2. Check answered support tickets
            val tickets = db.collection("support_tickets")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            tickets.documents.firstOrNull { doc ->
                val updated = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                val status = doc.getString("status")
                updated > lastCheckMs && status == "answered"
            }?.let { tk ->
                val subject = tk.getString("subject") ?: "تذكرة الدعم"
                val reply = tk.getString("lastReplyPreview") ?: "رد جديد من فريق الدعم"
                ShamNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = ShamNotificationHelper.CHANNEL_SUPPORT,
                    notificationId = tk.id.hashCode(),
                    title = "رد الدعم: $subject",
                    body = reply,
                    targetRoute = "support_center"
                )
            }

            // 3. Check report status updates
            val reports = db.collection("reports")
                .whereEqualTo("reporterId", uid)
                .get()
                .await()
            reports.documents.firstOrNull { doc ->
                val updated = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                val status = doc.getString("status")
                updated > lastCheckMs && status != null && status != "pending"
            }?.let { rep ->
                val tracking = rep.getString("trackingCode") ?: rep.id
                val statusAr = when (rep.getString("status")) {
                    "in_review" -> "قيد المراجعة"
                    "resolved" -> "تمت المعالجة"
                    "dismissed" -> "مغلق/مرفوض"
                    else -> "تم التحديث"
                }
                val note = rep.getString("adminNote")?.takeIf { it.isNotBlank() }
                ShamNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = ShamNotificationHelper.CHANNEL_SUPPORT,
                    notificationId = ("rep_" + rep.id).hashCode(),
                    title = "تحديث البلاغ $tracking: $statusAr",
                    body = note ?: "تم تحديث حالة بلاغك من قبل الإدارة.",
                    targetRoute = "reports"
                )
            }

            prefs.edit().putLong("last_sync_ms_$uid", nowMs).apply()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ShamNotifyWorker", "Background sync skipped: ${e.message}")
            Result.success()
        }
    }
}
