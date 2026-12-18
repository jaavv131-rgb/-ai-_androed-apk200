package com.example.ui.components.studio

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.KeyframeEasing
import com.example.video.KeyframeInterpolator
import com.example.video.VideoKeyframe
import com.example.video.VideoTrackClip
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full CapCut-style Keyframe editor panel supporting Video clips, PIP overlays, Text, and Stickers.
 * Includes X/Y, scale, rotation, opacity, all 6 easings (Linear, Ease In, Ease Out, Ease In/Out,
 * Bounce, cubic-Bezier with live curve preview), copy/paste, timing nudge, speed scaling, and presets.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedKeyframePanel(
    targetTitle: String,
    keyframes: List<VideoKeyframe>,
    itemStartMs: Long,
    itemDurationMs: Long,
    playheadMs: Long,
    copiedKeyframe: VideoKeyframe?,
    onUpsert: (
        scale: Float,
        rot: Float,
        opacity: Float,
        offX: Float,
        offY: Float,
        easing: KeyframeEasing,
        bx1: Float,
        by1: Float,
        bx2: Float,
        by2: Float
    ) -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Long) -> Unit,
    onCopy: (VideoKeyframe) -> Unit,
    onPaste: () -> Unit,
    onScaleTiming: (Float) -> Unit,
    onApplyPreset: (String) -> Unit,
    onClear: () -> Unit,
    onJumpTo: (Long) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    val safeDur = itemDurationMs.coerceAtLeast(100L)
    val localMs = (playheadMs - itemStartMs).coerceIn(0L, safeDur)
    val nearestKf = remember(keyframes, localMs) {
        keyframes.minByOrNull { abs(it.timeOffsetMs - localMs) }?.takeIf { abs(it.timeOffsetMs - localMs) < 120L }
    }

    var scale by remember { mutableFloatStateOf(1.0f) }
    var rot by remember { mutableFloatStateOf(0f) }
    var opacity by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    var easing by remember { mutableStateOf(KeyframeEasing.EASE_IN_OUT) }
    var bx1 by remember { mutableFloatStateOf(0.42f) }
    var by1 by remember { mutableFloatStateOf(0f) }
    var bx2 by remember { mutableFloatStateOf(0.58f) }
    var by2 by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(localMs, nearestKf?.id, targetTitle) {
        if (nearestKf != null) {
            scale = nearestKf.scale
            rot = nearestKf.rotationDeg
            opacity = nearestKf.opacity
            offX = nearestKf.offsetX
            offY = nearestKf.offsetY
            easing = nearestKf.easing
            bx1 = nearestKf.bezierX1
            by1 = nearestKf.bezierY1
            bx2 = nearestKf.bezierX2
            by2 = nearestKf.bezierY2
        } else if (keyframes.isNotEmpty()) {
            val ev = KeyframeInterpolator.evaluate(keyframes, localMs)
            scale = ev.scale
            rot = ev.rotationDeg
            opacity = ev.opacity
            offX = ev.offsetX
            offY = ev.offsetY
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(StudioThemeTokens.PanelBg)
            .testTag("unified_keyframe_panel")
    ) {
        StudioPanelHeader(
            title = "${st("الإطارات المفتاحية", "Keyframes")} — $targetTitle",
            subtitle = "${keyframes.size} ◆ • ${String.format("%.2fs", localMs / 1000f)}",
            onClose = onClose,
            trailing = {
                if (keyframes.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text(st("مسح الكل", "Clear")) }
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            if (keyframes.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(keyframes.sortedBy { it.timeOffsetMs }, key = { it.id }) { kf ->
                        val isAt = nearestKf?.id == kf.id
                        Surface(
                            color = if (isAt) StudioThemeTokens.AccentPrimary.copy(alpha = 0.22f) else StudioThemeTokens.CardBg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (isAt) StudioThemeTokens.AccentPrimary else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onJumpTo(itemStartMs + kf.timeOffsetMs) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "◆ ${String.format("%.2fs", kf.timeOffsetMs / 1000f)}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isAt) FontWeight.Bold else FontWeight.Normal,
                                    color = StudioThemeTokens.Warning
                                )
                                IconButton(
                                    onClick = { onCopy(kf) },
                                    modifier = Modifier.testTag("kf_copy_${kf.id}")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = st("نسخ", "Copy"), tint = ShamSilverMuted, modifier = Modifier.size(14.dp))
                                }
                                IconButton(
                                    onClick = { onDelete(kf.id) },
                                    modifier = Modifier.testTag("kf_delete_${kf.id}")
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Copy/Paste/Move/Scale timing controls
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (copiedKeyframe != null) {
                    OutlinedButton(onClick = onPaste, modifier = Modifier.testTag("kf_paste_btn")) {
                        Icon(Icons.Outlined.ContentPaste, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(st("لصق هنا", "Paste"), fontSize = 11.sp)
                    }
                }
                if (nearestKf != null) {
                    OutlinedButton(onClick = { onMove(nearestKf.id, (nearestKf.timeOffsetMs - 100L).coerceAtLeast(0L)) }) {
                        Text("-0.1s", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onMove(nearestKf.id, (nearestKf.timeOffsetMs + 100L).coerceAtMost(safeDur)) }) {
                        Text("+0.1s", fontSize = 11.sp)
                    }
                }
                if (keyframes.size >= 2) {
                    OutlinedButton(onClick = { onScaleTiming(0.75f) }) { Text(st("تسريع 0.75x", "Speed 0.75x"), fontSize = 11.sp) }
                    OutlinedButton(onClick = { onScaleTiming(1.35f) }) { Text(st("تبطيء 1.35x", "Stretch 1.35x"), fontSize = 11.sp) }
                }
            }

            // Easing selection (all 6 including Bezier)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(KeyframeEasing.entries) { e ->
                    FilterChip(
                        selected = easing == e,
                        onClick = { easing = e },
                        label = { Text(e.label(isEn), fontSize = 11.sp) },
                        modifier = Modifier.testTag("kf_easing_${e.key}")
                    )
                }
            }

            if (easing == KeyframeEasing.BEZIER) {
                Surface(
                    color = StudioThemeTokens.CanvasBlack,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, StudioThemeTokens.AccentPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            // Diagonal linear reference
                            drawLine(
                                color = Color(0xFF334155),
                                start = Offset(0f, h),
                                end = Offset(w, 0f),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                            )
                            val p1 = Offset(bx1 * w, h * (1f - by1.coerceIn(-0.3f, 1.3f)))
                            val p2 = Offset(bx2 * w, h * (1f - by2.coerceIn(-0.3f, 1.3f)))
                            drawLine(Color(0xFF64748B), Offset(0f, h), p1, strokeWidth = 1.5f)
                            drawLine(Color(0xFF64748B), Offset(w, 0f), p2, strokeWidth = 1.5f)

                            val path = Path().apply {
                                moveTo(0f, h)
                                for (i in 1..40) {
                                    val x = i / 40f
                                    val y = KeyframeInterpolator.solveCubicBezier(x, bx1, by1, bx2, by2)
                                    lineTo(x * w, h * (1f - y.coerceIn(-0.3f, 1.3f)))
                                }
                            }
                            drawPath(path, StudioThemeTokens.AccentPrimary, style = Stroke(width = 3.5f))
                            drawCircle(Color(0xFFFFC107), radius = 6f, center = p1)
                            drawCircle(Color(0xFF38BDF8), radius = 6f, center = p2)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                Triple(st("سلس", "Smooth"), 0.42f to 0f, 0.58f to 1f),
                                Triple(st("سريع", "Snap"), 0.16f to 1f, 0.30f to 1f),
                                Triple(st("سينمائي", "Cinema"), 0.65f to 0f, 0.35f to 1f),
                                Triple(st("ارتداد", "Pop"), 0.34f to 1.4f, 0.64f to 1f)
                            ).forEach { (label, c1, c2) ->
                                SuggestionChip(
                                    onClick = { bx1 = c1.first; by1 = c1.second; bx2 = c2.first; by2 = c2.second },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                StudioLabeledSlider("X1", String.format("%.2f", bx1), bx1, 0f..1f, { bx1 = it })
                                StudioLabeledSlider("Y1", String.format("%.2f", by1), by1, -0.4f..1.4f, { by1 = it })
                            }
                            Column(Modifier.weight(1f)) {
                                StudioLabeledSlider("X2", String.format("%.2f", bx2), bx2, 0f..1f, { bx2 = it })
                                StudioLabeledSlider("Y2", String.format("%.2f", by2), by2, -0.4f..1.4f, { by2 = it })
                            }
                        }
                    }
                }
            }

            StudioLabeledSlider(st("الحجم", "Scale"), "${String.format("%.2f", scale)}x", scale, 0.3f..3.0f, { scale = it })
            StudioLabeledSlider(st("الدوران", "Rotate"), "${rot.roundToInt()}°", rot, -180f..180f, { rot = it })
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(opacity * 100).roundToInt()}%", opacity, 0.05f..1f, { opacity = it })
            StudioLabeledSlider(st("إزاحة X", "Offset X"), "${(offX * 100).roundToInt()}%", offX, -0.6f..0.6f, { offX = it })
            StudioLabeledSlider(st("إزاحة Y", "Offset Y"), "${(offY * 100).roundToInt()}%", offY, -0.6f..0.6f, { offY = it })

            // Quick motion presets
            val motionPresets = listOf(
                "zoom_in" to st("تقريب", "Zoom In"),
                "zoom_out" to st("تبعيد", "Zoom Out"),
                "pan_left" to st("سحب يسار", "Pan Left"),
                "pan_right" to st("سحب يمين", "Pan Right"),
                "dramatic_spin" to st("دوران", "Spin"),
                "pulse" to st("نبض", "Pulse")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(motionPresets) { (key, label) ->
                    SuggestionChip(onClick = { onApplyPreset(key) }, label = { Text(label, fontSize = 11.sp) })
                }
            }

            Button(
                onClick = { onUpsert(scale, rot, opacity, offX, offY, easing, bx1, by1, bx2, by2) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().testTag("kf_save_btn")
            ) {
                Text(
                    if (nearestKf != null) st("تحديث Keyframe الحالي ◆", "Update Keyframe ◆")
                    else st("إضافة Keyframe عند المؤشر ◆", "Add Keyframe at Playhead ◆"),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

data class TrackBindOption(
    val id: String,
    val kind: String, // "text" | "sticker" | "pip"
    val label: String
)

/**
 * Motion Tracking panel backed by [com.example.video.MotionTrackEngine].
 * Lets the user position a tracking box, compute the target trajectory, and bind it as keyframes
 * onto any Text, Sticker, or PIP overlay.
 */
@Composable
fun MotionTrackingPanel(
    clip: VideoTrackClip,
    targetX: Float,
    targetY: Float,
    boxSize: Float,
    isTracking: Boolean,
    bindOptions: List<TrackBindOption>,
    onTargetChange: (Float, Float, Float) -> Unit,
    onStartTrack: () -> Unit,
    onBindOption: (TrackBindOption) -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(StudioThemeTokens.PanelBg)
            .testTag("motion_tracking_panel")
    ) {
        StudioPanelHeader(
            title = st("تتبع الحركة (Motion Tracking)", "Motion Tracking"),
            subtitle = clip.motionTrack?.let { "${it.samples.size} ${st("نقطة", "pts")}" } ?: st("جاهز", "Ready"),
            onClose = onClose
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                st("حدّد مربع الهدف فوق المعاينة ثم اضغط «بدء التتبع»، وبعدها اربطه بنص أو ملصق أو طبقة PIP.", "Position the target box on the preview, tap Start Tracking, then bind it to any Text, Sticker, or PIP overlay."),
                style = MaterialTheme.typography.labelSmall,
                color = ShamSilverMuted
            )
            StudioLabeledSlider(st("الهدف X", "Target X"), "${(targetX * 100).roundToInt()}%", targetX, 0.1f..0.9f, { onTargetChange(it, targetY, boxSize) })
            StudioLabeledSlider(st("الهدف Y", "Target Y"), "${(targetY * 100).roundToInt()}%", targetY, 0.1f..0.9f, { onTargetChange(targetX, it, boxSize) })
            StudioLabeledSlider(st("حجم المربع", "Box Size"), "${(boxSize * 100).roundToInt()}%", boxSize, 0.08f..0.38f, { onTargetChange(targetX, targetY, it) })

            Button(
                onClick = onStartTrack,
                enabled = !isTracking,
                colors = ButtonDefaults.buttonColors(containerColor = StudioThemeTokens.AccentPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().testTag("motion_track_start_btn")
            ) {
                if (isTracking) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                    Spacer(Modifier.width(8.dp))
                    Text(st("جارٍ تحليل الحركة…", "Tracking motion…"))
                } else {
                    Icon(Icons.Outlined.CenterFocusWeak, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(st("بدء تتبع الحركة", "Start Motion Tracking"), fontWeight = FontWeight.Bold)
                }
            }

            if (clip.motionTrack != null && clip.motionTrack.samples.isNotEmpty()) {
                val avgConf = clip.motionTrack.samples.map { it.confidence }.average()
                Text(
                    st("تم حفظ المسار (${clip.motionTrack.samples.size} نقطة • دقة ${(avgConf * 100).roundToInt()}%). اختر عنصراً للربط:", "Track saved (${clip.motionTrack.samples.size} pts • ${(avgConf * 100).roundToInt()}% confidence). Bind to:"),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioThemeTokens.AccentPrimaryBright
                )
                if (bindOptions.isEmpty()) {
                    Text(
                        st("أضف نصاً أو ملصقاً أو تراكب PIP أولاً لربطه بمسار التتبع.", "Add a Text, Sticker, or PIP layer first to bind this track."),
                        style = MaterialTheme.typography.labelSmall,
                        color = ShamSilverMuted
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(bindOptions, key = { "${it.kind}_${it.id}" }) { opt ->
                            OutlinedButton(
                                onClick = { onBindOption(opt) },
                                modifier = Modifier.testTag("motion_bind_${opt.kind}_${opt.id}")
                            ) {
                                Icon(Icons.Outlined.Link, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(opt.label, fontSize = 11.sp, color = ShamSilverBright)
                            }
                        }
                    }
                }
            }
        }
    }
}
