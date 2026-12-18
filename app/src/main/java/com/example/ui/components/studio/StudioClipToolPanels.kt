package com.example.ui.components.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.BackgroundCutoutSettings
import com.example.video.BeautySettings
import com.example.video.ChromaKeySettings
import com.example.video.ClipFitMode
import com.example.video.ClipMaskSettings
import com.example.video.ClipTransformSettings
import com.example.video.ColorGradingSettings
import com.example.video.CutoutMode
import com.example.video.KeyframeEasing
import com.example.video.MaskShapeType
import com.example.video.SlowMoInterpolationMode
import com.example.video.SpeedCurveEvaluator
import com.example.video.SpeedCurvePoint
import com.example.video.SpeedCurvePreset
import com.example.video.StudioAiTaskState
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private fun speedToLogUnit(speed: Float): Float =
    ((log10(speed.coerceIn(SpeedCurveEvaluator.MIN_SPEED, SpeedCurveEvaluator.MAX_SPEED).toDouble()) + 1.0) / 3.0).toFloat().coerceIn(0f, 1f)

private fun logUnitToSpeed(unit: Float): Float {
    val raw = 10.0.pow(unit.coerceIn(0f, 1f) * 3.0 - 1.0).toFloat()
    return when {
        raw < 1f -> (raw * 20f).roundToInt() / 20f
        raw < 10f -> (raw * 10f).roundToInt() / 10f
        else -> raw.roundToInt().toFloat()
    }.coerceIn(SpeedCurveEvaluator.MIN_SPEED, SpeedCurveEvaluator.MAX_SPEED)
}

private fun formatSpeedLabel(speed: Float): String = when {
    speed < 1f -> String.format("%.2fx", speed)
    speed < 10f -> String.format("%.1fx", speed)
    else -> String.format("%.0fx", speed)
}

@Composable
fun SpeedCurvePanel(
    clip: VideoTrackClip,
    initialCurveTab: Boolean,
    onSpeedChange: (Float) -> Unit,
    onCurveChange: (SpeedCurvePreset, List<SpeedCurvePoint>) -> Unit,
    onClose: () -> Unit,
    onSlowMoChange: (SlowMoInterpolationMode) -> Unit = {}
) {
    val isEn = LocalStudioEnglish.current
    var showCurve by remember(initialCurveTab) { mutableStateOf(initialCurveTab || clip.speedCurvePreset != SpeedCurvePreset.NONE) }
    val activePoints = remember(clip.speedCurvePreset, clip.speedCurvePoints) {
        if (clip.speedCurvePreset == SpeedCurvePreset.NONE) SpeedCurvePreset.CUSTOM.defaultPoints
        else SpeedCurveEvaluator.activePoints(clip.speedCurvePreset, clip.speedCurvePoints)
    }

    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("السرعة ومنحنى السرعة", "Speed & Curve"),
            subtitle = "${formatSpeedLabel(clip.speed)} • ${String.format("%.1f", clip.effectiveDurationMs / 1000f)}s",
            onClose = onClose
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showCurve, onClick = { showCurve = false }, label = { Text(st("عادي (0.1x-100x)", "Normal (0.1x-100x)")) })
                FilterChip(selected = showCurve, onClick = { showCurve = true }, label = { Text(st("منحنى", "Curve")) })
            }
            if (!showCurve) {
                StudioLabeledSlider(
                    label = st("سرعة التشغيل", "Playback speed"),
                    valueText = formatSpeedLabel(clip.speed),
                    value = speedToLogUnit(clip.speed),
                    valueRange = 0f..1f,
                    onValueChange = { onSpeedChange(logUnitToSpeed(it)) }
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0.1f, 0.25f, 0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 5.0f, 10.0f, 25.0f, 50.0f, 100.0f)) { sp ->
                        FilterChip(
                            selected = kotlin.math.abs(clip.speed - sp) < (sp * 0.08f).coerceAtLeast(0.03f) && clip.speedCurvePreset == SpeedCurvePreset.NONE,
                            onClick = { onSpeedChange(sp) },
                            label = { Text(formatSpeedLabel(sp)) },
                            modifier = Modifier.testTag("speed_preset_${sp}")
                        )
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SpeedCurvePreset.entries) { preset ->
                        FilterChip(
                            selected = clip.speedCurvePreset == preset,
                            onClick = { onCurveChange(preset, preset.defaultPoints) },
                            label = { Text(preset.label(isEn)) },
                            modifier = Modifier.testTag("speed_curve_${preset.key}")
                        )
                    }
                }
                if (clip.speedCurvePreset != SpeedCurvePreset.NONE) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioThemeTokens.CanvasBlack)
                            .padding(8.dp)
                    ) {
                        val baselineY = size.height * (1f - speedToLogUnit(1f))
                        drawLine(Color(0xFF334155), Offset(0f, baselineY), Offset(size.width, baselineY), strokeWidth = 1.5f)
                        val path = Path()
                        for (i in 0..40) {
                            val u = i / 40f
                            val sp = SpeedCurveEvaluator.sampleSpeedAt(u, activePoints)
                            val x = u * size.width
                            val y = size.height * (1f - speedToLogUnit(sp))
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, StudioThemeTokens.AccentPrimary, style = Stroke(width = 3.5f))
                        activePoints.forEach { pt ->
                            val x = pt.positionNorm * size.width
                            val y = size.height * (1f - speedToLogUnit(pt.speed))
                            drawCircle(Color.White, radius = 6f, center = Offset(x, y))
                            drawCircle(StudioThemeTokens.AccentPrimary, radius = 3.5f, center = Offset(x, y))
                        }
                    }
                    activePoints.forEachIndexed { idx, pt ->
                        StudioLabeledSlider(
                            label = "${st("نقطة", "Beat")} ${idx + 1} (${(pt.positionNorm * 100).roundToInt()}%)",
                            valueText = formatSpeedLabel(pt.speed),
                            value = speedToLogUnit(pt.speed),
                            valueRange = 0f..1f,
                            onValueChange = { u ->
                                val next = activePoints.toMutableList()
                                next[idx] = pt.copy(speed = logUnitToSpeed(u))
                                onCurveChange(SpeedCurvePreset.CUSTOM, next)
                            }
                        )
                    }
                }
            }
            Text(st("تنعيم الحركة البطيئة (Slow-Mo):", "Smooth Slow-Mo:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SlowMoInterpolationMode.entries) { mode ->
                    FilterChip(
                        selected = clip.slowMoMode == mode,
                        onClick = { onSlowMoChange(mode) },
                        label = { Text(mode.label(isEn), fontSize = 11.sp) },
                        modifier = Modifier.testTag("slowmo_mode_${mode.key}")
                    )
                }
            }
        }
    }
}

