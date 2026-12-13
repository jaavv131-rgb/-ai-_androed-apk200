package com.example.coding

import android.content.Context
import android.util.Base64
import com.example.utils.DocumentProcessor
import com.example.utils.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class AndroidValidationReport(
    val errors: List<String>,
    val warnings: List<String>,
    val composablesFound: List<String>,
    val activitiesFound: List<String>,
    val permissionsDeclared: List<String>,
    val hasGradleConfig: Boolean,
    val hasGithubWorkflow: Boolean
) {
    val isReadyForBuild: Boolean get() = errors.isEmpty()
}

class CloudApkBuildClient(
    private val context: Context,
    private val secretVault: StudioSecretVault,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
    private val allowLoopbackForTesting: Boolean = false
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    fun validateAndroidProject(project: StudioProject): AndroidValidationReport {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val cfg = project.apkConfig

        if (cfg.appName.isBlank()) errors.add("اسم التطبيق مطلوب في إعدادات البناء.")
        if (!packageRegex.matches(cfg.applicationId.trim())) {
            errors.add("معرّف الحزمة (${cfg.applicationId}) غير صالح؛ يجب أن يكون مثل com.example.myapp.")
        }
        if (cfg.versionCode < 1) errors.add("رقم الإصدار Version Code يجب أن يكون 1 أو أكبر.")
        if (cfg.targetSdk !in 24..36) warnings.add("يُنصح بأن يكون Target SDK بين 34 و 36.")
        if (cfg.minSdk > cfg.targetSdk) errors.add("Min SDK لا يمكن أن يكون أكبر من Target SDK.")
        if (cfg.signingMode == ApkSigningMode.CUSTOM_KEYSTORE) {
            if (cfg.keystoreAlias.isBlank()) errors.add("اسم Keystore Alias مطلوب للتوقيع المخصص.")
            val pass = secretVault.decryptSecret(cfg.encryptedSigningPassword).getOrDefault("")
            if (pass.isBlank()) errors.add("كلمة مرور التوقيع المخصص مطلوبة.")
        }

        val manifestFile = project.files.firstOrNull { it.path.endsWith("AndroidManifest.xml", true) }
        val gradleFiles = project.files.filter {
            it.path.endsWith("build.gradle.kts", true) || it.path.endsWith("build.gradle", true)
        }
        val kotlinFiles = project.files.filter { it.path.endsWith(".kt", true) || it.path.endsWith(".java", true) }
        val hasWorkflow = project.files.any { it.path.endsWith(".yml", true) || it.path.endsWith(".yaml", true) }

        if (project.type != StudioProjectType.ANDROID_APP) {
            errors.add("المشروع الحالي من نوع «${project.type.arabicLabel}». يتطلب بناء APK مشروع تطبيق أندرويد (Kotlin / Gradle).")
        }
        if (manifestFile == null) {
            errors.add("ملف AndroidManifest.xml مفقود من مساحة المشروع.")
        } else {
            if (!manifestFile.content.contains("<manifest")) errors.add("ملف AndroidManifest.xml لا يحتوي على وسم <manifest>.")
            if (!manifestFile.content.contains("android.intent.action.MAIN")) {
                warnings.add("لم يُعثر على نشاط رئيسي LAUNCHER في AndroidManifest.xml.")
            }
        }
        if (gradleFiles.isEmpty()) errors.add("ملفات Gradle (build.gradle.kts) غير موجودة في المشروع.")
        if (kotlinFiles.isEmpty()) errors.add("لا توجد ملفات مصدر Kotlin أو Java في المشروع.")

        kotlinFiles.forEach { kf ->
            val openBraces = kf.content.count { it == '{' }
            val closeBraces = kf.content.count { it == '}' }
            if (openBraces != closeBraces) {
                errors.add("عدم تطابق الأقواس {} في ${kf.path} ($openBraces مقابل $closeBraces).")
            }
        }

        val composables = mutableListOf<String>()
        val activities = mutableListOf<String>()
        val compRegex = Regex("@Composable\\s+(?:private\\s+|internal\\s+)?fun\\s+([A-Za-z0-9_]+)")
        val actRegex = Regex("class\\s+([A-Za-z0-9_]+)\\s*:\\s*(?:ComponentActivity|AppCompatActivity|Activity)")
        kotlinFiles.forEach { kf ->
            compRegex.findAll(kf.content).forEach { composables.add(it.groupValues[1]) }
            actRegex.findAll(kf.content).forEach { activities.add(it.groupValues[1]) }
        }

        val permissions = mutableListOf<String>()
        manifestFile?.let { mf ->
            Regex("uses-permission[^>]*android:name=[\"']([^\"']+)[\"']").findAll(mf.content).forEach {
                permissions.add(it.groupValues[1].substringAfterLast('.'))
            }
        }
        if (!hasWorkflow) warnings.add("لا يوجد ملف GitHub Actions (.github/workflows/build-apk.yml) داخل المشروع بعد.")

        return AndroidValidationReport(
            errors = errors,
            warnings = warnings,
            composablesFound = composables.distinct(),
            activitiesFound = activities.distinct(),
            permissionsDeclared = permissions.distinct(),
            hasGradleConfig = gradleFiles.isNotEmpty(),
            hasGithubWorkflow = hasWorkflow
        )
    }

    fun startCloudApkBuild(project: StudioProject): Flow<ApkBuildState> = flow {
        val logs = mutableListOf<String>()
        fun log(line: String) {
            logs.add(line)
        }

        log("1) فحص ملفات AndroidManifest و Gradle والأكواد...")
        emit(
            ApkBuildState(
                stage = ApkBuildStage.VALIDATING,
                progressPercent = 12,
                statusMessage = "جارٍ التحقق من سلامة بنية المشروع قبل الإرسال…",
                logLines = logs.toList()
            )
        )

        val report = validateAndroidProject(project)
        if (!report.isReadyForBuild) {
            log("فشل الفحص المسبق: ${report.errors.joinToString(" | ")}")
            emit(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    progressPercent = 0,
                    statusMessage = report.errors.firstOrNull() ?: "المشروع غير جاهز للبناء.",
                    validationErrors = report.errors,
                    validationWarnings = report.warnings,
                    logLines = logs.toList()
                )
            )
            return@flow
        }

        val cfg = project.apkConfig
        val token = secretVault.decryptSecret(cfg.encryptedBackendToken).getOrDefault("")
        when (cfg.backendMode) {
            ApkBuildBackendMode.CLOUD_HTTP -> {
                val baseUrl = cfg.cloudBuildBaseUrl.trim().trimEnd('/')
                if (!isAllowedEndpoint(baseUrl)) {
                    log("خادم البناء السحابي غير مضبوط برابط HTTPS.")
                    emit(
                        ApkBuildState(
                            stage = ApkBuildStage.FAILED,
                            progressPercent = 0,
                            statusMessage = "أدخل رابط HTTPS لخادم البناء السحابي في إعدادات البناء. لا يمكن بناء ملف APK محلياً على الهاتف بدون مترجم Gradle سحابي.",
                            validationWarnings = report.warnings,
                            logLines = logs.toList()
                        )
                    )
                    return@flow
                }
                runHttpCloudBuild(project, cfg, baseUrl, token, report, logs, ::emit)
            }

            ApkBuildBackendMode.GITHUB_ACTIONS -> {
                val slug = cfg.githubRepoSlug.trim().trim('/')
                if (!slug.contains('/') || token.isBlank()) {
                    log("بيانات مستودع GitHub أو رمز الوصول غير مكتملة.")
                    emit(
                        ApkBuildState(
                            stage = ApkBuildStage.FAILED,
                            progressPercent = 0,
                            statusMessage = "للبناء عبر GitHub Actions، أدخل اسم المستودع (owner/repo) ورمز GitHub PAT (بصلاحيات contents و actions).",
                            validationWarnings = report.warnings,
                            logLines = logs.toList()
                        )
                    )
                    return@flow
                }
                runGithubActionsBuild(project, cfg, slug, token, report, logs, ::emit)
            }
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun runHttpCloudBuild(
        project: StudioProject,
        cfg: StudioApkBuildConfig,
        baseUrl: String,
        token: String,
        report: AndroidValidationReport,
        logs: MutableList<String>,
        emitState: suspend (ApkBuildState) -> Unit
    ) {
        logs.add("2) تحضير حزمة المشروع للرفع إلى $baseUrl ...")
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.UPLOADING,
                progressPercent = 28,
                statusMessage = "جارٍ تغليف الملفات وإرسال طلب البناء إلى الخادم السحابي…",
                validationWarnings = report.warnings,
                logLines = logs.toList()
            )
        )

        val zipFile = DocumentProcessor.exportCodeProjectZip(
            context = context,
            projectName = project.name,
            files = project.files.associate { it.path to it.content }
        ).getOrElse { err ->
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "تعذر تجهيز حزمة ZIP: ${err.localizedMessage}",
                    logLines = logs.toList()
                )
            )
            return
        }
        val zipB64 = Base64.encodeToString(zipFile.readBytes(), Base64.NO_WRAP)

        val requestPayload = JSONObject().apply {
            put("projectName", project.name)
            put("appName", cfg.appName)
            put("applicationId", cfg.applicationId)
            put("versionName", cfg.versionName)
            put("versionCode", cfg.versionCode)
            put("targetSdk", cfg.targetSdk)
            put("minSdk", cfg.minSdk)
            put("signingMode", cfg.signingMode.key)
            put("projectZipBase64", zipB64)
        }

        val buildReq = Request.Builder()
            .url("$baseUrl/builds")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .post(requestPayload.toString().toRequestBody(jsonMediaType))
            .build()

        val createResp = runCatching {
            httpClient.newCall(buildReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${body.take(180)}")
                JSONObject(body)
            }
        }.getOrElse { err ->
            logs.add("فشل إرسال الطلب للخادم: ${err.localizedMessage}")
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "تعذر الاتصال بخادم البناء: ${err.localizedMessage}",
                    validationWarnings = report.warnings,
                    logLines = logs.toList()
                )
            )
            return
        }

        val buildId = createResp.optString("buildId").ifBlank { createResp.optString("id") }
        var apkDownloadUrl = createResp.optString("apkUrl")
        var status = createResp.optString("status", "queued").lowercase()

        logs.add("3) تم استلام مهمة البناء: $buildId ($status)")
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.BUILDING,
                progressPercent = 48,
                statusMessage = "الخادم يترجم المشروع عبر Gradle…",
                remoteBuildId = buildId,
                validationWarnings = report.warnings,
                logLines = logs.toList()
            )
        )

        var attempts = 0
        while (apkDownloadUrl.isBlank() && status !in setOf("succeeded", "completed", "failed", "error") && attempts < 24) {
            currentCoroutineContext().ensureActive()
            delay(if (allowLoopbackForTesting) 150L else 4000L)
            attempts++
            val pollReq = Request.Builder()
                .url("$baseUrl/builds/$buildId")
                .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
                .get()
                .build()
            val pollJson = runCatching {
                httpClient.newCall(pollReq).execute().use { resp ->
                    val b = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    JSONObject(b)
                }
            }.getOrNull() ?: continue

            status = pollJson.optString("status", status).lowercase()
            apkDownloadUrl = pollJson.optString("apkUrl", apkDownloadUrl)
            val errMsg = pollJson.optString("error")
            val pct = (50 + attempts * 2).coerceAtMost(85)
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.BUILDING,
                    progressPercent = pct,
                    statusMessage = "حالة الخادم: $status…",
                    remoteBuildId = buildId,
                    logLines = logs.toList()
                )
            )
            if (status in setOf("failed", "error")) {
                logs.add("فشل البناء السحابي: $errMsg")
                emitState(
                    ApkBuildState(
                        stage = ApkBuildStage.FAILED,
                        statusMessage = errMsg.ifBlank { "فشلت الترجمة السحابية على الخادم." },
                        remoteBuildId = buildId,
                        logLines = logs.toList()
                    )
                )
                return
            }
        }

        if (apkDownloadUrl.isBlank()) {
            logs.add("لم يُرجع الخادم رابط تنزيل APK مكتمل.")
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "لم يكتمل البناء أو لم يُرجع الخادم رابط APK صالحاً.",
                    remoteBuildId = buildId,
                    logLines = logs.toList()
                )
            )
            return
        }

        downloadAndVerifyRealApk(apkDownloadUrl, token, project.name, buildId, "", logs, emitState)
    }

    private suspend fun runGithubActionsBuild(
        project: StudioProject,
        cfg: StudioApkBuildConfig,
        repoSlug: String,
        token: String,
        report: AndroidValidationReport,
        logs: MutableList<String>,
        emitState: suspend (ApkBuildState) -> Unit
    ) {
        val branch = cfg.githubBranch.trim().ifBlank { "main" }
        val workflow = cfg.githubWorkflowFile.trim().ifBlank { "build-apk.yml" }
        val apiBase = if (allowLoopbackForTesting && cfg.cloudBuildBaseUrl.startsWith("http://")) {
            cfg.cloudBuildBaseUrl.trimEnd('/')
        } else {
            "https://api.github.com"
        }

        logs.add("2) مزامنة ملفات المشروع مع المستودع $repoSlug ($branch)...")
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.UPLOADING,
                progressPercent = 25,
                statusMessage = "جارٍ رفع ملفات المشروع إلى GitHub قبل تشغيل البناء…",
                validationWarnings = report.warnings,
                logLines = logs.toList()
            )
        )

        val pushResult = pushFilesToGithubBranch(apiBase, repoSlug, branch, token, project)
        if (pushResult.isFailure) {
            val msg = pushResult.exceptionOrNull()?.localizedMessage.orEmpty()
            logs.add("فشل رفع الملفات إلى GitHub: $msg")
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "تعذر رفع الملفات إلى GitHub: $msg",
                    logLines = logs.toList()
                )
            )
            return
        }

        logs.add("3) تشغيل workflow_dispatch للملف $workflow ...")
        val dispatchPayload = JSONObject().apply {
            put("ref", branch)
            put("inputs", JSONObject().apply {
                put("buildType", if (cfg.signingMode == ApkSigningMode.CUSTOM_KEYSTORE) "release" else "debug")
            })
        }
        val dispatchReq = Request.Builder()
            .url("$apiBase/repos/$repoSlug/actions/workflows/$workflow/dispatches")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .post(dispatchPayload.toString().toRequestBody(jsonMediaType))
            .build()

        val dispatched = runCatching {
            httpClient.newCall(dispatchReq).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(180)}")
            }
        }
        if (dispatched.isFailure) {
            val msg = dispatched.exceptionOrNull()?.localizedMessage.orEmpty()
            logs.add("تعذر تشغيل GitHub Actions: $msg")
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "فشل تشغيل workflow على GitHub: $msg",
                    logLines = logs.toList()
                )
            )
            return
        }

        emitState(
            ApkBuildState(
                stage = ApkBuildStage.BUILDING,
                progressPercent = 50,
                statusMessage = "تم إرسال البناء إلى GitHub Actions؛ بانتظار إكمال الترجمة…",
                logLines = logs.toList()
            )
        )

        var runId = ""
        var runHtmlUrl = ""
        var conclusion = ""
        var status = "queued"
        var polls = 0
        while (polls < 30 && conclusion.isBlank()) {
            currentCoroutineContext().ensureActive()
            delay(if (allowLoopbackForTesting) 150L else 5000L)
            polls++
            val runsReq = Request.Builder()
                .url("$apiBase/repos/$repoSlug/actions/workflows/$workflow/runs?per_page=1")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()
            val runObj = runCatching {
                httpClient.newCall(runsReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("workflow_runs")
                    if (arr != null && arr.length() > 0) arr.getJSONObject(0) else null
                }
            }.getOrNull() ?: continue

            runId = runObj.optLong("id").toString()
            runHtmlUrl = runObj.optString("html_url")
            status = runObj.optString("status", "in_progress")
            conclusion = runObj.optString("conclusion", "").takeUnless { it == "null" }.orEmpty()
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.BUILDING,
                    progressPercent = (50 + polls).coerceAtMost(85),
                    statusMessage = "GitHub Actions: $status",
                    remoteBuildId = runId,
                    remoteBuildUrl = runHtmlUrl,
                    logLines = logs.toList()
                )
            )
        }

        if (conclusion != "success") {
            logs.add("نتيجة التشغيل: $conclusion ($runHtmlUrl)")
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "انتهى بناء GitHub Actions بحالة: ${conclusion.ifBlank { status }}",
                    remoteBuildId = runId,
                    remoteBuildUrl = runHtmlUrl,
                    logLines = logs.toList()
                )
            )
            return
        }

        val artifactsReq = Request.Builder()
            .url("$apiBase/repos/$repoSlug/actions/runs/$runId/artifacts")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()
        val archiveUrl = runCatching {
            httpClient.newCall(artifactsReq).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("artifacts")
                if (arr != null && arr.length() > 0) arr.getJSONObject(0).getString("archive_download_url")
                else error("لم ينتج Workflow أي حزمة APK في Artifacts.")
            }
        }.getOrElse { err ->
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = err.localizedMessage ?: "تعذر قراءة مخرجات البناء.",
                    remoteBuildId = runId,
                    remoteBuildUrl = runHtmlUrl,
                    logLines = logs.toList()
                )
            )
            return
        }

        downloadAndVerifyGithubArtifactZip(archiveUrl, token, project.name, runId, runHtmlUrl, logs, emitState)
    }

    private fun pushFilesToGithubBranch(
        apiBase: String,
        repoSlug: String,
        branch: String,
        token: String,
        project: StudioProject
    ): Result<Unit> = runCatching {
        val headers = { req: Request.Builder ->
            req.header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
        }
        val refJson = httpClient.newCall(
            headers(Request.Builder().url("$apiBase/repos/$repoSlug/git/ref/heads/$branch").get()).build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("فشل قراءة فرع $branch (HTTP ${resp.code})")
            JSONObject(resp.body?.string().orEmpty())
        }
        val baseCommitSha = refJson.getJSONObject("object").getString("sha")
        val commitJson = httpClient.newCall(
            headers(Request.Builder().url("$apiBase/repos/$repoSlug/git/commits/$baseCommitSha").get()).build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            JSONObject(resp.body?.string().orEmpty())
        }
        val baseTreeSha = commitJson.getJSONObject("tree").getString("sha")

        val treeArray = JSONArray()
        project.files.filterNot { it.path.endsWith(".env") }.forEach { f ->
            treeArray.put(JSONObject().apply {
                put("path", f.path)
                put("mode", "100644")
                put("type", "blob")
                put("content", f.content)
            })
        }
        val newTreeSha = httpClient.newCall(
            headers(
                Request.Builder().url("$apiBase/repos/$repoSlug/git/trees")
                    .post(JSONObject().apply {
                        put("base_tree", baseTreeSha)
                        put("tree", treeArray)
                    }.toString().toRequestBody(jsonMediaType))
            ).build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("فشل إنشاء شجرة الملفات (HTTP ${resp.code})")
            JSONObject(resp.body?.string().orEmpty()).getString("sha")
        }

        val newCommitSha = httpClient.newCall(
            headers(
                Request.Builder().url("$apiBase/repos/$repoSlug/git/commits")
                    .post(JSONObject().apply {
                        put("message", "Sham Studio sync: ${project.name}")
                        put("tree", newTreeSha)
                        put("parents", JSONArray().put(baseCommitSha))
                    }.toString().toRequestBody(jsonMediaType))
            ).build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("فشل حفظ Commit (HTTP ${resp.code})")
            JSONObject(resp.body?.string().orEmpty()).getString("sha")
        }

        httpClient.newCall(
            headers(
                Request.Builder().url("$apiBase/repos/$repoSlug/git/refs/heads/$branch")
                    .patch(JSONObject().apply { put("sha", newCommitSha) }.toString().toRequestBody(jsonMediaType))
            ).build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("فشل تحديث الفرع (HTTP ${resp.code})")
        }
    }

    private suspend fun downloadAndVerifyRealApk(
        apkUrl: String,
        token: String,
        projectName: String,
        buildId: String,
        remoteUrl: String,
        logs: MutableList<String>,
        emitState: suspend (ApkBuildState) -> Unit
    ) {
        if (!isAllowedEndpoint(apkUrl)) {
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "رابط APK المستلم ليس HTTPS آمناً.",
                    logLines = logs.toList()
                )
            )
            return
        }
        logs.add("4) تنزيل ملف APK من الخادم...")
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.DOWNLOADING,
                progressPercent = 90,
                statusMessage = "جارٍ تنزيل ملف APK والتحقق من سلامته…",
                remoteBuildId = buildId,
                remoteBuildUrl = remoteUrl,
                logLines = logs.toList()
            )
        )
        val req = Request.Builder().url(apkUrl)
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .get().build()

        val bytes = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.bytes() ?: error("الملف فارغ")
            }
        }.getOrElse { err ->
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "فشل تنزيل APK: ${err.localizedMessage}",
                    logLines = logs.toList()
                )
            )
            return
        }

        saveVerifiedApkBytes(bytes, projectName, buildId, remoteUrl, logs, emitState)
    }

    private suspend fun downloadAndVerifyGithubArtifactZip(
        artifactUrl: String,
        token: String,
        projectName: String,
        runId: String,
        runHtmlUrl: String,
        logs: MutableList<String>,
        emitState: suspend (ApkBuildState) -> Unit
    ) {
        logs.add("4) تنزيل Artifact واستخراج ملف APK...")
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.DOWNLOADING,
                progressPercent = 90,
                statusMessage = "جارٍ تنزيل حزمة APK من GitHub Actions…",
                remoteBuildId = runId,
                remoteBuildUrl = runHtmlUrl,
                logLines = logs.toList()
            )
        )

        val req = Request.Builder()
            .url(artifactUrl)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()

        val apkBytes = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val zipRaw = resp.body?.bytes() ?: error("Artifact فارغ")
                var found: ByteArray? = null
                ZipInputStream(ByteArrayInputStream(zipRaw)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                            found = zis.readBytes()
                            break
                        }
                        entry = zis.nextEntry
                    }
                }
                found ?: error("الحزمة المنزلة لا تحتوي على ملف .apk")
            }
        }.getOrElse { err ->
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = err.localizedMessage ?: "فشل استخراج APK.",
                    remoteBuildId = runId,
                    remoteBuildUrl = runHtmlUrl,
                    logLines = logs.toList()
                )
            )
            return
        }

        saveVerifiedApkBytes(apkBytes, projectName, runId, runHtmlUrl, logs, emitState)
    }

    private suspend fun saveVerifiedApkBytes(
        bytes: ByteArray,
        projectName: String,
        buildId: String,
        remoteUrl: String,
        logs: MutableList<String>,
        emitState: suspend (ApkBuildState) -> Unit
    ) {
        // Real APK archives are ZIP containers starting with PK\x03\x04
        val isZipHeader = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZipHeader) {
            emitState(
                ApkBuildState(
                    stage = ApkBuildStage.FAILED,
                    statusMessage = "الملف المنزّل ليس حزمة APK صالحة (ترويسة ZIP مفقودة).",
                    logLines = logs.toList()
                )
            )
            return
        }
        val outDir = File(context.filesDir, "coding_studio/apks").apply { mkdirs() }
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "sham_app" }
        val apkFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.apk")
        apkFile.writeBytes(bytes)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val verifyInfo = runCatching { UpdateManager.verifyApkFile(context, apkFile) }.getOrNull()
        logs.add("تم الحفظ: ${apkFile.name} (${bytes.size / 1024} KB) | SHA-256: ${sha.take(12)}…")
        if (verifyInfo != null && verifyInfo.packageName != "غير معروف") {
            logs.add("الحزمة الموثقة: ${verifyInfo.packageName} v${verifyInfo.versionName}")
        }
        emitState(
            ApkBuildState(
                stage = ApkBuildStage.READY,
                progressPercent = 100,
                statusMessage = "تم بناء ملف APK حقيقي وتنزيله بنجاح (${bytes.size / 1024} KB).",
                remoteBuildId = buildId,
                remoteBuildUrl = remoteUrl,
                downloadedApkPath = apkFile.absolutePath,
                downloadedApkSha256 = sha,
                downloadedApkSizeBytes = bytes.size.toLong(),
                logLines = logs.toList()
            )
        )
    }

    private fun isAllowedEndpoint(url: String): Boolean {
        if (url.startsWith("https://", ignoreCase = true)) return true
        return allowLoopbackForTesting && (url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost"))
    }
}
