package com.example.coding

enum class StudioProjectType(
    val key: String,
    val arabicLabel: String,
    val subtitle: String,
    val defaultMainFile: String
) {
    ANDROID_APP(
        key = "android_app",
        arabicLabel = "تطبيق أندرويد",
        subtitle = "Kotlin + Jetpack Compose + Gradle + APK",
        defaultMainFile = "app/src/main/java/com/sham/app/MainActivity.kt"
    ),
    WEBSITE(
        key = "website",
        arabicLabel = "موقع إلكتروني",
        subtitle = "HTML5 + CSS3 + JavaScript متجاوب",
        defaultMainFile = "index.html"
    ),
    WEB_APP(
        key = "web_app",
        arabicLabel = "تطبيق ويب تفاعلي",
        subtitle = "Web App تفاعلي مع معاينة حية",
        defaultMainFile = "index.html"
    ),
    UTILITY(
        key = "utility",
        arabicLabel = "أداة / سكريبت",
        subtitle = "Python / Kotlin / JS / SQL",
        defaultMainFile = "main.py"
    );

    companion object {
        fun fromKey(key: String?): StudioProjectType =
            entries.firstOrNull { it.key == key } ?: ANDROID_APP
    }
}

enum class StudioTab(val index: Int, val arabicLabel: String) {
    CHAT(0, "المحادثة"),
    PREVIEW(1, "المعاينة"),
    FILES(2, "الملفات")
}

data class StudioFile(
    val path: String,
    val content: String,
    val lastModifiedAt: Long = System.currentTimeMillis(),
    val modifiedByAi: Boolean = false
)

data class StudioChatTurn(
    val id: String,
    val role: String, // "user" | "assistant" | "system"
    val text: String,
    val assistantLabel: String = "Sham AI",
    val modifiedPaths: List<String> = emptyList(),
    val attachmentSummary: String? = null,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class StudioRevision(
    val id: String,
    val label: String,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis(),
    val filesSnapshot: Map<String, String>
)

enum class StudioFileOpAction {
    UPSERT,
    DELETE
}

data class StudioFileOp(
    val action: StudioFileOpAction,
    val path: String,
    val content: String = ""
)

data class StudioPendingApproval(
    val assistantLabel: String,
    val assistantReply: String,
    val summary: String,
    val reason: String,
    val operations: List<StudioFileOp>
)

data class StudioAiEditPlan(
    val assistantReply: String,
    val summary: String,
    val requiresApprovalByModel: Boolean,
    val approvalReason: String,
    val operations: List<StudioFileOp>
)

enum class ExternalAiProviderType(
    val key: String,
    val arabicTitle: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val officialApiNote: String
) {
    OPENAI(
        key = "openai",
        arabicTitle = "OpenAI API",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        officialApiNote = "يتصل عبر مفتاح OpenAI API الرسمي (HTTPS) وبفوترة API مستقلة، وليس عبر تطبيق ChatGPT أو اشتراكه الشخصي."
    ),
    GEMINI(
        key = "gemini",
        arabicTitle = "Google Gemini API",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        officialApiNote = "يتصل مباشرة بواجهة Google Gemini REST API عبر مفتاح API الخاص بك."
    ),
    ANTHROPIC(
        key = "anthropic",
        arabicTitle = "Anthropic Claude API",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-7-sonnet-latest",
        officialApiNote = "يتصل بواجهة Anthropic Messages API الرسمية عبر مفتاح API المستقل."
    ),
    COMPATIBLE(
        key = "compatible",
        arabicTitle = "مزود OpenAI Compatible مخصص",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        officialApiNote = "يدعم أي خادم HTTPS متوافق مع بروتوكول OpenAI /v1/chat/completions و /v1/models."
    );

    companion object {
        fun fromKey(key: String?): ExternalAiProviderType =
            entries.firstOrNull { it.key == key } ?: OPENAI
    }
}

enum class ExternalConnectionStatus(val arabicLabel: String) {
    UNTESTED("غير مختبر"),
    CONNECTED("متصل وجاهز"),
    FAILED("فشل الاتصال")
}

data class ExternalAiConnection(
    val id: String,
    val providerType: ExternalAiProviderType,
    val displayName: String,
    val baseUrl: String,
    val encryptedApiKey: String,
    val availableModels: List<String> = listOf(providerType.defaultModel),
    val selectedModel: String = providerType.defaultModel,
    val status: ExternalConnectionStatus = ExternalConnectionStatus.UNTESTED,
    val lastStatusDetail: String = "",
    val lastCheckedAt: Long = 0L,
    val consentToSendProjectFiles: Boolean = false
)

enum class ApkBuildBackendMode(val key: String, val arabicLabel: String) {
    CLOUD_HTTP("cloud_http", "خادم بناء سحابي (HTTPS API)"),
    GITHUB_ACTIONS("github_actions", "GitHub Actions Workflow");

    companion object {
        fun fromKey(key: String?): ApkBuildBackendMode =
            entries.firstOrNull { it.key == key } ?: CLOUD_HTTP
    }
}

enum class ApkSigningMode(val key: String, val arabicLabel: String) {
    DEBUG("debug", "توقيع Debug افتراضي للاختبار"),
    CUSTOM_KEYSTORE("custom_keystore", "توقيع Keystore مخصص للإصدار");

    companion object {
        fun fromKey(key: String?): ApkSigningMode =
            entries.firstOrNull { it.key == key } ?: DEBUG
    }
}

data class StudioApkBuildConfig(
    val appName: String = "تطبيق شام",
    val applicationId: String = "com.sham.generated.app",
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val targetSdk: Int = 35,
    val minSdk: Int = 24,
    val iconPreset: String = "emerald_studio",
    val signingMode: ApkSigningMode = ApkSigningMode.DEBUG,
    val keystoreAlias: String = "upload",
    val encryptedSigningPassword: String = "",
    val backendMode: ApkBuildBackendMode = ApkBuildBackendMode.CLOUD_HTTP,
    val cloudBuildBaseUrl: String = "",
    val githubRepoSlug: String = "", // owner/repo
    val githubBranch: String = "main",
    val githubWorkflowFile: String = "build-apk.yml",
    val encryptedBackendToken: String = ""
)

enum class ApkBuildStage(val arabicLabel: String) {
    IDLE("جاهز للتحقق والبناء"),
    VALIDATING("فحص الملفات وبنية Gradle"),
    UPLOADING("رفع حزمة المشروع إلى خادم البناء"),
    BUILDING("ترجمة Gradle وبناء APK على الخادم"),
    DOWNLOADING("تنزيل ملف APK والتحقق من البصمة"),
    READY("تم بناء APK وتنزيله بنجاح"),
    FAILED("تعذر إتمام البناء")
}

data class ApkBuildState(
    val stage: ApkBuildStage = ApkBuildStage.IDLE,
    val progressPercent: Int = 0,
    val statusMessage: String = "",
    val validationErrors: List<String> = emptyList(),
    val validationWarnings: List<String> = emptyList(),
    val remoteBuildId: String = "",
    val remoteBuildUrl: String = "",
    val downloadedApkPath: String? = null,
    val downloadedApkSha256: String? = null,
    val downloadedApkSizeBytes: Long = 0L,
    val logLines: List<String> = emptyList()
)

data class StudioProject(
    val id: String,
    val name: String,
    val description: String,
    val type: StudioProjectType,
    val files: List<StudioFile>,
    val chatHistory: List<StudioChatTurn>,
    val revisions: List<StudioRevision>,
    val apkConfig: StudioApkBuildConfig,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