@Composable
fun ChromaKeyPanel(
    clip: VideoTrackClip,
    onChange: (ChromaKeySettings) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    val ck = clip.chromaKey
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("كروما كي (Chroma Key)", "Chroma Key"),
            onClose = onClose,
            trailing = {
                Switch(checked = ck.enabled, onCheckedChange = { onChange(ck.copy(enabled = it)) })
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            Text(st("اختر لون الخلفية المراد إزالته:", "Pick key color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StudioThemeTokens.ChromaSwatches) { (hex, labels) ->
                    val sel = ck.keyColorHex == hex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (sel) StudioThemeTokens.AccentPrimary.copy(alpha = 0.2f) else StudioThemeTokens.CardBg)
                            .border(1.dp, if (sel) StudioThemeTokens.AccentPrimary else StudioThemeTokens.DividerSubtle, RoundedCornerShape(20.dp))
                            .clickable { onChange(ck.copy(enabled = true, keyColorHex = hex)) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(Color(hex)).border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape))
                        Text(if (isEn) labels.second else labels.first, fontSize = 11.sp, color = ShamSilverBright)
                    }
                }
            }
            StudioLabeledSlider(st("الشدة", "Intensity"), "${(ck.intensity * 100).roundToInt()}%", ck.intensity, 0.05f..0.95f, { onChange(ck.copy(enabled = true, intensity = it)) })
            StudioLabeledSlider(st("الظل وإزالة التسرب", "Shadow & Spill"), "${(ck.shadow * 100).roundToInt()}%", ck.shadow, 0f..0.6f, { onChange(ck.copy(shadow = it)) })
            StudioLabeledSlider(st("نعومة الحواف", "Feather"), "${(ck.feather * 100).roundToInt()}%", ck.feather, 0.02f..0.5f, { onChange(ck.copy(feather = it)) })
        }
    }
}

