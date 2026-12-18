package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.coding.StudioChatTurn
import com.example.coding.StudioFileOpAction
import com.example.coding.StudioPendingApproval
import com.example.coding.StudioProject
import com.example.coding.StudioTab
import com.example.ui.components.AnimatedBrandWatermark
import com.example.ui.components.ApkCloudBuildDialog
import com.example.ui.components.ExternalAiManagerDialog
import com.example.ui.components.ExternalConsentDialog
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.StudioDiffViewerDialog
import com.example.ui.components.StudioFilesAndSnapshotsPane
import com.example.ui.components.StudioLivePreviewPane
import com.example.ui.components.StudioProjectsManagerDialog
import com.example.ui.components.WatermarkVariant
import com.example.ui.theme.ShamAiBubbleDark
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamUserBubbleGreen
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.CodingStudioViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodingStudioScreen(
    viewModel: CodingStudioViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val selectedFilePath by viewModel.selectedFilePath.collectAsStateWithLifecycle()
    val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsStateWithLifecycle()
    val externalConnections by viewModel.externalConnections.collectAsStateWithLifecycle()
    val activeConnectionId by viewModel.activeConnectionId.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val pendingConsent by viewModel.pendingConsentConnection.collectAsStateWithLifecycle()
    val attachedBitmap by viewModel.attachedBitmap.collectAsStateWithLifecycle()
    val attachedDoc by viewModel.attachedDocument.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val isTestingConn by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val previewHtml by viewModel.previewHtml.collectAsStateWithLifecycle()
    val androidReport by viewModel.androidValidation.collectAsStateWithLifecycle()
    val consoleLogs by viewModel.previewConsoleLogs.collectAsStateWithLifecycle()
    val apkBuildState by viewModel.apkBuildState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var showProjectsDialog by remember { mutableStateOf(false) }
    var showExternalAiDialog by remember { mutableStateOf(false) }
    var showApkDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::attachImageUri)
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::attachDocumentUri)
    }
    val zipImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importProjectZip)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
    ) {
        // Top Studio Header
        Surface(color = ShamSurfaceDark, tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("studio_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showProjectsDialog = true }
                            .testTag("studio_project_header")
                    ) {
                        Text(
                            text = activeProject?.name ?: "استوديو البرمجة",
                            style = MaterialTheme.typography.titleMedium,
                            color = ShamSilverBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeProject?.type?.arabicLabel ?: ""} • ${activeProject?.files?.size ?: 0} ملفات",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamEmerald,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { showProjectsDialog = true }, modifier = Modifier.testTag("studio_projects_button")) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = "إدارة المشاريع", tint = ShamSilverBright)
                    }
                    IconButton(onClick = { showExternalAiDialog = true }, modifier = Modifier.testTag("studio_external_ai_button")) {
                        Icon(Icons.Outlined.Hub, contentDescription = "ربط مساعد خارجي", tint = ShamBlue)
                    }
                    IconButton(onClick = { showApkDialog = true }, modifier = Modifier.testTag("studio_apk_build_button")) {
                        Icon(Icons.Outlined.Android, contentDescription = "إنشاء APK", tint = ShamEmerald)
                    }
                    IconButton(
                        onClick = { zipImportLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        modifier = Modifier.testTag("studio_header_import_zip_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = "استيراد مشروع ZIP", tint = ShamEmerald)
                    }
                    IconButton(onClick = viewModel::exportActiveProjectZip, modifier = Modifier.testTag("studio_export_zip_button")) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = "تصدير ZIP", tint = ShamSilverBright)
                    }
                }

                // Assistant Switcher Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = activeConnectionId == null,
                        onClick = { viewModel.selectAssistant(null) },
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Sham AI (مدمج)") },
                        modifier = Modifier.testTag("studio_assistant_sham")
                    )
                    externalConnections.forEach { conn ->
                        FilterChip(
                            selected = activeConnectionId == conn.id,
                            onClick = { viewModel.selectAssistant(conn.id) },
                            leadingIcon = { Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("${conn.displayName} • ${conn.selectedModel}") },
                            modifier = Modifier.testTag("studio_assistant_${conn.id}")
                        )
                    }
                    OutlinedButton(
                        onClick = { showExternalAiDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp).testTag("studio_connect_external_chip")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نموذج محلي / مستقل", fontSize = 12.sp)
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = activeTab.index,
                    containerColor = ShamSurfaceDark,
                    contentColor = ShamEmerald
                ) {
                    StudioTab.entries.forEach { tab ->
                        Tab(
                            selected = activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            text = { Text(tab.arabicLabel, maxLines = 1) },
                            modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        statusBanner?.let { banner ->
            Surface(color = ShamEmerald.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearStatusBanner, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق التنبيه", tint = ShamEmerald, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        val currentProj = activeProject
        if (currentProj == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ShamEmerald)
            }
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedBrandWatermark(
                    variant = WatermarkVariant.CORNER_BADGE,
                    size = 24.dp,
                    showLabel = true,
                    opacity = 0.08f,
                    playEntrance = false,
                    testTagName = "coding_workspace_watermark",
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
                when (activeTab) {
                    StudioTab.CHAT -> StudioChatPane(
                        project = currentProj,
                        isBusy = isAiBusy,
                        pendingApproval = pendingApproval,
                        hasImageAttachment = attachedBitmap != null,
                        attachedDocName = attachedDoc?.fileName,
                        onSendPrompt = viewModel::sendStudioPrompt,
                        onApprovePending = viewModel::approvePendingChanges,
                        onRejectPending = viewModel::rejectPendingChanges,
                        onOpenModifiedFile = { path ->
                            viewModel.selectFile(path)
                            viewModel.selectTab(StudioTab.FILES)
                        },
                        onPickImage = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onPickDoc = { docPicker.launch(arrayOf("*/*")) },
                        onClearAttachments = viewModel::clearAttachments
                    )

                    StudioTab.PREVIEW -> StudioLivePreviewPane(
                        project = currentProj,
                        previewHtml = previewHtml,
                        androidReport = androidReport,
                        consoleLogs = consoleLogs,
                        onRefreshPreview = { viewModel.refreshLivePreview() },
                        onConsoleLog = viewModel::appendPreviewConsoleLog,
                        onClearConsole = viewModel::clearPreviewConsole,
                        onOpenApkBuilder = { showApkDialog = true },
                        onExportZip = viewModel::exportActiveProjectZip
                    )

                    StudioTab.FILES -> StudioFilesAndSnapshotsPane(
                        project = currentProj,
                        selectedFilePath = selectedFilePath,
                        editorDraft = editorDraft,
                        hasUnsavedChanges = hasUnsavedChanges,
                        onSelectFile = viewModel::selectFile,
                        onEditorDraftChange = viewModel::updateEditorDraft,
                        onSaveEditor = viewModel::saveEditorChanges,
                        onAddNewFile = viewModel::addNewFile,
                        onDeleteFile = viewModel::deleteFileConfirmed,
                        onRestoreRevision = viewModel::restoreRevision,
                        onExportZip = viewModel::exportActiveProjectZip,
                        onImportZip = { zipImportLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                    )
                }
            }
        }
    }

    if (showProjectsDialog) {
        StudioProjectsManagerDialog(
            projects = projects,
            activeProjectId = activeProject?.id,
            onCreateProject = viewModel::createNewProject,
            onOpenProject = viewModel::openProject,
            onRenameProject = viewModel::renameActiveProject,
            onDuplicateProject = viewModel::duplicateProject,
            onDeleteProject = viewModel::deleteProject,
            onCreateFromTemplate = viewModel::createProjectFromTemplate,
            onDismiss = { showProjectsDialog = false }
        )
    }

    if (showExternalAiDialog) {
        ExternalAiManagerDialog(
            connections = externalConnections,
            activeConnectionId = activeConnectionId,
            isTesting = isTestingConn,
            maskKeyFn = viewModel::maskStoredKey,
            onSelectActive = viewModel::selectAssistant,
            onSaveConnection = viewModel::saveExternalConnection,
            onTestConnection = viewModel::testExternalConnection,
            onSelectModel = viewModel::updateConnectionModel,
            onDeleteConnection = viewModel::deleteExternalConnection,
            onDismiss = { showExternalAiDialog = false }
        )
    }

    pendingConsent?.let { conn ->
        ExternalConsentDialog(
            connection = conn,
            onApprove = viewModel::grantConsentForPendingExternalConnection,
            onDismiss = viewModel::dismissConsentPrompt
        )
    }

    if (showApkDialog && activeProject != null) {
        ApkCloudBuildDialog(
            project = activeProject!!,
            buildState = apkBuildState,
            onSaveConfig = viewModel::saveApkBuildConfig,
            onStartBuild = viewModel::startCloudApkBuild,
            onInstallApk = { viewModel.installOrShareBuiltApk(installDirectly = true) },
            onShareApk = { viewModel.installOrShareBuiltApk(installDirectly = false) },
            onExportZip = viewModel::exportActiveProjectZip,
            onDismiss = { showApkDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioChatPane(
    project: StudioProject,
    isBusy: Boolean,
    pendingApproval: StudioPendingApproval?,
    hasImageAttachment: Boolean,
    attachedDocName: String?,
    onSendPrompt: (String) -> Unit,
    onApprovePending: () -> Unit,
    onRejectPending: () -> Unit,
    onOpenModifiedFile: (String) -> Unit,
    onPickImage: () -> Unit,
    onPickDoc: () -> Unit,
    onClearAttachments: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var showPendingDiff by remember { mutableStateOf(false) }
    val quickPrompts = remember(project.type) {
        listOf(
            "أضف صفحة أو ميزة جديدة احترافية",
            "حسّن التصميم والألوان والتنسيق",
            "افحص الكود وأصلح أي أخطاء",
            "اشرح بنية المشروع الحالية"
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(project.chatHistory, key = { it.id }) { turn ->
                StudioChatBubble(turn = turn, onOpenFile = onOpenModifiedFile)
            }

            if (project.chatHistory.size <= 1) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPrompts.forEach { qp ->
                            OutlinedButton(onClick = { inputText = qp }) {
                                Text(qp, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (pendingApproval != null) {
                item {
                    ShamGlassCard(modifier = Modifier.testTag("studio_approval_card")) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ShamWarning)
                                Text("تعديلات تتطلب موافقتك قبل التطبيق", style = MaterialTheme.typography.titleSmall, color = ShamWarning)
                            }
                            Text(pendingApproval.reason, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            pendingApproval.operations.forEach { op ->
                                Text("• ${op.action.name}: ${op.path}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                            }
                            OutlinedButton(
                                onClick = { showPendingDiff = true },
                                modifier = Modifier.fillMaxWidth().testTag("studio_pending_diff_btn")
                            ) {
                                Text("مقارنة الفروقات قبل الاعتماد")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onApprovePending,
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier.weight(1f).testTag("studio_approve_changes_button")
                                ) {
                                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اعتماد وتطبيق")
                                }
                                OutlinedButton(onClick = onRejectPending, modifier = Modifier.weight(1f)) {
                                    Text("إلغاء", color = ShamError)
                                }
                            }
                        }
                    }
                }
            }

            if (isBusy) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ShamEmerald, strokeWidth = 2.dp)
                        Text("المساعد يحلل ملفات المشروع ويكتب التعديلات…", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                }
            }
        }

        HorizontalDivider(color = ShamEmerald.copy(alpha = 0.16f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ShamSurfaceDark)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasImageAttachment || attachedDocName != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(color = ShamEmerald.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = buildString {
                                if (hasImageAttachment) append("صورة مرفقة")
                                if (hasImageAttachment && attachedDocName != null) append(" + ")
                                if (attachedDocName != null) append(attachedDocName)
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamEmerald
                        )
                    }
                    TextButton(onClick = onClearAttachments) { Text("إزالة") }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onPickImage, modifier = Modifier.testTag("studio_attach_image_button")) {
                    Icon(Icons.Outlined.Image, contentDescription = "إرفاق صورة", tint = ShamBlue)
                }
                IconButton(onClick = onPickDoc, modifier = Modifier.testTag("studio_attach_file_button")) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = "إرفاق ملف", tint = ShamEmerald)
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("اكتب طلبك لتطوير المشروع…") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f).testTag("studio_chat_input")
                )
                IconButton(
                    onClick = {
                        val toSend = inputText
                        if (toSend.isNotBlank()) {
                            inputText = ""
                            onSendPrompt(toSend)
                        }
                    },
                    enabled = !isBusy && inputText.isNotBlank(),
                    modifier = Modifier.testTag("studio_chat_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "إرسال",
                        tint = if (inputText.isNotBlank() && !isBusy) ShamEmerald else ShamSilverMuted
                    )
                }
            }
        }
    }

    if (showPendingDiff && pendingApproval != null) {
        val beforeMap = remember(project.files) { project.files.associate { it.path to it.content } }
        val afterMap = remember(beforeMap, pendingApproval) {
            beforeMap.toMutableMap().apply {
                pendingApproval.operations.forEach { op ->
                    if (op.action == StudioFileOpAction.DELETE) remove(op.path)
                    else put(op.path, op.content)
                }
            }
        }
        StudioDiffViewerDialog(
            title = "معاينة التعديلات المقترحة",
            beforeFiles = beforeMap,
            afterFiles = afterMap,
            onDismiss = { showPendingDiff = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioChatBubble(
    turn: StudioChatTurn,
    onOpenFile: (String) -> Unit
) {
    val isUser = turn.role == "user"
    val bgColor = when {
        isUser -> ShamUserBubbleGreen
        turn.isError -> ShamError.copy(alpha = 0.16f)
        else -> ShamAiBubbleDark
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.Start else Arrangement.End
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bgColor)
                .border(
                    width = 0.8.dp,
                    color = if (isUser) ShamEmerald.copy(alpha = 0.45f) else ShamBlue.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isUser) "أنت" else turn.assistantLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (isUser) ShamEmerald else ShamBlue,
                fontWeight = FontWeight.Bold
            )
            turn.attachmentSummary?.let { att ->
                Text("مرفق: $att", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
            Text(
                text = turn.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (turn.isError) ShamError else ShamSilverBright
            )
            if (turn.modifiedPaths.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    turn.modifiedPaths.forEach { path ->
                        Surface(
                            color = ShamBlue.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { onOpenFile(path) }
                        ) {
                            Text(
                                text = "تعديل: $path",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = ShamBlue
                            )
                        }
                    }
                }
            }
        }
    }
}
