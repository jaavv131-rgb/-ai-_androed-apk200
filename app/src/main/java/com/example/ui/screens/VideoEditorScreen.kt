package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CropRotate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Filter
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AiMontageSheet
import com.example.ui.components.AnimatedBrandWatermark
import com.example.ui.components.EffectsLibrarySheet
import com.example.ui.components.WatermarkVariant
import com.example.ui.components.studio.AudioInspectorPanel
import com.example.ui.components.studio.CanvasAndRatioPanel
import com.example.ui.components.studio.ChromaKeyPanel
import com.example.ui.components.studio.ColorAdjustPanel
import com.example.ui.components.studio.CutoutAndBeautyPanel
import com.example.ui.components.studio.EffectInspectorPanel
import com.example.ui.components.studio.KeyframePanel
import com.example.ui.components.studio.LocalStudioEnglish
import com.example.ui.components.studio.MaskPanel
import com.example.ui.components.studio.MotionTrackingPanel
import com.example.ui.components.studio.OpacityBlendVolumePanel
import com.example.ui.components.studio.SpeedCurvePanel
import com.example.ui.components.studio.StickerInspectorPanel
import com.example.ui.components.studio.StudioAddTextDialog
import com.example.ui.components.studio.StudioAudioPickerDialog
import com.example.ui.components.studio.StudioDockActionItem
import com.example.ui.components.studio.StudioExportDialog
import com.example.ui.components.studio.StudioFontsPickerSheet
import com.example.ui.components.studio.StudioProjectsAndTemplatesDialog
import com.example.ui.components.studio.StudioSaveEffectTemplateDialog
import com.example.ui.components.studio.StudioStickersDialog
import com.example.ui.components.studio.StudioTextTemplatesSheet
import com.example.ui.components.studio.StudioThemeTokens
import com.example.ui.components.studio.StudioTimelineView
import com.example.ui.components.studio.TextInspectorPanel
import com.example.ui.components.studio.TrackBindOption
import com.example.ui.components.studio.TransformAndCropPanel
import com.example.ui.components.studio.TransitionPanel
import com.example.ui.components.studio.UnifiedKeyframePanel
import com.example.ui.components.studio.formatTimecode
import com.example.ui.components.studio.st
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.CutoutMode
import com.example.video.EffectCategory
import com.example.video.StudioLanguage
import com.example.viewmodel.TimelineSelection
import com.example.viewmodel.VideoEditorViewModel
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke

private enum class ActiveStudioPanel {
    NONE, SPEED, CURVE, CHROMA, MASK, CUTOUT, BEAUTY, TRANSFORM, ADJUST,
    KEYFRAME, MOTION_TRACK, TRANSITION, OPACITY_VOLUME, RATIO, CANVAS,
    TEXT_INSPECT, STICKER_INSPECT, EFFECT_INSPECT, AUDIO_INSPECT
}