@Composable
fun MaskPanel(
    clip: VideoTrackClip,
    onChange: (ClipMaskSettings) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    val m = clip.mask
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("الأقنعة (Masking)", "Mask"),
            onClose = onClose,
            trailing = {
                TextButton(onClick = { onChange(m.copy(inverted = !m.inverted)) }) {
                    Text(if (m.inverted) st("معكوس ✓", "Inverted ✓") else st("عكس", "Invert"))
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MaskShapeType.entries) { shape ->
                    FilterChip(
                        selected = m.shape == shape,
                        onClick = { onChange(m.copy(shape = shape)) },
                        label = { Text(shape.label(isEn)) }
                    )
                }
            }
            if (m.shape != MaskShapeType.NONE) {
                StudioLabeledSlider(st("العرض", "Width"), "${(m.widthNorm * 100).roundToInt()}%", m.widthNorm, 0.1f..1.4f, { onChange(m.copy(widthNorm = it)) })
                StudioLabeledSlider(st("الارتفاع", "Height"), "${(m.heightNorm * 100).roundToInt()}%", m.heightNorm, 0.1f..1.4f, { onChange(m.copy(heightNorm = it)) })
                StudioLabeledSlider(st("الموضع X", "Center X"), "${(m.centerX * 100).roundToInt()}%", m.centerX, 0f..1f, { onChange(m.copy(centerX = it)) })
                StudioLabeledSlider(st("الموضع Y", "Center Y"), "${(m.centerY * 100).roundToInt()}%", m.centerY, 0f..1f, { onChange(m.copy(centerY = it)) })
                StudioLabeledSlider(st("الدوران", "Rotation"), "${m.rotationDeg.roundToInt()}°", m.rotationDeg, -180f..180f, { onChange(m.copy(rotationDeg = it)) })
                StudioLabeledSlider(st("تنعيم الحافة", "Feather"), "${(m.feather * 100).roundToInt()}%", m.feather, 0f..0.5f, { onChange(m.copy(feather = it)) })
            }
        }
    }
}

