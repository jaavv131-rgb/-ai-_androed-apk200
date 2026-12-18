package com.example.ui.components.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamSilverMuted
import com.example.video.AppliedEffectLayer
import com.example.video.AudioTrackClip
import com.example.video.CanvasBackgroundSettings
import com.example.video.CanvasBgType
import com.example.video.StickerOverlayItem
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayItem
import com.example.video.TextTemplateCatalog
import com.example.video.VideoAspectRatio
import com.example.video.VoiceFilterPreset
import kotlin.math.roundToInt

@Composable
fun CanvasAndRatioPanel(
    aspectRatio: VideoAspectRatio,
    canvasBg: CanvasBackgroundSettings,
    initialCanvasTab: Boolean,
    onAspectChange: (VideoAspectRatio) -> Unit,
    onCanvasChange: (CanvasBackgroundSettings) -> Unit,
    onClose: () -> Unit
) {
    val isEn = LocalStudioEnglish.current
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = if (initialCanvasTab) st("خلفية اللوحة والنسبة", "Canvas & Ratio") else st("نسبة الأبعاد والخلفية", "Aspect Ratio & Canvas"),
            onClose = onClose
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            Text(st("الأبعاد:", "Aspect Ratio:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(VideoAspectRatio.entries) { ratio ->
                    FilterChip(
                        selected = aspectRatio == ratio,
                        onClick = { onAspectChange(ratio) },
                        label = { Text(ratio.label) }
                    )
                }
            }
            Text(st("خلفية الإطار:", "Canvas Background:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CanvasBgType.entries.forEach { t ->
                    FilterChip(
                        selected = canvasBg.type == t,
                        onClick = { onCanvasChange(canvasBg.copy(type = t)) },
                        label = { Text(t.label(isEn)) }
                    )
                }
            }
            when (canvasBg.type) {
                CanvasBgType.COLOR -> {
                    StudioColorSwatchRow(selectedHex = canvasBg.colorHex, onSelect = { onCanvasChange(canvasBg.copy(colorHex = it)) })
                }
                CanvasBgType.GRADIENT -> {
                    Text(st("اللون الأول:", "Start color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    StudioColorSwatchRow(selectedHex = canvasBg.colorHex, onSelect = { onCanvasChange(canvasBg.copy(colorHex = it)) })
                    Text(st("اللون الثاني:", "End color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    StudioColorSwatchRow(selectedHex = canvasBg.secondaryColorHex, onSelect = { onCanvasChange(canvasBg.copy(secondaryColorHex = it)) })
                }
                CanvasBgType.BLUR -> {
                    StudioLabeledSlider(
                        label = st("شدة الضبابية", "Blur Amount"),
                        valueText = "${(canvasBg.blurAmount * 100).roundToInt()}%",
                        value = canvasBg.blurAmount,
                        valueRange = 0.1f..1f,
                        onValueChange = { onCanvasChange(canvasBg.copy(blurAmount = it)) }
                    )
                }
            }
        }
    }
}

@Composable
fun TextInspectorPanel(
    item: TextOverlayItem,
    onUpdate: ((TextOverlayItem) -> TextOverlayItem) -> Unit,
    onAddKeyframe: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onOpenTemplates: () -> Unit = {},
    onOpenFonts: () -> Unit = {},
    onOpenKeyframes: () -> Unit = onAddKeyframe
) {
    val isEn = LocalStudioEnglish.current
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = st("تعديل النص والترجمة", "Edit Text & Caption"),
            subtitle = "${formatShortSec(item.startMs)} - ${formatShortSec(item.endMs)}",
            onClose = onClose,
            trailing = {
                IconButton(onClick = onDelete, modifier = Modifier.testTag("video_delete_selected_btn")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger)
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            OutlinedTextField(
                value = item.text,
                onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
                label = { Text(st("النص", "Text")) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(st("قوالب جاهزة:", "Templates:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onOpenTemplates, modifier = Modifier.testTag("text_inspector_templates_btn")) {
                        Text(st("معرض القوالب (100)", "100 Templates"))
                    }
                    OutlinedButton(onClick = onOpenFonts, modifier = Modifier.testTag("text_inspector_fonts_btn")) {
                        Text(st("الخطوط (28+)", "28+ Fonts"))
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TextTemplateCatalog.templates.take(24), key = { it.id }) { tpl ->
                    FilterChip(
                        selected = item.animation == tpl.animation && item.textColorHex == tpl.textColorHex,
                        onClick = {
                            onUpdate {
                                it.copy(
                                    text = it.text.ifBlank { tpl.sampleTextAr },
                                    fontKey = tpl.fontKey,
                                    animation = tpl.animation,
                                    textColorHex = tpl.textColorHex,
                                    bgColorHex = tpl.bgColorHex,
                                    strokeColorHex = tpl.strokeColorHex,
                                    strokeWidth = tpl.strokeWidth,
                                    shadowColorHex = tpl.shadowColorHex,
                                    shadowRadius = tpl.shadowRadius,
                                    animSpeed = tpl.animSpeed,
                                    fontSizeSp = tpl.fontSizeSp,
                                    letterSpacing = tpl.letterSpacing,
                                    isBold = tpl.isBold
                                )
                            }
                        },
                        label = { Text(if (isEn) tpl.nameEn else tpl.nameAr) },
                        modifier = Modifier.testTag("text_tpl_${tpl.id}")
                    )
                }
            }
            Text(st("الخط:", "Font:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ArabicFontOption.entries) { opt ->
                    FilterChip(
                        selected = item.fontKey.equals(opt.key, ignoreCase = true),
                        onClick = { onUpdate { it.copy(fontKey = opt.key) } },
                        label = { Text(opt.arabicName) }
                    )
                }
            }
            Text(st("الحركة:", "Animation:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TextAnimationStyle.entries) { anim ->
                    FilterChip(
                        selected = item.animation == anim,
                        onClick = { onUpdate { it.copy(animation = anim) } },
                        label = { Text(anim.label(isEn)) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = item.isBold, onClick = { onUpdate { it.copy(isBold = !it.isBold) } }, label = { Text(st("عريض", "Bold")) })
                OutlinedButton(onClick = onOpenKeyframes, modifier = Modifier.testTag("text_inspector_keyframes_btn")) {
                    Text("◆ ${st("إطارات مفتاحية", "Keyframes")} (${item.keyframes.size})")
                }
            }
            StudioLabeledSlider(st("سرعة الحركة", "Anim Speed"), "${String.format("%.2f", item.animSpeed)}x", item.animSpeed, 0.25f..3.0f, { v -> onUpdate { it.copy(animSpeed = v) } })
            Text(st("لون النص:", "Text Color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            StudioColorSwatchRow(selectedHex = item.textColorHex, onSelect = { c -> onUpdate { it.copy(textColorHex = c) } })
            Text(st("لون الخلفية:", "Background:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            StudioColorSwatchRow(selectedHex = item.bgColorHex, allowTransparent = true, onSelect = { c ->
                val withAlpha = if ((c ushr 24) == 0L) 0L else (0xAAL shl 24) or (c and 0x00FFFFFFL)
                onUpdate { it.copy(bgColorHex = withAlpha) }
            })
            Text(st("لون الظل:", "Shadow Color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            StudioColorSwatchRow(selectedHex = item.shadowColorHex, onSelect = { c -> onUpdate { it.copy(shadowColorHex = c) } })
            StudioLabeledSlider(st("نطاق الظل", "Shadow Radius"), "${String.format("%.1f", item.shadowRadius)}", item.shadowRadius, 0f..18f, { v -> onUpdate { it.copy(shadowRadius = v) } })
            Text(st("لون الإطار (Stroke):", "Stroke Color:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            StudioColorSwatchRow(selectedHex = item.strokeColorHex, onSelect = { c -> onUpdate { it.copy(strokeColorHex = c) } })
            StudioLabeledSlider(st("سمك الإطار", "Stroke Width"), "${String.format("%.1f", item.strokeWidth)}", item.strokeWidth, 0f..6f, { v -> onUpdate { it.copy(strokeWidth = v) } })
            StudioLabeledSlider(st("الحجم", "Font Size"), "${item.fontSizeSp.roundToInt()}", item.fontSizeSp, 12f..56f, { v -> onUpdate { it.copy(fontSizeSp = v) } })
            StudioLabeledSlider(st("الموضع X", "Pos X"), "${(item.xNorm * 100).roundToInt()}%", item.xNorm, 0.08f..0.92f, { v -> onUpdate { it.copy(xNorm = v) } })
            StudioLabeledSlider(st("الموضع Y", "Pos Y"), "${(item.yNorm * 100).roundToInt()}%", item.yNorm, 0.08f..0.92f, { v -> onUpdate { it.copy(yNorm = v) } })
            StudioLabeledSlider(st("الدوران", "Rotation"), "${item.rotationDeg.roundToInt()}°", item.rotationDeg, -180f..180f, { v -> onUpdate { it.copy(rotationDeg = v) } })
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(item.opacity * 100).roundToInt()}%", item.opacity, 0.05f..1f, { v -> onUpdate { it.copy(opacity = v) } })
            val durSec = ((item.endMs - item.startMs).coerceAtLeast(300L)) / 1000f
            StudioLabeledSlider(st("المدة", "Duration"), "${String.format("%.1f", durSec)}s", durSec, 0.5f..20f, { s ->
                onUpdate { it.copy(endMs = it.startMs + (s * 1000L).toLong()) }
            })
        }
    }
}

@Composable
fun StickerInspectorPanel(
    item: StickerOverlayItem,
    onUpdate: ((StickerOverlayItem) -> StickerOverlayItem) -> Unit,
    onAddKeyframe: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onOpenKeyframes: () -> Unit = onAddKeyframe
) {
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = "${item.emojiOrSymbol} ${item.label}",
            onClose = onClose,
            trailing = {
                IconButton(onClick = onDelete, modifier = Modifier.testTag("video_delete_selected_btn")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger)
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            OutlinedButton(onClick = onOpenKeyframes, modifier = Modifier.testTag("sticker_inspector_keyframes_btn")) {
                Text("◆ ${st("إطارات مفتاحية", "Keyframes")} (${item.keyframes.size})")
            }
            StudioLabeledSlider(st("الحجم", "Scale"), "${String.format("%.2f", item.scale)}x", item.scale, 0.3f..3.0f, { v -> onUpdate { it.copy(scale = v) } })
            StudioLabeledSlider(st("الموضع X", "Pos X"), "${(item.xNorm * 100).roundToInt()}%", item.xNorm, 0.05f..0.95f, { v -> onUpdate { it.copy(xNorm = v) } })
            StudioLabeledSlider(st("الموضع Y", "Pos Y"), "${(item.yNorm * 100).roundToInt()}%", item.yNorm, 0.05f..0.95f, { v -> onUpdate { it.copy(yNorm = v) } })
            StudioLabeledSlider(st("الدوران", "Rotation"), "${item.rotationDeg.roundToInt()}°", item.rotationDeg, -180f..180f, { v -> onUpdate { it.copy(rotationDeg = v) } })
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(item.opacity * 100).roundToInt()}%", item.opacity, 0.05f..1f, { v -> onUpdate { it.copy(opacity = v) } })
            val durSec = ((item.endMs - item.startMs).coerceAtLeast(300L)) / 1000f
            StudioLabeledSlider(st("المدة", "Duration"), "${String.format("%.1f", durSec)}s", durSec, 0.5f..20f, { s ->
                onUpdate { it.copy(endMs = it.startMs + (s * 1000L).toLong()) }
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectInspectorPanel(
    layer: AppliedEffectLayer,
    onUpdate: ((AppliedEffectLayer) -> AppliedEffectLayer) -> Unit,
    onToggleVisibility: () -> Unit,
    onMove: (Int) -> Unit,
    onSaveTemplate: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onReplace: () -> Unit = {}
) {
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = "✦ ${layer.titleAr}",
            subtitle = "${formatShortSec(layer.startMs)} - ${formatShortSec(layer.endMs)}",
            onClose = onClose,
            trailing = {
                IconButton(onClick = onToggleVisibility, modifier = Modifier.testTag("video_effect_visibility_btn")) {
                    Icon(if (layer.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, contentDescription = st("إظهار/إخفاء", "Toggle visibility"), tint = StudioThemeTokens.AccentPrimary)
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("video_delete_selected_btn")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger)
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = onReplace, modifier = Modifier.testTag("video_replace_effect_btn")) {
                    Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(16.dp), tint = StudioThemeTokens.CyanNeon)
                    Spacer(Modifier.width(4.dp))
                    Text(st("استبدال", "Replace"))
                }
                OutlinedButton(onClick = { onMove(-1) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(16.dp)); Text(st("للخلف", "Back")) }
                OutlinedButton(onClick = { onMove(1) }) { Text(st("للأمام", "Front")); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp)) }
                OutlinedButton(onClick = onSaveTemplate, modifier = Modifier.testTag("video_save_effect_template_btn")) {
                    Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(st("حفظ كقالب", "Save Preset"))
                }
            }
            StudioLabeledSlider(st("الشدة", "Intensity"), "${(layer.tweaks.intensity * 100).roundToInt()}%", layer.tweaks.intensity, 0.05f..1f, { v ->
                onUpdate { it.copy(tweaks = it.tweaks.copy(intensity = v)) }
            })
            StudioLabeledSlider(st("السرعة", "Speed"), "${String.format("%.2f", layer.tweaks.speed)}x", layer.tweaks.speed, 0.25f..2.5f, { v ->
                onUpdate { it.copy(tweaks = it.tweaks.copy(speed = v)) }
            })
            StudioLabeledSlider(st("الاتجاه", "Direction"), "${layer.tweaks.directionDeg.roundToInt()}°", layer.tweaks.directionDeg.coerceIn(0f, 360f), 0f..360f, { v ->
                onUpdate { it.copy(tweaks = it.tweaks.copy(directionDeg = v)) }
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = layer.tweaks.reversed,
                    onClick = { onUpdate { it.copy(tweaks = it.tweaks.copy(reversed = !it.tweaks.reversed)) } },
                    label = { Text(st("↺ عكس التأثير", "↺ Reverse Effect")) },
                    modifier = Modifier.testTag("effect_inspector_reverse_chip")
                )
            }
            StudioLabeledSlider(st("الشفافية", "Opacity"), "${(layer.opacity * 100).roundToInt()}%", layer.opacity, 0.05f..1f, { v ->
                onUpdate { it.copy(opacity = v) }
            })
            val startSec = (layer.startMs.coerceAtLeast(0L)) / 1000f
            val durMs = (layer.endMs - layer.startMs).coerceAtLeast(300L)
            StudioLabeledSlider(st("وقت البداية", "Start Time"), "${String.format("%.1f", startSec)}s", startSec, 0f..30f, { s ->
                val newStart = (s * 1000L).toLong().coerceAtLeast(0L)
                onUpdate { it.copy(startMs = newStart, endMs = newStart + durMs) }
            })
            val durSec = durMs / 1000f
            StudioLabeledSlider(st("المدة", "Duration"), "${String.format("%.1f", durSec)}s", durSec, 0.4f..25f, { s ->
                onUpdate { it.copy(endMs = it.startMs + (s * 1000L).toLong()) }
            })
            Text(st("اللون:", "Tint:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            StudioColorSwatchRow(selectedHex = layer.tweaks.tintColorHex, onSelect = { c ->
                onUpdate { it.copy(tweaks = it.tweaks.copy(tintColorHex = c)) }
            })
        }
    }
}

@Composable
fun AudioInspectorPanel(
    audio: AudioTrackClip,
    onUpdate: ((AudioTrackClip) -> AudioTrackClip) -> Unit,
    onPreview: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onSyncBeats: () -> Unit = {}
) {
    val isEn = LocalStudioEnglish.current
    Column(Modifier.fillMaxWidth().background(StudioThemeTokens.PanelBg)) {
        StudioPanelHeader(
            title = "♪ ${audio.title}",
            subtitle = "${formatShortSec(audio.startMs)} • ${String.format("%.1fs", audio.durationMs / 1000f)}",
            onClose = onClose,
            trailing = {
                IconButton(onClick = onPreview) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = st("استماع", "Preview"), tint = StudioThemeTokens.AccentPrimary)
                }
                IconButton(onClick = { onUpdate { it.copy(muted = !it.muted) } }) {
                    Icon(if (audio.muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = st("كتم", "Mute"), tint = ShamSilverMuted)
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("video_delete_selected_btn")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = st("حذف", "Delete"), tint = StudioThemeTokens.Danger)
                }
            }
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = audio.noiseReduction, onClick = { onUpdate { it.copy(noiseReduction = !it.noiseReduction) } }, label = { Text(st("تقليل الضوضاء", "Denoise")) })
                FilterChip(selected = audio.voiceEnhance, onClick = { onUpdate { it.copy(voiceEnhance = !it.voiceEnhance) } }, label = { Text(st("تحسين الصوت", "Enhance")) })
                FilterChip(selected = audio.echoEnabled, onClick = { onUpdate { it.copy(echoEnabled = !it.echoEnabled) } }, label = { Text(st("صدى", "Echo")) })
                FilterChip(
                    selected = audio.reversed,
                    onClick = { onUpdate { it.copy(reversed = !it.reversed) } },
                    label = { Text(st("↺ عكس", "↺ Reverse")) },
                    modifier = Modifier.testTag("audio_inspector_reverse_chip")
                )
            }
            OutlinedButton(
                onClick = onSyncBeats,
                modifier = Modifier.fillMaxWidth().testTag("audio_beat_sync_btn")
            ) {
                Text(st("♪ مزامنة الإيقاع التلقائية (Beat Sync)", "♪ Auto Beat Sync"))
            }
            Text(st("فلتر الصوت:", "Voice Filter:"), style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(VoiceFilterPreset.entries) { preset ->
                    FilterChip(
                        selected = audio.audioFilter == preset.key,
                        onClick = { onUpdate { it.copy(audioFilter = preset.key) } },
                        label = { Text(preset.label(isEn)) }
                    )
                }
            }
            StudioLabeledSlider(st("مستوى الصوت", "Volume"), "${(audio.volume * 100).roundToInt()}%", audio.volume, 0f..1.5f, { v -> onUpdate { it.copy(volume = v) } })
            StudioLabeledSlider(st("تلاشي الدخول", "Fade In"), "${audio.fadeInMs}ms", audio.fadeInMs.toFloat(), 0f..2000f, { v -> onUpdate { it.copy(fadeInMs = v.toLong()) } })
            StudioLabeledSlider(st("تلاشي الخروج", "Fade Out"), "${audio.fadeOutMs}ms", audio.fadeOutMs.toFloat(), 0f..2000f, { v -> onUpdate { it.copy(fadeOutMs = v.toLong()) } })
            StudioLabeledSlider(st("حدة الصوت (Pitch)", "Pitch"), "${String.format("%.2f", audio.pitchFactor)}x", audio.pitchFactor, 0.5f..2.0f, { v -> onUpdate { it.copy(pitchFactor = v) } })
        }
    }
}
