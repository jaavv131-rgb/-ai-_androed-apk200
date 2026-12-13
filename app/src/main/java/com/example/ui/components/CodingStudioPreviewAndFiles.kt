package com.example.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.coding.AndroidValidationReport
import com.example.coding.StudioProject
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

private class PreviewConsoleBridge(
    private val onConsoleEvent: (String, String) -> Unit
) {
    @JavascriptInterface
    fun onConsole(level: String, message: String) {
        onConsoleEvent(level, message)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioLivePreviewPane(
    project: StudioProject,
    previewHtml: String?,
    androidReport: AndroidValidationReport?,
    consoleLogs: List<String>,
    onRefreshPreview: () -> Unit,
    onConsoleLog: (String, String) -> Unit,
    onClearConsole: () -> Unit,
    onOpenApkBuilder: () -> Unit,
    onExportZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var reloadNonce by remember { mutableIntStateOf(0) }
    var desktopMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (previewHtml != null) {
            ShamGlassCard(modifier = Modifier.testTag("studio_web_preview_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("المعاينة التفاعلية الحية (HTML/CSS/JS)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                            Text("تُحدّث تلقائياً بعد تعديلات المساعد أو الحفظ اليدوي", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        Row {
                            TextButton(onClick = { desktopMode = !desktopMode }) {
                                Text(if (desktopMode) "هاتف" else "واسع")
                            }
                            IconButton(onClick = {
                                reloadNonce++
                                onRefreshPreview()
                            }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "إعادة تحميل المعاينة", tint = ShamEmerald)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, ShamEmerald.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.useWideViewPort = desktopMode
                                    settings.loadWithOverviewMode = desktopMode
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                            val scheme = request?.url?.scheme.orEmpty()
                                            return scheme !in setOf("https", "about", "data")
                                        }
                                    }
                                    webChromeClient = WebChromeClient()
                                    addJavascriptInterface(PreviewConsoleBridge(onConsoleEvent = onConsoleLog), "ShamPreviewBridge")
                                    loadDataWithBaseURL("https://shamstudio.local/", previewHtml, "text/html", "UTF-8", null)
                                }
                            },
                            update = { webView ->
                                webView.settings.useWideViewPort = desktopMode
                                webView.settings.loadWithOverviewMode = desktopMode
                                val taggedHtml = "$previewHtml\n<!-- r:$reloadNonce -->"
                                webView.loadDataWithBaseURL("https://shamstudio.local/", taggedHtml, "text/html", "UTF-8", null)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Terminal, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(18.dp))
                            Text("سجل Console والأخطاء (${consoleLogs.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                        }
                        if (consoleLogs.isNotEmpty()) {
                            TextButton(onClick = onClearConsole) { Text("مسح") }
                        }
                    }
                    if (consoleLogs.isEmpty()) {
                        Text("لا توجد مخرجات أو أخطاء JavaScript مسجلة حتى الآن.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ShamObsidian)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            consoleLogs.forEach { line ->
                                Text(
                                    text = line,
                                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp),
                                    color = if (line.startsWith("[ERR]")) ShamError else ShamSilverBright
                                )
                            }
                        }
                    }
                }
            }
        } else if (project.type == StudioProjectType.ANDROID_APP) {
            ShamGlassCard(modifier = Modifier.testTag("studio_android_preview_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Android, contentDescription = null, tint = ShamEmerald)
                        Column(Modifier.weight(1f)) {
                            Text("فحص وبنية تطبيق أندرويد", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                            Text("${project.apkConfig.appName} — ${project.apkConfig.applicationId}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        IconButton(onClick = onRefreshPreview) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "تحديث الفحص", tint = ShamEmerald)
                        }
                    }

                    Text(
                        "التشغيل الكامل لتطبيقات Kotlin/Compose يتم عبر ترجمة ملف APK على خادم بناء سحابي أو GitHub Actions. يعرض هذا القسم التحقق البنيوي الحقيقي لملفات مشروعك:",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )

                    androidReport?.let { rep ->
                        if (rep.errors.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                                Text("البنية الأولية وملفات Gradle وManifest جاهزة للبناء السحابي.", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                        } else {
                            rep.errors.forEach { err ->
                                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = ShamError, modifier = Modifier.size(18.dp))
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = ShamError)
                                }
                            }
                        }
                        rep.warnings.forEach { warn ->
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(18.dp))
                                Text(warn, style = MaterialTheme.typography.bodySmall, color = ShamWarning)
                            }
                        }

                        HorizontalDivider(color = ShamEmerald.copy(alpha = 0.16f))

                        if (rep.composablesFound.isNotEmpty()) {
                            Text("الشاشات والمكونات المكتشفة (@Composable):", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rep.composablesFound.forEach { comp ->
                                    Surface(color = ShamSurfaceDark, shape = RoundedCornerShape(8.dp)) {
                                        Text(comp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                                    }
                                }
                            }
                        }
                        Text(
                            "الأنشطة: ${rep.activitiesFound.ifEmpty { listOf("MainActivity") }.joinToString()} | الصلاحيات: ${rep.permissionsDeclared.ifEmpty { listOf("بدون صلاحيات حساسة") }.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onOpenApkBuilder,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إنشاء APK")
                        }
                        OutlinedButton(onClick = onExportZip, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تصدير ZIP")
                        }
                    }
                }
            }
        } else {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ملخص الأداة البرمجية (${project.files.size} ملفات)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Text(
                        "هذا المشروع لا يحتوي على صفحة HTML للمعاينة المباشرة؛ يمكنك تصفح الملفات أو تعديلها في تبويب «الملفات» أو تصديرها كحزمة ZIP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    OutlinedButton(onClick = onExportZip) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير المشروع ZIP")
                    }
                }
            }
        }
    }
}