@Composable
fun CutoutAndBeautyPanel(
    clip: VideoTrackClip,
    initialBeautyMode: Boolean,
    aiCutoutState: StudioAiTaskState,
    onCutoutChange: (BackgroundCutoutSettings) -> Unit,
    onBeautyChange: (BeautySettings) -> Unit,
    onAiRemoveBg: () -> Unit,
    onAiRemoveObject: (String) -> Unit,
    onClose: () -> Unit
) {
    var showBeauty by remember(initialBeautyMode) { mutableStateOf(initialBeautyMode) }
    var objectPrompt by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = if (showBeauty) st("تحسين البشرة والإضاءة", "Retouch & Beauty") else st("العزل وإزالة الخلفية", "Cutout & Erase"),
            onClose = onClose
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showBeauty, onClick = { showBeauty = false }, label = { Text(st("عزل / حذف", "Cutout")) })
                FilterChip(selected = showBeauty, onClick = { showBeauty = true }, label = { Text(st("تجميل البشرة", "Retouch")) })
            }
            if (!showBeauty) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = clip.cutout.mode == CutoutMode.NONE,
                        onClick = { onCutoutChange(BackgroundCutoutSettings(mode = CutoutMode.NONE)) },
                        label = { Text(st("بدون", "Off")) }
                    )
                    FilterChip(
                        selected = clip.cutout.mode == CutoutMode.SMART_BORDER,
                        onClick = { onCutoutChange(clip.cutout.copy(mode = CutoutMode.SMART_BORDER)) },
                        label = { Text(st("عزل محلي (أوفلاين)", "Local (Offline)")) }
                    )
                }
                if (clip.cutout.mode == CutoutMode.SMART_BORDER) {
                    StudioLabeledSlider(st("الحساسية", "Sensitivity"), "${(clip.cutout.sensitivity * 100).roundToInt()}%", clip.cutout.sensitivity, 0.08f..0.85f, { onCutoutChange(clip.cutout.copy(sensitivity = it)) })
                    StudioLabeledSlider(st("نعومة الحافة", "Feather"), "${(clip.cutout.feather * 100).roundToInt()}%", clip.cutout.feather, 0.04f..0.5f, { onCutoutChange(clip.cutout.copy(feather = it)) })
                }
                Button(
                    onClick = onAiRemoveBg,
                    enabled = aiCutoutState !is StudioAiTaskState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (aiCutoutState is StudioAiTaskState.Loading) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(st("إزالة الخلفية بالذكاء الاصطناعي (Gemini)", "Remove Background (Gemini AI)"))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = objectPrompt,
                        onValueChange = { objectPrompt = it },
                        placeholder = { Text(st("عنصر لإزالته (مثلاً: شخص، كوب…)", "Object to erase…")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { if (objectPrompt.isNotBlank()) { onAiRemoveObject(objectPrompt); objectPrompt = "" } },
                        enabled = objectPrompt.isNotBlank() && aiCutoutState !is StudioAiTaskState.Loading
                    ) { Text(st("إزالة", "Erase")) }
                }
                when (aiCutoutState) {
                    is StudioAiTaskState.Loading -> Text(aiCutoutState.label, style = MaterialTheme.typography.labelSmall, color = StudioThemeTokens.AccentSecondarySoft)
                    is StudioAiTaskState.Success -> Text(aiCutoutState.message, style = MaterialTheme.typography.labelSmall, color = StudioThemeTokens.AccentPrimary)
                    is StudioAiTaskState.Error -> Text(aiCutoutState.message, style = MaterialTheme.typography.labelSmall, color = StudioThemeTokens.Danger)
                    StudioAiTaskState.Idle -> Unit
                }
            } else {
                Text(
                    st("معالجة محلية انتقائية للون البشرة والإضاءة (بدون تغيير ملامح الوجه ثلاثي الأبعاد).", "Offline skin-tone smoothing and lighting retouch (no 3D facial reshaping)."),
                    style = MaterialTheme.typography.labelSmall,
                    color = ShamSilverMuted
                )
                val b = clip.beauty
                StudioLabeledSlider(st("تنعيم البشرة", "Smooth"), "${(b.smoothness * 100).roundToInt()}%", b.smoothness, 0f..1f, { onBeautyChange(b.copy(smoothness = it)) })
                StudioLabeledSlider(st("إشراقة البورتريه", "Brighten"), "${(b.brighten * 100).roundToInt()}%", b.brighten, 0f..1f, { onBeautyChange(b.copy(brighten = it)) })
                StudioLabeledSlider(st("توهج دافئ", "Warm Glow"), "${(b.warmGlow * 100).roundToInt()}%", b.warmGlow, 0f..1f, { onBeautyChange(b.copy(warmGlow = it)) })
                StudioLabeledSlider(st("إحمرار ناعم", "Rosy"), "${(b.rosy * 100).roundToInt()}%", b.rosy, 0f..1f, { onBeautyChange(b.copy(rosy = it)) })
                TextButton(onClick = { onBeautyChange(BeautySettings()) }) { Text(st("إعادة تعيين", "Reset")) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransformAndCropPanel(
    clip: VideoTrackClip,
    onTransformChange: (ClipTransformSettings) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onToggleReverse: () -> Unit,
    onStabilizeChange: (Float) -> Unit,
    onFreezeFrame: () -> Unit,
    onReplaceMedia: () -> Unit,
    onMergeNext: () -> Unit,
    onDuplicate: () -> Unit,
    onClose: () -> Unit,
    onExtractAudio: (() -> Unit)? = null,
    onMoveClip: ((Int) -> Unit)? = null
) {
    val isEn = LocalStudioEnglish.current
    val tf = clip.transform
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(title = st("التحويل والقص والتثبيت", "Transform & Stabilize"), onClose = onClose)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = onRotate90) {
                    Icon(Icons.AutoMirrored.Outlined.RotateRight, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text("90°")
                }
                FilterChip(selected = tf.flipHorizontal, onClick = onFlipH, label = { Text(st("قلب أفقي", "Flip H")) }, leadingIcon = { Icon(Icons.Outlined.Flip, null, Modifier.size(15.dp)) })
                FilterChip(selected = tf.flipVertical, onClick = onFlipV, label = { Text(st("قلب عمودي", "Flip V")) })
                FilterChip(selected = clip.reversed, onClick = onToggleReverse, label = { Text(st("عكس التشغيل", "Reverse")) })
                OutlinedButton(onClick = onFreezeFrame) { Icon(Icons.Outlined.AcUnit, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("تجميد", "Freeze")) }
                OutlinedButton(onClick = onReplaceMedia) { Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("استبدال", "Replace")) }
                OutlinedButton(onClick = onDuplicate) { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("تكرار", "Copy")) }
                if (!clip.isOverlayPip) {
                    OutlinedButton(onClick = onMergeNext) { Icon(Icons.AutoMirrored.Outlined.MergeType, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("دمج التالي", "Merge")) }
                }
                if (onExtractAudio != null) {
                    OutlinedButton(onClick = onExtractAudio, modifier = Modifier.testTag("transform_extract_audio_btn")) {
                        Text(st("استخراج الصوت", "Extract Audio"))
                    }
                }
                if (!clip.isOverlayPip && onMoveClip != null) {
                    OutlinedButton(onClick = { onMoveClip(-1) }) { Text(st("← تقديم", "← Earlier")) }
                    OutlinedButton(onClick = { onMoveClip(1) }) { Text(st("تأخير →", "Later →")) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClipFitMode.entries.forEach { mode ->
                    FilterChip(
                        selected = tf.fitMode == mode,
                        onClick = { onTransformChange(tf.copy(fitMode = mode)) },
                        label = { Text(mode.label(isEn)) }
                    )
                }
            }
            StudioLabeledSlider(st("تكبير/قص", "Zoom / Crop"), "${String.format("%.2f", tf.cropZoom)}x", tf.cropZoom, 0.6f..3.0f, { onTransformChange(tf.copy(cropZoom = it)) })
            StudioLabeledSlider(st("دوران دقيق", "Fine Rotate"), "${tf.rotationDeg.roundToInt()}°", tf.rotationDeg, -180f..360f, { onTransformChange(tf.copy(rotationDeg = it)) })
            StudioLabeledSlider(st("إزاحة X", "Pan X"), "${(tf.cropOffsetX * 100).roundToInt()}%", tf.cropOffsetX, -0.5f..0.5f, { onTransformChange(tf.copy(cropOffsetX = it)) })
            StudioLabeledSlider(st("إزاحة Y", "Pan Y"), "${(tf.cropOffsetY * 100).roundToInt()}%", tf.cropOffsetY, -0.5f..0.5f, { onTransformChange(tf.copy(cropOffsetY = it)) })
            StudioLabeledSlider(st("تثبيت الفيديو", "Stabilize"), "${(clip.stabilizationStrength * 100).roundToInt()}%", clip.stabilizationStrength, 0f..1f, onStabilizeChange)
            TextButton(onClick = { onTransformChange(ClipTransformSettings()); onStabilizeChange(0f) }) {
                Icon(Icons.Outlined.Restore, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("إعادة تعيين", "Reset"))
            }
        }
    }
}

