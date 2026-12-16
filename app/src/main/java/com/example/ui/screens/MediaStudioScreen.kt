package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ai.ShamImageAspectRatio
import com.example.ai.ShamImageStyle
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ToolsWorkspaceViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaStudioScreen(
    viewModel: ToolsWorkspaceViewModel,
    onOpenVideoEditor: () -> Unit = {},
    onOpenReport: (targetType: String, targetId: String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmap by viewModel.studioBitmap.collectAsStateWithLifecycle()
    val storyboardFrames by viewModel.storyboardFrames.collectAsStateWithLifecycle()
    val analysisText by viewModel.studioAnalysisText.collectAsStateWithLifecycle()
    val status by viewModel.studioStatus.collectAsStateWithLifecycle()
    val isBusy by viewModel.isStudioBusy.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) }
    var aiPrompt by remember { mutableStateOf("") }
    var selectedAspectRatio by remember { mutableStateOf(ShamImageAspectRatio.SQUARE_1_1) }
    var selectedStyle by remember { mutableStateOf(ShamImageStyle.AUTO) }
    var editPrompt by remember { mutableStateOf("") }
    var storyboardPrompt by remember { mutableStateOf("") }
    var startSec by remember { mutableStateOf("0") }
    var endSec by remember { mutableStateOf("10") }
    var selectedVideoUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.loadStudioImage(uri)
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedVideoUri = uri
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("media_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            com.example.ui.components.ShamUnifiedIcon(
                icon = Icons.Outlined.PhotoLibrary,
                contentDescription = "استوديو الصور والفيديو",
                boxSize = 34.dp
            )
            Spacer(Modifier.width(10.dp))
            Text("استوديو الصور والفيديو", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("استوديو الصور") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("استوديو الفيديو") })
        }

        if (isBusy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ShamEmerald, strokeWidth = 2.dp)
                Text(status ?: "جارٍ المعالجة…", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
        } else if (!status.isNullOrBlank()) {
            Text(status!!, style = MaterialTheme.typography.bodySmall, color = ShamBlue)
        }

        if (tabIndex == 0) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إنشاء صورة بالذكاء الاصطناعي (Nano Banana)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    OutlinedTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        label = { Text("وصف الصورة المطلوبة") },
                        placeholder = { Text("مثال: قلعة حلب وقت الغروب بأسلوب سينمائي حديث") },
                        modifier = Modifier.fillMaxWidth().testTag("media_image_prompt")
                    )
                    Text("الأبعاد:", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShamImageAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = selectedAspectRatio == ratio,
                                onClick = { selectedAspectRatio = ratio },
                                label = { Text(ratio.label) },
                                modifier = Modifier.testTag("media_ratio_${ratio.key}")
                            )
                        }
                    }
                    Text("الأسلوب الفني:", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShamImageStyle.entries.forEach { style ->
                            FilterChip(
                                selected = selectedStyle == style,
                                onClick = { selectedStyle = style },
                                label = { Text(style.arabicLabel) },
                                modifier = Modifier.testTag("media_style_${style.key}")
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { viewModel.generateAiImage(aiPrompt, selectedAspectRatio, selectedStyle) },
                            enabled = !isBusy && aiPrompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("media_generate_button")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("توليد صورة")
                        }
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("media_pick_image_button")
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("اختيار صورة")
                        }
                    }
                }
            }

            bitmap?.let { bmp ->
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "معاينة الصورة في الاستوديو",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        OutlinedTextField(
                            value = editPrompt,
                            onValueChange = { editPrompt = it },
                            label = { Text("تعليمات التعديل أو إزالة الخلفية بالذكاء الاصطناعي") },
                            placeholder = { Text("مثال: أزل الخلفية واجعلها بيضاء نقية") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.editAiImage(editPrompt) },
                                enabled = !isBusy && editPrompt.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = ShamBlue)
                            ) {
                                Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تعديل بالذكاء")
                            }
                            OutlinedButton(onClick = { viewModel.editAiImage("أزل الخلفية واجعل العنصر الرئيسي واضحاً على خلفية معزولة") }) {
                                Text("عزل الخلفية")
                            }
                            OutlinedButton(onClick = { viewModel.enhanceStudioBitmapLocally() }) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تحسين الألوان")
                            }
                            OutlinedButton(onClick = { viewModel.rotateStudioBitmap() }) {
                                Icon(Icons.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تدوير 90°")
                            }
                            OutlinedButton(onClick = { viewModel.analyzeStudioImage() }) {
                                Text("تحليل الصورة")
                            }
                            OutlinedButton(
                                onClick = { viewModel.saveStudioImageToGallery() },
                                modifier = Modifier.testTag("media_save_gallery_button")
                            ) {
                                Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ في المعرض")
                            }
                            OutlinedButton(onClick = { viewModel.compressAndShareStudioImage() }) {
                                Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ضغط ومشاركة")
                            }
                            OutlinedButton(
                                onClick = { onOpenReport("media", "studio_image_${aiPrompt.take(40).ifBlank { "item" }}") },
                                modifier = Modifier.testTag("media_report_button")
                            ) {
                                Icon(Icons.Outlined.Flag, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إبلاغ", color = ShamWarning)
                            }
                        }
                    }
                }
            }
        } else {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("محرر الفيديو المتكامل (خط زمني + مؤثرات + مونتاج AI)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Text(
                        "حرر مقاطعك والصور على خط زمني متعدد المسارات مع انتقالات وفلاتر ومؤثرات صوتية، أو أنشئ مونتاجاً تلقائياً بالذكاء الاصطناعي وصدّر فيديو H.264 MP4.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverBright
                    )
                    Button(
                        onClick = onOpenVideoEditor,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("open_full_video_editor_btn")
                    ) {
                        Icon(Icons.Outlined.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فتح محرر الفيديو الاحترافي")
                    }
                }
            }

            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("لوحة مشاهد فيديو مصوّرة بالذكاء (Storyboard)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    OutlinedTextField(
                        value = storyboardPrompt,
                        onValueChange = { storyboardPrompt = it },
                        label = { Text("فكرة الفيديو أو المشهد") },
                        placeholder = { Text("مثال: جولة صباحية في دمشق القديمة والمقهى التراثي") },
                        modifier = Modifier.fillMaxWidth().testTag("media_storyboard_input")
                    )
                    Button(
                        onClick = { viewModel.generateStoryboardSequence(storyboardPrompt, selectedStyle) },
                        enabled = !isBusy && storyboardPrompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                        modifier = Modifier.fillMaxWidth().testTag("media_storyboard_button")
                    ) {
                        Icon(Icons.Outlined.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إنشاء 3 مشاهد مصوّرة (16:9)")
                    }
                    if (storyboardFrames.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(storyboardFrames) { idx, frame ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        bitmap = frame.asImageBitmap(),
                                        contentDescription = "مشهد ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 220.dp, height = 124.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Text("المشهد ${idx + 1}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                                }
                            }
                        }
                    }
                }
            }

            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تحليل وقص الفيديو (محلي + ذكاء بصري)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Text(
                        "ملاحظة تقنية: استخراج الإطارات وتحليل محتوى الفيديو وقصّ مقاطع MP4 تعمل محلياً على جهازك وعبر Gemini Vision. توليد فيديو عصبي MP4 كامل من النص يتطلب خادم توليد فيديو خارجي غير مفعّل ضمن الحزمة القياسية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamWarning
                    )
                    Button(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("media_pick_video_button")
                    ) {
                        Icon(Icons.Outlined.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedVideoUri == null) "اختيار فيديو من الجهاز" else "تغيير الفيديو المحدد")
                    }

                    selectedVideoUri?.let { uri ->
                        Button(
                            onClick = { viewModel.analyzeOrTrimVideo(uri, null, null) },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("استخراج اللقطات وتحليل الفيديو بالذكاء")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = startSec,
                                onValueChange = { startSec = it.filter(Char::isDigit) },
                                label = { Text("البداية (ث)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = endSec,
                                onValueChange = { endSec = it.filter(Char::isDigit) },
                                label = { Text("النهاية (ث)") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val s = startSec.toLongOrNull() ?: 0L
                                val e = endSec.toLongOrNull() ?: (s + 5L)
                                viewModel.analyzeOrTrimVideo(uri, s, e)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("قص المقطع وحفظ MP4")
                        }
                    }
                }
            }
        }

        if (analysisText.isNotBlank()) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("نتيجة التحليل:", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                    Text(analysisText, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                }
            }
        }
    }
}
