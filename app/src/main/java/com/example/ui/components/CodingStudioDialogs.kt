package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.coding.ApkBuildBackendMode
import com.example.coding.ApkBuildStage
import com.example.coding.ApkBuildState
import com.example.coding.ApkSigningMode
import com.example.coding.ExternalAiConnection
import com.example.coding.ExternalAiProviderType
import com.example.coding.ExternalConnectionStatus
import com.example.coding.StudioApkBuildConfig
import com.example.coding.StudioProject
import com.example.coding.StudioProjectTemplates
import com.example.coding.StudioProjectType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioProjectsManagerDialog(
    projects: List<StudioProject>,
    activeProjectId: String?,
    onCreateProject: (name: String, type: StudioProjectType, description: String) -> Unit,
    onOpenProject: (String) -> Unit,
    onRenameProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onCreateFromTemplate: (templateId: String, name: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(StudioProjectType.ANDROID_APP) }
    var confirmDeleteProject by remember { mutableStateOf<StudioProject?>(null) }
    var showRenamePrompt by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إدارة المشاريع (${projects.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("إنشاء مشروع جديد", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("اسم المشروع الجديد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_new_project_name")
                )
                OutlinedTextField(
                    value = newDesc,
                    onValueChange = { newDesc = it },
                    label = { Text("وصف مختصر (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioProjectType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.arabicLabel) },
                            modifier = Modifier.testTag("studio_type_${t.key}")
                        )
                    }
                }
                Button(
                    onClick = {
                        onCreateProject(newName, selectedType, newDesc)
                        newName = ""
                        newDesc = ""
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("studio_create_project_confirm")
                ) {
                    Text("إنشاء وفتح المشروع")
                }

                Text("قوالب تفاعلية جاهزة (تشغيل فوري)", style = MaterialTheme.typography.labelLarge, color = ShamBlue)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioProjectTemplates.starterTemplates.forEach { tpl ->
                        OutlinedButton(
                            onClick = {
                                onCreateFromTemplate(tpl.id, newName)
                                newName = ""
                                newDesc = ""
                                onDismiss()
                            },
                            modifier = Modifier.testTag("studio_template_${tpl.id}")
                        ) {
                            Text(tpl.titleAr, fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(color = ShamEmerald.copy(alpha = 0.2f))
                Text("المشاريع السابقة", style = MaterialTheme.typography.titleSmall, color = ShamBlue)

                projects.forEach { proj ->
                    val isActive = proj.id == activeProjectId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) ShamEmerald.copy(alpha = 0.14f) else ShamSurfaceElevated)
                            .clickable {
                                onOpenProject(proj.id)
                                onDismiss()
                            }
                            .padding(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = proj.name + if (isActive) " (نشط)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                color = ShamSilverBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${proj.type.arabicLabel} • ${proj.files.size} ملفات",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted
                            )
                        }
                        if (isActive) {
                            IconButton(onClick = { showRenamePrompt = true }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "إعادة تسمية", tint = ShamBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { onDuplicateProject(proj.id) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "تكرار", tint = ShamEmerald, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { confirmDeleteProject = proj }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = ShamError, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )

    if (showRenamePrompt) {
        val currentName = projects.firstOrNull { it.id == activeProjectId }?.name.orEmpty()
        var renamed by remember { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { showRenamePrompt = false },
            title = { Text("إعادة تسمية المشروع") },
            text = {
                OutlinedTextField(value = renamed, onValueChange = { renamed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    if (renamed.isNotBlank()) onRenameProject(renamed)
                    showRenamePrompt = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showRenamePrompt = false }) { Text("إلغاء") } }
        )
    }

    confirmDeleteProject?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteProject = null },
            title = { Text("تأكيد حذف المشروع") },
            text = { Text("هل أنت متأكد من حذف «${target.name}» وجميع ملفاته وسجله؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target.id)
                        confirmDeleteProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = Color.White)
                ) { Text("حذف نهائي") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteProject = null }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExternalAiManagerDialog(
    connections: List<ExternalAiConnection>,
    activeConnectionId: String?,
    isTesting: Boolean,
    maskKeyFn: (String) -> String,
    onSelectActive: (String?) -> Unit,
    onSaveConnection: (
        existingId: String?,
        providerType: ExternalAiProviderType,
        displayName: String,
        baseUrl: String,
        rawApiKey: String,
        selectedModel: String,
        consentForFiles: Boolean
    ) -> Unit,
    onTestConnection: (String) -> Unit,
    onSelectModel: (String, String) -> Unit,
    onDeleteConnection: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var providerType by remember { mutableStateOf(ExternalAiProviderType.COMPATIBLE) }
    var displayName by remember { mutableStateOf(ExternalAiProviderType.COMPATIBLE.arabicTitle) }
    var baseUrl by remember { mutableStateOf(ExternalAiProviderType.COMPATIBLE.defaultBaseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf(ExternalAiProviderType.COMPATIBLE.defaultModel) }
    var consentChecked by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ربط نموذج مستقل / خادم محلي") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 510.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(color = ShamSurfaceDark, shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "استقلالية كاملة وتشفير محلي:",
                            style = MaterialTheme.typography.labelMedium,
                            color = ShamWarning
                        )
                        Text(
                            "يعمل Sham AI بنماذجه المدمجة والمحلية دون الحاجة إلى ChatGPT. يمكنك هنا ربط خادم نماذج محلي على الهاتف/الشبكة (مثل Ollama) أو واجهة API مستقلة عبر HTTPS مع تشفير المفاتيح محلياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                    }
                }

                // Provider Selector
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExternalAiProviderType.entries.forEach { p ->
                        FilterChip(
                            selected = providerType == p,
                            onClick = {
                                providerType = p
                                if (editingId == null) {
                                    displayName = p.arabicTitle
                                    baseUrl = p.defaultBaseUrl
                                    modelInput = p.defaultModel
                                }
                            },
                            label = { Text(p.arabicTitle, maxLines = 1) },
                            modifier = Modifier.testTag("ext_provider_${p.key}")
                        )
                    }
                }

                Text(providerType.officialApiNote, style = MaterialTheme.typography.bodySmall, color = ShamBlue)

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("اسم الاتصال") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("رابط الخادم Base URL (HTTPS)") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(if (editingId != null) "مفتاح API جديد (اتركه فارغاً للإبقاء على الحالي)" else "مفتاح API السري") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ext_api_key_input")
                )
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text("النموذج المختار (Model ID)") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Switch(checked = consentChecked, onCheckedChange = { consentChecked = it })
                    Spacer(Modifier.width(8.dp))
                    Text("أوافق على إرسال ملفات مشروعي لهذا المزود عند التبديل إليه", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                }

                Button(
                    onClick = {
                        onSaveConnection(editingId, providerType, displayName, baseUrl, apiKey, modelInput, consentChecked)
                        editingId = null
                        apiKey = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("ext_save_connection_button")
                ) {
                    Text(if (editingId != null) "تحديث الاتصال" else "حفظ الاتصال المشفّر")
                }

                if (connections.isNotEmpty()) {
                    HorizontalDivider(color = ShamEmerald.copy(alpha = 0.2f))
                    Text("المساعدون المربوطون (${connections.size})", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                    connections.forEach { conn ->
                        val isActive = conn.id == activeConnectionId
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) ShamEmerald.copy(alpha = 0.14f) else ShamSurfaceElevated)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${conn.displayName} (${conn.selectedModel})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                    Text(
                                        "${conn.status.arabicLabel} • ${maskKeyFn(conn.encryptedApiKey)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (conn.status) {
                                            ExternalConnectionStatus.CONNECTED -> ShamEmerald
                                            ExternalConnectionStatus.FAILED -> ShamError
                                            ExternalConnectionStatus.UNTESTED -> ShamSilverMuted
                                        }
                                    )
                                }
                                IconButton(onClick = {
                                    editingId = conn.id
                                    providerType = conn.providerType
                                    displayName = conn.displayName
                                    baseUrl = conn.baseUrl
                                    modelInput = conn.selectedModel
                                    consentChecked = conn.consentToSendProjectFiles
                                    apiKey = ""
                                }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "تعديل", tint = ShamBlue, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteConnection(conn.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = ShamError, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (conn.lastStatusDetail.isNotBlank()) {
                                Text(conn.lastStatusDetail, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                            }
                            if (conn.availableModels.size > 1) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    conn.availableModels.take(6).forEach { m ->
                                        FilterChip(
                                            selected = conn.selectedModel == m,
                                            onClick = { onSelectModel(conn.id, m) },
                                            label = { Text(m, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTestConnection(conn.id) },
                                    enabled = !isTesting,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isTesting) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Outlined.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("اختبار وجلب النماذج")
                                }
                                Button(
                                    onClick = {
                                        onSelectActive(if (isActive) null else conn.id)
                                        onDismiss()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (isActive) "العودة لـ Sham AI" else "استخدام الآن")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}

@Composable
fun ExternalConsentDialog(
    connection: ExternalAiConnection,
    onApprove: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("موافقة إرسال ملفات المشروع") },
        text = {
            Text(
                "أنت على وشك إرسال ملفات المشروع والطلب الحالي إلى المساعد الخارجي «${connection.displayName}» على (${connection.baseUrl}). هل توافق على مشاركة الملفات البرمجية مع هذا المزود؟"
            )
        },
        confirmButton = {
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
            ) { Text("أوافق وأرسل") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkCloudBuildDialog(
    project: StudioProject,
    buildState: ApkBuildState,
    onSaveConfig: (StudioApkBuildConfig, rawToken: String?, rawSigningPass: String?) -> Unit,
    onStartBuild: () -> Unit,
    onInstallApk: () -> Unit,
    onShareApk: () -> Unit,
    onExportZip: () -> Unit,
    onDismiss: () -> Unit
) {
    var cfg by remember(project.id, project.apkConfig) { mutableStateOf(project.apkConfig) }
    var rawTokenInput by remember { mutableStateOf("") }
    var rawSignPassInput by remember { mutableStateOf("") }

    val isRunning = buildState.stage in setOf(
        ApkBuildStage.VALIDATING,
        ApkBuildStage.UPLOADING,
        ApkBuildStage.BUILDING,
        ApkBuildStage.DOWNLOADING
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("بناء تطبيق Android (APK سحابي)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("إعدادات التطبيق والحزمة", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                OutlinedTextField(
                    value = cfg.appName,
                    onValueChange = { cfg = cfg.copy(appName = it) },
                    label = { Text("اسم التطبيق") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cfg.applicationId,
                    onValueChange = { cfg = cfg.copy(applicationId = it) },
                    label = { Text("معرّف الحزمة (Application ID)") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("apk_package_id_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cfg.versionName,
                        onValueChange = { cfg = cfg.copy(versionName = it) },
                        label = { Text("Version Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cfg.versionCode.toString(),
                        onValueChange = { cfg = cfg.copy(versionCode = it.toIntOrNull()?.coerceAtLeast(1) ?: 1) },
                        label = { Text("Version Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("التوقيع والأيقونة:", style = MaterialTheme.typography.labelMedium, color = ShamSilverBright)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApkSigningMode.entries.forEach { mode ->
                        FilterChip(
                            selected = cfg.signingMode == mode,
                            onClick = { cfg = cfg.copy(signingMode = mode) },
                            label = { Text(mode.arabicLabel, fontSize = 11.sp) }
                        )
                    }
                }
                if (cfg.signingMode == ApkSigningMode.CUSTOM_KEYSTORE) {
                    OutlinedTextField(
                        value = cfg.keystoreAlias,
                        onValueChange = { cfg = cfg.copy(keystoreAlias = it) },
                        label = { Text("Keystore Alias") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rawSignPassInput,
                        onValueChange = { rawSignPassInput = it },
                        label = { Text("كلمة مرور التوقيع (تُحفظ مشفّرة فقط)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = ShamEmerald.copy(alpha = 0.2f))
                Text("خادم البناء السحابي", style = MaterialTheme.typography.titleSmall, color = ShamBlue)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApkBuildBackendMode.entries.forEach { bm ->
                        FilterChip(
                            selected = cfg.backendMode == bm,
                            onClick = { cfg = cfg.copy(backendMode = bm) },
                            label = { Text(bm.arabicLabel, fontSize = 11.sp) }
                        )
                    }
                }

                if (cfg.backendMode == ApkBuildBackendMode.CLOUD_HTTP) {
                    OutlinedTextField(
                        value = cfg.cloudBuildBaseUrl,
                        onValueChange = { cfg = cfg.copy(cloudBuildBaseUrl = it) },
                        label = { Text("رابط خادم البناء (https://builder.yourdomain.com)") },
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rawTokenInput,
                        onValueChange = { rawTokenInput = it },
                        label = { Text("رمز تفويض الخادم Bearer Token (اختياري)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = cfg.githubRepoSlug,
                        onValueChange = { cfg = cfg.copy(githubRepoSlug = it) },
                        label = { Text("مستودع GitHub (owner/repo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.githubBranch,
                        onValueChange = { cfg = cfg.copy(githubBranch = it) },
                        label = { Text("الفرع (main)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rawTokenInput,
                        onValueChange = { rawTokenInput = it },
                        label = { Text("GitHub PAT Token (يُشفّر محلياً)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = {
                        onSaveConfig(cfg, rawTokenInput.takeIf { it.isNotBlank() }, rawSignPassInput.takeIf { it.isNotBlank() })
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حفظ إعدادات البناء") }

                Button(
                    onClick = {
                        onSaveConfig(cfg, rawTokenInput.takeIf { it.isNotBlank() }, rawSignPassInput.takeIf { it.isNotBlank() })
                        onStartBuild()
                    },
                    enabled = !isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("apk_start_build_button")
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRunning) "جارٍ البناء السحابي…" else "بدء فحص وبناء APK")
                }

                if (buildState.stage != ApkBuildStage.IDLE) {
                    Surface(color = ShamSurfaceElevated, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(buildState.stage.arabicLabel, style = MaterialTheme.typography.titleSmall, color = when (buildState.stage) {
                                ApkBuildStage.READY -> ShamEmerald
                                ApkBuildStage.FAILED -> ShamError
                                else -> ShamBlue
                            })
                            if (isRunning) {
                                LinearProgressIndicator(
                                    progress = { buildState.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ShamEmerald
                                )
                            }
                            if (buildState.statusMessage.isNotBlank()) {
                                Text(buildState.statusMessage, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            }
                            buildState.logLines.takeLast(6).forEach { line ->
                                Text("• $line", style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp), color = ShamSilverMuted)
                            }
                        }
                    }
                }

                if (buildState.stage == ApkBuildStage.READY && !buildState.downloadedApkPath.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onInstallApk,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("apk_install_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تثبيت APK")
                        }
                        OutlinedButton(onClick = onShareApk, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة APK")
                        }
                    }
                } else {
                    OutlinedButton(onClick = onExportZip, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تصدير كود المشروع جاهزاً لـ Android Studio / GitHub")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