@Composable
fun ColorAdjustPanel(
    clip: VideoTrackClip,
    isAiBusy: Boolean,
    onGradingChange: (ColorGradingSettings) -> Unit,
    onAutoEnhance: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val g = clip.colorGrading
    val params = listOf(
        "brightness" to st("السطوع", "Brightness"),
        "contrast" to st("التباين", "Contrast"),
        "saturation" to st("التشبع", "Saturation"),
        "exposure" to st("التعريض", "Exposure"),
        "highlights" to st("الإضاءة", "Highlights"),
        "shadows" to st("الظلال", "Shadows"),
        "warmth" to st("الحرارة", "Warmth"),
        "tint" to st("الصبغة", "Tint"),
        "fade" to st("البهتان", "Fade"),
        "vignette" to st("التعتيم", "Vignette"),
        "sharpen" to st("الحدة", "Sharpen"),
        "grain" to st("الحبيبات", "Grain")
    )
    var selectedParam by remember { mutableStateOf("brightness") }

    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("ضبط الألوان", "Adjust"),
            onClose = onClose,
            trailing = {
                TextButton(onClick = { onGradingChange(ColorGradingSettings(lutPresetKey = g.lutPresetKey)) }) {
                    Text(st("تصفير", "Reset"))
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onAutoEnhance(false) }, enabled = !isAiBusy, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(15.dp)); Spacer(Modifier.width(4.dp))
                    Text(st("تحسين تلقائي", "Auto"), fontSize = 11.sp)
                }
                Button(
                    onClick = { onAutoEnhance(true) },
                    enabled = !isAiBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(st("تحسين AI", "AI Enhance"), fontSize = 11.sp)
                }
            }
            when (selectedParam) {
                "brightness" -> StudioLabeledSlider(st("السطوع", "Brightness"), "${(g.brightness * 100).roundToInt()}", g.brightness, -0.5f..0.5f, { onGradingChange(g.copy(brightness = it)) })
                "contrast" -> StudioLabeledSlider(st("التباين", "Contrast"), "${(g.contrast * 100).roundToInt()}%", g.contrast, 0.5f..1.8f, { onGradingChange(g.copy(contrast = it)) })
                "saturation" -> StudioLabeledSlider(st("التشبع", "Saturation"), "${(g.saturation * 100).roundToInt()}%", g.saturation, 0f..2.0f, { onGradingChange(g.copy(saturation = it)) })
                "exposure" -> StudioLabeledSlider(st("التعريض", "Exposure"), "${(g.exposure * 100).roundToInt()}", g.exposure, -0.5f..0.5f, { onGradingChange(g.copy(exposure = it)) })
                "highlights" -> StudioLabeledSlider(st("الإضاءة", "Highlights"), "${(g.highlights * 100).roundToInt()}", g.highlights, -0.5f..0.5f, { onGradingChange(g.copy(highlights = it)) })
                "shadows" -> StudioLabeledSlider(st("الظلال", "Shadows"), "${(g.shadows * 100).roundToInt()}", g.shadows, -0.5f..0.5f, { onGradingChange(g.copy(shadows = it)) })
                "warmth" -> StudioLabeledSlider(st("الحرارة", "Warmth"), "${(g.warmth * 100).roundToInt()}", g.warmth, -0.5f..0.5f, { onGradingChange(g.copy(warmth = it)) })
                "tint" -> StudioLabeledSlider(st("الصبغة", "Tint"), "${(g.tint * 100).roundToInt()}", g.tint, -0.5f..0.5f, { onGradingChange(g.copy(tint = it)) })
                "fade" -> StudioLabeledSlider(st("البهتان", "Fade"), "${(g.fade * 100).roundToInt()}%", g.fade, 0f..0.6f, { onGradingChange(g.copy(fade = it)) })
                "vignette" -> StudioLabeledSlider(st("التعتيم", "Vignette"), "${(g.vignette * 100).roundToInt()}%", g.vignette, 0f..1f, { onGradingChange(g.copy(vignette = it)) })
                "sharpen" -> StudioLabeledSlider(st("الحدة", "Sharpen"), "${(g.sharpen * 100).roundToInt()}%", g.sharpen, 0f..1f, { onGradingChange(g.copy(sharpen = it)) })
                "grain" -> StudioLabeledSlider(st("الحبيبات", "Grain"), "${(g.grain * 100).roundToInt()}%", g.grain, 0f..1f, { onGradingChange(g.copy(grain = it)) })
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(params) { (key, label) ->
                    FilterChip(selected = selectedParam == key, onClick = { selectedParam = key }, label = { Text(label) })
                }
            }
        }
    }
}