@Composable
fun StudioFilesAndSnapshotsPane(
    project: StudioProject,
    selectedFilePath: String?,
    editorDraft: String,
    hasUnsavedChanges: Boolean,
    onSelectFile: (String) -> Unit,
    onEditorDraftChange: (String) -> Unit,
    onSaveEditor: () -> Unit,
    onAddNewFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onRestoreRevision: (String) -> Unit,
    onExportZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showNewFileDialog by remember { mutableStateOf(false) }
    var confirmDeletePath by remember { mutableStateOf<String?>(null) }
    var confirmRestoreRevId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShamGlassCard(modifier = Modifier.testTag("studio_files_tree_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("ملفات المشروع (${project.files.size})", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Row {
                        IconButton(onClick = { showNewFileDialog = true }, modifier = Modifier.testTag("studio_add_file_button")) {
                            Icon(Icons.Outlined.Add, contentDescription = "ملف جديد", tint = ShamEmerald)
                        }
                        IconButton(onClick = onExportZip) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = "تصدير ZIP", tint = ShamBlue)
                        }
                    }
                }

                project.files.forEach { file ->
                    val isSelected = file.path == selectedFilePath
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) ShamEmerald.copy(alpha = 0.14f) else ShamSurfaceElevated)
                            .clickable { onSelectFile(file.path) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("studio_file_row_${file.path}")
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = if (isSelected) ShamEmerald else ShamSilverMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = file.path,
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                            color = if (isSelected) ShamSilverBright else ShamSilverMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (file.modifiedByAi) {
                            Surface(color = ShamBlue.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                Text("AI", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, color = ShamBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = { confirmDeletePath = file.path }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الملف", tint = ShamSilverMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (selectedFilePath != null) {
            ShamGlassCard(modifier = Modifier.testTag("studio_code_editor_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selectedFilePath + if (hasUnsavedChanges) " *" else "",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = ShamBlue,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(selectedFilePath, editorDraft))
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ الكود", tint = ShamEmerald)
                        }
                        Button(
                            onClick = onSaveEditor,
                            enabled = hasUnsavedChanges,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.testTag("studio_save_file_button")
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حفظ")
                        }
                    }

                    OutlinedTextField(
                        value = editorDraft,
                        onValueChange = onEditorDraftChange,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, lineHeight = 18.sp, color = ShamSilverBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 420.dp)
                            .testTag("studio_code_editor")
                    )
                }
            }
        }

        if (project.revisions.isNotEmpty()) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                        Text("سجل النسخ والتعديلات (${project.revisions.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    }
                    project.revisions.take(10).forEach { rev ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ShamSurfaceElevated)
                                .padding(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(rev.label, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                Text(rev.summary, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(onClick = { confirmRestoreRevId = rev.id }) {
                                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استعادة")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewFileDialog) {
        var newPath by remember { mutableStateOf("") }
        var newBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("إنشاء ملف جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPath,
                        onValueChange = { newPath = it },
                        label = { Text("المسار النسبي (مثل utils.js أو Screen.kt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it },
                        label = { Text("المحتوى الأولي (اختياري)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPath.isNotBlank()) {
                            onAddNewFile(newPath, newBody)
                            showNewFileDialog = false
                        }
                    }
                ) { Text("إضافة") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("إلغاء") }
            }
        )
    }

    confirmDeletePath?.let { pathToDelete ->
        AlertDialog(
            onDismissRequest = { confirmDeletePath = null },
            title = { Text("تأكيد حذف الملف") },
            text = { Text("هل تريد حذف الملف «$pathToDelete» نهائياً من المشروع؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFile(pathToDelete)
                        confirmDeletePath = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = Color.White)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePath = null }) { Text("إلغاء") }
            }
        )
    }

    confirmRestoreRevId?.let { revId ->
        AlertDialog(
            onDismissRequest = { confirmRestoreRevId = null },
            title = { Text("استعادة نسخة سابقة") },
            text = { Text("سيتم حفظ الحالة الحالية تلقائياً ثم استرجاع ملفات تلك النسخة.") },
            confirmButton = {
                Button(onClick = {
                    onRestoreRevision(revId)
                    confirmRestoreRevId = null
                }) { Text("استعادة") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreRevId = null }) { Text("إلغاء") }
            }
        )
    }
}
