package com.example.utils

import android.content.Context
import android.net.Uri
import com.example.coding.CodingStudioRepository
import com.example.data.local.BrowserBookmarkEntity
import com.example.data.local.ClipboardEntryEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NoteEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.ShamDao
import com.example.data.local.ShamSettingsState
import com.example.ui.theme.ArabicFontOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupExportSummary(
    val conversationsCount: Int,
    val notesCount: Int,
    val remindersCount: Int,
    val expensesCount: Int,
    val codingProjectsCount: Int,
    val videoProjectsCount: Int,
    val effectsFilesCount: Int,
    val bytesWritten: Long
) {
    fun toArabicSummary(): String =
        "تم تصدير النسخة الاحتياطية بنجاح: $conversationsCount محادثة، $notesCount ملاحظة، $remindersCount تذكير، $expensesCount مصروف، $codingProjectsCount مشروع برمجي، $videoProjectsCount مشروع فيديو."
}

data class BackupRestoreSummary(
    val conversationsRestored: Int,
    val messagesRestored: Int,
    val notesRestored: Int,
    val remindersRestored: Int,
    val expensesRestored: Int,
    val bookmarksRestored: Int,
    val codingProjectsRestored: Int,
    val videoFilesRestored: Int,
    val effectFilesRestored: Int,
    val settingsRestored: Boolean
) {
    fun toArabicSummary(): String =
        "تمت الاستعادة بنجاح: $conversationsRestored محادثة، $notesRestored ملاحظة، $remindersRestored تذكير، $codingProjectsRestored مشروع برمجي، $videoFilesRestored ملف فيديو، $effectFilesRestored ملف مؤثرات."
}