@Composable
fun KeyframePanel(
    clip: VideoTrackClip,
    clipStartMs: Long,
    onAddOrUpdate: (Float, Float, Float, Float, Float, KeyframeEasing) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    onJumpTo: (Long) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    var scale by remember { mutableFloatStateOf(1.1f) }
    var rot by remember { mutableFloatStateOf(0f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    var easing by remember { mutableStateOf(KeyframeEasing.EASE_IN_OUT) }

    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("الإطارات المفتاحية (Keyframes)", "Keyframes"),
            subtitle = "${clip.keyframes.size} ◆",
            onClose = onClose,
            trailing = { if (clip.keyframes.isNotEmpty()) TextButton(onClick = onClear) { Text(st("مسح", "Clear")) } }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            if (clip.keyframes.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(clip.keyframes, key = { it.id }) { kf ->
                        Surface(
                            color = StudioThemeTokens.CardBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.clickable { onJumpTo(clipStartMs + kf.timeOffsetMs) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text("◆ ${String.format("%.1fs", kf.timeOffsetMs / 1000f)}", fontSize = 11.sp, color = StudioThemeTokens.Warning)
                                Spacer(Modifier.width(4.dp))
                                Text("✕", fontSize = 11.sp, color = ShamSilverMuted, modifier = Modifier.clickable { onDelete(kf.id) }.padding(2.dp))
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyframeEasing.entries.forEach { e ->
                    FilterChip(selected = easing == e, onClick = { easing = e }, label = { Text(e.label(isEn)) })
                }
            }
            StudioLabeledSlider(st("الحجم", "Scale"), "${String.format("%.2f", scale)}x", scale, 0.3f..3.0f, { scale = it })
            StudioLabeledSlider(st("الدوران", "Rotate"), "${rot.roundToInt()}°", rot, -180f..180f, { rot = it })
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(opacity * 100).roundToInt()}%", opacity, 0.05f..1f, { opacity = it })
            StudioLabeledSlider(st("إزاحة X", "Offset X"), "${(offX * 100).roundToInt()}%", offX, -0.5f..0.5f, { offX = it })
            StudioLabeledSlider(st("إزاحة Y", "Offset Y"), "${(offY * 100).roundToInt()}%", offY, -0.5f..0.5f, { offY = it })
            Button(
                onClick = { onAddOrUpdate(scale, rot, opacity, offX, offY, easing) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) { Text(st("حفظ Keyframe عند المؤشر", "Save Keyframe at Playhead")) }
        }
    }
}

@Composable
fun TransitionPanel(
    clip: VideoTrackClip,
    onSelect: (VideoTransitionType) -> Unit,
    onDurationChange: (Long) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    val infinite = rememberInfiniteTransition(label = "transition_thumbs")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "transition_phase"
    )
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(title = st("الانتقالات (Transitions)", "Transitions"), onClose = onClose)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VideoTransitionType.entries, key = { it.key }) { tr ->
                    val selected = clip.transitionIn == tr
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(66.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(tr) }
                            .padding(vertical = 2.dp)
                            .testTag("transition_tile_${tr.key}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, StudioThemeTokens.BrandGlowGradient, RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier.border(1.dp, StudioThemeTokens.DividerSubtle, RoundedCornerShape(10.dp))
                                    }
                                )
                        ) {
                            TransitionAnimatedThumbnail(
                                transition = tr,
                                phase = phase,
                                modifier = Modifier.size(58.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr.label(isEn),
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) StudioThemeTokens.AccentPrimaryBright else ShamSilverBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            StudioLabeledSlider(
                label = st("مدة الانتقال", "Duration"),
                valueText = "${String.format("%.2f", clip.transitionDurationMs / 1000f)}s",
                value = clip.transitionDurationMs.toFloat(),
                valueRange = 200f..1500f,
                onValueChange = { onDurationChange(it.toLong()) }
            )
        }
    }
}

