package com.example.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ShamImageAspectRatio
import com.example.ai.ShamImageStyle
import com.example.ai.ShamModelTier
import com.example.data.local.AuditLogEntity
import com.example.data.local.BrowserBookmarkEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.ClipboardEntryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.MerchantDebtEntity
import com.example.data.local.MerchantProductEntity
import com.example.data.local.MerchantSaleEntity
import com.example.data.local.NoteEntity
import com.example.data.local.PasswordEntryEntity
import com.example.data.local.ReleaseRecordEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SocialConnectionEntity
import com.example.data.local.SocialPostEntity
import com.example.data.remote.PendingSocialConfirmation
import com.example.data.remote.SocialPlatformSpec
import com.example.data.remote.WebSearchResult
import com.example.di.ShamContainer
import com.example.security.KeystoreCrypto
import com.example.service.ShamAlarmReceiver
import com.example.utils.DocumentProcessor
import com.example.utils.MediaStudioProcessor
import com.example.utils.ParsedDocument
import com.example.utils.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

const val CODING_PROJECT_CATEGORY = "coding_project"

data class BrowserTabModel(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "بحث شام AI",
    val url: String = "https://ar.wikipedia.org"
)

class ToolsWorkspaceViewModel(
    private val container: ShamContainer,
    private val currentUserId: String?
) : ViewModel() {

    private val dao = container.dao
    private val aiRepo = container.aiRepository
    private val webSearch = container.webSearchService
    private val syncRepo get() = container.firestoreSyncRepository
    private val socialRepo get() = container.socialManagerRepository
    private val context = container.appContext

    // Browser & Web Search
    private val _tabs = MutableStateFlow(listOf(BrowserTabModel()))
    val tabs: StateFlow<List<BrowserTabModel>> = _tabs.asStateFlow()

    private val _activeTabIndex = MutableStateFlow(0)
    val activeTabIndex: StateFlow<Int> = _activeTabIndex.asStateFlow()

    private val _webSearchResults = MutableStateFlow<List<WebSearchResult>>(emptyList())
    val webSearchResults: StateFlow<List<WebSearchResult>> = _webSearchResults.asStateFlow()

    private val _browserStatus = MutableStateFlow<String?>(null)
    val browserStatus: StateFlow<String?> = _browserStatus.asStateFlow()

    private val _pageAiSummary = MutableStateFlow("")
    val pageAiSummary: StateFlow<String> = _pageAiSummary.asStateFlow()

    private val _isBrowserBusy = MutableStateFlow(false)
    val isBrowserBusy: StateFlow<Boolean> = _isBrowserBusy.asStateFlow()

    val bookmarks: StateFlow<List<BrowserBookmarkEntity>> = dao.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val history: StateFlow<List<BrowserHistoryEntity>> = dao.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Media Studio
    private val _studioBitmap = MutableStateFlow<Bitmap?>(null)
    val studioBitmap: StateFlow<Bitmap?> = _studioBitmap.asStateFlow()

    private val _studioAnalysisText = MutableStateFlow("")
    val studioAnalysisText: StateFlow<String> = _studioAnalysisText.asStateFlow()

    private val _studioStatus = MutableStateFlow<String?>(null)
    val studioStatus: StateFlow<String?> = _studioStatus.asStateFlow()

    private val _isStudioBusy = MutableStateFlow(false)
    val isStudioBusy: StateFlow<Boolean> = _isStudioBusy.asStateFlow()

    private val _storyboardFrames = MutableStateFlow<List<Bitmap>>(emptyList())
    val storyboardFrames: StateFlow<List<Bitmap>> = _storyboardFrames.asStateFlow()

    // Files
    private val _openedDocument = MutableStateFlow<ParsedDocument?>(null)
    val openedDocument: StateFlow<ParsedDocument?> = _openedDocument.asStateFlow()

    private val _docSummary = MutableStateFlow("")
    val docSummary: StateFlow<String> = _docSummary.asStateFlow()

    private val _docQaAnswer = MutableStateFlow("")
    val docQaAnswer: StateFlow<String> = _docQaAnswer.asStateFlow()

    private val _fileStatus = MutableStateFlow<String?>(null)
    val fileStatus: StateFlow<String?> = _fileStatus.asStateFlow()

    private val _isFileBusy = MutableStateFlow(false)
    val isFileBusy: StateFlow<Boolean> = _isFileBusy.asStateFlow()

    // Coding Lab
    private val _codingOutput = MutableStateFlow("")
    val codingOutput: StateFlow<String> = _codingOutput.asStateFlow()

    private val _isCodingBusy = MutableStateFlow(false)
    val isCodingBusy: StateFlow<Boolean> = _isCodingBusy.asStateFlow()

    private val _codingStatus = MutableStateFlow<String?>(null)
    val codingStatus: StateFlow<String?> = _codingStatus.asStateFlow()

    // Daily Tools
    val notes: StateFlow<List<NoteEntity>> = dao.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val savedCodeProjects: StateFlow<List<NoteEntity>> = dao.observeNotes()
        .map { list -> list.filter { it.category == CODING_PROJECT_CATEGORY } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val reminders: StateFlow<List<ReminderEntity>> = dao.observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val expenses: StateFlow<List<ExpenseEntity>> = dao.observeExpenses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val passwords: StateFlow<List<PasswordEntryEntity>> = dao.observePasswords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val clipboardItems: StateFlow<List<ClipboardEntryEntity>> = dao.observeClipboard()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Merchant Mode
    val merchantProducts: StateFlow<List<MerchantProductEntity>> = dao.observeMerchantProducts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val merchantSales: StateFlow<List<MerchantSaleEntity>> = dao.observeMerchantSales()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val merchantDebts: StateFlow<List<MerchantDebtEntity>> = dao.observeMerchantDebts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Social Hub & Releases
    val socialConnections: StateFlow<List<SocialConnectionEntity>> = dao.observeSocialConnections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val socialPosts: StateFlow<List<SocialPostEntity>> = dao.observeSocialPosts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    val releases: StateFlow<List<ReleaseRecordEntity>> = dao.observeReleases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _pendingSocialConfirmation = MutableStateFlow<PendingSocialConfirmation?>(null)
    val pendingSocialConfirmation: StateFlow<PendingSocialConfirmation?> = _pendingSocialConfirmation.asStateFlow()

    private val _socialStatusBanner = MutableStateFlow<String?>(null)
    val socialStatusBanner: StateFlow<String?> = _socialStatusBanner.asStateFlow()

    private val _isSocialBusy = MutableStateFlow(false)
    val isSocialBusy: StateFlow<Boolean> = _isSocialBusy.asStateFlow()

    private val _updateStatus = MutableStateFlow<String?>(null)
    val updateStatus: StateFlow<String?> = _updateStatus.asStateFlow()

    val isGuestMode: Boolean get() = currentUserId == null

    init {
        if (currentUserId != null) {
            seedSocialPlatformsIfEmpty()
        }
    }

    private fun requireSignedIn(actionName: String, onBlocked: (String) -> Unit): Boolean {
        if (currentUserId != null) return true
        onBlocked("ميزة «$actionName» تتطلب تسجيل الدخول بحساب Google.")
        return false
    }

    private fun seedSocialPlatformsIfEmpty() {
        viewModelScope.launch {
            socialRepo.ensureSeededPlatforms()
        }
    }

    // --- Browser & Web Search ---
    fun addTab(url: String = "https://ar.wikipedia.org") {
        _tabs.value = _tabs.value + BrowserTabModel(title = "تبويب جديد", url = url)
        _activeTabIndex.value = _tabs.value.lastIndex
    }

    fun selectTab(index: Int) {
        if (index in _tabs.value.indices) _activeTabIndex.value = index
    }

    fun closeTab(index: Int) {
        if (_tabs.value.size <= 1) return
        _tabs.value = _tabs.value.filterIndexed { i, _ -> i != index }
        _activeTabIndex.value = _activeTabIndex.value.coerceIn(0, _tabs.value.lastIndex)
    }

    fun updateActiveTab(title: String, url: String) {
        val idx = _activeTabIndex.value
        val list = _tabs.value.toMutableList()
        if (idx in list.indices) {
            list[idx] = list[idx].copy(title = title.ifBlank { url }, url = url)
            _tabs.value = list
        }
        viewModelScope.launch {
            dao.upsertHistory(
                BrowserHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { url },
                    url = url
                )
            )
        }
    }

    fun searchInternet(query: String) {
        if (!requireSignedIn("البحث الذكي") { _browserStatus.value = it }) return
        if (query.isBlank()) return
        viewModelScope.launch {
            _isBrowserBusy.value = true
            _browserStatus.value = null
            webSearch.searchWeb(query, limit = 8)
                .onSuccess { _webSearchResults.value = it }
                .onFailure { _browserStatus.value = it.localizedMessage }
            _isBrowserBusy.value = false
        }
    }

    fun summarizeOpenPage(url: String, question: String? = null) {
        if (!requireSignedIn("تلخيص المتصفح") { _browserStatus.value = it }) return
        viewModelScope.launch {
            _isBrowserBusy.value = true
            _browserStatus.value = null
            webSearch.fetchPageContent(url)
                .onSuccess { page ->
                    val prompt = if (question.isNullOrBlank()) {
                        "لخّص محتوى هذه الصفحة بالعربية بشكل واضح ومختصر:\nالعنوان: ${page.title}\nالنص:\n${page.cleanText}"
                    } else {
                        "أجب عن سؤال المستخدم اعتماداً على محتوى هذه الصفحة فقط:\nالسؤال: $question\nالعنوان: ${page.title}\nالنص:\n${page.cleanText}"
                    }
                    aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, prompt)
                        .onSuccess { _pageAiSummary.value = it }
                        .onFailure { _browserStatus.value = it.localizedMessage }
                }
                .onFailure { _browserStatus.value = "تعذر قراءة الصفحة: ${it.localizedMessage}" }
            _isBrowserBusy.value = false
        }
    }

    fun addBookmark(title: String, url: String) {
        viewModelScope.launch {
            dao.upsertBookmark(BrowserBookmarkEntity(UUID.randomUUID().toString(), title, url))
        }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { dao.deleteBookmark(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { dao.clearHistory() }
    }

    // --- Media Studio ---
    fun loadStudioImage(uri: Uri) {
        if (!requireSignedIn("استوديو الوسائط") { _studioStatus.value = it }) return
        viewModelScope.launch {
            _isStudioBusy.value = true
            val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri)
            if (bmp != null) {
                _studioBitmap.value = bmp
                _studioStatus.value = "تم تحميل الصورة (${bmp.width}×${bmp.height})"
            } else {
                _studioStatus.value = "تعذر تحميل الصورة."
            }
            _isStudioBusy.value = false
        }
    }

    fun generateAiImage(
        prompt: String,
        aspectRatio: ShamImageAspectRatio = ShamImageAspectRatio.SQUARE_1_1,
        style: ShamImageStyle = ShamImageStyle.AUTO
    ) {
        if (!requireSignedIn("توليد الصور") { _studioStatus.value = it }) return
        if (prompt.isBlank()) return
        viewModelScope.launch {
            _isStudioBusy.value = true
            _studioStatus.value = "جارٍ التوليد عبر Nano Banana (${aspectRatio.key} • ${style.arabicLabel})…"
            aiRepo.generateOrEditImage(
                prompt = prompt,
                aspectRatio = aspectRatio,
                style = style
            )
                .onSuccess { bmp ->
                    _studioBitmap.value = bmp
                    _studioStatus.value = "تم توليد الصورة بنجاح (${bmp.width}×${bmp.height})."
                }
                .onFailure { _studioStatus.value = it.localizedMessage }
            _isStudioBusy.value = false
        }
    }

    fun editAiImage(instruction: String) {
        if (!requireSignedIn("تعديل الصور") { _studioStatus.value = it }) return
        val src = _studioBitmap.value ?: return
        viewModelScope.launch {
            _isStudioBusy.value = true
            _studioStatus.value = "جارٍ تعديل الصورة بالذكاء الاصطناعي…"
            aiRepo.generateOrEditImage(instruction, src)
                .onSuccess { bmp ->
                    _studioBitmap.value = bmp
                    _studioStatus.value = "تم تعديل الصورة بنجاح."
                }
                .onFailure { _studioStatus.value = it.localizedMessage }
            _isStudioBusy.value = false
        }
    }

    fun enhanceStudioBitmapLocally() {
        val src = _studioBitmap.value ?: return
        _studioBitmap.value = MediaStudioProcessor.enhanceBitmap(src)
        _studioStatus.value = "تم تحسين التباين والألوان محلياً."
    }

    fun rotateStudioBitmap() {
        val src = _studioBitmap.value ?: return
        _studioBitmap.value = MediaStudioProcessor.rotateBitmap(src, 90f)
    }

    fun analyzeStudioImage(question: String = "حلّل هذه الصورة بالتفصيل بالعربية.") {
        if (!requireSignedIn("تحليل الصور") { _studioStatus.value = it }) return
        val src = _studioBitmap.value ?: return
        viewModelScope.launch {
            _isStudioBusy.value = true
            aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, question, listOf(src))
                .onSuccess { _studioAnalysisText.value = it }
                .onFailure { _studioStatus.value = it.localizedMessage }
            _isStudioBusy.value = false
        }
    }

    fun compressAndShareStudioImage() {
        val src = _studioBitmap.value ?: return
        viewModelScope.launch {
            MediaStudioProcessor.compressBitmapToFile(context, src, quality = 70)
                .onSuccess { (file, bytes) ->
                    _studioStatus.value = "تم الضغط (${bytes / 1024} KB)"
                    DocumentProcessor.shareFile(context, file, "image/jpeg")
                }
                .onFailure { _studioStatus.value = it.localizedMessage }
        }
    }

    fun saveStudioImageToGallery() {
        val src = _studioBitmap.value ?: return
        viewModelScope.launch {
            MediaStudioProcessor.saveBitmapToGallery(context, src)
                .onSuccess { savedPath ->
                    _studioStatus.value = "تم حفظ الصورة بنجاح في: $savedPath"
                }
                .onFailure { _studioStatus.value = it.localizedMessage ?: "تعذر حفظ الصورة في المعرض." }
        }
    }

    fun generateStoryboardSequence(scenePrompt: String, style: ShamImageStyle = ShamImageStyle.CINEMATIC) {
        if (!requireSignedIn("اللوحة المصورة") { _studioStatus.value = it }) return
        if (scenePrompt.isBlank()) return
        viewModelScope.launch {
            _isStudioBusy.value = true
            _storyboardFrames.value = emptyList()
            val frameLabels = listOf(
                "Opening establishing wide shot for: $scenePrompt",
                "Mid-action dynamic keyframe for: $scenePrompt",
                "Climactic finale frame for: $scenePrompt"
            )
            val generated = mutableListOf<Bitmap>()
            var lastErr: String? = null
            for ((idx, framePrompt) in frameLabels.withIndex()) {
                _studioStatus.value = "جارٍ رسم المشهد ${idx + 1} من ${frameLabels.size}…"
                aiRepo.generateOrEditImage(
                    prompt = framePrompt,
                    aspectRatio = ShamImageAspectRatio.LANDSCAPE_16_9,
                    style = style
                ).onSuccess { bmp ->
                    generated.add(bmp)
                    _storyboardFrames.value = generated.toList()
                }.onFailure { err ->
                    lastErr = err.localizedMessage
                }
            }
            _studioStatus.value = if (generated.isNotEmpty()) {
                "تم توليد ${generated.size} مشاهد مصوّرة (Storyboard) بنسبة 16:9."
            } else {
                lastErr ?: "تعذر توليد اللوحة المصوّرة."
            }
            _isStudioBusy.value = false
        }
    }

    fun analyzeOrTrimVideo(uri: Uri, trimStartSec: Long?, trimEndSec: Long?) {
        if (!requireSignedIn("استوديو الفيديو") { _studioStatus.value = it }) return
        viewModelScope.launch {
            _isStudioBusy.value = true
            if (trimStartSec != null && trimEndSec != null && trimEndSec > trimStartSec) {
                MediaStudioProcessor.trimVideoClip(context, uri, trimStartSec, trimEndSec)
                    .onSuccess { file ->
                        _studioStatus.value = "تم قص الفيديو (${file.length() / 1024} KB)"
                        DocumentProcessor.shareFile(context, file, "video/mp4")
                    }
                    .onFailure { _studioStatus.value = "تعذر قص الفيديو: ${it.localizedMessage}" }
            } else {
                MediaStudioProcessor.extractVideoFrames(context, uri, 4)
                    .onSuccess { frames ->
                        _studioBitmap.value = frames.first()
                        _studioStatus.value = "تم استخراج ${frames.size} لقطات لتحليل الفيديو."
                        aiRepo.generateSingleShot(
                            ShamModelTier.SHAM_PRO,
                            "هذه لقطات متتالية من فيديو أرسله المستخدم. اشرح محتوى الفيديو وما يحدث فيه بالعربية.",
                            frames
                        ).onSuccess { _studioAnalysisText.value = it }
                            .onFailure { _studioStatus.value = it.localizedMessage }
                    }
                    .onFailure { _studioStatus.value = it.localizedMessage }
            }
            _isStudioBusy.value = false
        }
    }

    // --- Files & Documents ---
    fun openDocument(uri: Uri) {
        if (!requireSignedIn("إدارة الملفات") { _fileStatus.value = it }) return
        viewModelScope.launch {
            _isFileBusy.value = true
            _fileStatus.value = null
            _docSummary.value = ""
            _docQaAnswer.value = ""
            DocumentProcessor.readDocumentFromUri(context, uri)
                .onSuccess { doc ->
                    _openedDocument.value = doc
                    _fileStatus.value = "تمت قراءة ${doc.fileName} (${doc.extension.uppercase()})"
                }
                .onFailure { _fileStatus.value = it.localizedMessage }
            _isFileBusy.value = false
        }
    }

    fun summarizeOpenedDocument() {
        if (!requireSignedIn("تلخيص المستندات") { _fileStatus.value = it }) return
        val doc = _openedDocument.value ?: return
        viewModelScope.launch {
            _isFileBusy.value = true
            val prompt = "لخّص هذا المستند (${doc.fileName}) واستخرج أهم النقاط والجداول بالعربية:\n${doc.extractedText.take(12_000)}"
            aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, prompt, doc.pdfPreviewBitmaps.take(4))
                .onSuccess { _docSummary.value = it }
                .onFailure { _fileStatus.value = it.localizedMessage }
            _isFileBusy.value = false
        }
    }

    fun askQuestionAboutDocument(question: String) {
        if (!requireSignedIn("أسئلة المستندات") { _fileStatus.value = it }) return
        val doc = _openedDocument.value ?: return
        if (question.isBlank()) return
        viewModelScope.launch {
            _isFileBusy.value = true
            val prompt = """
                أجب بدقة ووضوح باللغة العربية عن سؤال المستخدم اعتماداً على الملف المفتوح (${doc.fileName}):
                السؤال: $question
                محتوى الملف:
                ${doc.extractedText.take(12_000)}
            """.trimIndent()
            aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, prompt, doc.pdfPreviewBitmaps.take(4))
                .onSuccess { _docQaAnswer.value = it }
                .onFailure { _fileStatus.value = it.localizedMessage }
            _isFileBusy.value = false
        }
    }

    fun exportTextDocument(title: String, content: String, format: String, tableRows: List<List<String>> = emptyList()) {
        viewModelScope.launch {
            DocumentProcessor.exportDocument(context, title, format, title, content, tableRows)
                .onSuccess { file ->
                    _fileStatus.value = "تم التصدير: ${file.name}"
                    DocumentProcessor.shareFile(context, file)
                }
                .onFailure { _fileStatus.value = it.localizedMessage }
        }
    }

    // --- Coding Lab ---
    fun runCodingAiTask(language: String, codeOrPrompt: String, actionType: String) {
        if (!requireSignedIn("مختبر البرمجة") { _codingStatus.value = it }) return
        if (codeOrPrompt.isBlank()) return
        viewModelScope.launch {
            _isCodingBusy.value = true
            val prompt = when (actionType) {
                "explain" -> "اشرح هذا الكود بلغة $language خطوة بخطوة بالعربية:\n```$language\n$codeOrPrompt\n```"
                "fix" -> "أصلح الأخطاء في كود $language التالي واذكر سبب كل خطأ بالعربية:\n```$language\n$codeOrPrompt\n```"
                "ui" -> "أنشئ واجهة تطبيق Jetpack Compose / Android كاملة ومتجاوبة باللغة العربية RTL للوصف التالي:\n$codeOrPrompt"
                else -> "اكتب كوداً نظيفاً وقابلاً للتشغيل بلغة $language للمهمة التالية:\n$codeOrPrompt"
            }
            aiRepo.generateSingleShot(ShamModelTier.SHAM_PRO, prompt)
                .onSuccess { _codingOutput.value = it }
                .onFailure { _codingOutput.value = "خطأ: ${it.localizedMessage}" }
            _isCodingBusy.value = false
        }
    }

    fun exportCodeProject(filename: String, content: String) {
        if (!requireSignedIn("تصدير الكود") { _codingStatus.value = it }) return
        viewModelScope.launch {
            val file = File(File(context.filesDir, "exports").apply { mkdirs() }, filename.ifBlank { "Main.kt" })
            file.writeText(content)
            _codingStatus.value = "تم تصدير الملف: ${file.name}"
            DocumentProcessor.shareFile(context, file, "text/plain")
        }
    }

    fun exportCodeProjectZipBundle(projectTitle: String, filename: String, language: String, code: String) {
        if (!requireSignedIn("تصدير الكود") { _codingStatus.value = it }) return
        if (code.isBlank()) return
        viewModelScope.launch {
            val safeFile = filename.ifBlank { "Main.kt" }
            val readme = "# $projectTitle\n\nاللغة: $language\nالملف الرئيسي: $safeFile\nتم الإنشاء والتصدير بواسطة مختبر البرمجة في Sham AI.\n"
            val files = mapOf(
                safeFile to code,
                "README.md" to readme
            )
            DocumentProcessor.exportCodeProjectZip(context, projectTitle.ifBlank { safeFile }, files)
                .onSuccess { zipFile ->
                    _codingStatus.value = "تم تصدير حزمة المشروع (${zipFile.name})"
                    DocumentProcessor.shareFile(context, zipFile, "application/zip")
                }
                .onFailure { _codingStatus.value = it.localizedMessage }
        }
    }

    fun saveCodeProject(title: String, language: String, filename: String, code: String) {
        if (!requireSignedIn("حفظ المشروع البرمجي") { _codingStatus.value = it }) return
        if (code.isBlank()) return
        viewModelScope.launch {
            val safeTitle = title.ifBlank { filename.ifBlank { "مشروع $language" } }
            val payload = "[$language | $filename]\n$code"
            val note = NoteEntity(
                id = UUID.randomUUID().toString(),
                title = safeTitle,
                body = payload,
                category = CODING_PROJECT_CATEGORY
            )
            dao.upsertNote(note)
            if (currentUserId != null && webSearch.isOnline()) {
                syncRepo.syncNote(note).onSuccess { dao.upsertNote(note.copy(syncedToCloud = true)) }
            }
            _codingStatus.value = "تم حفظ المشروع البرمجي «$safeTitle» محلياً للعودة إليه لاحقاً."
        }
    }

    fun loadCodingOutputText(text: String) {
        _codingOutput.value = text
    }

    // --- Daily Tools CRUD ---
    fun saveNote(title: String, body: String, category: String = "عام") {
        if (currentUserId == null) return
        if (title.isBlank() && body.isBlank()) return
        viewModelScope.launch {
            val note = NoteEntity(
                id = UUID.randomUUID().toString(),
                title = title.ifBlank { "ملاحظة جديدة" },
                body = body,
                category = category.ifBlank { "عام" }
            )
            dao.upsertNote(note)
            if (webSearch.isOnline()) {
                syncRepo.syncNote(note).onSuccess { dao.upsertNote(note.copy(syncedToCloud = true)) }
            }
        }
    }

    fun deleteNote(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deleteNote(id) }
    }

    fun addReminder(title: String, minutesFromNow: Int) {
        if (currentUserId == null || title.isBlank()) return
        viewModelScope.launch {
            val trigger = System.currentTimeMillis() + minutesFromNow.coerceAtLeast(1) * 60_000L
            val id = UUID.randomUUID().toString()
            dao.upsertReminder(ReminderEntity(id, title, trigger, alarmEnabled = true, completed = false))
            ShamAlarmReceiver.scheduleReminder(context, id, title, trigger)
        }
    }

    fun toggleReminder(item: ReminderEntity) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.upsertReminder(item.copy(completed = !item.completed)) }
    }

    fun deleteReminder(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deleteReminder(id) }
    }

    fun addExpense(title: String, amount: Double, currency: String, category: String) {
        if (currentUserId == null || title.isBlank()) return
        viewModelScope.launch {
            dao.upsertExpense(ExpenseEntity(UUID.randomUUID().toString(), title, amount, currency, category))
        }
    }

    fun deleteExpense(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deleteExpense(id) }
    }

    fun saveEncryptedPassword(service: String, username: String, rawSecret: String, notes: String = "") {
        if (currentUserId == null || service.isBlank() || rawSecret.isBlank()) return
        viewModelScope.launch {
            val encrypted = KeystoreCrypto.encrypt(rawSecret)
            dao.upsertPassword(PasswordEntryEntity(UUID.randomUUID().toString(), service, username, encrypted, notes))
        }
    }

    fun decryptPassword(encrypted: String): String {
        if (currentUserId == null) return "يتطلب تسجيل الدخول بحساب Google"
        return runCatching { KeystoreCrypto.decrypt(encrypted) }.getOrDefault("تعذر فك التشفير")
    }

    fun deletePassword(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deletePassword(id) }
    }

    fun addClipboardItem(content: String) {
        if (currentUserId == null || content.isBlank()) return
        viewModelScope.launch { dao.upsertClipboard(ClipboardEntryEntity(UUID.randomUUID().toString(), content)) }
    }

    fun toggleClipboardPin(item: ClipboardEntryEntity) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.upsertClipboard(item.copy(pinned = !item.pinned)) }
    }

    fun deleteClipboardItem(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deleteClipboard(id) }
    }

    // --- Merchant Mode CRUD ---
    fun saveMerchantProduct(name: String, barcode: String, buyPrice: Double, sellPrice: Double, stock: Int, category: String) {
        if (currentUserId == null || name.isBlank()) return
        viewModelScope.launch {
            val prod = MerchantProductEntity(UUID.randomUUID().toString(), name, barcode, buyPrice, sellPrice, stock, category)
            dao.upsertMerchantProduct(prod)
            if (webSearch.isOnline()) {
                syncRepo.syncMerchantProduct(prod).onSuccess { dao.upsertMerchantProduct(prod.copy(syncedToCloud = true)) }
            }
        }
    }

    fun deleteMerchantProduct(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch { dao.deleteMerchantProduct(id) }
    }

    fun recordMerchantSale(product: MerchantProductEntity, qty: Int, customerName: String, onCredit: Boolean) {
        if (currentUserId == null) return
        viewModelScope.launch {
            val safeQty = qty.coerceIn(1, product.stockQuantity.coerceAtLeast(1))
            val total = product.sellPrice * safeQty
            val profit = (product.sellPrice - product.buyPrice) * safeQty
            val invoiceNo = "INV-${(1000..9999).random()}"
            val sale = MerchantSaleEntity(
                id = UUID.randomUUID().toString(),
                invoiceNumber = invoiceNo,
                itemsSummary = "${product.name} × $safeQty",
                totalAmount = total,
                profitAmount = profit,
                customerName = customerName.ifBlank { "زبون نقدي" },
                paidOnCredit = onCredit
            )
            dao.upsertMerchantSale(sale)
            dao.upsertMerchantProduct(product.copy(stockQuantity = (product.stockQuantity - safeQty).coerceAtLeast(0), updatedAt = System.currentTimeMillis()))
            if (onCredit) {
                val debt = MerchantDebtEntity(
                    id = UUID.randomUUID().toString(),
                    partyName = customerName.ifBlank { "زبون آجل" },
                    partyType = "customer",
                    amount = total,
                    note = "فاتورة $invoiceNo"
                )
                dao.upsertMerchantDebt(debt)
                if (webSearch.isOnline()) syncRepo.syncMerchantDebt(debt)
            }
            if (webSearch.isOnline()) syncRepo.syncMerchantSale(sale)
        }
    }

    fun addMerchantDebt(partyName: String, partyType: String, amount: Double, phone: String, note: String) {
        if (currentUserId == null || partyName.isBlank()) return
        viewModelScope.launch {
            val debt = MerchantDebtEntity(UUID.randomUUID().toString(), partyName, partyType, amount, phone, note)
            dao.upsertMerchantDebt(debt)
            if (webSearch.isOnline()) syncRepo.syncMerchantDebt(debt)
        }
    }

    fun toggleDebtSettled(debt: MerchantDebtEntity) {
        if (currentUserId == null) return
        viewModelScope.launch {
            val updated = debt.copy(settled = !debt.settled, updatedAt = System.currentTimeMillis())
            dao.upsertMerchantDebt(updated)
            if (webSearch.isOnline()) syncRepo.syncMerchantDebt(updated)
        }
    }

    // --- Social Hub / Sham Social Manager ---
    fun getSocialPlatformSpecs(): List<SocialPlatformSpec> = socialRepo.supportedPlatforms

    fun updateSocialDraft(platformId: String, account: String, connected: Boolean, draft: String) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        viewModelScope.launch {
            val existing = dao.getSocialConnectionOnce(platformId)
            val name = existing?.platformName ?: platformId
            val updated = (existing ?: SocialConnectionEntity(platformId, name)).copy(
                connectedAccount = account,
                connected = connected,
                draftText = draft,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsertSocialConnection(updated)
            dao.insertAuditLog(AuditLogEntity(UUID.randomUUID().toString(), "social", "تحديث حساب $name", "الحساب: $account"))
        }
    }

    fun launchOfficialSocialOAuth(activityContext: android.content.Context, platformId: String) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        socialRepo.launchOfficialOAuth(activityContext, platformId)
            .onFailure { _socialStatusBanner.value = it.localizedMessage }
    }

    fun handleSocialOAuthCallback(uri: Uri) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        viewModelScope.launch {
            socialRepo.handleOAuthCallback(uri)
                .onSuccess { name -> _socialStatusBanner.value = "تم ربط $name بنجاح عبر OAuth المشفر." }
                .onFailure { _socialStatusBanner.value = it.localizedMessage }
        }
    }

    fun connectTelegramBot(botToken: String, targetChannel: String) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        viewModelScope.launch {
            _isSocialBusy.value = true
            socialRepo.connectTelegramBot(botToken, targetChannel)
                .onSuccess { botUser -> _socialStatusBanner.value = "تم ربط $botUser مع Telegram بنجاح." }
                .onFailure { _socialStatusBanner.value = it.localizedMessage }
            _isSocialBusy.value = false
        }
    }

    fun disconnectSocialPlatform(platformId: String) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        viewModelScope.launch {
            socialRepo.disconnectPlatform(platformId)
            _socialStatusBanner.value = "تم فصل الحساب ومسح رمز التفويض المحلي."
        }
    }

    fun generateSocialAiText(task: String, platformName: String, topicOrDraft: String, onResult: (String) -> Unit) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        viewModelScope.launch {
            _isSocialBusy.value = true
            socialRepo.generateAiAssist(task, platformName, topicOrDraft)
                .onSuccess { onResult(it) }
                .onFailure { _socialStatusBanner.value = it.localizedMessage }
            _isSocialBusy.value = false
        }
    }

    fun requestSocialConfirmation(
        actionType: String,
        platformId: String,
        platformName: String,
        caption: String,
        mediaUri: String = "",
        scheduledAtMillis: Long = 0L,
        postIdToDelete: String? = null
    ) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        val conn = socialConnections.value.firstOrNull { it.platformId == platformId }
        _pendingSocialConfirmation.value = PendingSocialConfirmation(
            actionType = actionType,
            platformId = platformId,
            platformName = platformName,
            caption = caption,
            targetChatOrAccount = conn?.connectedAccount.orEmpty(),
            mediaUri = mediaUri,
            scheduledAtMillis = scheduledAtMillis,
            postIdToDelete = postIdToDelete
        )
    }

    fun cancelPendingSocialAction() {
        _pendingSocialConfirmation.value = null
    }

    fun confirmPendingSocialAction(activityContext: android.content.Context) {
        if (!requireSignedIn("Sham Social Manager") { _socialStatusBanner.value = it }) return
        val pending = _pendingSocialConfirmation.value ?: return
        _pendingSocialConfirmation.value = null
        viewModelScope.launch {
            _isSocialBusy.value = true
            when (pending.actionType) {
                "delete" -> {
                    pending.postIdToDelete?.let { dao.deleteSocialPost(it) }
                    _socialStatusBanner.value = "تم حذف السجل بعد تأكيدك."
                }
                "schedule" -> {
                    val delayMins = ((pending.scheduledAtMillis - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
                    socialRepo.scheduleSocialPost(
                        platformId = pending.platformId,
                        platformName = pending.platformName,
                        caption = pending.caption,
                        mediaUri = pending.mediaUri,
                        delayMinutes = delayMins
                    ).onSuccess {
                        _socialStatusBanner.value = "تمت جدولة المنشور على ${pending.platformName} بعد $delayMins دقيقة."
                    }
                }
                else -> {
                    socialRepo.executeConfirmedPublish(pending.platformId, pending.caption, pending.mediaUri)
                        .onSuccess { post ->
                            if (post.status == "published") {
                                _socialStatusBanner.value = "تم النشر المباشر على ${pending.platformName} بنجاح."
                            } else {
                                _socialStatusBanner.value = "تم تجهيز المنشور وفتح ${pending.platformName}."
                                socialRepo.launchOfficialShareIntent(
                                    activityContext,
                                    pending.platformId,
                                    pending.targetChatOrAccount,
                                    pending.caption
                                )
                            }
                        }
                        .onFailure { _socialStatusBanner.value = it.localizedMessage }
                }
            }
            _isSocialBusy.value = false
        }
    }

    // --- Local APK Verification (Standalone, no remote manifest server) ---
    fun inspectLocalApkUpdate(uri: Uri) {
        viewModelScope.launch {
            _updateStatus.value = "جارٍ فحص التوقيع وبصمة SHA-256…"
            UpdateManager.inspectAndVerifyApkUri(context, uri)
                .onSuccess { (file, ver) ->
                    val rec = ReleaseRecordEntity(
                        id = UUID.randomUUID().toString(),
                        versionName = ver.versionName,
                        versionCode = ver.versionCode.toInt(),
                        changelog = "حزمة APK محلية (${ver.packageName})",
                        sha256Checksum = ver.sha256Hex,
                        localApkPath = file.absolutePath,
                        signatureVerified = ver.isSignatureValid
                    )
                    dao.upsertRelease(rec)
                    _updateStatus.value = if (ver.isSignatureValid) {
                        "تم التحقق من سلامة وتوقيع APK بنجاح (v${ver.versionName})."
                    } else {
                        "تم فحص الملف (SHA-256: ${ver.sha256Hex.take(16)}...) — توقيع مختلف عن النسخة المثبتة."
                    }
                }
                .onFailure { _updateStatus.value = it.localizedMessage }
        }
    }

    fun installRelease(release: ReleaseRecordEntity) {
        if (release.localApkPath.isNotBlank()) {
            val f = File(release.localApkPath)
            if (f.exists()) {
                UpdateManager.openApkForUserInstall(context, f)
            } else {
                _updateStatus.value = "ملف APK المحلي غير موجود على الجهاز."
            }
        }
    }
}