class LocalBackupManager(
    private val context: Context,
    private val dao: ShamDao,
    private val settingsStore: SettingsDataStore,
    private val codingRepo: CodingStudioRepository
) {
    private val appContext = context.applicationContext

    suspend fun exportBackupToUri(
        uri: Uri,
        userScopeKey: String? = null
    ): Result<BackupExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val out = appContext.contentResolver.openOutputStream(uri)
                ?: error("تعذر فتح ملف الوجهة لحفظ النسخة الاحتياطية.")
            out.use { exportBackupToStream(it, userScopeKey) }
        }
    }

    suspend fun exportBackupToStream(
        outputStream: OutputStream,
        userScopeKey: String? = null
    ): BackupExportSummary = withContext(Dispatchers.IO) {
        val settings = settingsStore.settingsFlow.first()
        val conversations = if (userScopeKey != null) {
            dao.observeConversationsForScope(userScopeKey).first()
        } else {
            dao.observeConversations().first()
        }
        val notes = dao.observeNotes().first()
        val reminders = dao.observeReminders().first()
        val expenses = dao.observeExpenses().first()
        val clipboard = dao.observeClipboard().first()
        val bookmarks = dao.observeBookmarks().first()
        val codingProjects = codingRepo.listProjects()

        val videoDir = File(appContext.filesDir, "video_studio")
        val effectsDir = File(appContext.filesDir, "sham_effects")

        var videoCount = 0
        var effectsCount = 0
        var bytesEstimate = 0L

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
            val settingsJson = JSONObject().apply {
                put("fontKey", settings.typography.selectedFont.key)
                put("applyFontToAll", settings.typography.applyToAllText)
                put("applyThuluthToChats", settings.typography.applyThuluthToChats)
                put("fontScale", settings.typography.fontScale.toDouble())
                put("fontWeightLevel", settings.typography.fontWeightLevel)
                put("selectedModelKey", settings.selectedModelKey)
                put("activeExternalProviderId", settings.activeExternalProviderId)
                put("voiceBackgroundEnabled", settings.voiceBackgroundEnabled)
                put("merchantModeEnabled", settings.merchantModeEnabled)
                put("autoCheckUpdates", settings.autoCheckUpdates)
                put("hideNotificationPreview", settings.hideNotificationPreview)
            }
            bytesEstimate += writeZipTextEntry(zip, "settings.json", settingsJson.toString(2))

            val roomJson = JSONObject().apply {
                put("conversations", JSONArray().apply {
                    conversations.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("title", c.title)
                            put("modelTier", c.modelTier)
                            put("lastPreview", c.lastPreview)
                            put("messageCount", c.messageCount)
                            put("syncedToCloud", c.syncedToCloud)
                            put("ownerScopeKey", c.ownerScopeKey)
                            put("createdAt", c.createdAt)
                            put("updatedAt", c.updatedAt)
                        })
                    }
                })
                put("messages", JSONArray().apply {
                    conversations.forEach { c ->
                        dao.getMessagesOnce(c.id).forEach { m ->
                            put(JSONObject().apply {
                                put("id", m.id)
                                put("conversationId", m.conversationId)
                                put("role", m.role)
                                put("content", m.content)
                                put("modelUsed", m.modelUsed)
                                m.attachmentSummary?.let { put("attachmentSummary", it) }
                                m.sourcesText?.let { put("sourcesText", it) }
                                put("createdAt", m.createdAt)
                            })
                        }
                    }
                })
                put("notes", JSONArray().apply {
                    notes.forEach { n ->
                        put(JSONObject().apply {
                            put("id", n.id)
                            put("title", n.title)
                            put("body", n.body)
                            put("category", n.category)
                            put("createdAt", n.createdAt)
                            put("updatedAt", n.updatedAt)
                        })
                    }
                })
                put("reminders", JSONArray().apply {
                    reminders.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("triggerAtMillis", r.triggerAtMillis)
                            put("alarmEnabled", r.alarmEnabled)
                            put("completed", r.completed)
                            put("createdAt", r.createdAt)
                        })
                    }
                })
                put("expenses", JSONArray().apply {
                    expenses.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("title", e.title)
                            put("amount", e.amount)
                            put("currency", e.currency)
                            put("category", e.category)
                            put("createdAt", e.createdAt)
                        })
                    }
                })
                put("clipboard", JSONArray().apply {
                    clipboard.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("content", c.content)
                            put("pinned", c.pinned)
                            put("createdAt", c.createdAt)
                        })
                    }
                })
                put("bookmarks", JSONArray().apply {
                    bookmarks.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id)
                            put("title", b.title)
                            put("url", b.url)
                            put("createdAt", b.createdAt)
                        })
                    }
                })
            }
            bytesEstimate += writeZipTextEntry(zip, "room_data.json", roomJson.toString(2))

            // Coding studio workspace directories (excluding secret files & .env)
            val codingProjectsRoot = File(appContext.filesDir, "coding_studio/projects")
            if (codingProjectsRoot.exists()) {
                codingProjectsRoot.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(codingProjectsRoot).invariantSeparatorsPath
                    if (isSafeNonSecretBackupFile(rel, f.length())) {
                        bytesEstimate += writeZipFileEntry(zip, "coding_studio_projects/$rel", f)
                    }
                }
            }

            // Video studio projects
            if (videoDir.exists()) {
                videoDir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(videoDir).invariantSeparatorsPath
                    if (isSafeNonSecretBackupFile(rel, f.length())) {
                        bytesEstimate += writeZipFileEntry(zip, "video_studio/$rel", f)
                        if (rel.startsWith("projects/") && rel.endsWith(".json")) {
                            videoCount++
                        }
                    }
                }
            }

            // Effects cache & custom presets
            if (effectsDir.exists()) {
                effectsDir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.relativeTo(effectsDir).invariantSeparatorsPath
                    if (isSafeNonSecretBackupFile(rel, f.length())) {
                        bytesEstimate += writeZipFileEntry(zip, "sham_effects/$rel", f)
                        effectsCount++
                    }
                }
            }

            val manifest = JSONObject().apply {
                put("schemaVersion", 1)
                put("appName", "Sham AI")
                put("exportedAtMillis", System.currentTimeMillis())
                put("secretsExcluded", true)
                put("conversationsCount", conversations.size)
                put("notesCount", notes.size)
                put("codingProjectsCount", codingProjects.size)
                put("videoProjectsCount", videoCount)
                put("effectsFilesCount", effectsCount)
            }
            bytesEstimate += writeZipTextEntry(zip, "manifest.json", manifest.toString(2))
        }

        BackupExportSummary(
            conversationsCount = conversations.size,
            notesCount = notes.size,
            remindersCount = reminders.size,
            expensesCount = expenses.size,
            codingProjectsCount = codingProjects.size,
            videoProjectsCount = videoCount,
            effectsFilesCount = effectsCount,
            bytesWritten = bytesEstimate
        )
    }

    suspend fun importBackupFromUri(uri: Uri): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: error("تعذر قراءة ملف النسخة الاحتياطية المختار.")
            input.use { importBackupFromStream(it) }
        }
    }

    suspend fun importBackupFromStream(inputStream: InputStream): BackupRestoreSummary = withContext(Dispatchers.IO) {
        var settingsRestored = false
        var conversationsRestored = 0
        var messagesRestored = 0
        var notesRestored = 0
        var remindersRestored = 0
        var expensesRestored = 0
        var bookmarksRestored = 0
        val codingProjectDirsSeen = linkedSetOf<String>()
        var videoFilesRestored = 0
        var effectFilesRestored = 0

        var settingsJsonStr: String? = null
        var roomJsonStr: String? = null

        val codingRoot = File(appContext.filesDir, "coding_studio/projects").apply { mkdirs() }
        val videoRoot = File(appContext.filesDir, "video_studio").apply { mkdirs() }
        val effectsRoot = File(appContext.filesDir, "sham_effects").apply { mkdirs() }

        var totalBytesRead = 0L
        val maxTotalBytes = 64L * 1024L * 1024L

        ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val entryPath = sanitizeZipPath(entry.name)
                    if (entryPath != null && !isSecretFileName(entryPath)) {
                        val bytes = zip.readBytesCapped(maxEntryBytes = 8 * 1024 * 1024)
                        totalBytesRead += bytes.size
                        if (totalBytesRead > maxTotalBytes) {
                            error("حجم ملف النسخة الاحتياطية يتجاوز الحد الآمن المسموح.")
                        }
                        when {
                            entryPath == "settings.json" -> {
                                settingsJsonStr = bytes.toString(StandardCharsets.UTF_8)
                            }
                            entryPath == "room_data.json" -> {
                                roomJsonStr = bytes.toString(StandardCharsets.UTF_8)
                            }
                            entryPath.startsWith("coding_studio_projects/") -> {
                                val rel = entryPath.removePrefix("coding_studio_projects/")
                                val target = resolveSafeChild(codingRoot, rel)
                                target.parentFile?.mkdirs()
                                target.writeBytes(bytes)
                                rel.substringBefore('/').takeIf { it.isNotBlank() }?.let { codingProjectDirsSeen.add(it) }
                            }
                            entryPath.startsWith("video_studio/") -> {
                                val rel = entryPath.removePrefix("video_studio/")
                                val target = resolveSafeChild(videoRoot, rel)
                                target.parentFile?.mkdirs()
                                target.writeBytes(bytes)
                                videoFilesRestored++
                            }
                            entryPath.startsWith("sham_effects/") -> {
                                val rel = entryPath.removePrefix("sham_effects/")
                                val target = resolveSafeChild(effectsRoot, rel)
                                target.parentFile?.mkdirs()
                                target.writeBytes(bytes)
                                effectFilesRestored++
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        if (settingsJsonStr == null && roomJsonStr == null && codingProjectDirsSeen.isEmpty() && videoFilesRestored == 0) {
            error("الملف المختار لا يحتوي على بيانات نسخة احتياطية صالحة من Sham AI.")
        }

        settingsJsonStr?.let { raw ->
            val obj = JSONObject(raw)
            obj.optString("fontKey").takeIf { it.isNotBlank() }?.let { fk ->
                settingsStore.setFontOption(ArabicFontOption.fromKey(fk))
            }
            if (obj.has("applyFontToAll")) settingsStore.setApplyFontToAll(obj.optBoolean("applyFontToAll"))
            if (obj.has("applyThuluthToChats")) settingsStore.setApplyThuluthToChats(obj.optBoolean("applyThuluthToChats"))
            if (obj.has("fontScale")) settingsStore.setFontScale(obj.optDouble("fontScale", 1.0).toFloat())
            if (obj.has("fontWeightLevel")) settingsStore.setFontWeightLevel(obj.optInt("fontWeightLevel", 400))
            obj.optString("selectedModelKey").takeIf { it.isNotBlank() }?.let { settingsStore.setSelectedModel(it) }
            if (obj.has("activeExternalProviderId")) {
                settingsStore.setActiveExternalProviderId(obj.optString("activeExternalProviderId", ""))
            }
            if (obj.has("voiceBackgroundEnabled")) settingsStore.setVoiceBackgroundEnabled(obj.optBoolean("voiceBackgroundEnabled"))
            if (obj.has("merchantModeEnabled")) settingsStore.setMerchantModeEnabled(obj.optBoolean("merchantModeEnabled"))
            if (obj.has("autoCheckUpdates")) settingsStore.setAutoCheckUpdates(obj.optBoolean("autoCheckUpdates"))
            if (obj.has("hideNotificationPreview")) settingsStore.setHideNotificationPreview(obj.optBoolean("hideNotificationPreview"))
            settingsRestored = true
        }

        roomJsonStr?.let { raw ->
            val root = JSONObject(raw)
            root.optJSONArray("conversations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertConversation(
                        ConversationEntity(
                            id = o.getString("id"),
                            title = o.optString("title", "محادثة مستعادة"),
                            modelTier = o.optString("modelTier", "SHAM"),
                            lastPreview = o.optString("lastPreview", ""),
                            messageCount = o.optInt("messageCount", 0),
                            syncedToCloud = o.optBoolean("syncedToCloud", false),
                            ownerScopeKey = o.optString("ownerScopeKey", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    conversationsRestored++
                }
            }
            root.optJSONArray("messages")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val convId = o.optString("conversationId")
                    if (convId.isNotBlank()) {
                        dao.upsertMessage(
                            MessageEntity(
                                id = o.getString("id"),
                                conversationId = convId,
                                role = o.optString("role", "user"),
                                content = o.optString("content", ""),
                                modelUsed = o.optString("modelUsed", "Sham AI"),
                                attachmentSummary = o.optString("attachmentSummary").takeIf { it.isNotBlank() },
                                sourcesText = o.optString("sourcesText").takeIf { it.isNotBlank() },
                                createdAt = o.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                        messagesRestored++
                    }
                }
            }
            root.optJSONArray("notes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertNote(
                        NoteEntity(
                            id = o.getString("id"),
                            title = o.optString("title", ""),
                            body = o.optString("body", ""),
                            category = o.optString("category", "عام"),
                            syncedToCloud = false,
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    notesRestored++
                }
            }
            root.optJSONArray("reminders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertReminder(
                        ReminderEntity(
                            id = o.getString("id"),
                            title = o.optString("title", ""),
                            triggerAtMillis = o.optLong("triggerAtMillis", System.currentTimeMillis()),
                            alarmEnabled = o.optBoolean("alarmEnabled", true),
                            completed = o.optBoolean("completed", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    remindersRestored++
                }
            }
            root.optJSONArray("expenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertExpense(
                        ExpenseEntity(
                            id = o.getString("id"),
                            title = o.optString("title", ""),
                            amount = o.optDouble("amount", 0.0),
                            currency = o.optString("currency", "ل.س"),
                            category = o.optString("category", "شخصي"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    expensesRestored++
                }
            }
            root.optJSONArray("clipboard")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertClipboard(
                        ClipboardEntryEntity(
                            id = o.getString("id"),
                            content = o.optString("content", ""),
                            pinned = o.optBoolean("pinned", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertBookmark(
                        BrowserBookmarkEntity(
                            id = o.getString("id"),
                            title = o.optString("title", ""),
                            url = o.optString("url", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    bookmarksRestored++
                }
            }
        }

        BackupRestoreSummary(
            conversationsRestored = conversationsRestored,
            messagesRestored = messagesRestored,
            notesRestored = notesRestored,
            remindersRestored = remindersRestored,
            expensesRestored = expensesRestored,
            bookmarksRestored = bookmarksRestored,
            codingProjectsRestored = codingProjectDirsSeen.size,
            videoFilesRestored = videoFilesRestored,
            effectFilesRestored = effectFilesRestored,
            settingsRestored = settingsRestored
        )
    }

    private fun isSafeNonSecretBackupFile(relativePath: String, byteSize: Long): Boolean {
        if (byteSize > 4L * 1024L * 1024L) return false
        return !isSecretFileName(relativePath)
    }

    private fun isSecretFileName(path: String): Boolean {
        val lower = path.lowercase()
        val name = lower.substringAfterLast('/')
        return name == ".env" ||
            name.startsWith(".env.") ||
            name == "project_secrets.json" ||
            name == "external_providers.json" ||
            lower.endsWith(".jks") ||
            lower.endsWith(".keystore")
    }

    private fun sanitizeZipPath(raw: String): String? {
        val norm = raw.trim().replace('\\', '/').trimStart('/')
        if (norm.isEmpty() || norm.contains('\u0000')) return null
        val segments = norm.split('/').filter { it.isNotBlank() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." }) return null
        return segments.joinToString("/")
    }

    private fun resolveSafeChild(root: File, relativePath: String): File {
        val rootCanon = root.canonicalFile
        val candidate = File(rootCanon, relativePath).canonicalFile
        val prefix = rootCanon.path.trimEnd(File.separatorChar) + File.separatorChar
        require(candidate.path.startsWith(prefix)) { "مسار غير آمن خارج مجلد التطبيق: $relativePath" }
        return candidate
    }

    private fun writeZipTextEntry(zip: ZipOutputStream, entryName: String, content: String): Long {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
        return bytes.size.toLong()
    }

    private fun writeZipFileEntry(zip: ZipOutputStream, entryName: String, file: File): Long {
        val bytes = file.readBytes()
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
        return bytes.size.toLong()
    }

    private fun ZipInputStream.readBytesCapped(maxEntryBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxEntryBytes) {
                error("يحتوي الأرشيف على ملف أكبر من الحد المسموح.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
