package com.example.ui.components.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AnimatedBrandWatermark
import com.example.ui.components.WatermarkVariant
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.ExportConfig
import com.example.video.ExportDeviceCapabilities
import com.example.video.ExportQualityPreset
import com.example.video.TextAnimationStyle
import com.example.video.VideoAspectRatio
import com.example.video.VideoExportState
import com.example.video.VideoProject
import com.example.video.VideoProjectTemplates

@Composable
fun StudioExportDialog(
    aspectRatio: VideoAspectRatio,
    totalDurationMs: Long,
    config: ExportConfig,
    capabilities: ExportDeviceCapabilities,
    exportState: VideoExportState,
    onConfigChange: (ExportConfig) -> Unit,
    onStartExport: (ExportConfig) -> Unit,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit,
    onContinueInBackground: () -> Unit = onDismiss,
    onCancelExport: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = { if (exportState is VideoExportState.Exporting) onContinueInBackground() else onDismiss() },
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        textContentColor = ShamSilverBright,
        title = { Text(st("تصدير الفيديو MP4", "Export MP4 Video"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                when (exportState) {
                    is VideoExportState.Exporting -> {
                        AnimatedBrandWatermark(
                            variant = WatermarkVariant.AI_LOADING,
                            size = 46.dp,
                            showLabel = true,
                            testTagName = "export_loading_watermark",
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 4.dp)
                        )
                        Text(exportState.statusLabel, style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(
                            progress = { exportState.progress.coerceIn(0f, 1f) },
                            color = StudioThemeTokens.AccentPrimary,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("${(exportState.progress * 100).toInt()}%", fontWeight = FontWeight.Bold, color = StudioThemeTokens.AccentPrimaryBright)
                    }
                    is VideoExportState.Completed -> {
                        val sizeMb = (exportState.fileSizeBytes / (1024f * 1024f)).coerceAtLeast(0.01f)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = StudioThemeTokens.AccentPrimary)
                            Text(st("اكتمل التصدير بنجاح!", "Export completed!"), fontWeight = FontWeight.Bold)
                        }
                        Text(
                            buildString {
                                append(st("الحجم: ", "Size: "))
                                append(String.format("%.2f MB", sizeMb))
                                append(" • ")
                                append(st("المدة: ", "Duration: "))
                                append(formatShortSec(exportState.durationMs))
                                append("\n")
                                append(
                                    if (exportState.includedAudio) st("✓ تم دمج المسار الصوتي AAC", "✓ AAC audio mixed")
                                    else st("فيديو بدون مسار صوتي مضاف", "Video only (no active audio track)")
                                )
                                if (exportState.includedWatermark) {
                                    append("\n")
                                    append(st("✓ تم تضمين العلامة المائية المتحركة (SHOR AI)", "✓ Animated watermark (SHOR AI) included"))
                                }
                                if (exportState.galleryUriString != null) {
                                    append("\n")
                                    append(st("✓ محفوظ في معرض الجهاز (Movies/ShamAI)", "✓ Saved to Gallery (Movies/ShamAI)"))
                                }
                                if (exportState.statusNote.isNotBlank()) {
                                    append("\n\n")
                                    append(exportState.statusNote)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                        Button(
                            onClick = { onShare(exportState.filePath) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().testTag("export_share_btn")
                        ) {
                            Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                            Text(st("مشاركة الفيديو", "Share Video"))
                        }
                    }
                    is VideoExportState.Failed -> {
                        Text(exportState.errorMessage, color = StudioThemeTokens.Danger, style = MaterialTheme.typography.bodySmall)
                    }
                    VideoExportState.Idle -> {
                        Text(st("الدقة:", "Resolution:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExportQualityPreset.entries) { preset ->
                                val (w, h) = preset.resolveDimensions(aspectRatio)
                                val suffix = if (preset == ExportQualityPreset.UHD_4K && !capabilities.supports4k) " (1080p*)" else ""
                                FilterChip(
                                    selected = config.quality == preset,
                                    onClick = {
                                        onConfigChange(config.copy(quality = preset, bitrateBps = preset.bitrateBps))
                                    },
                                    label = { Text("${preset.label}$suffix\n${w}×${h}", fontSize = 10.sp) },
                                    modifier = Modifier.testTag("export_quality_${preset.key}")
                                )
                            }
                        }
                        if (config.quality == ExportQualityPreset.UHD_4K && !capabilities.supports4k) {
                            Text(
                                st("* مشفر العتاد على هذا الجهاز لا يدعم 4K؛ سيتم التصدير بدقة 1080p تلقائياً.", "* Hardware encoder lacks 4K support; will export at 1080p."),
                                fontSize = 10.sp,
                                color = StudioThemeTokens.Warning
                            )
                        }
                        Text(st("معدل الإطارات (FPS):", "Frame Rate (FPS):"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(24, 30, 50, 60).forEach { fps ->
                                FilterChip(
                                    selected = config.fps == fps,
                                    onClick = { onConfigChange(config.copy(fps = fps)) },
                                    label = { Text("$fps") }
                                )
                            }
                        }
                        val maxMbps = if (config.quality == ExportQualityPreset.UHD_4K) 40f else 20f
                        StudioLabeledSlider(
                            label = st("معدل البت (Bitrate)", "Bitrate"),
                            valueText = "${String.format("%.1f", config.bitrateMbps)} Mbps",
                            value = config.bitrateMbps.coerceIn(1f, maxMbps),
                            valueRange = 1f..maxMbps,
                            onValueChange = { mbps -> onConfigChange(config.copy(bitrateBps = (mbps * 1_000_000f).toInt())) }
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(st("تضمين الصوت المدمج (AAC)", "Include Mixed Audio (AAC)"), style = MaterialTheme.typography.bodySmall)
                            Switch(checked = config.includeAudio, onCheckedChange = { onConfigChange(config.copy(includeAudio = it)) })
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(st("Smart HDR (تحسين النطاق الديناميكي)", "Smart HDR (Tone Boost)"), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    if (capabilities.supportsHdr10) {
                                        st("تحسين تباين وإضاءة Smart HDR (مشفّر HDR10 موجود؛ الإخراج متوافق 8-bit MP4)", "Smart HDR tone boost (HDR10 codec present; compatible 8-bit MP4)")
                                    } else {
                                        st("الجهاز لا يدعم مشفّر 10-bit HDR10 — سيُطبّق تحسين Smart HDR على إخراج SDR", "No 10-bit HDR10 encoder — applies Smart HDR boost on SDR output")
                                    },
                                    fontSize = 10.sp,
                                    color = ShamSilverMuted
                                )
                            }
                            Switch(
                                checked = config.smartHdr,
                                onCheckedChange = { onConfigChange(config.copy(smartHdr = it)) },
                                modifier = Modifier.testTag("export_smart_hdr_switch")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                AnimatedBrandWatermark(
                                    variant = WatermarkVariant.CORNER_BADGE,
                                    size = 22.dp,
                                    showLabel = false,
                                    playEntrance = false,
                                    enabled = config.includeWatermark,
                                    testTagName = "export_dialog_watermark_preview"
                                )
                                Column {
                                    Text(
                                        st("العلامة المائية المتحركة (SHOR AI)", "Animated Watermark (SHOR AI)"),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        st("تظهر بشفافية في زاوية الفيديو", "Transparent overlay in video corner"),
                                        fontSize = 10.sp,
                                        color = ShamSilverMuted
                                    )
                                }
                            }
                            Switch(
                                checked = config.includeWatermark,
                                onCheckedChange = { onConfigChange(config.copy(includeWatermark = it)) },
                                modifier = Modifier.testTag("export_watermark_switch")
                            )
                        }
                        Surface(color = StudioThemeTokens.CardBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${st("الحجم التقديري:", "Est. size:")} ~${String.format("%.1f MB", config.estimateFileSizeMb(totalDurationMs))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioThemeTokens.AccentPrimaryBright,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (exportState) {
                is VideoExportState.Idle, is VideoExportState.Failed -> {
                    Button(
                        onClick = { onStartExport(config) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                        modifier = Modifier.testTag("export_start_btn")
                    ) { Text(st("بدء التصدير", "Export")) }
                }
                is VideoExportState.Exporting -> {
                    Button(
                        onClick = onContinueInBackground,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                        modifier = Modifier.testTag("export_continue_bg_btn")
                    ) { Text(st("متابعة في الخلفية", "Continue in Background")) }
                }
                is VideoExportState.Completed -> {
                    TextButton(onClick = onDismiss) { Text(st("تم", "Done")) }
                }
            }
        },
        dismissButton = {
            if (exportState is VideoExportState.Exporting) {
                TextButton(onClick = onCancelExport, modifier = Modifier.testTag("export_cancel_btn")) {
                    Text(st("إلغاء", "Cancel"), color = StudioThemeTokens.Danger)
                }
            } else {
                TextButton(onClick = onDismiss) { Text(st("إغلاق", "Close")) }
            }
        }
    )
}

@Composable
fun StudioProjectsAndTemplatesDialog(
    initialTemplatesTab: Boolean,
    projects: List<VideoProject>,
    activeProjectId: String,
    onCreateProject: (String) -> Unit,
    onOpenProject: (String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showTemplates by remember(initialTemplatesTab) { mutableStateOf(initialTemplatesTab) }
    var newTitle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        textContentColor = ShamSilverBright,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showTemplates, onClick = { showTemplates = false }, label = { Text(st("مشاريعي", "Projects")) })
                FilterChip(selected = showTemplates, onClick = { showTemplates = true }, label = { Text(st("القوالب", "Templates")) })
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                if (!showTemplates) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            placeholder = { Text(st("اسم مشروع جديد…", "New project title…")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onCreateProject(newTitle); newTitle = ""; onDismiss() },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black)
                        ) { Text(st("إنشاء", "New")) }
                    }
                    projects.forEach { proj ->
                        val active = proj.id == activeProjectId
                        Surface(
                            color = if (active) StudioThemeTokens.AccentPrimary.copy(alpha = 0.14f) else StudioThemeTokens.CardBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenProject(proj.id); onDismiss() }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(proj.title, fontWeight = FontWeight.Bold, color = if (active) StudioThemeTokens.AccentPrimary else ShamSilverBright)
                                    Text("${proj.aspectRatio.label} • ${formatShortSec(proj.totalDurationMs())} • ${proj.clips.size} ${st("مقطع", "clips")}", fontSize = 11.sp, color = ShamSilverMuted)
                                }
                                IconButton(onClick = { onDuplicateProject(proj.id) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = st("نسخ", "Duplicate"), tint = ShamSilverMuted)
                                }
                                IconButton(onClick = { onDeleteProject(proj.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger)
                                }
                            }
                        }
                    }
                } else {
                    VideoProjectTemplates.all.forEach { tpl ->
                        Surface(
                            color = StudioThemeTokens.CardBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onApplyTemplate(tpl.id); onDismiss() }
                                .testTag("video_template_${tpl.id}")
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(tpl.titleAr, fontWeight = FontWeight.Bold, color = Color(tpl.accentColorHex))
                                    Text(tpl.aspectRatio.label, fontSize = 11.sp, color = ShamSilverMuted)
                                }
                                Text(tpl.subtitleAr, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(st("إغلاق", "Close")) } }
    )
}

@Composable
fun StudioAddTextDialog(
    onAddManual: (String, TextAnimationStyle, String) -> Unit,
    onPickMediaForAutoCaptions: () -> Unit,
    onGenerateFromScript: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenTemplates: (() -> Unit)? = null,
    onOpenFonts: (() -> Unit)? = null
) {
    val isEn = LocalStudioEnglish.current
    var mode by remember { mutableStateOf("manual") }
    var text by remember { mutableStateOf("") }
    var script by remember { mutableStateOf("") }
    var anim by remember { mutableStateOf(TextAnimationStyle.FADE_UP) }
    var fontKey by remember { mutableStateOf("CAIRO") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        textContentColor = ShamSilverBright,
        title = { Text(st("إضافة نص وترجمة", "Add Text & Captions")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == "manual", onClick = { mode = "manual" }, label = { Text(st("يدوي", "Manual")) })
                    FilterChip(selected = mode == "auto", onClick = { mode = "auto" }, label = { Text(st("ترجمة تلقائية", "Auto")) })
                }
                if (onOpenTemplates != null || onOpenFonts != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        if (onOpenTemplates != null) {
                            OutlinedButton(
                                onClick = { onDismiss(); onOpenTemplates() },
                                modifier = Modifier.weight(1f).testTag("add_text_open_templates_btn")
                            ) { Text(st("قوالب (100)", "Templates (100)"), fontSize = 11.sp, maxLines = 1) }
                        }
                        if (onOpenFonts != null) {
                            OutlinedButton(
                                onClick = { onDismiss(); onOpenFonts() },
                                modifier = Modifier.weight(1f).testTag("add_text_open_fonts_btn")
                            ) { Text(st("الخطوط (28+)", "Fonts (28+)"), fontSize = 11.sp, maxLines = 1) }
                        }
                    }
                }
                if (mode == "manual") {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text(st("اكتب النص هنا…", "Type text here…")) },
                        modifier = Modifier.fillMaxWidth().testTag("video_text_input")
                    )
                    Text(st("الخط:", "Font:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ArabicFontOption.entries) { opt ->
                            FilterChip(selected = fontKey == opt.key, onClick = { fontKey = opt.key }, label = { Text(opt.arabicName) })
                        }
                    }
                    Text(st("الحركة:", "Animation:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TextAnimationStyle.entries) { a ->
                            FilterChip(selected = anim == a, onClick = { anim = a }, label = { Text(a.label(isEn)) })
                        }
                    }
                } else {
                    Button(
                        onClick = { onPickMediaForAutoCaptions(); onDismiss() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Subtitles, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(st("استخراج الترجمة من ملف صوت/فيديو (Gemini)", "Transcribe Audio/Video (Gemini)"))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(st("أو قسّم نصاً مكتوباً تلقائياً (أوفلاين):", "Or split a written script offline:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    OutlinedTextField(
                        value = script,
                        onValueChange = { script = it },
                        minLines = 3,
                        placeholder = { Text(st("الصق نص التعليق الصوتي هنا…", "Paste voiceover script…")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (mode == "manual") {
                Button(
                    onClick = { if (text.isNotBlank()) { onAddManual(text, anim, fontKey); onDismiss() } },
                    enabled = text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                    modifier = Modifier.testTag("video_text_confirm_btn")
                ) { Text(st("إضافة", "Add")) }
            } else {
                Button(
                    onClick = { if (script.isNotBlank()) { onGenerateFromScript(script); onDismiss() } },
                    enabled = script.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black)
                ) { Text(st("تقسيم وإضافة", "Generate")) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(st("إلغاء", "Cancel")) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioStickersDialog(
    onPickSticker: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val stickers = remember {
        listOf(
            "✨" to "بريق", "🔥" to "نار", "⚡" to "برق", "🎬" to "كلاكيت",
            "🎥" to "كاميرا", "🌟" to "نجمة", "💎" to "ماسة", "🚀" to "صاروخ",
            "❤️" to "قلب", "🎵" to "موسيقى", "🔔" to "جرس", "👍" to "إعجاب",
            "🎉" to "احتفال", "👑" to "تاج", "💥" to "انفجار", "📍" to "موقع",
            "⏰" to "ساعة", "💯" to "100%", "🎯" to "هدف", "🏆" to "كأس"
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        title = { Text(st("الملصقات (Stickers)", "Stickers")) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stickers.forEach { (emoji, label) ->
                    Surface(
                        color = StudioThemeTokens.CardBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onPickSticker(emoji, label); onDismiss() }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                            Text(emoji, fontSize = 24.sp)
                            Text(label, fontSize = 10.sp, color = ShamSilverMuted)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(st("إغلاق", "Close")) } }
    )
}

@Composable
fun StudioAudioPickerDialog(
    onImportAudioFile: () -> Unit,
    onOpenSfxLibrary: () -> Unit,
    onDismiss: () -> Unit,
    onOpenTts: (() -> Unit)? = null,
    onExtractFromClip: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        title = { Text(st("إضافة صوت ومؤثرات", "Add Audio & SFX")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onImportAudioFile(); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.AudioFile, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(st("استيراد ملف صوت من الجهاز (MP3/WAV)", "Import Audio from Device"))
                }
                OutlinedButton(
                    onClick = { onOpenSfxLibrary(); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.GraphicEq, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(st("مكتبة المؤثرات الصوتية SFX", "Browse SFX Library"))
                }
                if (onOpenTts != null) {
                    OutlinedButton(
                        onClick = { onDismiss(); onOpenTts() },
                        modifier = Modifier.fillMaxWidth().testTag("audio_picker_tts_btn")
                    ) {
                        Text(st("تحويل النص إلى كلام (TTS)", "Text-to-Speech (TTS)"))
                    }
                }
                if (onExtractFromClip != null) {
                    OutlinedButton(
                        onClick = { onDismiss(); onExtractFromClip() },
                        modifier = Modifier.fillMaxWidth().testTag("audio_picker_extract_btn")
                    ) {
                        Text(st("استخراج الصوت من المقطع المحدد", "Extract Audio from Clip"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(st("إغلاق", "Close")) } }
    )
}

@Composable
fun StudioSaveEffectTemplateDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioThemeTokens.PanelBg,
        titleContentColor = StudioThemeTokens.AccentPrimary,
        title = { Text(st("حفظ سلسلة المؤثرات كقالب", "Save Effect Chain Preset")) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(st("اسم القالب…", "Preset name…")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("video_save_template_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                modifier = Modifier.testTag("video_save_template_confirm_btn")
            ) { Text(st("حفظ", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(st("إلغاء", "Cancel")) } }
    )
}
