package com.example.coding

import android.content.Context
import android.net.Uri
import com.example.data.local.NoteEntity
import com.example.utils.DocumentProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipInputStream

class CodingStudioRepository(
    context: Context,
    val secretVault: StudioSecretVault = StudioSecretVault()
) {
    private val appContext = context.applicationContext
    private val studioRoot = File(appContext.filesDir, "coding_studio").apply { mkdirs() }
    private val projectsDir = File(studioRoot, "projects").apply { mkdirs() }
    private val providersFile = File(studioRoot, "external_providers.json")
    private val secretsFile = File(studioRoot, "project_secrets.json")

    fun sanitizeRelativePath(rawPath: String): String {
        val normalized = rawPath.trim()
            .replace('\\', '/')
            .trimStart('/')
        require(normalized.isNotEmpty()) { "مسار الملف فارغ." }
        require(!normalized.contains('\u0000')) { "مسار الملف غير صالح." }
        val segments = normalized.split('/').filter { it.isNotBlank() && it != "." }
        require(segments.isNotEmpty() && segments.none { it == ".." }) { "مسار غير آمن خارج مساحة المشروع: $rawPath" }
        return segments.joinToString("/")
    }

    suspend fun listProjects(): List<StudioProject> = withContext(Dispatchers.IO) {
        val dirs = projectsDir.listFiles { f -> f.isDirectory }?.toList().orEmpty()
        dirs.mapNotNull { dir -> runCatching { readProjectDir(dir) }.getOrNull() }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun getProject(projectId: String): StudioProject? = withContext(Dispatchers.IO) {
        val dir = File(projectsDir, safeId(projectId))
        if (!dir.exists()) return@withContext null
        runCatching { readProjectDir(dir) }.getOrNull()
    }

    suspend fun createProject(
        name: String,
        type: StudioProjectType,
        description: String = "",
        customApkConfig: StudioApkBuildConfig? = null
    ): StudioProject = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val cleanName = name.trim().ifBlank { "مشروع ${type.arabicLabel}" }
        val apkCfg = (customApkConfig ?: StudioApkBuildConfig(
            appName = cleanName,
            applicationId = generateSafeApplicationId(cleanName)
        )).copy(appName = cleanName)

        val starterFiles = StudioProjectTemplates.createStarterFiles(type, cleanName, apkCfg)
        val project = StudioProject(
            id = id,
            name = cleanName,
            description = description.ifBlank { type.subtitle },
            type = type,
            files = starterFiles,
            chatHistory = listOf(
                StudioChatTurn(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = "تم إنشاء مشروع «$cleanName» (${type.arabicLabel}) مع ${starterFiles.size} ملفات جاهزة. اطلب أي تعديل أو ميزة جديدة وسأنفذها مباشرة على ملفات المشروع.",
                    assistantLabel = "Sham AI",
                    createdAt = now
                )
            ),
            revisions = listOf(
                StudioRevision(
                    id = UUID.randomUUID().toString(),
                    label = "النسخة الأولية",
                    summary = "تهيئة بنية المشروع الأساسية (${starterFiles.size} ملفات)",
                    createdAt = now,
                    filesSnapshot = starterFiles.associate { it.path to it.content }
                )
            ),
            apkConfig = apkCfg,
            createdAt = now,
            updatedAt = now
        )
        writeProject(project)
        project
    }

    suspend fun importLegacyNoteIfMissing(note: NoteEntity): StudioProject? = withContext(Dispatchers.IO) {
        val existing = listProjects().firstOrNull { it.id == "legacy_${note.id}" }
        if (existing != null) return@withContext existing

        val firstLine = note.body.lineSequence().firstOrNull().orEmpty()
        val parsedLang = firstLine.substringAfter("[", "").substringBefore("|").trim()
        val parsedFile = firstLine.substringAfter("| ", "").substringBefore("]").trim()
            .ifBlank { "Main.kt" }
        val codeBody = note.body.substringAfter("\n", note.body)
        val inferredType = when {
            parsedFile.endsWith(".html", true) || parsedLang.contains("HTML", true) -> StudioProjectType.WEBSITE
            parsedFile.endsWith(".kt", true) || parsedLang.contains("Compose", true) -> StudioProjectType.ANDROID_APP
            else -> StudioProjectType.UTILITY
        }
        val project = StudioProject(
            id = "legacy_${note.id}",
            name = note.title.ifBlank { "مشروع مستورد" },
            description = "تم استيراده من مشاريع المختبر السابقة ($parsedLang)",
            type = inferredType,
            files = listOf(StudioFile(sanitizeRelativePath(parsedFile), codeBody, note.updatedAt, false)),
            chatHistory = emptyList(),
            revisions = listOf(
                StudioRevision(
                    id = UUID.randomUUID().toString(),
                    label = "النسخة المستوردة",
                    summary = "استيراد تلقائي للملف $parsedFile",
                    createdAt = note.updatedAt,
                    filesSnapshot = mapOf(sanitizeRelativePath(parsedFile) to codeBody)
                )
            ),
            apkConfig = StudioApkBuildConfig(
                appName = note.title.ifBlank { "ShamApp" },
                applicationId = generateSafeApplicationId(note.title)
            ),
            createdAt = note.updatedAt,
            updatedAt = note.updatedAt
        )
        writeProject(project)
        project
    }

    suspend fun saveProject(project: StudioProject): StudioProject = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        writeProject(updated)
        updated
    }

    suspend fun renameProject(projectId: String, newName: String): StudioProject? = withContext(Dispatchers.IO) {
        val proj = getProject(projectId) ?: return@withContext null
        val clean = newName.trim().ifBlank { return@withContext proj }
        saveProject(proj.copy(name = clean, apkConfig = proj.apkConfig.copy(appName = clean)))
    }

    suspend fun duplicateProject(projectId: String): StudioProject? = withContext(Dispatchers.IO) {
        val src = getProject(projectId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copyId = UUID.randomUUID().toString()
        val copyName = "${src.name} (نسخة)"
        val copy = src.copy(
            id = copyId,
            name = copyName,
            apkConfig = src.apkConfig.copy(appName = copyName),
            createdAt = now,
            updatedAt = now
        )
        writeProject(copy)
        copy
    }

    suspend fun deleteProject(projectId: String): Boolean = withContext(Dispatchers.IO) {
        val dir = File(projectsDir, safeId(projectId))
        removeProjectSecrets(projectId)
        dir.deleteRecursively()
    }

    suspend fun upsertFile(
        projectId: String,
        rawPath: String,
        content: String,
        modifiedByAi: Boolean
    ): StudioProject? = withContext(Dispatchers.IO) {
        val proj = getProject(projectId) ?: return@withContext null
        val safePath = sanitizeRelativePath(rawPath)
        val now = System.currentTimeMillis()
        val newList = proj.files.toMutableList()
        val idx = newList.indexOfFirst { it.path == safePath }
        val fileObj = StudioFile(safePath, content, now, modifiedByAi)
        if (idx >= 0) newList[idx] = fileObj else newList.add(fileObj)
        saveProject(proj.copy(files = newList))
    }

    suspend fun deleteFile(projectId: String, rawPath: String): StudioProject? = withContext(Dispatchers.IO) {
        val proj = getProject(projectId) ?: return@withContext null
        val safePath = sanitizeRelativePath(rawPath)
        val dir = File(projectsDir, safeId(projectId))
        val wsFile = File(File(dir, "workspace"), safePath)
        if (wsFile.exists()) wsFile.delete()
        val updated = proj.copy(files = proj.files.filterNot { it.path == safePath })
        saveProject(updated)
    }

    suspend fun applyOperationsWithSnapshot(
        projectId: String,
        operations: List<StudioFileOp>,
        revisionLabel: String,
        revisionSummary: String
    ): StudioProject? = withContext(Dispatchers.IO) {
        val proj = getProject(projectId) ?: return@withContext null
        if (operations.isEmpty()) return@withContext proj

        val snapshotBefore = StudioRevision(
            id = UUID.randomUUID().toString(),
            label = revisionLabel,
            summary = revisionSummary,
            createdAt = System.currentTimeMillis(),
            filesSnapshot = proj.files.associate { it.path to it.content }
        )

        val fileMap = proj.files.associateBy { it.path }.toMutableMap()
        val now = System.currentTimeMillis()
        operations.forEach { op ->
            val path = sanitizeRelativePath(op.path)
            when (op.action) {
                StudioFileOpAction.UPSERT -> {
                    fileMap[path] = StudioFile(path, op.content, now, modifiedByAi = true)
                }
                StudioFileOpAction.DELETE -> {
                    fileMap.remove(path)
                }
            }
        }
        val updatedRevisions = (listOf(snapshotBefore) + proj.revisions).take(25)
        saveProject(proj.copy(files = fileMap.values.sortedBy { it.path }, revisions = updatedRevisions))
    }

    suspend fun restoreRevision(projectId: String, revisionId: String): StudioProject? = withContext(Dispatchers.IO) {
        val proj = getProject(projectId) ?: return@withContext null
        val rev = proj.revisions.firstOrNull { it.id == revisionId } ?: return@withContext proj
        val backupCurrent = StudioRevision(
            id = UUID.randomUUID().toString(),
            label = "نسخة تلقائية قبل الاستعادة",
            summary = "تم الحفظ تلقائياً قبل العودة إلى: ${rev.label}",
            createdAt = System.currentTimeMillis(),
            filesSnapshot = proj.files.associate { it.path to it.content }
        )
        val now = System.currentTimeMillis()
        val restoredFiles = rev.filesSnapshot.entries.sortedBy { it.key }.map { (p, body) ->
            StudioFile(sanitizeRelativePath(p), body, now, modifiedByAi = false)
        }
        val revisions = (listOf(backupCurrent) + proj.revisions).take(25)
        saveProject(proj.copy(files = restoredFiles, revisions = revisions))
    }

    fun evaluateRequiresApproval(project: StudioProject, ops: List<StudioFileOp>, modelRequestedApproval: Boolean): Pair<Boolean, String> {
        if (ops.isEmpty()) return false to ""
        val deletes = ops.filter { it.action == StudioFileOpAction.DELETE }
        if (deletes.isNotEmpty()) {
            return true to "سيتم حذف ${deletes.size} ملفات (${deletes.joinToString { it.path }})."
        }
        val sensitiveConfigs = ops.filter {
            it.path.endsWith("AndroidManifest.xml", true) ||
                it.path.endsWith("build.gradle.kts", true) ||
                it.path.endsWith("build.gradle", true)
        }
        val existingMap = project.files.associateBy { it.path }
        val existingOverwritten = ops.count { existingMap.containsKey(it.path) }
        val largeDiff = ops.any { op ->
            val oldLen = existingMap[op.path]?.content?.length ?: 0
            oldLen > 200 && kotlin.math.abs(op.content.length - oldLen) > (oldLen * 0.65)
        }
        return when {
            sensitiveConfigs.isNotEmpty() && existingOverwritten > 0 ->
                true to "تعديل ملفات إعدادات حساسة (${sensitiveConfigs.joinToString { it.path }})."
            existingOverwritten >= 3 ->
                true to "سيتم تعديل $existingOverwritten ملفات قائمة دفعة واحدة."
            largeDiff ->
                true to "تغيير كبير على محتوى ملف موجود."
            modelRequestedApproval ->
                true to "المساعد يقترح مراجعة هذه التغييرات قبل تطبيقها."
            else -> false to ""
        }
    }

    suspend fun exportProjectZip(project: StudioProject): Result<File> {
        // Never include secrets or token metadata inside exported ZIP
        val cleanMap = project.files
            .filterNot { it.path.contains(".env", ignoreCase = true) && it.path.endsWith(".env") }
            .associate { it.path to it.content }
        return DocumentProcessor.exportCodeProjectZip(appContext, project.name, cleanMap)
    }

    suspend fun importProjectFromZipUri(
        uri: Uri,
        suggestedName: String = "مشروع مستورد"
    ): Result<StudioProject> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = appContext.contentResolver.openInputStream(uri)
                ?: error("تعذر فتح ملف ZIP المختار.")
            stream.use { importProjectFromZipStream(it, suggestedName) }
        }
    }

    suspend fun importProjectFromZipStream(
        inputStream: InputStream,
        suggestedName: String = "مشروع مستورد"
    ): StudioProject = withContext(Dispatchers.IO) {
        val rawEntries = linkedMapOf<String, String>()
        val binaryExtensions = setOf(
            "png", "jpg", "jpeg", "webp", "gif", "ico", "jar", "aar", "class",
            "dex", "so", "apk", "aab", "keystore", "jks", "ttf", "otf", "woff", "woff2", "mp4", "mp3", "wav"
        )
        var totalChars = 0
        val maxFiles = 150
        val maxTotalChars = 3_000_000

        ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && rawEntries.size < maxFiles) {
                if (!entry.isDirectory) {
                    val safe = runCatching { sanitizeRelativePath(entry.name) }.getOrNull()
                    if (safe != null) {
                        val fileName = safe.substringAfterLast('/')
                        val ext = fileName.substringAfterLast('.', "").lowercase()
                        val isSecret = fileName.equals(".env", ignoreCase = true) ||
                            fileName.startsWith(".env.", ignoreCase = true) ||
                            safe.contains("/.git/") ||
                            safe.startsWith(".git/") ||
                            safe.contains("node_modules/") ||
                            safe.startsWith("build/")
                        if (!isSecret && ext !in binaryExtensions) {
                            val buf = ByteArray(8192)
                            val baos = ByteArrayOutputStream()
                            var fileBytes = 0
                            while (true) {
                                val r = zip.read(buf)
                                if (r <= 0) break
                                fileBytes += r
                                if (fileBytes > 256 * 1024) break
                                baos.write(buf, 0, r)
                            }
                            if (fileBytes <= 256 * 1024) {
                                val text = baos.toByteArray().toString(StandardCharsets.UTF_8)
                                if (!text.contains('\u0000') && totalChars + text.length <= maxTotalChars) {
                                    rawEntries[safe] = text
                                    totalChars += text.length
                                }
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        require(rawEntries.isNotEmpty()) { "ملف ZIP فارغ أو لا يحتوي على ملفات برمجية نصية صالحة." }

        // Strip common single top-level directory wrapper if all files share it
        val firstSegments = rawEntries.keys.map { it.substringBefore('/', "") }.distinct()
        val hasSingleRoot = firstSegments.size == 1 && firstSegments.first().isNotBlank() && rawEntries.keys.all { '/' in it }
        val normalizedMap = if (hasSingleRoot) {
            val prefix = "${firstSegments.first()}/"
            rawEntries.entries.associate { (k, v) -> k.removePrefix(prefix) to v }
        } else {
            rawEntries
        }

        val now = System.currentTimeMillis()
        val cleanName = suggestedName.trim().removeSuffix(".zip").ifBlank { "مشروع مستورد" }
        val inferredType = when {
            normalizedMap.keys.any { it.equals("AndroidManifest.xml", true) || it.endsWith("build.gradle.kts", true) || it.endsWith("build.gradle", true) } ->
                StudioProjectType.ANDROID_APP
            normalizedMap.keys.any { it.endsWith(".html", true) } ->
                StudioProjectType.WEB_APP
            else ->
                StudioProjectType.UTILITY
        }
        val studioFiles = normalizedMap.entries.sortedBy { it.key }.map { (path, content) ->
            StudioFile(sanitizeRelativePath(path), content, now, modifiedByAi = false)
        }
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            description = "تم الاستيراد من أرشيف ZIP (${studioFiles.size} ملفاً)",
            type = inferredType,
            files = studioFiles,
            chatHistory = listOf(
                StudioChatTurn(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = "تم استيراد مشروع «$cleanName» بنجاح (${studioFiles.size} ملفات نصية). يمكنك الآن تعديل الأكواد أو طلب تحسينها بالذكاء الاصطناعي.",
                    assistantLabel = "Sham AI",
                    createdAt = now
                )
            ),
            revisions = listOf(
                StudioRevision(
                    id = UUID.randomUUID().toString(),
                    label = "استيراد ZIP الأولي",
                    summary = "استيراد ${studioFiles.size} ملفاً من أرشيف ZIP",
                    createdAt = now,
                    filesSnapshot = studioFiles.associate { it.path to it.content }
                )
            ),
            apkConfig = StudioApkBuildConfig(
                appName = cleanName,
                applicationId = generateSafeApplicationId(cleanName)
            ),
            createdAt = now,
            updatedAt = now
        )
        writeProject(project)
        project
    }

    // --- External AI Connections (Secrets encrypted via KeystoreCrypto) ---
    suspend fun listExternalConnections(): List<ExternalAiConnection> = withContext(Dispatchers.IO) {
        if (!providersFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(providersFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val rawProvider = o.optString("providerType").lowercase()
                    val baseUrl = o.optString("baseUrl", "")
                    if (rawProvider == "openai" || baseUrl.contains("api.openai.com", true) || baseUrl.contains("chatgpt.com", true)) {
                        continue
                    }
                    val type = ExternalAiProviderType.fromKey(rawProvider)
                    val modelsArr = o.optJSONArray("availableModels")
                    val models = buildList {
                        if (modelsArr != null) {
                            for (m in 0 until modelsArr.length()) add(modelsArr.getString(m))
                        }
                    }.ifEmpty { listOf(type.defaultModel) }
                    add(
                        ExternalAiConnection(
                            id = o.getString("id"),
                            providerType = type,
                            displayName = o.optString("displayName", type.arabicTitle),
                            baseUrl = baseUrl.ifBlank { type.defaultBaseUrl },
                            encryptedApiKey = o.optString("encryptedApiKey", ""),
                            availableModels = models,
                            selectedModel = o.optString("selectedModel", models.first()),
                            status = runCatching { ExternalConnectionStatus.valueOf(o.optString("status", "UNTESTED")) }
                                .getOrDefault(ExternalConnectionStatus.UNTESTED),
                            lastStatusDetail = o.optString("lastStatusDetail", ""),
                            lastCheckedAt = o.optLong("lastCheckedAt", 0L),
                            consentToSendProjectFiles = o.optBoolean("consentToSendProjectFiles", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveExternalConnection(connection: ExternalAiConnection, rawApiKeyIfChanged: String?): Result<ExternalAiConnection> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(!connection.baseUrl.contains("api.openai.com", true) && !connection.baseUrl.contains("chatgpt.com", true)) {
                    "تم إلغاء ربط ChatGPT و OpenAI من Sham AI."
                }
                val isLocal = connection.baseUrl.startsWith("http://127.0.0.1") || connection.baseUrl.startsWith("http://localhost")
                val encryptedKey = if (!rawApiKeyIfChanged.isNullOrBlank()) {
                    secretVault.encryptSecret(rawApiKeyIfChanged).getOrThrow()
                } else if (isLocal) {
                    connection.encryptedApiKey
                } else {
                    require(connection.encryptedApiKey.isNotBlank()) { "مفتاح API مطلوب." }
                    connection.encryptedApiKey
                }
                val finalConn = connection.copy(encryptedApiKey = encryptedKey)
                val existing = listExternalConnections().toMutableList()
                val idx = existing.indexOfFirst { it.id == finalConn.id }
                if (idx >= 0) existing[idx] = finalConn else existing.add(0, finalConn)
                writeExternalConnections(existing)
                finalConn
            }
        }

    suspend fun deleteExternalConnection(connectionId: String) = withContext(Dispatchers.IO) {
        val remaining = listExternalConnections().filterNot { it.id == connectionId }
        writeExternalConnections(remaining)
    }

    private fun writeExternalConnections(list: List<ExternalAiConnection>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("providerType", c.providerType.key)
                put("displayName", c.displayName)
                put("baseUrl", c.baseUrl)
                put("encryptedApiKey", c.encryptedApiKey)
                put("availableModels", JSONArray(c.availableModels))
                put("selectedModel", c.selectedModel)
                put("status", c.status.name)
                put("lastStatusDetail", c.lastStatusDetail)
                put("lastCheckedAt", c.lastCheckedAt)
                put("consentToSendProjectFiles", c.consentToSendProjectFiles)
            })
        }
        providersFile.writeText(arr.toString(2), StandardCharsets.UTF_8)
    }

    private fun writeProject(project: StudioProject) {
        val dir = File(projectsDir, safeId(project.id)).apply { mkdirs() }
        val ws = File(dir, "workspace").apply { mkdirs() }

        // Keep workspace files synced with exact relative paths
        val currentRelPaths = project.files.map { sanitizeRelativePath(it.path) }.toSet()
        ws.walkBottomUp().forEach { existing ->
            if (existing.isFile) {
                val rel = existing.relativeTo(ws).invariantSeparatorsPath
                if (rel !in currentRelPaths) existing.delete()
            }
        }
        project.files.forEach { sf ->
            val rel = sanitizeRelativePath(sf.path)
            val target = File(ws, rel)
            target.parentFile?.mkdirs()
            target.writeText(sf.content, StandardCharsets.UTF_8)
        }

        // Save secrets strictly in separate encrypted vault map, never inside project.json workspace
        saveProjectSecrets(project.id, project.apkConfig.encryptedBackendToken, project.apkConfig.encryptedSigningPassword)

        val meta = JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("description", project.description)
            put("type", project.type.key)
            put("createdAt", project.createdAt)
            put("updatedAt", project.updatedAt)
            put("fileMeta", JSONArray().apply {
                project.files.forEach { f ->
                    put(JSONObject().apply {
                        put("path", f.path)
                        put("lastModifiedAt", f.lastModifiedAt)
                        put("modifiedByAi", f.modifiedByAi)
                    })
                }
            })
            put("chatHistory", JSONArray().apply {
                project.chatHistory.takeLast(80).forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("role", t.role)
                        put("text", t.text)
                        put("assistantLabel", t.assistantLabel)
                        put("modifiedPaths", JSONArray(t.modifiedPaths))
                        t.attachmentSummary?.let { put("attachmentSummary", it) }
                        put("isError", t.isError)
                        put("createdAt", t.createdAt)
                    })
                }
            })
            put("revisions", JSONArray().apply {
                project.revisions.take(25).forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("label", r.label)
                        put("summary", r.summary)
                        put("createdAt", r.createdAt)
                        put("filesSnapshot", JSONObject(r.filesSnapshot))
                    })
                }
            })
            put("apkConfig", JSONObject().apply {
                val c = project.apkConfig
                put("appName", c.appName)
                put("applicationId", c.applicationId)
                put("versionName", c.versionName)
                put("versionCode", c.versionCode)
                put("targetSdk", c.targetSdk)
                put("minSdk", c.minSdk)
                put("iconPreset", c.iconPreset)
                put("signingMode", c.signingMode.key)
                put("keystoreAlias", c.keystoreAlias)
                put("backendMode", c.backendMode.key)
                put("cloudBuildBaseUrl", c.cloudBuildBaseUrl)
                put("githubRepoSlug", c.githubRepoSlug)
                put("githubBranch", c.githubBranch)
                put("githubWorkflowFile", c.githubWorkflowFile)
            })
        }
        File(dir, "project.json").writeText(meta.toString(2), StandardCharsets.UTF_8)
    }

    private fun readProjectDir(dir: File): StudioProject {
        val metaFile = File(dir, "project.json")
        val meta = JSONObject(metaFile.readText(StandardCharsets.UTF_8))
        val ws = File(dir, "workspace")
        val metaMap = mutableMapOf<String, Pair<Long, Boolean>>()
        val fileMetaArr = meta.optJSONArray("fileMeta")
        if (fileMetaArr != null) {
            for (i in 0 until fileMetaArr.length()) {
                val fm = fileMetaArr.getJSONObject(i)
                metaMap[fm.getString("path")] = fm.optLong("lastModifiedAt", System.currentTimeMillis()) to fm.optBoolean("modifiedByAi", false)
            }
        }
        val files = if (ws.exists()) {
            ws.walkTopDown().filter { it.isFile }.map { file ->
                val rel = file.relativeTo(ws).invariantSeparatorsPath
                val (ts, aiMod) = metaMap[rel] ?: (file.lastModified() to false)
                StudioFile(rel, file.readText(StandardCharsets.UTF_8), ts, aiMod)
            }.sortedBy { it.path }.toList()
        } else emptyList()

        val chatArr = meta.optJSONArray("chatHistory")
        val chats = buildList {
            if (chatArr != null) {
                for (i in 0 until chatArr.length()) {
                    val o = chatArr.getJSONObject(i)
                    val pathsArr = o.optJSONArray("modifiedPaths")
                    val paths = buildList {
                        if (pathsArr != null) for (p in 0 until pathsArr.length()) add(pathsArr.getString(p))
                    }
                    add(
                        StudioChatTurn(
                            id = o.getString("id"),
                            role = o.getString("role"),
                            text = o.getString("text"),
                            assistantLabel = o.optString("assistantLabel", "Sham AI"),
                            modifiedPaths = paths,
                            attachmentSummary = o.optString("attachmentSummary").takeIf { it.isNotBlank() },
                            isError = o.optBoolean("isError", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

        val revArr = meta.optJSONArray("revisions")
        val revisions = buildList {
            if (revArr != null) {
                for (i in 0 until revArr.length()) {
                    val o = revArr.getJSONObject(i)
                    val snapObj = o.optJSONObject("filesSnapshot") ?: JSONObject()
                    val map = mutableMapOf<String, String>()
                    snapObj.keys().forEach { k -> map[k] = snapObj.getString(k) }
                    add(
                        StudioRevision(
                            id = o.getString("id"),
                            label = o.optString("label", "نسخة"),
                            summary = o.optString("summary", ""),
                            createdAt = o.optLong("createdAt", 0L),
                            filesSnapshot = map
                        )
                    )
                }
            }
        }

        val projId = meta.getString("id")
        val (encToken, encSignPass) = readProjectSecrets(projId)
        val apkObj = meta.optJSONObject("apkConfig")
        val apkCfg = if (apkObj != null) {
            StudioApkBuildConfig(
                appName = apkObj.optString("appName", meta.getString("name")),
                applicationId = apkObj.optString("applicationId", "com.sham.generated.app"),
                versionName = apkObj.optString("versionName", "1.0.0"),
                versionCode = apkObj.optInt("versionCode", 1),
                targetSdk = apkObj.optInt("targetSdk", 35),
                minSdk = apkObj.optInt("minSdk", 24),
                iconPreset = apkObj.optString("iconPreset", "emerald_studio"),
                signingMode = ApkSigningMode.fromKey(apkObj.optString("signingMode")),
                keystoreAlias = apkObj.optString("keystoreAlias", "upload"),
                encryptedSigningPassword = encSignPass,
                backendMode = ApkBuildBackendMode.fromKey(apkObj.optString("backendMode")),
                cloudBuildBaseUrl = apkObj.optString("cloudBuildBaseUrl", ""),
                githubRepoSlug = apkObj.optString("githubRepoSlug", ""),
                githubBranch = apkObj.optString("githubBranch", "main"),
                githubWorkflowFile = apkObj.optString("githubWorkflowFile", "build-apk.yml"),
                encryptedBackendToken = encToken
            )
        } else StudioApkBuildConfig(appName = meta.getString("name"))

        return StudioProject(
            id = projId,
            name = meta.getString("name"),
            description = meta.optString("description", ""),
            type = StudioProjectType.fromKey(meta.optString("type")),
            files = files,
            chatHistory = chats,
            revisions = revisions,
            apkConfig = apkCfg,
            createdAt = meta.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = meta.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun saveProjectSecrets(projectId: String, encryptedToken: String, encryptedSigningPass: String) {
        val root = loadSecretsRoot()
        root.put(projectId, JSONObject().apply {
            put("token", encryptedToken)
            put("signingPass", encryptedSigningPass)
        })
        secretsFile.writeText(root.toString(), StandardCharsets.UTF_8)
    }

    private fun readProjectSecrets(projectId: String): Pair<String, String> {
        val root = loadSecretsRoot()
        val o = root.optJSONObject(projectId) ?: return "" to ""
        return o.optString("token", "") to o.optString("signingPass", "")
    }

    private fun removeProjectSecrets(projectId: String) {
        val root = loadSecretsRoot()
        root.remove(projectId)
        secretsFile.writeText(root.toString(), StandardCharsets.UTF_8)
    }

    private fun loadSecretsRoot(): JSONObject = runCatching {
        if (secretsFile.exists()) JSONObject(secretsFile.readText(StandardCharsets.UTF_8)) else JSONObject()
    }.getOrDefault(JSONObject())

    private fun safeId(id: String): String = id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    private fun generateSafeApplicationId(name: String): String {
        val slug = name.lowercase().replace(Regex("[^a-z0-9]"), "").take(14).ifBlank { "studioapp" }
        return "com.sham.$slug"
    }
}
