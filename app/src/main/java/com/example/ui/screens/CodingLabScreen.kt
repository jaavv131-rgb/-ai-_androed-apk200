package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ToolsWorkspaceViewModel
import org.json.JSONArray
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CodingLabScreen(
    viewModel: ToolsWorkspaceViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val codingOutput by viewModel.codingOutput.collectAsStateWithLifecycle()
    val codingStatus by viewModel.codingStatus.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedCodeProjects.collectAsStateWithLifecycle()
    val isBusy by viewModel.isCodingBusy.collectAsStateWithLifecycle()

    val languages = listOf("Kotlin", "Jetpack Compose", "Python", "JavaScript", "HTML/CSS", "JSON", "SQL")
    var selectedLang by remember { mutableStateOf("Kotlin") }
    var projectTitle by remember { mutableStateOf("مشروع شام") }
    var inputCodeOrPrompt by remember { mutableStateOf("") }
    var filenameInput by remember { mutableStateOf("ShamProject.kt") }
    var sandboxHtmlPreview by remember { mutableStateOf<String?>(null) }
    var localCheckResult by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("coding_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("مختبر البرمجة وإنشاء التطبيقات", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("اختر اللغة البرمجية:", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    languages.forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = {
                                selectedLang = lang
                                filenameInput = when (lang) {
                                    "Python" -> "script.py"
                                    "JavaScript" -> "app.js"
                                    "HTML/CSS" -> "index.html"
                                    "JSON" -> "data.json"
                                    "SQL" -> "schema.sql"
                                    else -> "Main.kt"
                                }
                            },
                            label = { Text(lang) }
                        )
                    }
                }

                OutlinedTextField(
                    value = inputCodeOrPrompt,
                    onValueChange = { inputCodeOrPrompt = it },
                    label = { Text("أدخل وصف البرنامج أو الصق الكود هنا") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp, color = ShamSilverBright),
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("coding_input_field")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.runCodingAiTask(selectedLang, inputCodeOrPrompt, "write") },
                        enabled = !isBusy && inputCodeOrPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("coding_write_button")
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("كتابة كود")
                    }
                    Button(
                        onClick = { viewModel.runCodingAiTask(selectedLang, inputCodeOrPrompt, "ui") },
                        enabled = !isBusy && inputCodeOrPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue)
                    ) {
                        Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("واجهة تطبيق")
                    }
                    OutlinedButton(
                        onClick = { viewModel.runCodingAiTask(selectedLang, inputCodeOrPrompt, "explain") },
                        enabled = !isBusy && inputCodeOrPrompt.isNotBlank()
                    ) { Text("شرح") }
                    OutlinedButton(
                        onClick = { viewModel.runCodingAiTask(selectedLang, inputCodeOrPrompt, "fix") },
                        enabled = !isBusy && inputCodeOrPrompt.isNotBlank()
                    ) {
                        Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إصلاح الأخطاء")
                    }
                }

                if (isBusy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ShamEmerald, strokeWidth = 2.dp)
                        Text("جارٍ توليد الكود عبر Sham Pro…", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text(
                    "ملاحظة: يمكنك تصدير المشاريع وملفات Kotlin/Compose وتشغيل معاينة HTML/JS محلياً، أما تصدير ملف APK قابل للتثبيت فيتطلب مترجم Android Gradle على حاسوب أو GitHub Actions (حمايةً لسياسات أمان Android).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamWarning
                )
            }
        }

        val activeCode = codingOutput.ifBlank { inputCodeOrPrompt }
        if (activeCode.isNotBlank()) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المخرج والمعاينة:", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                    if (codingOutput.isNotBlank()) {
                        Text(
                            text = codingOutput,
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp, lineHeight = 20.sp),
                            color = ShamSilverBright
                        )
                    }

                    OutlinedTextField(
                        value = projectTitle,
                        onValueChange = { projectTitle = it },
                        label = { Text("عنوان المشروع") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("coding_project_title_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = filenameInput,
                            onValueChange = { filenameInput = it },
                            label = { Text("اسم الملف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Sham Code", activeCode))
                            localCheckResult = "تم نسخ الكود إلى الحافظة."
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ الكود", tint = ShamEmerald)
                        }
                        IconButton(onClick = { viewModel.exportCodeProject(filenameInput, activeCode) }) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = "تصدير الملف", tint = ShamEmerald)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.saveCodeProject(projectTitle, selectedLang, filenameInput, activeCode) },
                            modifier = Modifier.testTag("coding_save_project_button")
                        ) {
                            Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حفظ المشروع")
                        }
                        OutlinedButton(
                            onClick = { viewModel.exportCodeProjectZipBundle(projectTitle, filenameInput, selectedLang, activeCode) },
                            modifier = Modifier.testTag("coding_export_zip_button")
                        ) {
                            Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تصدير حزمة ZIP")
                        }
                    }

                    codingStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                    }

                    OutlinedButton(
                        onClick = {
                            val extractedHtml = Regex("```html\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
                                .find(activeCode)?.groupValues?.getOrNull(1)
                            when {
                                extractedHtml != null || activeCode.contains("<html", ignoreCase = true) -> {
                                    sandboxHtmlPreview = extractedHtml ?: activeCode
                                    localCheckResult = "تم تشغيل معاينة الويب المحلية أدناه."
                                }
                                selectedLang == "JSON" -> {
                                    localCheckResult = runCatching {
                                        val trimmed = activeCode.trim()
                                        if (trimmed.startsWith("[")) JSONArray(trimmed).toString(2)
                                        else JSONObject(trimmed).toString(2)
                                        "بنية JSON سليمة 100%."
                                    }.getOrElse { "خطأ في صيغة JSON: ${it.localizedMessage}" }
                                }
                                else -> {
                                    val openBraces = activeCode.count { it == '{' }
                                    val closeBraces = activeCode.count { it == '}' }
                                    val openParens = activeCode.count { it == '(' }
                                    val closeParens = activeCode.count { it == ')' }
                                    localCheckResult = if (openBraces == closeBraces && openParens == closeParens) {
                                        "فحص الأقواس والصياغة الأولي: متوازن (${activeCode.lines().size} سطر)."
                                    } else {
                                        "تنبيه: عدم تطابق في الأقواس ({ $openBraces vs } $closeBraces | ( $openParens vs ) $closeParens)."
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("coding_sandbox_button")
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("معاينة / فحص محلي آمن")
                    }

                    localCheckResult?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                    }
                }
            }
        }

        sandboxHtmlPreview?.let { html ->
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("معاينة HTML/JS المحلية", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        }

        if (savedProjects.isNotEmpty()) {
            ShamGlassCard(modifier = Modifier.testTag("coding_saved_projects_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المشاريع البرمجية المحفوظة (${savedProjects.size})", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    savedProjects.forEach { proj ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(proj.title, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                Text(
                                    proj.body.lineSequence().firstOrNull().orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ShamSilverMuted
                                )
                            }
                            OutlinedButton(onClick = {
                                val firstLine = proj.body.lineSequence().firstOrNull().orEmpty()
                                val restoredCode = proj.body.substringAfter("\n", proj.body)
                                val parsedFile = firstLine.substringAfter("| ", "").substringBefore("]").trim()
                                projectTitle = proj.title
                                if (parsedFile.isNotBlank()) filenameInput = parsedFile
                                viewModel.loadCodingOutputText(restoredCode)
                                inputCodeOrPrompt = restoredCode
                            }) {
                                Text("فتح")
                            }
                            IconButton(onClick = { viewModel.deleteNote(proj.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف المشروع", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}