@Composable
fun VideoEditorScreen(
    viewModel: VideoEditorViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val project by viewModel.activeProject.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val previewBitmap by viewModel.previewBitmap.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val studioLang by viewModel.studioLanguage.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreenPreview.collectAsStateWithLifecycle()
    val exportConfig by viewModel.exportConfig.collectAsStateWithLifecycle()
    val deviceCaps by viewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val allEffects by viewModel.allEffects.collectAsStateWithLifecycle()
    val favEffects by viewModel.favoriteEffectIds.collectAsStateWithLifecycle()
    val downloadedEffects by viewModel.downloadedEffectIds.collectAsStateWithLifecycle()
    val downloadedPacks by viewModel.downloadedPackKeys.collectAsStateWithLifecycle()
    val downloadingPack by viewModel.downloadingPackKey.collectAsStateWithLifecycle()
    val recentEffects by viewModel.recentEffectIds.collectAsStateWithLifecycle()
    val chainTemplates by viewModel.chainTemplates.collectAsStateWithLifecycle()
    val chatHistory by viewModel.montageChatHistory.collectAsStateWithLifecycle()
    val aiImageState by viewModel.aiImageState.collectAsStateWithLifecycle()
    val aiCaptionState by viewModel.aiCaptionState.collectAsStateWithLifecycle()
    val aiCutoutState by viewModel.aiCutoutState.collectAsStateWithLifecycle()
    val officialPacks by viewModel.officialPacks.collectAsStateWithLifecycle()
    val onlyOfficialMode by viewModel.onlyOfficialEffectsMode.collectAsStateWithLifecycle()
    val sfxPreviewEnabled by viewModel.sfxPreviewEnabled.collectAsStateWithLifecycle()
    val suggestedEffects by viewModel.suggestedEffects.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val copiedKeyframe by viewModel.copiedKeyframe.collectAsStateWithLifecycle()
    val isTrackingMotion by viewModel.isTrackingMotion.collectAsStateWithLifecycle()

    var activePanel by remember { mutableStateOf(ActiveStudioPanel.NONE) }
    var inClipEditDock by remember { mutableStateOf(false) }
    var effectsSheetCategory by remember { mutableStateOf<EffectCategory?>(null) }
    var showEffectsSheet by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var aiSheetInitialTab by remember { mutableStateOf("chat") }
    var showExportDialog by remember { mutableStateOf(false) }
    var showProjectsDialog by remember { mutableStateOf(false) }
    var openTemplatesTab by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showTextTemplatesSheet by remember { mutableStateOf(false) }
    var showFontsPickerSheet by remember { mutableStateOf(false) }
    var showStickersDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var pendingAddAsPip by remember { mutableStateOf(false) }
    var pendingReplaceClipId by remember { mutableStateOf<String?>(null) }
    var pendingReplaceEffectLayerId by remember { mutableStateOf<String?>(null) }
    var trackTargetX by remember { mutableFloatStateOf(0.5f) }
    var trackTargetY by remember { mutableFloatStateOf(0.5f) }
    var trackBoxSize by remember { mutableFloatStateOf(0.18f) }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val isVid = context.contentResolver.getType(uri).orEmpty().startsWith("video/")
            val replaceId = pendingReplaceClipId
            if (replaceId != null) {
                viewModel.replaceClipMedia(replaceId, uri, isVid)
                pendingReplaceClipId = null
            } else {
                viewModel.addMediaUri(uri, isVid, asPipOverlay = pendingAddAsPip)
            }
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importAudioUri(uri)
    }
    val captionMediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.generateAutoCaptionsFromUri(uri)
    }

    val isEnglish = studioLang == StudioLanguage.EN
    val selectedClip = remember(selection, project) {
        when (val s = selection) {
            is TimelineSelection.Clip -> if (s.isPip) project.overlayClips.firstOrNull { it.id == s.clipId } else project.clips.firstOrNull { it.id == s.clipId }
            else -> null
        } ?: project.clipTimeRanges().firstOrNull { playheadMs in it.second }?.first ?: project.clips.firstOrNull()
    }
    val selectedText = remember(selection, project) {
        (selection as? TimelineSelection.Text)?.let { s -> project.textOverlays.firstOrNull { it.id == s.textId } }
    }
    val selectedSticker = remember(selection, project) {
        (selection as? TimelineSelection.Sticker)?.let { s -> project.stickerOverlays.firstOrNull { it.id == s.stickerId } }
    }
    val selectedEffect = remember(selection, project) {
        (selection as? TimelineSelection.Effect)?.let { s -> project.appliedEffects.firstOrNull { it.id == s.layerId } }
    }
    val selectedAudio = remember(selection, project) {
        (selection as? TimelineSelection.Audio)?.let { s -> project.audioClips.firstOrNull { it.id == s.audioId } }
    }

    CompositionLocalProvider(
        LocalStudioEnglish provides isEnglish,
        LocalLayoutDirection provides if (isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StudioThemeTokens.WorkspaceBg)
                .testTag("video_editor_screen")
        ) {
            AnimatedBrandWatermark(
                variant = WatermarkVariant.CORNER_BADGE,
                size = 24.dp,
                showLabel = true,
                opacity = 0.09f,
                playEntrance = false,
                testTagName = "montage_workspace_watermark",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 62.dp)
            )
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Studio Bar
                if (!isFullscreen) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(StudioThemeTokens.DockBg)
                            .padding(horizontal = 4.dp)
                    ) {
                        IconButton(onClick = { viewModel.pausePlayback(); onBack() }, modifier = Modifier.testTag("video_editor_back_btn")) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = st("رجوع", "Back"), tint = ShamSilverBright)
                        }
                        Image(
                            painter = painterResource(id = R.drawable.ic_sham_logo_src_1796970706098),
                            contentDescription = "Sham AI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .border(1.4.dp, StudioThemeTokens.BrandGlowGradient, CircleShape)
                        )
                        Spacer(Modifier.width(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { openTemplatesTab = false; showProjectsDialog = true }
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .testTag("video_projects_btn")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = StudioThemeTokens.AccentPrimary, modifier = Modifier.size(16.dp))
                            Text(project.title, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { viewModel.toggleStudioLanguage() }, modifier = Modifier.testTag("video_lang_toggle_btn")) {
                            Text(studioLang.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StudioThemeTokens.AccentSecondarySoft)
                        }
                        Surface(
                            color = StudioThemeTokens.CardBg,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { showExportDialog = true }.padding(end = 4.dp)
                        ) {
                            Text(
                                exportConfig.quality.label.substringBefore(' '),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ShamSilverBright,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioThemeTokens.BrandGradient)
                                .clickable { viewModel.pausePlayback(); showExportDialog = true }
                                .padding(horizontal = 12.dp)
                                .testTag("video_open_export_btn")
                        ) {
                            Text(st("تصدير", "Export"), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black)
                        }
                    }
                    HorizontalDivider(color = StudioThemeTokens.DividerSubtle)
                }

                // 2. Live Preview Stage
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(
                            when {
                                isFullscreen -> 1f
                                showEffectsSheet -> 0.44f
                                activePanel != ActiveStudioPanel.NONE -> 0.34f
                                else -> 0.42f
                            }
                        )
                        .background(StudioThemeTokens.CanvasBlack)
                    .clickable { viewModel.togglePlayback() }
                    .padding(6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .aspectRatio(project.aspectRatio.ratio, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                ) {
                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = st("معاينة الفيديو", "Video preview"),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("Sham AI Studio", color = ShamSilverMuted, style = MaterialTheme.typography.labelMedium)
                    }
                    if (activePanel == ActiveStudioPanel.MOTION_TRACK && !isFullscreen) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = trackTargetX * size.width
                            val cy = trackTargetY * size.height
                            val side = trackBoxSize * minOf(size.width, size.height)
                            drawRect(
                                color = StudioThemeTokens.AccentPrimary,
                                topLeft = Offset(cx - side / 2f, cy - side / 2f),
                                size = Size(side, side),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            drawLine(StudioThemeTokens.AccentPrimary, Offset(cx - 10f, cy), Offset(cx + 10f, cy), strokeWidth = 2f)
                            drawLine(StudioThemeTokens.AccentPrimary, Offset(cx, cy - 10f), Offset(cx, cy + 10f), strokeWidth = 2f)
                        }
                    }
                    if (exportConfig.includeWatermark) {
                        AnimatedBrandWatermark(
                            variant = WatermarkVariant.STUDIO_OVERLAY,
                            size = if (isFullscreen) 30.dp else 22.dp,
                            showLabel = true,
                            opacity = 0.84f,
                            playEntrance = true,
                            testTagName = "studio_animated_watermark",
                            modifier = Modifier
                                .align(AbsoluteAlignment.BottomRight)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Text(project.aspectRatio.label, fontSize = 10.sp, color = ShamSilverBright, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                if (isFullscreen) {
                    IconButton(
                        onClick = { viewModel.setFullscreenPreview(false) },
                        modifier = Modifier.align(Alignment.TopEnd).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(Icons.Outlined.FullscreenExit, contentDescription = st("خروج من ملء الشاشة", "Exit fullscreen"), tint = Color.White)
                    }
                } else if (showEffectsSheet) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                pendingAddAsPip = false
                                pendingReplaceClipId = null
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            }
                            .testTag("effects_add_user_media_btn")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = st("إضافة صورة أو فيديو", "Add photo or video"),
                                tint = StudioThemeTokens.CapCutSheetAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = st("وسائطي", "Media"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.togglePlayback() },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .testTag("effects_preview_play_btn")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = st("تشغيل أو إيقاف المعاينة", "Play or pause preview"),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                statusBanner?.let { msg ->
                    Surface(
                        color = StudioThemeTokens.CardBg.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .clickable { viewModel.clearStatusBanner() }
                    ) {
                        Text(msg, fontSize = 11.sp, color = StudioThemeTokens.AccentPrimaryBright, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                }
            }

            if (!isFullscreen) {
                // 3. Transport Strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(StudioThemeTokens.DockBg)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        "${formatTimecode(playheadMs)} / ${formatTimecode(project.totalDurationMs())}",
                        fontSize = 11.sp,
                        color = ShamSilverBright,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.togglePlayback() }, modifier = Modifier.testTag("video_play_pause_btn")) {
                        Icon(if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = st("تشغيل/إيقاف", "Play/Pause"), tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = { viewModel.undo() }, enabled = canUndo, modifier = Modifier.testTag("video_undo_btn")) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = st("تراجع", "Undo"), tint = if (canUndo) ShamSilverBright else ShamSilverMuted.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { viewModel.redo() }, enabled = canRedo, modifier = Modifier.testTag("video_redo_btn")) {
                            Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = st("إعادة", "Redo"), tint = if (canRedo) ShamSilverBright else ShamSilverMuted.copy(alpha = 0.35f), modifier = Modifier.size(20.dp))
                        }
                        val hasKfAtPlayhead = remember(selection, selectedClip, selectedText, selectedSticker, playheadMs, project) {
                            when (selection) {
                                is TimelineSelection.Text -> selectedText?.let { t ->
                                    val loc = (playheadMs - t.startMs).coerceAtLeast(0L)
                                    t.keyframes.any { kotlin.math.abs(it.timeOffsetMs - loc) < 120L }
                                } == true
                                is TimelineSelection.Sticker -> selectedSticker?.let { s ->
                                    val loc = (playheadMs - s.startMs).coerceAtLeast(0L)
                                    s.keyframes.any { kotlin.math.abs(it.timeOffsetMs - loc) < 120L }
                                } == true
                                else -> selectedClip?.let { c ->
                                    val stMs = project.clipTimeRanges().firstOrNull { it.first.id == c.id }?.second?.first ?: c.timelineStartMs
                                    val loc = (playheadMs - stMs).coerceAtLeast(0L)
                                    c.keyframes.any { kotlin.math.abs(it.timeOffsetMs - loc) < 120L }
                                } == true
                            }
                        }
                        IconButton(
                            onClick = {
                                viewModel.toggleKeyframeAtPlayheadForSelection()
                                activePanel = ActiveStudioPanel.KEYFRAME
                            },
                            modifier = Modifier.testTag("transport_keyframe_btn")
                        ) {
                            Icon(
                                Icons.Outlined.Diamond,
                                contentDescription = st("إطار مفتاحي", "Keyframe"),
                                tint = if (hasKfAtPlayhead) StudioThemeTokens.AccentPrimary else StudioThemeTokens.Warning,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.setFullscreenPreview(true) }) {
                            Icon(Icons.Outlined.Fullscreen, contentDescription = st("ملء الشاشة", "Fullscreen"), tint = ShamSilverMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                HorizontalDivider(color = StudioThemeTokens.DividerSubtle)

                // 4. Multi-Track Timeline OR Docked Contextual Tool Panel
                val middleModifier = Modifier.fillMaxWidth().weight(
                    when {
                        showEffectsSheet -> 0.56f
                        activePanel != ActiveStudioPanel.NONE -> 0.66f
                        else -> 0.58f
                    }
                )
                Column(modifier = middleModifier) {
                    StudioTimelineView(
                        project = project,
                        playheadMs = playheadMs,
                        selection = selection,
                        onSeek = { viewModel.seekTo(it) },
                        onSelect = { sel ->
                            viewModel.selectTimelineItem(sel)
                            when (sel) {
                                is TimelineSelection.Clip -> { inClipEditDock = true; if (activePanel in setOf(ActiveStudioPanel.TEXT_INSPECT, ActiveStudioPanel.STICKER_INSPECT, ActiveStudioPanel.EFFECT_INSPECT, ActiveStudioPanel.AUDIO_INSPECT)) activePanel = ActiveStudioPanel.NONE }
                                is TimelineSelection.Text -> { inClipEditDock = false; activePanel = ActiveStudioPanel.TEXT_INSPECT }
                                is TimelineSelection.Sticker -> { inClipEditDock = false; activePanel = ActiveStudioPanel.STICKER_INSPECT }
                                is TimelineSelection.Effect -> { inClipEditDock = false; activePanel = ActiveStudioPanel.EFFECT_INSPECT }
                                is TimelineSelection.Audio -> { inClipEditDock = false; activePanel = ActiveStudioPanel.AUDIO_INSPECT }
                                TimelineSelection.None -> activePanel = ActiveStudioPanel.NONE
                            }
                        },
                        onAddMedia = {
                            pendingAddAsPip = false
                            pendingReplaceClipId = null
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        onToggleMainMute = {
                            val allMuted = project.clips.all { it.muted }
                            project.clips.forEach { if (it.muted == allMuted) viewModel.toggleClipMute(it.id) }
                        },
                        onClickTransition = { clipId ->
                            viewModel.selectTimelineItem(TimelineSelection.Clip(clipId, false))
                            inClipEditDock = true
                            activePanel = ActiveStudioPanel.TRANSITION
                        },
                        onAddAudio = { showAudioDialog = true },
                        modifier = Modifier.weight(if (activePanel != ActiveStudioPanel.NONE) 0.44f else 1f)
                    )

                    AnimatedVisibility(
                        visible = activePanel != ActiveStudioPanel.NONE,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (activePanel != ActiveStudioPanel.NONE) Modifier.weight(0.56f) else Modifier)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxWidth().height(1.5.dp).background(StudioThemeTokens.BrandGradient))
                            AnimatedContent(
                                targetState = activePanel,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "studio_tool_panel",
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            ) { panel ->
                                val closePanel = { activePanel = ActiveStudioPanel.NONE }
                                when (panel) {
                                ActiveStudioPanel.SPEED, ActiveStudioPanel.CURVE -> selectedClip?.let { c ->
                                    SpeedCurvePanel(
                                        clip = c,
                                        initialCurveTab = activePanel == ActiveStudioPanel.CURVE,
                                        onSpeedChange = { viewModel.updateClipSpeed(c.id, it, recordHistory = false) },
                                        onCurveChange = { pr, pts -> viewModel.updateClipSpeedCurve(c.id, pr, pts, recordHistory = false) },
                                        onSlowMoChange = { viewModel.updateClipSlowMoMode(c.id, it) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.CHROMA -> selectedClip?.let { c ->
                                    ChromaKeyPanel(c, { viewModel.updateClipChromaKey(c.id, it, recordHistory = false) }, closePanel)
                                }
                                ActiveStudioPanel.MASK -> selectedClip?.let { c ->
                                    MaskPanel(c, { viewModel.updateClipMask(c.id, it, recordHistory = false) }, closePanel)
                                }
                                ActiveStudioPanel.CUTOUT, ActiveStudioPanel.BEAUTY -> selectedClip?.let { c ->
                                    CutoutAndBeautyPanel(
                                        clip = c,
                                        initialBeautyMode = activePanel == ActiveStudioPanel.BEAUTY,
                                        aiCutoutState = aiCutoutState,
                                        onCutoutChange = { viewModel.updateClipCutout(c.id, it, recordHistory = false) },
                                        onBeautyChange = { viewModel.updateClipBeauty(c.id, it, recordHistory = false) },
                                        onAiRemoveBg = { viewModel.removeClipBackgroundAi(c.id) },
                                        onAiRemoveObject = { viewModel.removeClipObjectAi(c.id, it) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.TRANSFORM -> selectedClip?.let { c ->
                                    TransformAndCropPanel(
                                        clip = c,
                                        onTransformChange = { viewModel.updateClipTransform(c.id, it, recordHistory = false) },
                                        onRotate90 = { viewModel.rotateClip90(c.id) },
                                        onFlipH = { viewModel.toggleClipFlipH(c.id) },
                                        onFlipV = { viewModel.toggleClipFlipV(c.id) },
                                        onToggleReverse = { viewModel.toggleClipReverse(c.id) },
                                        onStabilizeChange = { viewModel.updateClipStabilization(c.id, it, recordHistory = false) },
                                        onFreezeFrame = { viewModel.freezeFrameAtPlayhead(c.id) },
                                        onReplaceMedia = {
                                            pendingReplaceClipId = c.id
                                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        },
                                        onMergeNext = { viewModel.mergeWithNextClip(c.id) },
                                        onDuplicate = { viewModel.duplicateClip(c.id) },
                                        onExtractAudio = { viewModel.extractAudioFromClip(c.id) },
                                        onMoveClip = { delta -> viewModel.moveClip(c.id, delta) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.ADJUST -> selectedClip?.let { c ->
                                    ColorAdjustPanel(
                                        clip = c,
                                        isAiBusy = isAiBusy,
                                        onGradingChange = { viewModel.updateClipGrading(c.id, it, recordHistory = false) },
                                        onAutoEnhance = { viewModel.autoEnhanceClip(c.id, it) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.KEYFRAME -> {
                                    val kfInfo = when (selection) {
                                        is TimelineSelection.Text -> selectedText?.let { t ->
                                            Triple(t.text.take(18), t.keyframes, t.startMs to (t.endMs - t.startMs))
                                        }
                                        is TimelineSelection.Sticker -> selectedSticker?.let { s ->
                                            Triple("${s.emojiOrSymbol} ${s.label}", s.keyframes, s.startMs to (s.endMs - s.startMs))
                                        }
                                        else -> selectedClip?.let { c ->
                                            val clipStart = project.clipTimeRanges().firstOrNull { it.first.id == c.id }?.second?.first ?: c.timelineStartMs
                                            Triple(c.title, c.keyframes, clipStart to c.effectiveDurationMs)
                                        }
                                    }
                                    val kfSel = when (selection) {
                                        is TimelineSelection.Text, is TimelineSelection.Sticker, is TimelineSelection.Clip -> selection
                                        else -> selectedClip?.let { TimelineSelection.Clip(it.id, it.isOverlayPip) } ?: TimelineSelection.None
                                    }
                                    kfInfo?.let { (title, kfs, span) ->
                                        UnifiedKeyframePanel(
                                            targetTitle = title,
                                            keyframes = kfs,
                                            itemStartMs = span.first,
                                            itemDurationMs = span.second,
                                            playheadMs = playheadMs,
                                            copiedKeyframe = copiedKeyframe,
                                            onUpsert = { sc, rot, op, ox, oy, ea, x1, y1, x2, y2 ->
                                                viewModel.upsertKeyframeForTarget(kfSel, sc, rot, op, ox, oy, ea, x1, y1, x2, y2)
                                            },
                                            onDelete = { viewModel.deleteKeyframeForTarget(kfSel, it) },
                                            onMove = { id, ms -> viewModel.moveKeyframeForTarget(kfSel, id, ms) },
                                            onCopy = { viewModel.copyKeyframe(it) },
                                            onPaste = { viewModel.pasteKeyframeForTarget(kfSel) },
                                            onScaleTiming = { viewModel.scaleKeyframesForTarget(kfSel, it) },
                                            onApplyPreset = { viewModel.applyKeyframeMotionPresetForTarget(kfSel, it) },
                                            onClear = { viewModel.clearKeyframesForTarget(kfSel) },
                                            onJumpTo = { viewModel.seekTo(it) },
                                            onClose = closePanel
                                        )
                                    }
                                }
                                ActiveStudioPanel.MOTION_TRACK -> selectedClip?.let { c ->
                                    val options = remember(project) {
                                        buildList {
                                            project.textOverlays.forEach { add(TrackBindOption(it.id, "text", "T ${it.text.take(12)}")) }
                                            project.stickerOverlays.forEach { add(TrackBindOption(it.id, "sticker", "${it.emojiOrSymbol} ${it.label}")) }
                                            project.overlayClips.forEach { add(TrackBindOption(it.id, "pip", "PIP: ${it.title.take(10)}")) }
                                        }
                                    }
                                    MotionTrackingPanel(
                                        clip = c,
                                        targetX = trackTargetX,
                                        targetY = trackTargetY,
                                        boxSize = trackBoxSize,
                                        isTracking = isTrackingMotion,
                                        bindOptions = options,
                                        onTargetChange = { x, y, b -> trackTargetX = x; trackTargetY = y; trackBoxSize = b },
                                        onStartTrack = { viewModel.runMotionTracking(c.id, trackTargetX, trackTargetY, trackBoxSize) },
                                        onBindOption = { opt -> viewModel.bindMotionTrackToOverlay(c.id, opt.kind, opt.id) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.TRANSITION -> selectedClip?.let { c ->
                                    TransitionPanel(
                                        clip = c,
                                        onSelect = { viewModel.updateClipTransition(c.id, it) },
                                        onDurationChange = { viewModel.updateClipTransitionDuration(c.id, it, recordHistory = false) },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.OPACITY_VOLUME -> selectedClip?.let { c ->
                                    OpacityBlendVolumePanel(
                                        clip = c,
                                        onOpacityBlendChange = { op, bm -> viewModel.updateClipOpacityAndBlend(c.id, op, bm, recordHistory = false) },
                                        onVolumeChange = { viewModel.updateClipVolume(c.id, it, recordHistory = false) },
                                        onPipChange = if (c.isOverlayPip) { x, y, sc -> viewModel.updatePipPosition(c.id, x, y, sc) } else null,
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.RATIO, ActiveStudioPanel.CANVAS -> CanvasAndRatioPanel(
                                    aspectRatio = project.aspectRatio,
                                    canvasBg = project.canvasBackground,
                                    initialCanvasTab = activePanel == ActiveStudioPanel.CANVAS,
                                    onAspectChange = { viewModel.setAspectRatio(it) },
                                    onCanvasChange = { viewModel.updateCanvasBackground(it, recordHistory = false) },
                                    onClose = closePanel
                                )
                                ActiveStudioPanel.TEXT_INSPECT -> selectedText?.let { t ->
                                    TextInspectorPanel(
                                        item = t,
                                        onUpdate = { fn -> viewModel.updateTextOverlay(t.id, recordHistory = false, transform = fn) },
                                        onAddKeyframe = { viewModel.addTextKeyframeAtPlayhead(t.id) },
                                        onOpenTemplates = { showTextTemplatesSheet = true },
                                        onOpenFonts = { showFontsPickerSheet = true },
                                        onOpenKeyframes = { activePanel = ActiveStudioPanel.KEYFRAME },
                                        onDelete = { viewModel.deleteSelectedItem(); closePanel() },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.STICKER_INSPECT -> selectedSticker?.let { sItem ->
                                    StickerInspectorPanel(
                                        item = sItem,
                                        onUpdate = { fn -> viewModel.updateStickerOverlay(sItem.id, recordHistory = false, transform = fn) },
                                        onAddKeyframe = { viewModel.addStickerKeyframeAtPlayhead(sItem.id) },
                                        onOpenKeyframes = { activePanel = ActiveStudioPanel.KEYFRAME },
                                        onDelete = { viewModel.deleteSelectedItem(); closePanel() },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.EFFECT_INSPECT -> selectedEffect?.let { fx ->
                                    EffectInspectorPanel(
                                        layer = fx,
                                        onUpdate = { fn -> viewModel.updateEffectLayer(fx.id, recordHistory = false, transform = fn) },
                                        onToggleVisibility = { viewModel.toggleEffectVisibility(fx.id) },
                                        onMove = { viewModel.moveEffectLayer(fx.id, it) },
                                        onSaveTemplate = { showSaveTemplateDialog = true },
                                        onDelete = { viewModel.deleteSelectedItem(); closePanel() },
                                        onClose = closePanel,
                                        onReplace = {
                                            pendingReplaceEffectLayerId = fx.id
                                            effectsSheetCategory = fx.category
                                            showEffectsSheet = true
                                        }
                                    )
                                }
                                ActiveStudioPanel.AUDIO_INSPECT -> selectedAudio?.let { au ->
                                    AudioInspectorPanel(
                                        audio = au,
                                        onUpdate = { fn -> viewModel.updateAudioClipAdvanced(au.id, recordHistory = false, transform = fn) },
                                        onPreview = { viewModel.previewAudioClip(au) },
                                        onSyncBeats = { viewModel.syncClipsToAudioBeats(au.id) },
                                        onDelete = { viewModel.deleteSelectedItem(); closePanel() },
                                        onClose = closePanel
                                    )
                                }
                                ActiveStudioPanel.NONE -> Unit
                                }
                            }
                        }
                    }
                }

                // 5. Pinned CapCut-Style Bottom Toolbar Dock
                HorizontalDivider(color = StudioThemeTokens.DividerSubtle)
                AnimatedContent(
                    targetState = inClipEditDock,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "studio_bottom_dock",
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioThemeTokens.DockBg)
                        .navigationBarsPadding()
                ) { clipDock ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp)
                    ) {
                        if (!clipDock) {
                        StudioDockActionItem(Icons.Outlined.ContentCut, st("تعديل", "Edit"), modifier = Modifier.testTag("video_dock_edit_btn")) {
                            inClipEditDock = true
                            if (selectedClip != null && selection !is TimelineSelection.Clip) {
                                viewModel.selectTimelineItem(TimelineSelection.Clip(selectedClip.id, selectedClip.isOverlayPip))
                            }
                        }
                        StudioDockActionItem(Icons.Outlined.MusicNote, st("صوت", "Audio"), modifier = Modifier.testTag("video_dock_audio_btn")) { showAudioDialog = true }
                        StudioDockActionItem(Icons.Outlined.TextFields, st("نص", "Text"), modifier = Modifier.testTag("video_dock_text_btn")) { showTextDialog = true }
                        StudioDockActionItem(Icons.Outlined.Layers, st("تراكب", "Overlay"), modifier = Modifier.testTag("video_add_pip_btn")) {
                            pendingAddAsPip = true
                            pendingReplaceClipId = null
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        }
                        StudioDockActionItem(Icons.Outlined.AutoFixHigh, st("تأثيرات", "Effects"), modifier = Modifier.testTag("video_open_effects_btn")) {
                            pendingReplaceEffectLayerId = null
                            effectsSheetCategory = null
                            showEffectsSheet = true
                        }
                        StudioDockActionItem(Icons.Outlined.AutoAwesome, st("ذكاء AI", "AI"), tint = StudioThemeTokens.AccentPrimary, modifier = Modifier.testTag("video_open_ai_montage_btn")) {
                            aiSheetInitialTab = "chat"
                            viewModel.refreshSuggestedEffects()
                            showAiSheet = true
                        }
                        StudioDockActionItem(Icons.Outlined.EmojiEmotions, st("ملصقات", "Stickers")) { showStickersDialog = true }
                        StudioDockActionItem(Icons.Outlined.Filter, st("فلاتر", "Filters")) {
                            pendingReplaceEffectLayerId = null
                            effectsSheetCategory = EffectCategory.FILTER_LUT
                            showEffectsSheet = true
                        }
                        StudioDockActionItem(Icons.Outlined.Tune, st("ضبط", "Adjust"), selected = activePanel == ActiveStudioPanel.ADJUST) { activePanel = ActiveStudioPanel.ADJUST }
                        StudioDockActionItem(Icons.Outlined.AspectRatio, st("نسبة", "Ratio"), selected = activePanel == ActiveStudioPanel.RATIO, modifier = Modifier.testTag("video_aspect_btn")) { activePanel = ActiveStudioPanel.RATIO }
                        StudioDockActionItem(Icons.Outlined.Wallpaper, st("خلفية", "Canvas"), selected = activePanel == ActiveStudioPanel.CANVAS) { activePanel = ActiveStudioPanel.CANVAS }
                        StudioDockActionItem(Icons.Outlined.Dashboard, st("قوالب", "Templates"), modifier = Modifier.testTag("video_templates_btn")) { openTemplatesTab = true; showProjectsDialog = true }
                        } else {
                        StudioDockActionItem(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, st("رجوع", "Back"), tint = StudioThemeTokens.AccentSecondarySoft) {
                            inClipEditDock = false
                            activePanel = ActiveStudioPanel.NONE
                        }
                        StudioDockActionItem(Icons.Outlined.ContentCut, st("قص", "Split"), modifier = Modifier.testTag("video_split_clip_btn")) { viewModel.splitSelectedOrPlayheadClip() }
                        StudioDockActionItem(Icons.Outlined.Speed, st("سرعة", "Speed"), selected = activePanel == ActiveStudioPanel.SPEED) { activePanel = ActiveStudioPanel.SPEED }
                        StudioDockActionItem(Icons.AutoMirrored.Outlined.ShowChart, st("منحنى", "Curve"), selected = activePanel == ActiveStudioPanel.CURVE) { activePanel = ActiveStudioPanel.CURVE }
                        StudioDockActionItem(Icons.Outlined.Diamond, st("مفتاح", "Key"), selected = activePanel == ActiveStudioPanel.KEYFRAME, modifier = Modifier.testTag("video_add_keyframe_btn")) { activePanel = ActiveStudioPanel.KEYFRAME }
                        StudioDockActionItem(Icons.Outlined.CenterFocusStrong, st("تتبع حركة", "Track"), selected = activePanel == ActiveStudioPanel.MOTION_TRACK, modifier = Modifier.testTag("video_motion_track_btn")) { activePanel = ActiveStudioPanel.MOTION_TRACK }
                        StudioDockActionItem(Icons.Outlined.MusicNote, st("استخراج صوت", "Extract")) { selectedClip?.let { viewModel.extractAudioFromClip(it.id) } }
                        StudioDockActionItem(Icons.Outlined.BlurOn, st("عزل", "Cutout"), selected = activePanel == ActiveStudioPanel.CUTOUT) { activePanel = ActiveStudioPanel.CUTOUT }
                        StudioDockActionItem(Icons.Outlined.Filter, st("كروما", "Chroma"), selected = activePanel == ActiveStudioPanel.CHROMA) { activePanel = ActiveStudioPanel.CHROMA }
                        StudioDockActionItem(Icons.Outlined.CenterFocusStrong, st("قناع", "Mask"), selected = activePanel == ActiveStudioPanel.MASK) { activePanel = ActiveStudioPanel.MASK }
                        StudioDockActionItem(Icons.Outlined.Tune, st("ضبط", "Adjust"), selected = activePanel == ActiveStudioPanel.ADJUST) { activePanel = ActiveStudioPanel.ADJUST }
                        StudioDockActionItem(Icons.Outlined.CropRotate, st("تحويل", "Transform"), selected = activePanel == ActiveStudioPanel.TRANSFORM) { activePanel = ActiveStudioPanel.TRANSFORM }
                        StudioDockActionItem(Icons.Outlined.Replay, st("عكس", "Reverse"), selected = selectedClip?.reversed == true) { selectedClip?.let { viewModel.toggleClipReverse(it.id) } }
                        StudioDockActionItem(Icons.Outlined.FaceRetouchingNatural, st("تجميل", "Retouch"), selected = activePanel == ActiveStudioPanel.BEAUTY) { activePanel = ActiveStudioPanel.BEAUTY }
                        StudioDockActionItem(Icons.Outlined.Opacity, st("دمج/صوت", "Blend"), selected = activePanel == ActiveStudioPanel.OPACITY_VOLUME) { activePanel = ActiveStudioPanel.OPACITY_VOLUME }
                        StudioDockActionItem(Icons.AutoMirrored.Outlined.CompareArrows, st("انتقال", "Trans"), selected = activePanel == ActiveStudioPanel.TRANSITION) { activePanel = ActiveStudioPanel.TRANSITION }
                        StudioDockActionItem(Icons.Outlined.AcUnit, st("تجميد", "Freeze")) { selectedClip?.let { viewModel.freezeFrameAtPlayhead(it.id) } }
                        StudioDockActionItem(Icons.Outlined.SwapHoriz, st("استبدال", "Replace")) {
                            selectedClip?.let { c ->
                                pendingReplaceClipId = c.id
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            }
                        }
                        StudioDockActionItem(Icons.Outlined.ContentCopy, st("تكرار", "Copy"), modifier = Modifier.testTag("video_duplicate_clip_btn")) { selectedClip?.let { viewModel.duplicateClip(it.id) } }
                        StudioDockActionItem(Icons.AutoMirrored.Outlined.MergeType, st("دمج", "Merge")) { selectedClip?.let { viewModel.mergeWithNextClip(it.id) } }
                        StudioDockActionItem(Icons.Outlined.DeleteOutline, st("حذف", "Delete"), tint = StudioThemeTokens.Danger, modifier = Modifier.testTag("video_delete_selected_btn")) {
                            viewModel.deleteSelectedItem()
                            inClipEditDock = false
                            activePanel = ActiveStudioPanel.NONE
                        }
                        }
                    }
                }
            }
            }

            // CapCut-style docked bottom half-sheet Effects Library (keeps live preview visible above!)
            AnimatedVisibility(
                visible = showEffectsSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.56f)
            ) {
                EffectsLibrarySheet(
                    presets = allEffects,
                    favoriteIds = favEffects,
                    downloadedIds = downloadedEffects,
                    isAiBusy = isAiBusy,
                    onToggleFavorite = { viewModel.toggleEffectFavorite(it) },
                    onDownloadOffline = { viewModel.downloadEffectOffline(it) },
                    onImportCustomUri = { viewModel.importCustomEffectUri(it) },
                    onGenerateAiEffect = { viewModel.generateAiEffect(it) },
                    onApplyEffect = { p, tw -> viewModel.applyEffectPreset(p, tw) },
                    recentIds = recentEffects,
                    chainTemplates = chainTemplates,
                    onApplyChainTemplate = { viewModel.applyEffectChainTemplate(it) },
                    onDeleteChainTemplate = { viewModel.deleteEffectChainTemplate(it) },
                    initialCategory = effectsSheetCategory,
                    downloadedPackKeys = downloadedPacks,
                    downloadingPackKey = downloadingPack,
                    onDownloadCategoryPack = { viewModel.downloadCategoryPack(it) },
                    isEnglish = isEnglish,
                    onDismiss = {
                        showEffectsSheet = false
                        pendingReplaceEffectLayerId = null
                    },
                    officialPacks = officialPacks,
                    onlyOfficialMode = onlyOfficialMode,
                    replaceLayerId = pendingReplaceEffectLayerId,
                    activeEffectLayer = selectedEffect ?: project.appliedEffects.lastOrNull(),
                    onImportOfficialPackUri = { viewModel.importOfficialPackUri(it) },
                    onDeleteOfficialPack = { viewModel.deleteOfficialPack(it) },
                    onToggleOnlyOfficialMode = { viewModel.setOnlyOfficialEffectsMode(it) },
                    onReplaceEffect = { layerId, preset, tweaks ->
                        viewModel.replaceEffectLayer(layerId, preset, tweaks)
                    },
                    onUpdateActiveLayer = { layerId, fn ->
                        viewModel.updateEffectLayer(layerId, recordHistory = false, transform = fn)
                    },
                    onDeleteActiveLayer = { layerId ->
                        viewModel.selectTimelineItem(TimelineSelection.Effect(layerId))
                        viewModel.deleteSelectedItem()
                    },
                    sfxPreviewEnabled = sfxPreviewEnabled,
                    onToggleSfxPreview = { viewModel.toggleSfxPreview() },
                    onAddPairedSfx = { viewModel.attachPairedSfx(it) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showAiSheet) {
            AiMontageSheet(
                isAiBusy = isAiBusy,
                onGenerateMontage = { ins, pr, style -> viewModel.generateAiMontage(ins, pr, style) },
                onDismiss = { showAiSheet = false; viewModel.resetAiTaskStates() },
                chatHistory = chatHistory,
                onSendCommand = { viewModel.sendMontageChatCommand(it) },
                hasSelectedClip = selectedClip != null,
                aiImageState = aiImageState,
                aiCaptionState = aiCaptionState,
                aiCutoutState = aiCutoutState,
                onGenerateAiImage = { pr, stOpt, pip, anim -> viewModel.generateAiImageIntoTimeline(pr, stOpt, pip, anim) },
                onAiRemoveBg = { selectedClip?.let { viewModel.removeClipBackgroundAi(it.id) } },
                onAiRemoveObject = { desc -> selectedClip?.let { viewModel.removeClipObjectAi(it.id, desc) } },
                onApplyLocalCutout = { selectedClip?.let { viewModel.updateClipCutout(it.id, it.cutout.copy(mode = CutoutMode.SMART_BORDER)) } },
                onPickMediaForCaptions = { captionMediaPicker.launch(arrayOf("audio/*", "video/*")) },
                onCaptionsFromScript = { viewModel.generateAutoCaptionsFromScript(it) },
                onAnimateSelectedClip = { style -> selectedClip?.let { viewModel.animatePhotoClip(it.id, style) } },
                isEnglish = isEnglish,
                suggestedEffects = suggestedEffects,
                onApplySuggestedEffect = { preset -> viewModel.applyEffectPreset(preset, preset.defaultTweaks) },
                initialTab = aiSheetInitialTab,
                ttsState = ttsState,
                onGenerateTts = { txt, preset -> viewModel.generateTtsIntoTimeline(txt, preset) },
                onAutoArrangeClips = { viewModel.autoArrangeClips() },
                onAnalyzeProjectContent = { viewModel.analyzeProjectContentWithAi() }
            )
        }

        if (showExportDialog) {
            StudioExportDialog(
                aspectRatio = project.aspectRatio,
                totalDurationMs = project.totalDurationMs(),
                config = exportConfig,
                capabilities = deviceCaps,
                exportState = exportState,
                onConfigChange = { viewModel.updateExportConfig(it) },
                onStartExport = { viewModel.exportMp4(it) },
                onShare = { viewModel.shareExportedMp4(it) },
                onDismiss = { showExportDialog = false; viewModel.resetExportState() },
                onContinueInBackground = { showExportDialog = false },
                onCancelExport = { viewModel.cancelExport() }
            )
        }

        if (showProjectsDialog) {
            StudioProjectsAndTemplatesDialog(
                initialTemplatesTab = openTemplatesTab,
                projects = projects,
                activeProjectId = project.id,
                onCreateProject = { viewModel.createNewProject(it) },
                onOpenProject = { viewModel.openProject(it) },
                onDuplicateProject = { viewModel.duplicateProject(it) },
                onDeleteProject = { viewModel.deleteProject(it) },
                onApplyTemplate = { viewModel.applyProjectTemplate(it) },
                onDismiss = { showProjectsDialog = false }
            )
        }

        if (showTextDialog) {
            StudioAddTextDialog(
                onAddManual = { txt, anim, fk -> viewModel.addTextOverlay(txt, anim, fk) },
                onPickMediaForAutoCaptions = { captionMediaPicker.launch(arrayOf("audio/*", "video/*")) },
                onGenerateFromScript = { viewModel.generateAutoCaptionsFromScript(it) },
                onDismiss = { showTextDialog = false },
                onOpenTemplates = { showTextTemplatesSheet = true },
                onOpenFonts = { showFontsPickerSheet = true }
            )
        }

        if (showTextTemplatesSheet) {
            StudioTextTemplatesSheet(
                isEnglish = isEnglish,
                onSelectTemplate = { tpl ->
                    viewModel.applyTextTemplate(tpl, updateSelectedIfAny = selectedText != null)
                    activePanel = ActiveStudioPanel.TEXT_INSPECT
                    showTextTemplatesSheet = false
                },
                onDismiss = { showTextTemplatesSheet = false }
            )
        }

        if (showFontsPickerSheet) {
            StudioFontsPickerSheet(
                selectedFontKey = selectedText?.fontKey ?: "CAIRO",
                isEnglish = isEnglish,
                onSelectFont = { key ->
                    val target = selectedText
                    if (target != null) {
                        viewModel.updateTextOverlay(target.id) { it.copy(fontKey = key) }
                    } else {
                        viewModel.addTextOverlay(if (isEnglish) "Sham AI Text" else "نص شام AI", fontKey = key)
                        activePanel = ActiveStudioPanel.TEXT_INSPECT
                    }
                    showFontsPickerSheet = false
                },
                onDismiss = { showFontsPickerSheet = false }
            )
        }

        if (showStickersDialog) {
            StudioStickersDialog(
                onPickSticker = { emoji, label -> viewModel.addStickerOverlay(emoji, label) },
                onDismiss = { showStickersDialog = false }
            )
        }

        if (showAudioDialog) {
            StudioAudioPickerDialog(
                onImportAudioFile = { audioPicker.launch(arrayOf("audio/*")) },
                onOpenSfxLibrary = { effectsSheetCategory = EffectCategory.AUDIO_SFX; showEffectsSheet = true },
                onDismiss = { showAudioDialog = false },
                onOpenTts = { aiSheetInitialTab = "tts"; showAiSheet = true },
                onExtractFromClip = selectedClip?.let { c -> { viewModel.extractAudioFromClip(c.id) } }
            )
        }

        if (showSaveTemplateDialog) {
            StudioSaveEffectTemplateDialog(
                onConfirm = { viewModel.saveCurrentEffectsAsTemplate(it) },
                onDismiss = { showSaveTemplateDialog = false }
            )
        }
    }
}
