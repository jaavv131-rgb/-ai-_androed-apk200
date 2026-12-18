package com.example.ui.components.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.AudioDspAndMixer
import com.example.video.SpeedCurvePreset
import com.example.video.VideoKeyframe
import com.example.video.VideoProject
import com.example.video.VideoTransitionType
import com.example.viewmodel.TimelineSelection
import kotlin.math.roundToLong

@Composable
fun StudioTimelineView(
    project: VideoProject,
    playheadMs: Long,
    selection: TimelineSelection,
    onSeek: (Long) -> Unit,
    onSelect: (TimelineSelection) -> Unit,
    onAddMedia: () -> Unit,
    onToggleMainMute: () -> Unit,
    onClickTransition: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAddAudio: () -> Unit = {}
) {
    val totalMs = project.totalDurationMs().coerceAtLeast(1000L)
    var pxPerSecDp by remember { mutableFloatStateOf(58f) }
    val density = LocalDensity.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val trackWidthDp: Dp = ((totalMs / 1000f) * pxPerSecDp).coerceAtLeast(320f).dp
    val playheadXDp: Dp = ((playheadMs / 1000f) * pxPerSecDp).dp
    val currentPlayheadMs by rememberUpdatedState(playheadMs)
    val allMainMuted = project.clips.isNotEmpty() && project.clips.all { it.muted }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioThemeTokens.PanelBg)
            .testTag("video_multi_track_timeline")
    ) {
        // Compact Scrubber + Zoom bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .height(48.dp)
        ) {
            IconButton(
                onClick = onToggleMainMute,
                modifier = Modifier.testTag("video_mute_main_btn")
            ) {
                Icon(
                    imageVector = if (allMainMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = st("كتم الصوت الرئيسي", "Mute main audio"),
                    tint = if (allMainMuted) StudioThemeTokens.Danger else ShamSilverMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Slider(
                value = playheadMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                onValueChange = { onSeek(it.roundToLong()) },
                valueRange = 0f..totalMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = StudioThemeTokens.AccentPrimary,
                    inactiveTrackColor = StudioThemeTokens.DividerSubtle
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("video_timeline_scrubber")
            )
            IconButton(onClick = { pxPerSecDp = (pxPerSecDp - 14f).coerceIn(28f, 140f) }) {
                Icon(Icons.Outlined.ZoomOut, contentDescription = st("تصغير", "Zoom out"), tint = ShamSilverMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { pxPerSecDp = (pxPerSecDp + 14f).coerceIn(28f, 140f) }) {
                Icon(Icons.Outlined.ZoomIn, contentDescription = st("تكبير", "Zoom in"), tint = ShamSilverMuted, modifier = Modifier.size(18.dp))
            }
        }

        // Scrollable Multi-Track Canvas (Always LTR along the time axis, even in Arabic UI)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
                    .pointerInput(pxPerSecDp, totalMs) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val pxPerSec = with(density) { pxPerSecDp.dp.toPx() }.coerceAtLeast(1f)
                            val deltaMs = ((dragAmount / pxPerSec) * 1000f).roundToLong()
                            onSeek((currentPlayheadMs + deltaMs).coerceIn(0L, totalMs))
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.width(trackWidthDp + 84.dp)
                ) {
                    // 1. Time Ruler
                    TimeRulerRow(totalMs = totalMs, pxPerSecDp = pxPerSecDp, width = trackWidthDp)

                    // 2. Main Video Track with clickable transition connectors & trailing '+' button
                    Box(modifier = Modifier.height(54.dp).fillMaxWidth()) {
                        val ranges = project.clipTimeRanges()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            ranges.forEachIndexed { idx, (clip, _) ->
                                val wDp = ((clip.effectiveDurationMs / 1000f) * pxPerSecDp).coerceAtLeast(48f).dp
                                val isSel = selection is TimelineSelection.Clip && selection.clipId == clip.id && !selection.isPip
                                val accent = Color(clip.accentColorHex)
                                Box(
                                    modifier = Modifier
                                        .width(wDp)
                                        .fillMaxHeight()
                                        .padding(end = 2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.18f), accent.copy(alpha = 0.32f))
                                            )
                                        )
                                        .border(
                                            width = if (isSel) 2.dp else 1.dp,
                                            color = if (isSel) Color.White else StudioThemeTokens.TrackVideoBorder.copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onSelect(TimelineSelection.Clip(clip.id, isPip = false)) }
                                        .testTag("timeline_clip_${clip.id}")
                                ) {
                                    // Subtle CapCut-style filmstrip frame divider ticks
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val frameStep = 28.dp.toPx()
                                        var fx = frameStep
                                        while (fx < size.width) {
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.08f),
                                                start = Offset(fx, 2f),
                                                end = Offset(fx, size.height - 2f),
                                                strokeWidth = 1f
                                            )
                                            fx += frameStep
                                        }
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = if (isSel) 10.dp else 6.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = clip.title,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = String.format("%.1fs", clip.effectiveDurationMs / 1000f),
                                                fontSize = 9.sp,
                                                color = ShamSilverBright
                                            )
                                            if (clip.speedCurvePreset != SpeedCurvePreset.NONE) {
                                                Text("⚡", fontSize = 9.sp)
                                            } else if (clip.speed != 1f) {
                                                Text("${String.format("%.1f", clip.speed)}x", fontSize = 9.sp, color = StudioThemeTokens.AccentPrimaryBright)
                                            }
                                            if (clip.reversed) Text("⟲", fontSize = 9.sp, color = StudioThemeTokens.Warning)
                                            if (clip.keyframes.isNotEmpty()) Text("◆${clip.keyframes.size}", fontSize = 8.sp, color = StudioThemeTokens.Warning)
                                        }
                                    }
                                    if (clip.keyframes.isNotEmpty()) {
                                        KeyframeDiamondsOverlay(
                                            keyframes = clip.keyframes,
                                            durationMs = clip.effectiveDurationMs,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .height(12.dp)
                                        )
                                    }
                                    // Crisp CapCut-style left/right selection trim bars
                                    if (isSel) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .width(6.dp)
                                                .fillMaxHeight()
                                                .background(Color.White)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .width(6.dp)
                                                .fillMaxHeight()
                                                .background(Color.White)
                                        )
                                    }
                                    if (idx > 0) {
                                        val hasTr = clip.transitionIn != VideoTransitionType.NONE
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .minimumInteractiveComponentSize()
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(if (hasTr) StudioThemeTokens.AccentPrimary else Color(0xFF1E293B))
                                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                                .clickable { onClickTransition(clip.id) }
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Outlined.CompareArrows,
                                                contentDescription = st("انتقال", "Transition"),
                                                tint = if (hasTr) Color.Black else Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            // Pinned '+' Add Media button at end of main track
                            Surface(
                                color = StudioThemeTokens.AccentPrimary,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clickable(onClick = onAddMedia)
                                    .testTag("video_add_media_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Add, contentDescription = st("إضافة وسائط", "Add media"), tint = Color.Black, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }

                    // 2b. CapCut-style quick "+ Add audio" row right beneath main track
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .width(trackWidthDp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioThemeTokens.TileBg.copy(alpha = 0.85f))
                            .border(0.8.dp, StudioThemeTokens.TrackAudioBorder.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                            .clickable(onClick = onAddAudio)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("timeline_add_audio_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = StudioThemeTokens.TrackAudioBorder,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = st("+ إضافة صوت", "+ Add audio"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = ShamSilverBright
                        )
                    }

                    // 3. PIP Overlays Track
                    if (project.overlayClips.isNotEmpty()) {
                        PositionedTrackRow(height = 30.dp, width = trackWidthDp) {
                            project.overlayClips.forEach { pip ->
                                val left = ((pip.timelineStartMs / 1000f) * pxPerSecDp).dp
                                val w = ((pip.effectiveDurationMs / 1000f) * pxPerSecDp).coerceAtLeast(42f).dp
                                val isSel = selection is TimelineSelection.Clip && selection.clipId == pip.id && selection.isPip
                                TrackPill(
                                    label = "PIP: ${pip.title}",
                                    bg = StudioThemeTokens.TrackPip,
                                    border = if (isSel) Color.White else StudioThemeTokens.TrackPipBorder,
                                    keyframes = pip.keyframes,
                                    durationMs = pip.effectiveDurationMs,
                                    modifier = Modifier.offset(x = left).width(w),
                                    onClick = { onSelect(TimelineSelection.Clip(pip.id, isPip = true)) }
                                )
                            }
                        }
                    }

                    // 4. Text / Captions Track
                    if (project.textOverlays.isNotEmpty()) {
                        PositionedTrackRow(height = 28.dp, width = trackWidthDp) {
                            project.textOverlays.forEach { t ->
                                val left = ((t.startMs / 1000f) * pxPerSecDp).dp
                                val dur = (t.endMs - t.startMs).coerceAtLeast(300L)
                                val w = ((dur / 1000f) * pxPerSecDp).coerceAtLeast(44f).dp
                                val isSel = selection is TimelineSelection.Text && selection.textId == t.id
                                TrackPill(
                                    label = "T ${t.text}",
                                    bg = StudioThemeTokens.TrackText,
                                    border = if (isSel) Color.White else StudioThemeTokens.TrackTextBorder,
                                    keyframes = t.keyframes,
                                    durationMs = dur,
                                    modifier = Modifier.offset(x = left).width(w),
                                    onClick = { onSelect(TimelineSelection.Text(t.id)) }
                                )
                            }
                        }
                    }

                    // 5. Stickers Track
                    if (project.stickerOverlays.isNotEmpty()) {
                        PositionedTrackRow(height = 26.dp, width = trackWidthDp) {
                            project.stickerOverlays.forEach { stItem ->
                                val left = ((stItem.startMs / 1000f) * pxPerSecDp).dp
                                val dur = (stItem.endMs - stItem.startMs).coerceAtLeast(300L)
                                val w = ((dur / 1000f) * pxPerSecDp).coerceAtLeast(40f).dp
                                val isSel = selection is TimelineSelection.Sticker && selection.stickerId == stItem.id
                                TrackPill(
                                    label = "${stItem.emojiOrSymbol} ${stItem.label}",
                                    bg = StudioThemeTokens.TrackSticker,
                                    border = if (isSel) Color.White else StudioThemeTokens.TrackStickerBorder,
                                    keyframes = stItem.keyframes,
                                    durationMs = dur,
                                    modifier = Modifier.offset(x = left).width(w),
                                    onClick = { onSelect(TimelineSelection.Sticker(stItem.id)) }
                                )
                            }
                        }
                    }

                    // 6. Applied Effects Track
                    if (project.appliedEffects.isNotEmpty()) {
                        PositionedTrackRow(height = 28.dp, width = trackWidthDp) {
                            project.appliedEffects.forEach { fx ->
                                val left = ((fx.startMs / 1000f) * pxPerSecDp).dp
                                val w = (((fx.endMs - fx.startMs).coerceAtLeast(300L) / 1000f) * pxPerSecDp).coerceAtLeast(48f).dp
                                val isSel = selection is TimelineSelection.Effect && selection.layerId == fx.id
                                TrackPill(
                                    label = "✦ ${fx.titleAr}",
                                    bg = StudioThemeTokens.TrackEffect.copy(alpha = if (fx.isVisible) 1f else 0.4f),
                                    border = if (isSel) Color.White else StudioThemeTokens.TrackEffectBorder,
                                    hidden = !fx.isVisible,
                                    modifier = Modifier.offset(x = left).width(w),
                                    onClick = { onSelect(TimelineSelection.Effect(fx.id)) }
                                )
                            }
                        }
                    }

                    // 7. Audio / SFX Track with Waveform Bars
                    if (project.audioClips.isNotEmpty()) {
                        PositionedTrackRow(height = 34.dp, width = trackWidthDp) {
                            project.audioClips.forEach { audio ->
                                val left = ((audio.startMs / 1000f) * pxPerSecDp).dp
                                val w = ((audio.durationMs.coerceAtLeast(300L) / 1000f) * pxPerSecDp).coerceAtLeast(52f).dp
                                val isSel = selection is TimelineSelection.Audio && selection.audioId == audio.id
                                val bars = remember(audio.id, audio.muted, audio.volume) {
                                    AudioDspAndMixer.generateWaveformPreviewBars(audio, 22)
                                }
                                Box(
                                    modifier = Modifier
                                        .offset(x = left)
                                        .width(w)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(StudioThemeTokens.TrackAudio.copy(alpha = if (audio.muted) 0.4f else 1f))
                                        .border(if (isSel) 2.dp else 1.dp, if (isSel) Color.White else StudioThemeTokens.TrackAudioBorder, RoundedCornerShape(6.dp))
                                        .clickable { onSelect(TimelineSelection.Audio(audio.id)) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val step = size.width / bars.size.coerceAtLeast(1)
                                        val midY = size.height / 2f
                                        bars.forEachIndexed { i, amp ->
                                            val x = i * step + step * 0.5f
                                            val h = size.height * amp * 0.42f
                                            drawLine(
                                                color = StudioThemeTokens.TrackAudioBorder.copy(alpha = 0.45f),
                                                start = Offset(x, midY - h),
                                                end = Offset(x, midY + h),
                                                strokeWidth = 2.5f,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (audio.muted) "🔇 ${audio.title}" else "♪ ${audio.title}",
                                        fontSize = 9.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.CenterStart)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                }

                // Vertical Playhead Indicator Line with subtle Sham AI neon glow
                Box(
                    modifier = Modifier
                        .offset(x = playheadXDp - 1.dp)
                        .width(4.dp)
                        .height(240.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    StudioThemeTokens.AccentPrimary.copy(alpha = 0.38f),
                                    StudioThemeTokens.AccentSecondary.copy(alpha = 0.16f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .offset(x = playheadXDp)
                        .width(2.dp)
                        .height(240.dp)
                        .background(Color.White)
                )
                Box(
                    modifier = Modifier
                        .offset(x = playheadXDp - 5.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(StudioThemeTokens.BrandGlowGradient)
                        .border(1.2.dp, Color.White, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun TimeRulerRow(totalMs: Long, pxPerSecDp: Float, width: Dp) {
    val totalSec = ((totalMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    Box(modifier = Modifier.width(width).height(18.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pxPerSec = pxPerSecDp.dp.toPx()
            for (s in 0..totalSec) {
                val x = s * pxPerSec
                drawLine(
                    color = Color(0xFF475569),
                    start = Offset(x, size.height - 8f),
                    end = Offset(x, size.height),
                    strokeWidth = 2f
                )
                if (s < totalSec && pxPerSecDp >= 44f) {
                    drawLine(
                        color = Color(0xFF334155),
                        start = Offset(x + pxPerSec * 0.5f, size.height - 4f),
                        end = Offset(x + pxPerSec * 0.5f, size.height),
                        strokeWidth = 1.5f
                    )
                }
            }
        }
        val labelStep = if (pxPerSecDp < 40f) 2 else 1
        for (s in 0..totalSec step labelStep) {
            Text(
                text = formatShortSec(s * 1000L),
                fontSize = 8.sp,
                color = ShamSilverMuted,
                modifier = Modifier.offset(x = (s * pxPerSecDp).dp, y = 0.dp)
            )
        }
    }
}

@Composable
private fun PositionedTrackRow(
    height: Dp,
    width: Dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.03f))
    ) {
        content()
    }
}

@Composable
private fun TrackPill(
    label: String,
    bg: Color,
    border: Color,
    hidden: Boolean = false,
    keyframes: List<VideoKeyframe> = emptyList(),
    durationMs: Long = 1000L,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp)
        ) {
            if (hidden) {
                Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = ShamSilverMuted, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                fontSize = 9.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall
            )
        }
        if (keyframes.isNotEmpty()) {
            KeyframeDiamondsOverlay(
                keyframes = keyframes,
                durationMs = durationMs,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(10.dp)
            )
        }
    }
}

@Composable
private fun KeyframeDiamondsOverlay(
    keyframes: List<VideoKeyframe>,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val safeDur = durationMs.coerceAtLeast(100L).toFloat()
    Canvas(modifier = modifier) {
        val r = 4.dp.toPx().coerceAtMost(size.height * 0.45f)
        val cy = size.height - r - 1.dp.toPx()
        val diamondColor = Color(0xFFFFC107)
        val strokeColor = Color(0xFF000000)
        keyframes.forEach { kf ->
            val frac = (kf.timeOffsetMs / safeDur).coerceIn(0f, 1f)
            val cx = (frac * size.width).coerceIn(r, (size.width - r).coerceAtLeast(r))
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            drawPath(path, color = diamondColor)
            drawPath(path, color = strokeColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
        }
    }
}
