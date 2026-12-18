package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.ShamImageStyle
import com.example.ui.components.studio.StudioThemeTokens
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamBlueSoft
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.video.AiMontageMediaInput
import com.example.video.EffectPreset
import com.example.video.MontageChatMessage
import com.example.video.MontageStylePreset
import com.example.video.StudioAiTaskState
import com.example.video.StudioTtsHelper
import com.example.video.StudioTtsVoicePreset
import com.example.video.SuggestedEffectItem

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiMontageSheet(
    isAiBusy: Boolean,
    onGenerateMontage: (List<AiMontageMediaInput>, String, MontageStylePreset) -> Unit,
    onDismiss: () -> Unit,
    chatHistory: List<MontageChatMessage> = emptyList(),
    onSendCommand: (String) -> Unit = {},
    hasSelectedClip: Boolean = false,
    aiImageState: StudioAiTaskState = StudioAiTaskState.Idle,
    aiCaptionState: StudioAiTaskState = StudioAiTaskState.Idle,
    aiCutoutState: StudioAiTaskState = StudioAiTaskState.Idle,
    onGenerateAiImage: (String, ShamImageStyle, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onAiRemoveBg: () -> Unit = {},
    onAiRemoveObject: (String) -> Unit = {},
    onApplyLocalCutout: () -> Unit = {},
    onPickMediaForCaptions: () -> Unit = {},
    onCaptionsFromScript: (String) -> Unit = {},
    onAnimateSelectedClip: (String) -> Unit = {},
    isEnglish: Boolean = false,
    suggestedEffects: List<SuggestedEffectItem> = emptyList(),
    onApplySuggestedEffect: (EffectPreset) -> Unit = {},
    initialTab: String = "chat",
    ttsState: StudioAiTaskState = StudioAiTaskState.Idle,
    onGenerateTts: (String, StudioTtsVoicePreset) -> Unit = { _, _ -> },
    onAutoArrangeClips: () -> Unit = {},
    onAnalyzeProjectContent: () -> Unit = {}
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) } // chat | auto | image | cutout | captions | tts
    val selectedInputs = remember { mutableStateListOf<AiMontageMediaInput>() }
    var prompt by remember { mutableStateOf("") }
    var commandInput by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(MontageStylePreset.CINEMATIC) }

    var imgPrompt by remember { mutableStateOf("") }
    var imgStyle by remember { mutableStateOf(ShamImageStyle.CINEMATIC) }
    var imgAsPip by remember { mutableStateOf(false) }
    var imgAnimate by remember { mutableStateOf(true) }

    var erasePrompt by remember { mutableStateOf("") }
    var scriptInput by remember { mutableStateOf("") }
    var ttsText by remember { mutableStateOf("") }
    var ttsPreset by remember { mutableStateOf(StudioTtsHelper.presets.first()) }

    val quickCommands = remember(isEnglish) {
        if (isEnglish) {
            listOf(
                "Make it Reels 9:16", "Auto enhance color", "Cinematic LUT",
                "Add golden sparks", "Split at playhead", "Slow motion",
                "Remove background", "Enhance audio", "Add new scene", "Reverse clip", "Suggest effects"
            )
        } else {
            listOf(
                "خليه ريلز 9:16", "ضبطلي الألوان", "اعملو سينمائي",
                "حطلي شرار ذهبي", "قصو من هون", "ساوي بطيء",
                "شيل الخلفية", "زبط الصوت", "ضيف مشهد جديد", "شغلو بالعكس", "اقترحلي تأثيرات"
            )
        }
    }

    val multiMediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris: List<Uri> ->
        uris.forEach { uri ->
            val isVid = context.contentResolver.getType(uri).orEmpty().startsWith("video/")
            if (selectedInputs.none { it.sourceUri == uri }) {
                selectedInputs.add(AiMontageMediaInput(sourceUri = uri, isVideo = isVid))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ShamSurfaceDark,
        contentColor = ShamSilverBright,
        modifier = Modifier.testTag("ai_montage_sheet")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_sham_logo_src_1796970706098),
                        contentDescription = "Sham AI",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, StudioThemeTokens.BrandGlowGradient, CircleShape)
                    )
                    Column {
                        Text(
                            if (isEnglish) "Sham AI Montage Assistant" else "مساعد مونتاج Sham AI الذكي",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ShamEmerald
                        )
                        Text(
                            if (isEnglish) "Understands Arabic, Syrian dialect & English" else "يفهم العربية الفصحى واللهجة السورية والإنجليزية",
                            fontSize = 10.sp,
                            color = ShamSilverMuted
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = ShamSilverBright)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = activeTab == "chat", onClick = { activeTab = "chat" }, label = { Text(if (isEnglish) "Commands" else "أوامر") }, modifier = Modifier.testTag("ai_montage_mode_chat")) }
                item { FilterChip(selected = activeTab == "auto", onClick = { activeTab = "auto" }, label = { Text(if (isEnglish) "Auto Edit" else "مونتاج تلقائي") }, modifier = Modifier.testTag("ai_montage_mode_auto")) }
                item { FilterChip(selected = activeTab == "image", onClick = { activeTab = "image" }, label = { Text(if (isEnglish) "AI Image" else "توليد صورة") }, modifier = Modifier.testTag("ai_montage_mode_image")) }
                item { FilterChip(selected = activeTab == "cutout", onClick = { activeTab = "cutout" }, label = { Text(if (isEnglish) "Cutout" else "عزل وحذف") }, modifier = Modifier.testTag("ai_montage_mode_cutout")) }
                item { FilterChip(selected = activeTab == "captions", onClick = { activeTab = "captions" }, label = { Text(if (isEnglish) "Captions" else "ترجمة وتحريك") }, modifier = Modifier.testTag("ai_montage_mode_captions")) }
                item { FilterChip(selected = activeTab == "tts", onClick = { activeTab = "tts" }, label = { Text(if (isEnglish) "Voice TTS" else "نص لصوت") }, modifier = Modifier.testTag("ai_montage_mode_tts")) }
            }

            val activeAiTaskLabel = when {
                aiImageState is StudioAiTaskState.Loading -> aiImageState.label
                aiCaptionState is StudioAiTaskState.Loading -> aiCaptionState.label
                aiCutoutState is StudioAiTaskState.Loading -> aiCutoutState.label
                ttsState is StudioAiTaskState.Loading -> ttsState.label
                isAiBusy -> if (isEnglish) "Processing with AI…" else "جارٍ المعالجة بالذكاء الاصطناعي…"
                else -> null
            }
            if (activeAiTaskLabel != null) {
                Surface(
                    color = ShamSurfaceElevated.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ShamEmerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        AnimatedBrandWatermark(
                            variant = WatermarkVariant.AI_LOADING,
                            size = 32.dp,
                            showLabel = true,
                            playEntrance = false,
                            testTagName = "ai_sheet_loading_watermark"
                        )
                        Text(
                            text = activeAiTaskLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverBright,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            when (activeTab) {
                "chat" -> {
                    if (suggestedEffects.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isEnglish) "Smart Suggestions for Your Project" else "اقتراحات ذكية لمشروعك",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = StudioThemeTokens.CyanNeon
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(suggestedEffects, key = { it.preset.id }) { item ->
                                    Surface(
                                        color = ShamSurfaceElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .width(176.dp)
                                            .border(1.dp, StudioThemeTokens.AccentPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                            .testTag("ai_suggested_effect_${item.preset.id}")
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(10.dp)
                                        ) {
                                            Text(
                                                text = item.preset.titleAr,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ShamSilverBright,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isEnglish) item.reasonEn else item.reasonAr,
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp,
                                                color = ShamSilverMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            OutlinedButton(
                                                onClick = { onApplySuggestedEffect(item.preset) },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = if (isEnglish) "Apply" else "تطبيق",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ShamEmerald
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        quickCommands.forEach { cmd ->
                            SuggestionChip(onClick = { if (!isAiBusy) onSendCommand(cmd) }, label = { Text(cmd, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    if (chatHistory.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                            chatHistory.forEach { msg ->
                                Surface(
                                    color = if (msg.isUser) ShamBlue.copy(alpha = 0.25f) else ShamSurfaceElevated,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(0.92f).align(if (msg.isUser) Alignment.End else Alignment.Start)
                                ) {
                                    Text(msg.text, style = MaterialTheme.typography.bodySmall, color = if (msg.isUser) ShamSilverBright else ShamEmerald, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            placeholder = { Text(if (isEnglish) "e.g. Make it Reels 9:16 + golden sparks" else "مثال: خليه ريلز وحطلي شرار ذهبي…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("ai_montage_command_input")
                        )
                        Button(
                            onClick = { val s = commandInput.trim(); if (s.isNotEmpty()) { onSendCommand(s); commandInput = "" } },
                            enabled = !isAiBusy && commandInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.testTag("ai_montage_command_send_btn")
                        ) {
                            if (isAiBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ShamObsidian)
                            else Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                "auto" -> {
                    OutlinedButton(
                        onClick = { multiMediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        modifier = Modifier.fillMaxWidth().testTag("ai_montage_pick_media_btn")
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(if (selectedInputs.isEmpty()) (if (isEnglish) "Pick photos & videos" else "اختيار صور ومقاطع فيديو") else "${selectedInputs.size} ${if (isEnglish) "selected" else "عناصر محددة"}")
                    }
                    if (selectedInputs.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            selectedInputs.forEachIndexed { idx, item ->
                                InputChip(selected = true, onClick = { selectedInputs.removeAt(idx) }, label = { Text("${if (item.isVideo) "Video" else "Photo"} ${idx + 1} ✕") })
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MontageStylePreset.entries.forEach { preset ->
                            FilterChip(selected = selectedStyle == preset, onClick = { selectedStyle = preset }, label = { Text(preset.arabicLabel) }, modifier = Modifier.testTag("ai_montage_style_${preset.key}"))
                        }
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text(if (isEnglish) "Theme or mood (optional)" else "وصف أجواء المونتاج (اختياري)") },
                        modifier = Modifier.fillMaxWidth().testTag("ai_montage_prompt_input")
                    )
                    Button(
                        onClick = { onGenerateMontage(selectedInputs.toList(), prompt, selectedStyle); onDismiss() },
                        enabled = !isAiBusy && selectedInputs.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("ai_montage_generate_btn")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(if (isEnglish) "Build Auto Montage" else "إنشاء المونتاج التلقائي")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onAutoArrangeClips, modifier = Modifier.weight(1f).testTag("ai_auto_arrange_btn")) {
                            Text(if (isEnglish) "Auto Arrange" else "ترتيب تلقائي", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onAnalyzeProjectContent(); activeTab = "chat" },
                            modifier = Modifier.weight(1f).testTag("ai_analyze_content_btn")
                        ) {
                            Text(if (isEnglish) "Analyze Video" else "تحليل واقتراحات", fontSize = 11.sp)
                        }
                    }
                }
                "image" -> {
                    OutlinedTextField(
                        value = imgPrompt,
                        onValueChange = { imgPrompt = it },
                        label = { Text(if (isEnglish) "Describe the image to generate" else "صف الصورة المطلوب توليدها") },
                        placeholder = { Text(if (isEnglish) "Golden sunset over Damascus…" else "غروب ذهبي فوق قلعة دمشق…") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("ai_image_prompt_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ShamImageStyle.entries) { stOpt ->
                            FilterChip(selected = imgStyle == stOpt, onClick = { imgStyle = stOpt }, label = { Text(stOpt.arabicLabel) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = imgAsPip, onClick = { imgAsPip = !imgAsPip }, label = { Text(if (isEnglish) "Add as PIP" else "إضافة كتراكب PIP") })
                        FilterChip(selected = imgAnimate, onClick = { imgAnimate = !imgAnimate }, label = { Text(if (isEnglish) "Animate motion" else "تحريك تلقائي") })
                    }
                    Button(
                        onClick = { if (imgPrompt.isNotBlank()) onGenerateAiImage(imgPrompt, imgStyle, imgAsPip, imgAnimate) },
                        enabled = imgPrompt.isNotBlank() && aiImageState !is StudioAiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("ai_image_generate_btn")
                    ) {
                        if (aiImageState is StudioAiTaskState.Loading) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ShamObsidian)
                        } else {
                            Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                            Text(if (isEnglish) "Generate Image (Gemini)" else "توليد وإضافة للخط الزمني")
                        }
                    }
                    AiTaskStatusLine(aiImageState)
                }
                "cutout" -> {
                    if (!hasSelectedClip) {
                        Text(if (isEnglish) "Select a clip on the timeline first." else "اختر مقطعاً من الخط الزمني أولاً لتطبيق العزل أو الحذف.", color = ShamWarning, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = onApplyLocalCutout, enabled = hasSelectedClip, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isEnglish) "Apply Local Smart Cutout (Offline)" else "عزل الخلفية محلياً (أوفلاين)")
                    }
                    Button(
                        onClick = onAiRemoveBg,
                        enabled = hasSelectedClip && aiCutoutState !is StudioAiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isEnglish) "Remove Background (Gemini AI)" else "إزالة الخلفية بالذكاء الاصطناعي (Gemini)") }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = erasePrompt,
                            onValueChange = { erasePrompt = it },
                            placeholder = { Text(if (isEnglish) "Object to remove…" else "العنصر المراد إزالته…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { if (erasePrompt.isNotBlank()) { onAiRemoveObject(erasePrompt); erasePrompt = "" } },
                            enabled = hasSelectedClip && erasePrompt.isNotBlank() && aiCutoutState !is StudioAiTaskState.Loading
                        ) { Text(if (isEnglish) "Erase" else "إزالة") }
                    }
                    AiTaskStatusLine(aiCutoutState)
                }
                "captions" -> {
                    Button(
                        onClick = onPickMediaForCaptions,
                        enabled = aiCaptionState !is StudioAiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Subtitles, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (isEnglish) "Auto Captions from Audio/Video (Gemini)" else "ترجمة تلقائية من صوت/فيديو (Gemini)")
                    }
                    OutlinedTextField(
                        value = scriptInput,
                        onValueChange = { scriptInput = it },
                        label = { Text(if (isEnglish) "Script to Captions (Offline)" else "تحويل نص مكتوب إلى ترجمة (أوفلاين)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { if (scriptInput.isNotBlank()) { onCaptionsFromScript(scriptInput); scriptInput = "" } },
                        enabled = scriptInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isEnglish) "Split Script into Captions" else "تقسيم وإضافة للخط الزمني") }
                    AiTaskStatusLine(aiCaptionState)

                    Surface(color = ShamSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.MovieFilter, null, tint = ShamBlueSoft, modifier = Modifier.size(18.dp))
                                Text(if (isEnglish) "Animate Photo into Motion Clip" else "تحريك الصورة إلى مقطع متحرك", fontWeight = FontWeight.Bold, color = ShamBlueSoft)
                            }
                            Text(
                                if (isEnglish) "Note: Generative cloud video synthesis (Image-to-Video / Veo) is not available in the current SDK. Use real keyframe motion presets below to animate still clips smoothly."
                                else "ملاحظة بشفافية: توليد الفيديو السحابي التوليدي (مثل Veo) غير متاح في حزمة SDK الحالية؛ يمكنك تحريك الصور فعلياً عبر قوالب الحركة والإطارات المفتاحية أدناه.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ShamSilverMuted
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    "zoom_in" to "تقريب", "zoom_out" to "تبعيد",
                                    "pan_left" to "سحب يسار", "pan_right" to "سحب يمين",
                                    "dramatic_spin" to "دوران سينمائي", "pulse" to "نبض"
                                ).forEach { (key, label) ->
                                    SuggestionChip(
                                        onClick = { onAnimateSelectedClip(key) },
                                        enabled = hasSelectedClip,
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
                "tts" -> {
                    Text(
                        if (isEnglish) "Convert any text into a local WAV voiceover using your device's TTS voices (offline when voice pack is installed)."
                        else "حوّل أي نص إلى تعليق صوتي WAV محلي وأضفه مباشرة إلى الخط الزمني (يعمل أوفلاين عند توفر حزمة الصوت على الجهاز).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    OutlinedTextField(
                        value = ttsText,
                        onValueChange = { ttsText = it },
                        label = { Text(if (isEnglish) "Voiceover script" else "نص التعليق الصوتي") },
                        placeholder = { Text(if (isEnglish) "Welcome to Sham AI Studio…" else "أهلاً بكم في استوديو Sham AI…") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("ai_tts_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StudioTtsHelper.presets, key = { it.key }) { preset ->
                            FilterChip(
                                selected = ttsPreset.key == preset.key,
                                onClick = { ttsPreset = preset },
                                label = { Text(if (isEnglish) preset.labelEn else preset.labelAr) },
                                modifier = Modifier.testTag("ai_tts_voice_${preset.key}")
                            )
                        }
                    }
                    Button(
                        onClick = { if (ttsText.isNotBlank()) onGenerateTts(ttsText, ttsPreset) },
                        enabled = ttsText.isNotBlank() && ttsState !is StudioAiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("ai_tts_generate_btn")
                    ) {
                        if (ttsState is StudioAiTaskState.Loading) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ShamObsidian)
                        } else {
                            Text(if (isEnglish) "Synthesize & Add to Timeline" else "توليد وإضافة إلى مسار الصوت")
                        }
                    }
                    AiTaskStatusLine(ttsState)
                }
            }
        }
    }
}

@Composable
private fun AiTaskStatusLine(state: StudioAiTaskState) {
    when (state) {
        is StudioAiTaskState.Loading -> Text(state.label, style = MaterialTheme.typography.bodySmall, color = ShamBlueSoft)
        is StudioAiTaskState.Success -> Text(state.message, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
        is StudioAiTaskState.Error -> Text(state.message, style = MaterialTheme.typography.bodySmall, color = ShamError)
        StudioAiTaskState.Idle -> Unit
    }
}
