package com.example.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.coding.AndroidValidationReport
import com.example.coding.ApkBuildStage
import com.example.coding.ApkBuildState
import com.example.coding.CloudApkBuildClient
import com.example.coding.CodingStudioRepository
import com.example.coding.ExternalAiClient
import com.example.coding.ExternalAiConnection
import com.example.coding.ExternalAiProviderType
import com.example.coding.ExternalConnectionStatus
import com.example.coding.StudioAiOrchestrator
import com.example.coding.StudioApkBuildConfig
import com.example.coding.StudioChatTurn
import com.example.coding.StudioFileOp
import com.example.coding.StudioPendingApproval
import com.example.coding.StudioProject
import com.example.coding.StudioProjectTemplates
import com.example.coding.StudioProjectType
import com.example.coding.StudioTab
import com.example.di.ShamContainer
import com.example.utils.DocumentProcessor
import com.example.utils.MediaStudioProcessor
import com.example.utils.ParsedDocument
import com.example.utils.UpdateManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class CodingStudioViewModel(
    private val container: ShamContainer,
    private val currentUserId: String? = null,
    private val externalAiClient: ExternalAiClient = ExternalAiClient(),
    private val cloudApkBuildClient: CloudApkBuildClient = CloudApkBuildClient(
        context = container.appContext,
        secretVault = container.codingStudioRepository.secretVault
    ),
    private val orchestrator: StudioAiOrchestrator = StudioAiOrchestrator(
        webSearchService = container.webSearchService,
        secretVault = container.codingStudioRepository.secretVault,
        externalAiClient = externalAiClient
    )
) : ViewModel() {

    private val context = container.appContext
    private val repo: CodingStudioRepository = container.codingStudioRepository

    val isGuestMode: Boolean get() = false

    private val _projects = MutableStateFlow<List<StudioProject>>(emptyList())
    val projects: StateFlow<List<StudioProject>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow<StudioProject?>(null)
    val activeProject: StateFlow<StudioProject?> = _activeProject.asStateFlow()

    private val _activeTab = MutableStateFlow(StudioTab.CHAT)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    private val _selectedFilePath = MutableStateFlow<String?>(null)
    val selectedFilePath: StateFlow<String?> = _selectedFilePath.asStateFlow()

    private val _editorDraft = MutableStateFlow("")
    val editorDraft: StateFlow<String> = _editorDraft.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private val _externalConnections = MutableStateFlow<List<ExternalAiConnection>>(emptyList())
    val externalConnections: StateFlow<List<ExternalAiConnection>> = _externalConnections.asStateFlow()

    private val _activeConnectionId = MutableStateFlow<String?>(null)
    val activeConnectionId: StateFlow<String?> = _activeConnectionId.asStateFlow()

    private val _pendingApproval = MutableStateFlow<StudioPendingApproval?>(null)
    val pendingApproval: StateFlow<StudioPendingApproval?> = _pendingApproval.asStateFlow()

    private val _pendingConsentConnection = MutableStateFlow<ExternalAiConnection?>(null)
    val pendingConsentConnection: StateFlow<ExternalAiConnection?> = _pendingConsentConnection.asStateFlow()
    private var queuedInstructionAfterConsent: String? = null

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    private val _attachedDocument = MutableStateFlow<ParsedDocument?>(null)
    val attachedDocument: StateFlow<ParsedDocument?> = _attachedDocument.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _previewHtml = MutableStateFlow<String?>(null)
    val previewHtml: StateFlow<String?> = _previewHtml.asStateFlow()

    private val _androidValidation = MutableStateFlow<AndroidValidationReport?>(null)
    val androidValidation: StateFlow<AndroidValidationReport?> = _androidValidation.asStateFlow()

    private val _previewConsoleLogs = MutableStateFlow<List<String>>(emptyList())
    val previewConsoleLogs: StateFlow<List<String>> = _previewConsoleLogs.asStateFlow()

    private val _apkBuildState = MutableStateFlow(ApkBuildState())
    val apkBuildState: StateFlow<ApkBuildState> = _apkBuildState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var activeBuildJob: Job? = null

    init {
        viewModelScope.launch {
            bootstrapWorkspace()
        }
    }

    private suspend fun bootstrapWorkspace() {
        runCatching {
            val legacyNotes = container.dao.observeNotes().first()
                .filter { it.category == CODING_PROJECT_CATEGORY }
            legacyNotes.forEach { repo.importLegacyNoteIfMissing(it) }
        }
        val loadedProjects = repo.listProjects()
        if (loadedProjects.isEmpty()) {
            val starter = repo.createProject(
                name = "تطبيق شام التفاعلي",
                type = StudioProjectType.WEB_APP,
                description = "مشروع ويب تفاعلي جاهز للمعاينة والتطوير الفوري"
            )
            setProjectActive(starter)
            _projects.value = listOf(starter)
        } else {
            _projects.value = loadedProjects
            setProjectActive(loadedProjects.first())
        }
        _externalConnections.value = repo.listExternalConnections()
    }

    private fun requireSignedIn(@Suppress("UNUSED_PARAMETER") actionName: String = "استوديو البرمجة"): Boolean = true

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun selectTab(tab: StudioTab) {
        _activeTab.value = tab
        if (tab == StudioTab.PREVIEW) {
            refreshLivePreview()
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val proj = repo.getProject(projectId) ?: return@launch
            setProjectActive(proj)
            _activeTab.value = StudioTab.CHAT
            _statusBanner.value = "تم فتح مشروع «${proj.name}»."
        }
    }

    fun createNewProject(name: String, type: StudioProjectType, description: String = "") {
        if (!requireSignedIn("إنشاء مشروع")) return
        viewModelScope.launch {
            val created = repo.createProject(name, type, description)
            refreshProjectList(created.id)
            _activeTab.value = StudioTab.CHAT
            _statusBanner.value = "تم إنشاء مشروع «${created.name}» (${type.arabicLabel})."
        }
    }

    fun createProjectFromTemplate(templateId: String, name: String) {
        if (!requireSignedIn("إنشاء مشروع من قالب")) return
        val template = StudioProjectTemplates.starterTemplates.firstOrNull { it.id == templateId } ?: return
        viewModelScope.launch {
            val finalName = name.trim().ifBlank { template.titleAr }
            val created = repo.createProject(finalName, template.projectType, template.subtitleAr)
            val templateFiles = StudioProjectTemplates.createTemplateFiles(template.id, finalName)
            val saved = repo.saveProject(created.copy(files = templateFiles))
            refreshProjectList(saved.id)
            _activeTab.value = StudioTab.PREVIEW
            _statusBanner.value = "تم إنشاء مشروع «${saved.name}» من قالب ${template.titleAr}."
        }
    }

    fun renameActiveProject(newName: String) {
        if (!requireSignedIn("إعادة تسمية المشروع")) return
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            repo.renameProject(current.id, newName)?.let { updated ->
                refreshProjectList(updated.id)
                _statusBanner.value = "تمت إعادة التسمية إلى «${updated.name}»."
            }
        }
    }

    fun duplicateProject(projectId: String) {
        if (!requireSignedIn("تكرار المشروع")) return
        viewModelScope.launch {
            repo.duplicateProject(projectId)?.let { copy ->
                refreshProjectList(copy.id)
                _statusBanner.value = "تم تكرار المشروع: «${copy.name}»."
            }
        }
    }

    fun deleteProject(projectId: String) {
        if (!requireSignedIn("حذف المشروع")) return
        viewModelScope.launch {
            repo.deleteProject(projectId)
            val remaining = repo.listProjects()
            if (remaining.isEmpty()) {
                val fresh = repo.createProject("مشروع جديد", StudioProjectType.ANDROID_APP)
                _projects.value = listOf(fresh)
                setProjectActive(fresh)
            } else {
                _projects.value = remaining
                if (_activeProject.value?.id == projectId) {
                    setProjectActive(remaining.first())
                }
            }
            _statusBanner.value = "تم حذف المشروع."
        }
    }

    // --- File Selection & Editor ---
    fun selectFile(path: String) {
        val proj = _activeProject.value ?: return
        val file = proj.files.firstOrNull { it.path == path } ?: return
        _selectedFilePath.value = file.path
        _editorDraft.value = file.content
        _hasUnsavedChanges.value = false
    }

    fun updateEditorDraft(newContent: String) {
        _editorDraft.value = newContent
        val currentFile = _activeProject.value?.files?.firstOrNull { it.path == _selectedFilePath.value }
        _hasUnsavedChanges.value = currentFile?.content != newContent
    }

    fun saveEditorChanges() {
        if (!requireSignedIn("حفظ التعديلات")) return
        val proj = _activeProject.value ?: return
        val path = _selectedFilePath.value ?: return
        val draft = _editorDraft.value
        viewModelScope.launch {
            repo.upsertFile(proj.id, path, draft, modifiedByAi = false)?.let { updated ->
                _hasUnsavedChanges.value = false
                refreshProjectList(updated.id)
                refreshLivePreview(updated)
                _statusBanner.value = "تم حفظ $path"
            }
        }
    }

    fun addNewFile(relativePath: String, initialContent: String = "") {
        if (!requireSignedIn("إضافة ملف")) return
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                val safePath = repo.sanitizeRelativePath(relativePath)
                repo.upsertFile(proj.id, safePath, initialContent, modifiedByAi = false)
            }.onSuccess { updated ->
                if (updated != null) {
                    refreshProjectList(updated.id)
                    selectFile(repo.sanitizeRelativePath(relativePath))
                    _statusBanner.value = "تمت إضافة الملف بنجاح."
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage
            }
        }
    }

    fun deleteFileConfirmed(relativePath: String) {
        if (!requireSignedIn("حذف ملف")) return
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            repo.deleteFile(proj.id, relativePath)?.let { updated ->
                refreshProjectList(updated.id)
                _statusBanner.value = "تم حذف $relativePath"
            }
        }
    }

    fun restoreRevision(revisionId: String) {
        if (!requireSignedIn("استعادة نسخة")) return
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            repo.restoreRevision(proj.id, revisionId)?.let { updated ->
                refreshProjectList(updated.id)
                refreshLivePreview(updated)
                _statusBanner.value = "تمت استعادة النسخة السابقة بنجاح."
            }
        }
    }

    fun exportActiveProjectZip() {
        if (!requireSignedIn("تصدير المشروع")) return
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            repo.exportProjectZip(proj)
                .onSuccess { zipFile ->
                    _statusBanner.value = "تم تصدير الحزمة: ${zipFile.name}"
                    DocumentProcessor.shareFile(context, zipFile, "application/zip")
                }
                .onFailure { err ->
                    _statusBanner.value = "تعذر تصدير ZIP: ${err.localizedMessage}"
                }
        }
    }

    fun importProjectZip(uri: Uri) {
        if (!requireSignedIn("استيراد مشروع ZIP")) return
        viewModelScope.launch {
            val docName = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                }
            }.getOrNull().orEmpty().ifBlank { "مشروع مستورد" }

            repo.importProjectFromZipUri(uri, docName)
                .onSuccess { imported ->
                    refreshProjectList(imported.id)
                    _activeTab.value = StudioTab.FILES
                    _statusBanner.value = "تم استيراد «${imported.name}» (${imported.files.size} ملفاً)."
                }
                .onFailure { err ->
                    _statusBanner.value = "تعذر استيراد ZIP: ${err.localizedMessage ?: "أرشيف غير صالح"}"
                }
        }
    }

    // --- Attachments & Preview Console ---
    fun attachImageUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri, maxDim = 1200)
            if (bmp != null) {
                _attachedBitmap.value = bmp
                _statusBanner.value = "تم إرفاق صورة مرجعية مع الطلب."
            } else {
                _statusBanner.value = "تعذر قراءة الصورة المرفقة."
            }
        }
    }

    fun attachDocumentUri(uri: Uri) {
        viewModelScope.launch {
            DocumentProcessor.readDocumentFromUri(context, uri)
                .onSuccess { doc ->
                    _attachedDocument.value = doc
                    if (doc.pdfPreviewBitmaps.isNotEmpty() && _attachedBitmap.value == null) {
                        _attachedBitmap.value = doc.pdfPreviewBitmaps.first()
                    }
                    _statusBanner.value = "تم إرفاق ملف: ${doc.fileName}"
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun clearAttachments() {
        _attachedBitmap.value = null
        _attachedDocument.value = null
    }

    fun appendPreviewConsoleLog(level: String, message: String) {
        val formatted = "[$level] $message"
        _previewConsoleLogs.value = (_previewConsoleLogs.value + formatted).takeLast(40)
    }

    fun clearPreviewConsole() {
        _previewConsoleLogs.value = emptyList()
    }

    fun refreshLivePreview(projectOverride: StudioProject? = null) {
        val proj = projectOverride ?: _activeProject.value ?: return
        _previewHtml.value = StudioProjectTemplates.buildWebPreviewHtml(proj.files)
        if (proj.type == StudioProjectType.ANDROID_APP) {
            _androidValidation.value = cloudApkBuildClient.validateAndroidProject(proj)
        } else {
            _androidValidation.value = null
        }
    }

    // --- Assistant Switcher & Chat Editing ---
    fun selectAssistant(connectionId: String?) {
        _activeConnectionId.value = connectionId
    }

    fun sendStudioPrompt(rawInstruction: String) {
        if (!requireSignedIn("البرمجة بالذكاء الاصطناعي")) return
        val instruction = rawInstruction.trim()
        val proj = _activeProject.value ?: return
        if (instruction.isEmpty() || _isAiBusy.value) return

        val selectedExternal = _activeConnectionId.value?.let { id ->
            _externalConnections.value.firstOrNull { it.id == id }
        }
        if (selectedExternal != null && !selectedExternal.consentToSendProjectFiles) {
            queuedInstructionAfterConsent = instruction
            _pendingConsentConnection.value = selectedExternal
            return
        }
        executeStudioPrompt(proj, instruction, selectedExternal)
    }

    fun grantConsentForPendingExternalConnection() {
        val conn = _pendingConsentConnection.value ?: return
        val queued = queuedInstructionAfterConsent
        _pendingConsentConnection.value = null
        queuedInstructionAfterConsent = null
        viewModelScope.launch {
            val updated = conn.copy(consentToSendProjectFiles = true)
            repo.saveExternalConnection(updated, rawApiKeyIfChanged = null)
            _externalConnections.value = repo.listExternalConnections()
            if (!queued.isNullOrBlank()) {
                _activeProject.value?.let { proj ->
                    executeStudioPrompt(proj, queued, updated)
                }
            }
        }
    }

    fun dismissConsentPrompt() {
        _pendingConsentConnection.value = null
        queuedInstructionAfterConsent = null
    }

    private fun executeStudioPrompt(
        projectSnapshot: StudioProject,
        instruction: String,
        externalConn: ExternalAiConnection?
    ) {
        val attachmentLabel = buildList {
            if (_attachedBitmap.value != null) add("صورة مرجعية")
            _attachedDocument.value?.let { add(it.fileName) }
        }.joinToString(" + ").takeIf { it.isNotBlank() }

        val userTurn = StudioChatTurn(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = instruction,
            attachmentSummary = attachmentLabel
        )
        val assistantLabel = externalConn?.let { "${it.displayName} (${it.selectedModel})" } ?: "Sham AI"

        viewModelScope.launch {
            _isAiBusy.value = true
            val withUserTurn = repo.saveProject(
                projectSnapshot.copy(chatHistory = projectSnapshot.chatHistory + userTurn)
            )
            refreshProjectList(withUserTurn.id)

            val result = orchestrator.generateProjectEdit(
                project = withUserTurn,
                activeFilePath = _selectedFilePath.value,
                userInstruction = instruction,
                attachedBitmap = _attachedBitmap.value,
                attachedDocText = _attachedDocument.value?.extractedText,
                externalConnection = externalConn
            )
            clearAttachments()

            result.onSuccess { plan ->
                val latestProj = repo.getProject(withUserTurn.id) ?: withUserTurn
                if (plan.operations.isEmpty()) {
                    val replyTurn = StudioChatTurn(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        text = plan.assistantReply,
                        assistantLabel = assistantLabel
                    )
                    val saved = repo.saveProject(latestProj.copy(chatHistory = latestProj.chatHistory + replyTurn))
                    refreshProjectList(saved.id)
                } else {
                    val (needsApproval, reason) = repo.evaluateRequiresApproval(
                        project = latestProj,
                        ops = plan.operations,
                        modelRequestedApproval = plan.requiresApprovalByModel
                    )
                    if (needsApproval) {
                        _pendingApproval.value = StudioPendingApproval(
                            assistantLabel = assistantLabel,
                            assistantReply = plan.assistantReply,
                            summary = plan.summary,
                            reason = plan.approvalReason.ifBlank { reason },
                            operations = plan.operations
                        )
                    } else {
                        commitOperationsToProject(
                            project = latestProj,
                            ops = plan.operations,
                            replyText = plan.assistantReply,
                            summary = plan.summary,
                            assistantLabel = assistantLabel
                        )
                    }
                }
            }.onFailure { err ->
                val latestProj = repo.getProject(withUserTurn.id) ?: withUserTurn
                val errTurn = StudioChatTurn(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = err.localizedMessage ?: "تعذر إتمام الطلب مع المساعد.",
                    assistantLabel = assistantLabel,
                    isError = true
                )
                val saved = repo.saveProject(latestProj.copy(chatHistory = latestProj.chatHistory + errTurn))
                refreshProjectList(saved.id)
            }
            _isAiBusy.value = false
        }
    }

    fun approvePendingChanges() {
        if (!requireSignedIn("اعتماد التعديلات")) return
        val pending = _pendingApproval.value ?: return
        val proj = _activeProject.value ?: return
        _pendingApproval.value = null
        viewModelScope.launch {
            commitOperationsToProject(
                project = proj,
                ops = pending.operations,
                replyText = pending.assistantReply,
                summary = pending.summary,
                assistantLabel = pending.assistantLabel
            )
        }
    }

    fun rejectPendingChanges() {
        val pending = _pendingApproval.value ?: return
        val proj = _activeProject.value ?: return
        _pendingApproval.value = null
        viewModelScope.launch {
            val turn = StudioChatTurn(
                id = UUID.randomUUID().toString(),
                role = "system",
                text = "تم إلغاء التعديلات المقترحة (${pending.operations.size} ملفات) بناءً على طلبك.",
                assistantLabel = pending.assistantLabel
            )
            val saved = repo.saveProject(proj.copy(chatHistory = proj.chatHistory + turn))
            refreshProjectList(saved.id)
        }
    }

    private suspend fun commitOperationsToProject(
        project: StudioProject,
        ops: List<StudioFileOp>,
        replyText: String,
        summary: String,
        assistantLabel: String
    ) {
        val updated = repo.applyOperationsWithSnapshot(
            projectId = project.id,
            operations = ops,
            revisionLabel = summary.ifBlank { "تعديل عبر $assistantLabel" },
            revisionSummary = "شمل ${ops.size} ملفات: ${ops.joinToString { it.path }}"
        ) ?: return
        val paths = ops.map { it.path }
        val aiTurn = StudioChatTurn(
            id = UUID.randomUUID().toString(),
            role = "assistant",
            text = replyText,
            assistantLabel = assistantLabel,
            modifiedPaths = paths
        )
        val saved = repo.saveProject(updated.copy(chatHistory = updated.chatHistory + aiTurn))
        refreshProjectList(saved.id)
        ops.firstOrNull()?.path?.let { firstModified ->
            if (saved.files.any { it.path == firstModified }) selectFile(firstModified)
        }
        refreshLivePreview(saved)
    }

    // --- External AI Connections ---
    fun saveExternalConnection(
        existingId: String?,
        providerType: ExternalAiProviderType,
        displayName: String,
        baseUrl: String,
        rawApiKey: String,
        selectedModel: String,
        consentForFiles: Boolean
    ) {
        if (!requireSignedIn("اتصالات الذكاء الخارجي")) return
        viewModelScope.launch {
            val existing = _externalConnections.value.firstOrNull { it.id == existingId }
            val cleanBase = baseUrl.trim().ifBlank { providerType.defaultBaseUrl }
            val validationRes = runCatching { externalAiClient.validateEndpointUrl(cleanBase) }
            if (validationRes.isFailure) {
                _statusBanner.value = validationRes.exceptionOrNull()?.localizedMessage
                return@launch
            }
            val conn = ExternalAiConnection(
                id = existing?.id ?: UUID.randomUUID().toString(),
                providerType = providerType,
                displayName = displayName.trim().ifBlank { providerType.arabicTitle },
                baseUrl = validationRes.getOrThrow(),
                encryptedApiKey = existing?.encryptedApiKey.orEmpty(),
                availableModels = existing?.availableModels?.ifEmpty { listOf(providerType.defaultModel) }
                    ?: listOf(selectedModel.ifBlank { providerType.defaultModel }),
                selectedModel = selectedModel.trim().ifBlank { providerType.defaultModel },
                status = existing?.status ?: ExternalConnectionStatus.UNTESTED,
                lastStatusDetail = existing?.lastStatusDetail.orEmpty(),
                lastCheckedAt = existing?.lastCheckedAt ?: 0L,
                consentToSendProjectFiles = consentForFiles
            )
            repo.saveExternalConnection(conn, rawApiKey.takeIf { it.isNotBlank() })
                .onSuccess { saved ->
                    _externalConnections.value = repo.listExternalConnections()
                    _statusBanner.value = "تم حفظ المساعد الخارجي (${saved.displayName}) مشفراً على الجهاز."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage
                }
        }
    }

    fun testExternalConnection(connectionId: String) {
        if (!requireSignedIn("اختبار الاتصال")) return
        val conn = _externalConnections.value.firstOrNull { it.id == connectionId } ?: return
        viewModelScope.launch {
            _isTestingConnection.value = true
            val rawKey = repo.secretVault.decryptSecret(conn.encryptedApiKey).getOrDefault("")
            val testRes = externalAiClient.testConnectionAndFetchModels(
                providerType = conn.providerType,
                baseUrl = conn.baseUrl,
                rawApiKey = rawKey
            )
            testRes.onSuccess { result ->
                val updated = conn.copy(
                    status = if (result.connected) ExternalConnectionStatus.CONNECTED else ExternalConnectionStatus.FAILED,
                    availableModels = result.models.ifEmpty { conn.availableModels },
                    selectedModel = if (conn.selectedModel in result.models) conn.selectedModel
                    else result.models.firstOrNull() ?: conn.selectedModel,
                    lastStatusDetail = result.statusDetail,
                    lastCheckedAt = System.currentTimeMillis()
                )
                repo.saveExternalConnection(updated, rawApiKeyIfChanged = null)
                _externalConnections.value = repo.listExternalConnections()
                _statusBanner.value = result.statusDetail
            }.onFailure { err ->
                val updated = conn.copy(
                    status = ExternalConnectionStatus.FAILED,
                    lastStatusDetail = err.localizedMessage ?: "فشل الاختبار",
                    lastCheckedAt = System.currentTimeMillis()
                )
                repo.saveExternalConnection(updated, rawApiKeyIfChanged = null)
                _externalConnections.value = repo.listExternalConnections()
                _statusBanner.value = updated.lastStatusDetail
            }
            _isTestingConnection.value = false
        }
    }

    fun updateConnectionModel(connectionId: String, modelId: String) {
        val conn = _externalConnections.value.firstOrNull { it.id == connectionId } ?: return
        viewModelScope.launch {
            repo.saveExternalConnection(conn.copy(selectedModel = modelId), rawApiKeyIfChanged = null)
            _externalConnections.value = repo.listExternalConnections()
        }
    }

    fun deleteExternalConnection(connectionId: String) {
        viewModelScope.launch {
            repo.deleteExternalConnection(connectionId)
            if (_activeConnectionId.value == connectionId) _activeConnectionId.value = null
            _externalConnections.value = repo.listExternalConnections()
            _statusBanner.value = "تم حذف اتصال المساعد الخارجي."
        }
    }

    fun maskStoredKey(encryptedKey: String): String =
        repo.secretVault.decryptSecret(encryptedKey).map { repo.secretVault.maskSecret(it) }.getOrDefault("مشفر")

    // --- Cloud APK Build ---
    fun saveApkBuildConfig(
        config: StudioApkBuildConfig,
        rawBackendTokenIfChanged: String?,
        rawSigningPasswordIfChanged: String?
    ) {
        if (!requireSignedIn("إعدادات بناء APK")) return
        val proj = _activeProject.value ?: return
        viewModelScope.launch {
            val encToken = if (!rawBackendTokenIfChanged.isNullOrBlank()) {
                repo.secretVault.encryptSecret(rawBackendTokenIfChanged).getOrElse {
                    _statusBanner.value = it.localizedMessage
                    return@launch
                }
            } else config.encryptedBackendToken

            val encPass = if (!rawSigningPasswordIfChanged.isNullOrBlank()) {
                repo.secretVault.encryptSecret(rawSigningPasswordIfChanged).getOrElse {
                    _statusBanner.value = it.localizedMessage
                    return@launch
                }
            } else config.encryptedSigningPassword

            val finalCfg = config.copy(
                encryptedBackendToken = encToken,
                encryptedSigningPassword = encPass
            )
            var updatedFiles = proj.files
            if (proj.type == StudioProjectType.ANDROID_APP) {
                updatedFiles = proj.files.map { f ->
                    when {
                        f.path.equals("app/build.gradle.kts", ignoreCase = true) -> {
                            val patched = f.content
                                .replace(Regex("applicationId\\s*=\\s*\"[^\"]+\""), "applicationId = \"${finalCfg.applicationId}\"")
                                .replace(Regex("versionCode\\s*=\\s*\\d+"), "versionCode = ${finalCfg.versionCode}")
                                .replace(Regex("versionName\\s*=\\s*\"[^\"]+\""), "versionName = \"${finalCfg.versionName}\"")
                                .replace(Regex("targetSdk\\s*=\\s*\\d+"), "targetSdk = ${finalCfg.targetSdk}")
                                .replace(Regex("minSdk\\s*=\\s*\\d+"), "minSdk = ${finalCfg.minSdk}")
                            f.copy(content = patched, lastModifiedAt = System.currentTimeMillis())
                        }
                        f.path.endsWith("res/values/strings.xml", ignoreCase = true) -> {
                            val escName = finalCfg.appName.replace("<", "&lt;").replace("&", "&amp;")
                            val patched = f.content.replace(
                                Regex("<string\\s+name=\"app_name\">.*?</string>"),
                                "<string name=\"app_name\">$escName</string>"
                            )
                            f.copy(content = patched, lastModifiedAt = System.currentTimeMillis())
                        }
                        else -> f
                    }
                }
            }
            val saved = repo.saveProject(proj.copy(name = finalCfg.appName.ifBlank { proj.name }, files = updatedFiles, apkConfig = finalCfg))
            refreshProjectList(saved.id)
            refreshLivePreview(saved)
            _statusBanner.value = "تم حفظ إعدادات بناء APK بنجاح."
        }
    }

    fun startCloudApkBuild() {
        if (!requireSignedIn("بناء حزمة APK")) return
        val proj = _activeProject.value ?: return
        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            cloudApkBuildClient.startCloudApkBuild(proj).collect { state ->
                _apkBuildState.value = state
            }
        }
    }

    fun installOrShareBuiltApk(installDirectly: Boolean) {
        val path = _apkBuildState.value.downloadedApkPath ?: return
        val file = File(path)
        if (!file.exists()) {
            _statusBanner.value = "ملف APK غير موجود على القرص."
            return
        }
        if (installDirectly) {
            val launched = UpdateManager.openApkForUserInstall(context, file)
            if (!launched) _statusBanner.value = "تعذر فتح مثبّت الحزم؛ يمكنك مشاركة الملف أو حفظه."
        } else {
            DocumentProcessor.shareFile(context, file, "application/vnd.android.package-archive")
        }
    }

    fun resetApkBuildState() {
        activeBuildJob?.cancel()
        _apkBuildState.value = ApkBuildState()
    }

    private suspend fun refreshProjectList(selectedId: String) {
        val list = repo.listProjects()
        _projects.value = list
        list.firstOrNull { it.id == selectedId }?.let { setProjectActive(it) }
    }

    private fun setProjectActive(project: StudioProject) {
        _activeProject.value = project
        val currentSel = _selectedFilePath.value
        val targetFile = project.files.firstOrNull { it.path == currentSel }
            ?: project.files.firstOrNull { it.path == project.type.defaultMainFile }
            ?: project.files.firstOrNull()
        _selectedFilePath.value = targetFile?.path
        _editorDraft.value = targetFile?.content.orEmpty()
        _hasUnsavedChanges.value = false
        refreshLivePreview(project)
    }
}
