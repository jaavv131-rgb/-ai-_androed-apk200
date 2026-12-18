package com.example.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.SettingsDataStore
import com.example.data.local.ShamDatabase
import com.example.data.remote.COLLECTION_LOGIN_REQUESTS
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.LoginApprovalStatus
import com.example.data.remote.isPlatformOwnerEmail
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class ShamAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "تذكير من Sham AI"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.reminders_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val openPending = PendingIntent.getActivity(
            context, 301, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تنبيه شام AI")
            .setContentText(title)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .build()
        nm.notify((System.currentTimeMillis() % 100_000).toInt(), notification)
    }

    companion object {
        const val CHANNEL_ID = "sham_reminders_channel"
        const val EXTRA_TITLE = "reminder_title"

        fun scheduleReminder(context: Context, id: String, title: String, triggerAtMillis: Long) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, ShamAlarmReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, title)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                id.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }
}

class ShamSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val user = Firebase.auth.currentUser ?: return Result.success()
        if (!isPlatformOwnerEmail(user.email, user.isEmailVerified)) {
            val approved = runCatching {
                val fs = FirebaseFirestore.getInstance(
                    applicationContext.getString(R.string.firestore_database_id)
                )
                val snap = fs.collection(COLLECTION_LOGIN_REQUESTS)
                    .document(user.uid)
                    .get()
                    .await()
                snap.exists() && snap.getString("status") == LoginApprovalStatus.APPROVED.key
            }.getOrDefault(false)
            if (!approved) return Result.success()
        }
        val db = ShamDatabase.getInstance(applicationContext)
        val dao = db.shamDao()
        val settings = SettingsDataStore(applicationContext).settingsFlow.first()
        val remote = FirestoreSyncRepository(applicationContext)

        remote.syncUserProfile(user.displayName ?: "مستخدم شام", user.email, settings)
        dao.observeConversations().first().filter { !it.syncedToCloud }.forEach { conv ->
            val msgs = dao.getMessagesOnce(conv.id)
            remote.syncConversation(conv, msgs).onSuccess {
                dao.upsertConversation(conv.copy(syncedToCloud = true))
            }
        }
        dao.observeNotes().first().filter { !it.syncedToCloud }.forEach { note ->
            remote.syncNote(note).onSuccess {
                dao.upsertNote(note.copy(syncedToCloud = true))
            }
        }
        SettingsDataStore(applicationContext).setLastSyncTimestamp(System.currentTimeMillis())
        return Result.success()
    }

    companion object {
        fun schedulePeriodicSync(context: Context) {
            val req = PeriodicWorkRequestBuilder<ShamSyncWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "sham_cloud_sync",
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
