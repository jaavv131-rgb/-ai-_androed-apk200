package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.viewmodel.ToolsWorkspaceViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesManagerScreen(
    viewModel: ToolsWorkspaceViewModel,
    onOpenReport: (targetType: String, targetId: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val doc by viewModel.openedDocument.collectAsStateWithLifecycle()
    val docSummary by viewModel.docSummary.collectAsStateWithLifecycle()
    val docQaAnswer by viewModel.docQaAnswer.collectAsStateWithLifecycle()
    val fileStatus by viewModel.fileStatus.collectAsStateWithLifecycle()
    val isBusy by viewModel.isFileBusy.collectAsStateWithLifecycle()

    var searchTerm by remember { mutableStateOf("") }
    var docQuestion by remember { mutableStateOf("") }
    var exportTitle by remember { mutableStateOf("تقرير شام AI") }
    var exportBody by remember { mutableStateOf("") }
    var exportFormat by remember { mutableStateOf("pdf") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openDocument(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("files_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            com.example.ui.components.ShamUnifiedIcon(
                icon = Icons.Outlined.FolderOpen,
                contentDescription = "إدارة الملفات والمستندات",
                boxSize = 34.dp
            )
            Spacer(Modifier.width(10.dp))
            Text("إدارة الملفات والمستندات", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("قراءة PDF و Word و Excel و PowerPoint والصور والأكواد", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                Button(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("files_open_button")
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار ملف من الهاتف")
                }
                if (isBusy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ShamEmerald, strokeWidth = 2.dp)
                        Text("جارٍ قراءة الملف أو تحليله…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                fileStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                }
            }
        }

        doc?.let { parsed ->
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(parsed.fileName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text("النوع: ${parsed.extension.uppercase()}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { viewModel.summarizeOpenedDocument() },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                                modifier = Modifier.testTag("files_summarize_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تلخيص AI")
                            }
                            IconButton(
                                onClick = { onOpenReport("media", "file_${parsed.fileName.take(60)}") },
                                modifier = Modifier.testTag("files_report_button")
                            ) {
                                Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ عن الملف", tint = com.example.ui.theme.ShamWarning)
                            }
                        }
                    }

                    if (parsed.pdfPreviewBitmaps.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(parsed.pdfPreviewBitmaps) { idx, bmp ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "صفحة ${idx + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .height(220.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Text("صفحة ${idx + 1}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = searchTerm,
                        onValueChange = { searchTerm = it },
                        label = { Text("بحث داخل محتوى الملف") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = docQuestion,
                            onValueChange = { docQuestion = it },
                            label = { Text("اسأل شام عن محتوى هذا الملف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("files_qa_input")
                        )
                        Button(
                            onClick = { viewModel.askQuestionAboutDocument(docQuestion) },
                            enabled = !isBusy && docQuestion.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.testTag("files_qa_button")
                        ) { Text("سؤال") }
                    }

                    val displayContent = remember(parsed.extractedText, searchTerm) {
                        if (searchTerm.isBlank()) parsed.extractedText
                        else parsed.extractedText.lines().filter { it.contains(searchTerm, ignoreCase = true) }
                            .joinToString("\n")
                            .ifBlank { "لا توجد أسطر مطابقة لـ «$searchTerm»." }
                    }
                    Text(displayContent.take(6000), style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                }
            }
        }

        if (docQaAnswer.isNotBlank()) {
            ShamGlassCard(modifier = Modifier.testTag("files_qa_answer_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("إجابة شام عن الملف:", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                    Text(docQaAnswer, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                }
            }
        }

        if (docSummary.isNotBlank()) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الملخص الذكي:", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Text(docSummary, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                    OutlinedButton(onClick = {
                        exportTitle = "ملخص ${doc?.fileName ?: "مستند"}"
                        exportBody = docSummary
                    }) {
                        Text("نسخ الملخص إلى نموذج التصدير")
                    }
                }
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إنشاء وتصدير ملف جديد", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                OutlinedTextField(
                    value = exportTitle,
                    onValueChange = { exportTitle = it },
                    label = { Text("عنوان المستند") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = exportBody,
                    onValueChange = { exportBody = it },
                    label = { Text("محتوى المستند (أو أسطر مفصولة بـ | لجداول Excel)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("pdf", "docx", "xlsx", "csv", "txt").forEach { fmt ->
                        FilterChip(
                            selected = exportFormat == fmt,
                            onClick = { exportFormat = fmt },
                            label = { Text(fmt.uppercase()) }
                        )
                    }
                }
                Button(
                    onClick = { viewModel.exportTextDocument(exportTitle, exportBody.ifBlank { docSummary }, exportFormat) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("files_export_button")
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تصدير ومشاركة (${exportFormat.uppercase()})")
                }
            }
        }
    }
}