@Composable
fun OpacityBlendVolumePanel(
    clip: VideoTrackClip,
    onOpacityBlendChange: (Float, String) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPipChange: ((Float, Float, Float) -> Unit)?,
    onClose: () -> Unit
) {
    val modes = listOf("normal", "screen", "multiply", "overlay", "lighten", "darken")
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(title = st("الشفافية والدمج والصوت", "Opacity, Blend & Volume"), onClose = onClose)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(clip.opacity * 100).roundToInt()}%", clip.opacity, 0.05f..1f, { onOpacityBlendChange(it, clip.blendMode) })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(modes) { m ->
                    FilterChip(selected = clip.blendMode == m, onClick = { onOpacityBlendChange(clip.opacity, m) }, label = { Text(m.uppercase()) })
                }
            }
            StudioLabeledSlider(st("صوت المقطع", "Clip Volume"), "${(clip.volume * 100).roundToInt()}%", clip.volume, 0f..1.5f, onVolumeChange)
            if (clip.isOverlayPip && onPipChange != null) {
                StudioLabeledSlider(st("حجم PIP", "PIP Scale"), "${(clip.pipScale * 100).roundToInt()}%", clip.pipScale, 0.12f..1.0f, { onPipChange(clip.pipX, clip.pipY, it) })
                StudioLabeledSlider(st("موضع PIP X", "PIP X"), "${(clip.pipX * 100).roundToInt()}%", clip.pipX, 0.05f..0.95f, { onPipChange(it, clip.pipY, clip.pipScale) })
                StudioLabeledSlider(st("موضع PIP Y", "PIP Y"), "${(clip.pipY * 100).roundToInt()}%", clip.pipY, 0.05f..0.95f, { onPipChange(clip.pipX, it, clip.pipScale) })
            }
        }
    }
}
