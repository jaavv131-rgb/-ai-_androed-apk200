package com.example.viewmodel

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ShamImageAspectRatio
import com.example.ai.ShamImageStyle
import com.example.di.ShamContainer
import com.example.utils.DocumentProcessor
import com.example.video.AiMontageMediaInput
import com.example.video.AiMontageResult
import com.example.video.AppliedEffectLayer
import com.example.video.AudioDspAndMixer
import com.example.video.AudioTrackClip
import com.example.video.BackgroundCutoutSettings
import com.example.video.BeautySettings
import com.example.video.CanvasBackgroundSettings
import com.example.video.ChromaKeySettings
import com.example.video.ClipMaskSettings
import com.example.video.ClipTransformSettings
import com.example.video.ColorGradingSettings
import com.example.video.CutoutMode
import com.example.video.EffectCategory
import com.example.video.EffectChainTemplate
import com.example.video.EffectPreset
import com.example.video.EffectTweakParams
import com.example.video.ExportConfig
import com.example.video.ExportDeviceCapabilities
import com.example.video.ExportQualityPreset
import com.example.video.KeyframeEasing
import com.example.video.KeyframeInterpolator
import com.example.video.MontageChatMessage
import com.example.video.MontageStylePreset
import com.example.video.MotionTrackData
import com.example.video.MotionTrackEngine
import com.example.video.OfficialEffectPack
import com.example.video.SfxWaveStyle
import com.example.video.SlowMoInterpolationMode
import com.example.video.SpeedCurveEvaluator
import com.example.video.SpeedCurvePoint
import com.example.video.SpeedCurvePreset
import com.example.video.StickerOverlayItem
import com.example.video.StudioAiTaskState
import com.example.video.StudioLanguage
import com.example.video.StudioTtsHelper
import com.example.video.StudioTtsVoicePreset
import com.example.video.SuggestedEffectItem
import com.example.video.TextAnimationStyle
import com.example.video.TextOverlayItem
import com.example.video.TextStyleTemplate
import com.example.video.VideoAspectRatio
import com.example.video.VideoClipSourceType
import com.example.video.VideoExportState
import com.example.video.VideoKeyframe
import com.example.video.VideoProject
import com.example.video.VideoProjectTemplates
import com.example.video.VideoTrackClip
import com.example.video.VideoTransitionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

sealed interface TimelineSelection {
    data object None : TimelineSelection
    data class Clip(val clipId: String, val isPip: Boolean = false) : TimelineSelection
    data class Text(val textId: String) : TimelineSelection
    data class Sticker(val stickerId: String) : TimelineSelection
    data class Effect(val layerId: String) : TimelineSelection
    data class Audio(val audioId: String) : TimelineSelection
}

class VideoEditorViewModel(
    private val container: ShamContainer,
    private val currentUserId: String? = null
) : ViewModel() {

    private val repo = container.videoStudioRepository
    private val effectsRepo = container.effectsLibraryRepository
    private val renderer = container.videoTimelineRenderer
    private val exporter = container.videoMp4Exporter
    private val montagePlanner = container.aiMontagePlanner
    val appContext get() = container.appContext

    val isGuestMode: Boolean get() = false

    private val _projects = MutableStateFlow<List<VideoProject>>(emptyList())
    val projects: StateFlow<List<VideoProject>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow(VideoProject())
    val activeProject: StateFlow<VideoProject> = _activeProject.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _selection = MutableStateFlow<TimelineSelection>(TimelineSelection.None)
    val selection: StateFlow<TimelineSelection> = _selection.asStateFlow()

    private val _studioLanguage = MutableStateFlow(StudioLanguage.AR)
    val studioLanguage: StateFlow<StudioLanguage> = _studioLanguage.asStateFlow()

    private val _isFullscreenPreview = MutableStateFlow(false)
    val isFullscreenPreview: StateFlow<Boolean> = _isFullscreenPreview.asStateFlow()

    private val _exportConfig = MutableStateFlow(ExportConfig())
    val exportConfig: StateFlow<ExportConfig> = _exportConfig.asStateFlow()

    private val _deviceCapabilities = MutableStateFlow(ExportDeviceCapabilities())
    val deviceCapabilities: StateFlow<ExportDeviceCapabilities> = _deviceCapabilities.asStateFlow()

    // Effects Library State
    private val _allEffects = MutableStateFlow<List<EffectPreset>>(emptyList())
    val allEffects: StateFlow<List<EffectPreset>> = _allEffects.asStateFlow()

    private val _favoriteEffectIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteEffectIds: StateFlow<Set<String>> = _favoriteEffectIds.asStateFlow()

    private val _downloadedEffectIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedEffectIds: StateFlow<Set<String>> = _downloadedEffectIds.asStateFlow()

    private val _downloadedPackKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadedPackKeys: StateFlow<Set<String>> = _downloadedPackKeys.asStateFlow()

    private val _downloadingPackKey = MutableStateFlow<String?>(null)
    val downloadingPackKey: StateFlow<String?> = _downloadingPackKey.asStateFlow()

    private val _officialPacks = MutableStateFlow<List<OfficialEffectPack>>(emptyList())
    val officialPacks: StateFlow<List<OfficialEffectPack>> = _officialPacks.asStateFlow()

    private val _onlyOfficialEffectsMode = MutableStateFlow(false)
    val onlyOfficialEffectsMode: StateFlow<Boolean> = _onlyOfficialEffectsMode.asStateFlow()

    private val _sfxPreviewEnabled = MutableStateFlow(true)
    val sfxPreviewEnabled: StateFlow<Boolean> = _sfxPreviewEnabled.asStateFlow()

    private val _suggestedEffects = MutableStateFlow<List<SuggestedEffectItem>>(emptyList())
    val suggestedEffects: StateFlow<List<SuggestedEffectItem>> = _suggestedEffects.asStateFlow()

    private val _recentEffectIds = MutableStateFlow<List<String>>(emptyList())
    val recentEffectIds: StateFlow<List<String>> = _recentEffectIds.asStateFlow()

    private val _chainTemplates = MutableStateFlow<List<EffectChainTemplate>>(emptyList())
    val chainTemplates: StateFlow<List<EffectChainTemplate>> = _chainTemplates.asStateFlow()

    private val _montageChatHistory = MutableStateFlow<List<MontageChatMessage>>(emptyList())
    val montageChatHistory: StateFlow<List<MontageChatMessage>> = _montageChatHistory.asStateFlow()

    // AI Task States
    private val _aiImageState = MutableStateFlow<StudioAiTaskState>(StudioAiTaskState.Idle)
    val aiImageState: StateFlow<StudioAiTaskState> = _aiImageState.asStateFlow()

    private val _aiCaptionState = MutableStateFlow<StudioAiTaskState>(StudioAiTaskState.Idle)
    val aiCaptionState: StateFlow<StudioAiTaskState> = _aiCaptionState.asStateFlow()

    private val _aiCutoutState = MutableStateFlow<StudioAiTaskState>(StudioAiTaskState.Idle)
    val aiCutoutState: StateFlow<StudioAiTaskState> = _aiCutoutState.asStateFlow()

    // Undo / Redo history stacks
    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()
    private val maxHistorySize = 30

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _ttsState = MutableStateFlow<StudioAiTaskState>(StudioAiTaskState.Idle)
    val ttsState: StateFlow<StudioAiTaskState> = _ttsState.asStateFlow()

    private val _copiedKeyframe = MutableStateFlow<VideoKeyframe?>(null)
    val copiedKeyframe: StateFlow<VideoKeyframe?> = _copiedKeyframe.asStateFlow()

    private val _isTrackingMotion = MutableStateFlow(false)
    val isTrackingMotion: StateFlow<Boolean> = _isTrackingMotion.asStateFlow()

    private val _motionTrackOverlay = MutableStateFlow<MotionTrackData?>(null)
    val motionTrackOverlay: StateFlow<MotionTrackData?> = _motionTrackOverlay.asStateFlow()

    val exportState: StateFlow<VideoExportState> = container.videoExportManager.state
    val activeExportTitle: StateFlow<String> = container.videoExportManager.activeProjectTitle

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var playbackJob: Job? = null
    private var renderJob: Job? = null
    private var audioPreviewPlayer: MediaPlayer? = null

    init {
        viewModelScope.launch { bootstrap() }
    }

    private suspend fun bootstrap() {
        val watermarkEnabled = runCatching {
            container.settingsStore.settingsFlow.first().exportWatermarkEnabled
        }.getOrDefault(false)
        _exportConfig.value = _exportConfig.value.copy(includeWatermark = watermarkEnabled)
        val loaded = repo.listProjects()
        val legacyOnly = loaded.singleOrNull()?.takeIf { p ->
            p.clips.size == 1 &&
                p.clips.first().sourceType == VideoClipSourceType.COLOR_CARD &&
                p.clips.first().title == "مشهد افتتاحي — شام AI" &&
                p.appliedEffects.isEmpty() &&
                p.overlayClips.isEmpty() &&
                p.audioClips.isEmpty()
        }
        val first = when {
            legacyOnly != null -> {
                repo.deleteProject(legacyOnly.id)
                repo.createStarterProject()
            }
            loaded.isNotEmpty() -> loaded.first()
            else -> repo.createStarterProject()
        }
        _projects.value = if (loaded.isEmpty() || legacyOnly != null) listOf(first) else loaded
        _activeProject.value = first
        _allEffects.value = effectsRepo.getAllPresets()
        _favoriteEffectIds.value = effectsRepo.loadFavoriteIds()
        _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
        _downloadedPackKeys.value = effectsRepo.loadDownloadedPackKeys()
        _officialPacks.value = effectsRepo.loadOfficialPacks()
        _onlyOfficialEffectsMode.value = effectsRepo.loadOnlyOfficialMode()
        _recentEffectIds.value = effectsRepo.loadRecentIds()
        _chainTemplates.value = effectsRepo.loadChainTemplates()
        _deviceCapabilities.value = withContext(Dispatchers.Default) { exporter.probeDeviceCapabilities() }
        refreshSuggestedEffects()
        renderFrameAt(0L)
    }

    fun clearStatusBanner() { _statusBanner.value = null }

    fun selectTimelineItem(sel: TimelineSelection) { _selection.value = sel }

    fun toggleStudioLanguage() {
        _studioLanguage.value = if (_studioLanguage.value == StudioLanguage.AR) StudioLanguage.EN else StudioLanguage.AR
    }

    fun setFullscreenPreview(enabled: Boolean) { _isFullscreenPreview.value = enabled }

    fun updateExportConfig(config: ExportConfig) {
        val prevWatermark = _exportConfig.value.includeWatermark
        _exportConfig.value = config
        if (prevWatermark != config.includeWatermark) {
            viewModelScope.launch {
                container.settingsStore.setExportWatermarkEnabled(config.includeWatermark)
            }
        }
    }

    fun resetAiTaskStates() {
        _aiImageState.value = StudioAiTaskState.Idle
        _aiCaptionState.value = StudioAiTaskState.Idle
        _aiCutoutState.value = StudioAiTaskState.Idle
        _ttsState.value = StudioAiTaskState.Idle
    }

    fun snapshotHistoryForDrag() {
        val current = _activeProject.value
        if (undoStack.lastOrNull() !== current) {
            undoStack.addLast(current)
            while (undoStack.size > maxHistorySize) undoStack.removeFirst()
            redoStack.clear()
            syncHistoryFlags()
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_activeProject.value)
        syncHistoryFlags()
        restoreProjectSnapshot(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_activeProject.value)
        syncHistoryFlags()
        restoreProjectSnapshot(next)
    }

    private fun restoreProjectSnapshot(snapshot: VideoProject) {
        _activeProject.value = snapshot
        _selection.value = TimelineSelection.None
        val clamped = _playheadMs.value.coerceIn(0L, snapshot.totalDurationMs())
        _playheadMs.value = clamped
        renderFrameAt(clamped)
        viewModelScope.launch {
            repo.saveProject(snapshot)
            _projects.value = repo.listProjects()
        }
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    // --- Projects & Templates ---
    fun createNewProject(title: String = "مشروع فيديو جديد") {
        viewModelScope.launch {
            val created = repo.createStarterProject(title.trim().ifBlank { "مشروع فيديو جديد" })
            clearHistory()
            _projects.value = repo.listProjects()
            _activeProject.value = created
            _selection.value = TimelineSelection.None
            seekTo(0L)
            _statusBanner.value = "تم إنشاء «${created.title}»."
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val copy = repo.duplicateProject(projectId) ?: return@launch
            _projects.value = repo.listProjects()
            _statusBanner.value = "تم نسخ المشروع: «${copy.title}»."
        }
    }

    fun renameProject(projectId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        if (_activeProject.value.id == projectId) {
            updateProject { it.copy(title = clean) }
        } else {
            viewModelScope.launch {
                val found = repo.getProject(projectId) ?: return@launch
                repo.saveProject(found.copy(title = clean))
                _projects.value = repo.listProjects()
            }
        }
    }

    fun applyProjectTemplate(templateId: String) {
        val tpl = VideoProjectTemplates.findById(templateId) ?: return
        viewModelScope.launch {
            val built = tpl.build(null)
            built.audioClips.forEach { audio ->
                val preset = effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == audio.sfxWaveStyle }
                if (preset != null) runCatching { effectsRepo.getOrCreateAudioSfxFile(preset) }
            }
            val saved = repo.saveProject(built)
            clearHistory()
            _projects.value = repo.listProjects()
            _activeProject.value = saved
            _selection.value = TimelineSelection.None
            seekTo(0L)
            _statusBanner.value = "تم إنشاء مشروع من قالب «${tpl.titleAr}»."
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val found = repo.getProject(projectId) ?: return@launch
            clearHistory()
            _activeProject.value = found
            _selection.value = TimelineSelection.None
            seekTo(0L)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repo.deleteProject(projectId)
            val remaining = repo.listProjects()
            val next = remaining.firstOrNull() ?: repo.createStarterProject()
            _projects.value = if (remaining.isEmpty()) listOf(next) else remaining
            if (_activeProject.value.id == projectId) {
                clearHistory()
                _activeProject.value = next
                _selection.value = TimelineSelection.None
                seekTo(0L)
            }
        }
    }

    fun setAspectRatio(ratio: VideoAspectRatio) {
        updateProject { it.copy(aspectRatio = ratio) }
    }

    fun updateCanvasBackground(bg: CanvasBackgroundSettings, recordHistory: Boolean = true) {
        updateProject(recordHistory = recordHistory) { it.copy(canvasBackground = bg) }
    }

    // --- Playback & Preview ---
    fun seekTo(ms: Long) {
        val clamped = ms.coerceIn(0L, _activeProject.value.totalDurationMs())
        _playheadMs.value = clamped
        renderFrameAt(clamped)
    }

    fun togglePlayback() {
        if (_isPlaying.value) {
            pausePlayback()
        } else {
            _isPlaying.value = true
            playbackJob?.cancel()
            playbackJob = viewModelScope.launch {
                val total = _activeProject.value.totalDurationMs()
                if (_playheadMs.value >= total - 50L) _playheadMs.value = 0L
                while (_isPlaying.value) {
                    val next = _playheadMs.value + 50L
                    if (next >= _activeProject.value.totalDurationMs()) {
                        _playheadMs.value = 0L
                        renderFrameAt(0L)
                        _isPlaying.value = false
                        break
                    } else {
                        _playheadMs.value = next
                        renderFrameAt(next)
                    }
                    delay(50L)
                }
            }
        }
    }

    fun pausePlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
    }

    private fun renderFrameAt(ms: Long) {
        val proj = _activeProject.value
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                renderer.renderFrame(
                    project = proj,
                    positionMs = ms,
                    outWidth = proj.aspectRatio.previewWidth,
                    outHeight = proj.aspectRatio.previewHeight
                )
            }
            _previewBitmap.value = bmp
        }
    }

    // --- Media & Clip Actions ---
    fun addMediaUri(uri: Uri, isVideo: Boolean, asPipOverlay: Boolean = false) {
        viewModelScope.launch {
            repo.copyMediaUriLocally(uri, if (isVideo) "mp4" else "jpg")
                .onSuccess { (file, durMs) ->
                    val clip = VideoTrackClip(
                        sourceUri = file.absolutePath,
                        title = if (isVideo) "فيديو" else "صورة",
                        sourceType = if (isVideo) VideoClipSourceType.VIDEO else VideoClipSourceType.IMAGE,
                        trimStartMs = 0L,
                        trimEndMs = durMs,
                        sourceDurationMs = durMs,
                        isOverlayPip = asPipOverlay,
                        timelineStartMs = if (asPipOverlay) _playheadMs.value else 0L
                    )
                    updateProject { proj ->
                        if (asPipOverlay) proj.copy(overlayClips = proj.overlayClips + clip)
                        else proj.copy(clips = proj.clips + clip)
                    }
                    _selection.value = TimelineSelection.Clip(clip.id, isPip = asPipOverlay)
                    _statusBanner.value = if (asPipOverlay) "تمت إضافة طبقة تراكب PIP." else "تمت إضافة المقطع للخط الزمني."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر إضافة الملف." }
        }
    }

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            val displayName = repo.queryDisplayName(uri).substringBeforeLast('.').ifBlank { "مقطع صوتي" }
            repo.copyMediaUriLocally(uri, "mp3")
                .onSuccess { (file, durMs) ->
                    val clip = AudioTrackClip(
                        title = displayName,
                        sourcePathOrUri = file.absolutePath,
                        sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                        startMs = _playheadMs.value,
                        durationMs = durMs.coerceIn(500L, 120_000L)
                    )
                    updateProject { it.copy(audioClips = it.audioClips + clip) }
                    _selection.value = TimelineSelection.Audio(clip.id)
                    _statusBanner.value = "تمت إضافة الصوت «$displayName»."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر استيراد الملف الصوتي." }
        }
    }

    fun replaceClipMedia(clipId: String, uri: Uri, isVideo: Boolean) {
        viewModelScope.launch {
            repo.copyMediaUriLocally(uri, if (isVideo) "mp4" else "jpg")
                .onSuccess { (file, durMs) ->
                    updateClipById(clipId) { c ->
                        c.copy(
                            sourceUri = file.absolutePath,
                            sourceType = if (isVideo) VideoClipSourceType.VIDEO else VideoClipSourceType.IMAGE,
                            title = if (isVideo) "فيديو" else "صورة",
                            trimStartMs = 0L,
                            trimEndMs = durMs,
                            sourceDurationMs = durMs,
                            cutout = if (c.cutout.mode == CutoutMode.AI_CLOUD) BackgroundCutoutSettings() else c.cutout
                        )
                    }
                    _statusBanner.value = "تم استبدال وسائط المقطع مع الحفاظ على التعديلات."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر استبدال الملف." }
        }
    }

    fun freezeFrameAtPlayhead(clipId: String) {
        val proj = _activeProject.value
        val rangePair = proj.clipTimeRanges().firstOrNull { it.first.id == clipId }
        val clip = rangePair?.first ?: proj.overlayClips.firstOrNull { it.id == clipId } ?: return
        val localMs = if (rangePair != null) {
            (_playheadMs.value - rangePair.second.first).coerceIn(0L, clip.effectiveDurationMs)
        } else {
            (_playheadMs.value - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
        }
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                val frame = renderer.extractRawClipFrame(clip, localMs, proj.aspectRatio.previewWidth, proj.aspectRatio.previewHeight)
                repo.saveBitmapToMedia(frame, "freeze")
            }
            val frozen = VideoTrackClip(
                sourceUri = file.absolutePath,
                title = "تجميد: ${clip.title}",
                sourceType = VideoClipSourceType.IMAGE,
                trimStartMs = 0L,
                trimEndMs = 3000L,
                sourceDurationMs = 3000L,
                transitionIn = VideoTransitionType.NONE,
                colorGrading = clip.colorGrading,
                transform = clip.transform
            )
            updateProject { p ->
                val next = if (clip.isOverlayPip) p.overlayClips + frozen.copy(isOverlayPip = true, timelineStartMs = _playheadMs.value)
                else p.clips.flatMap { if (it.id == clip.id) listOf(it, frozen) else listOf(it) }
                if (clip.isOverlayPip) p.copy(overlayClips = next) else p.copy(clips = next)
            }
            _selection.value = TimelineSelection.Clip(frozen.id, clip.isOverlayPip)
            _statusBanner.value = "تم إنشاء لقطة مجمّدة (3 ثوانٍ) وإضافتها للخط الزمني."
        }
    }

    fun mergeWithNextClip(clipId: String) {
        val list = _activeProject.value.clips
        val idx = list.indexOfFirst { it.id == clipId }
        if (idx < 0 || idx >= list.lastIndex) {
            _statusBanner.value = "لا يوجد مقطع تالٍ لدمجه مع المقطع المحدد."
            return
        }
        val a = list[idx]
        val b = list[idx + 1]
        val merged = if (a.sourceUri.isNotBlank() && a.sourceUri == b.sourceUri && a.sourceType == b.sourceType && abs(a.trimEndMs - b.trimStartMs) <= 400L) {
            a.copy(
                trimEndMs = b.trimEndMs.coerceAtLeast(a.trimEndMs),
                sourceDurationMs = maxOf(a.sourceDurationMs, b.sourceDurationMs, b.trimEndMs),
                title = "${a.title} (مدمج)"
            )
        } else {
            val combinedDur = (a.effectiveDurationMs + b.effectiveDurationMs).coerceAtLeast(1000L)
            a.copy(
                trimStartMs = 0L,
                trimEndMs = if (a.sourceType == VideoClipSourceType.IMAGE || a.sourceType == VideoClipSourceType.COLOR_CARD) combinedDur else a.trimEndMs,
                sourceDurationMs = maxOf(a.sourceDurationMs, combinedDur),
                transitionIn = a.transitionIn,
                title = "${a.title} + ${b.title}"
            )
        }
        val next = list.toMutableList().apply {
            set(idx, merged)
            removeAt(idx + 1)
        }
        updateProject { it.copy(clips = next) }
        _selection.value = TimelineSelection.Clip(merged.id, false)
        _statusBanner.value = "تم دمج المقطعين بنجاح."
    }

    fun splitSelectedOrPlayheadClip() {
        val pos = _playheadMs.value
        val proj = _activeProject.value
        val ranges = proj.clipTimeRanges()
        val match = ranges.firstOrNull { pos in (it.second.first + 200L)..(it.second.last - 200L) }
        if (match == null) {
            _statusBanner.value = "ضع مؤشر التشغيل داخل مقطع بطول كافٍ لإجراء القص."
            return
        }
        val (targetClip, range) = match
        val timelineOffset = pos - range.first
        val rawSpan = (targetClip.trimEndMs - targetClip.trimStartMs).coerceAtLeast(300L)
        val mapped = SpeedCurveEvaluator.mapTimelineToSourceOffsetMs(
            timelineOffset, rawSpan, targetClip.speed, targetClip.speedCurvePreset, targetClip.speedCurvePoints
        )
        val sourceSplitMs = if (targetClip.reversed) targetClip.trimEndMs - mapped else targetClip.trimStartMs + mapped
        if (sourceSplitMs <= targetClip.trimStartMs + 250L || sourceSplitMs >= targetClip.trimEndMs - 250L) {
            _statusBanner.value = "نقطة القص قريبة جداً من حافة المقطع."
            return
        }
        val firstHalf = targetClip.copy(trimEndMs = sourceSplitMs, speedCurvePreset = SpeedCurvePreset.NONE, speedCurvePoints = emptyList())
        val secondHalf = targetClip.copy(
            id = UUID.randomUUID().toString(),
            trimStartMs = sourceSplitMs,
            transitionIn = VideoTransitionType.NONE,
            keyframes = emptyList(),
            speedCurvePreset = SpeedCurvePreset.NONE,
            speedCurvePoints = emptyList()
        )
        val nextClips = proj.clips.flatMap { c -> if (c.id == targetClip.id) listOf(firstHalf, secondHalf) else listOf(c) }
        updateProject { it.copy(clips = nextClips) }
        _selection.value = TimelineSelection.Clip(secondHalf.id, false)
        _statusBanner.value = "تم قص المقطع إلى جزأين عند المؤشر."
    }

    fun updateClipSpeed(clipId: String, newSpeed: Float, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) {
            it.copy(
                speed = newSpeed.coerceIn(SpeedCurveEvaluator.MIN_SPEED, SpeedCurveEvaluator.MAX_SPEED),
                speedCurvePreset = SpeedCurvePreset.NONE
            )
        }
    }

    fun updateClipSpeedCurve(
        clipId: String,
        preset: SpeedCurvePreset,
        points: List<SpeedCurvePoint> = preset.defaultPoints,
        recordHistory: Boolean = true
    ) {
        val clamped = points.map {
            it.copy(speed = it.speed.coerceIn(SpeedCurveEvaluator.MIN_CURVE_SPEED, SpeedCurveEvaluator.MAX_CURVE_SPEED))
        }
        updateClipById(clipId, recordHistory) {
            it.copy(speedCurvePreset = preset, speedCurvePoints = if (preset == SpeedCurvePreset.NONE) emptyList() else clamped)
        }
    }

    fun updateClipSlowMoMode(clipId: String, mode: SlowMoInterpolationMode) {
        updateClipById(clipId) { it.copy(slowMoMode = mode) }
        _statusBanner.value = "تم ضبط تنعيم الحركة البطيئة: ${mode.arabicLabel}."
    }

    fun updateClipTrim(clipId: String, trimStartMs: Long, trimEndMs: Long, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { c ->
            val safeStart = trimStartMs.coerceIn(0L, (c.sourceDurationMs - 300L).coerceAtLeast(0L))
            val safeEnd = trimEndMs.coerceIn(safeStart + 300L, c.sourceDurationMs.coerceAtLeast(300L))
            c.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
        }
    }

    fun updateClipTransition(clipId: String, transition: VideoTransitionType) {
        updateClipById(clipId) { it.copy(transitionIn = transition) }
    }

    fun updateClipTransitionDuration(clipId: String, durationMs: Long, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(transitionDurationMs = durationMs.coerceIn(150L, 1500L)) }
    }

    fun updateClipGrading(clipId: String, grading: ColorGradingSettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(colorGrading = grading) }
    }

    fun toggleClipMute(clipId: String) {
        updateClipById(clipId) { it.copy(muted = !it.muted) }
    }

    fun updateClipVolume(clipId: String, volume: Float, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(volume = volume.coerceIn(0f, 1.5f), muted = volume <= 0.01f) }
    }

    fun toggleClipReverse(clipId: String) {
        updateClipById(clipId) { it.copy(reversed = !it.reversed) }
    }

    fun updateClipTransform(clipId: String, transform: ClipTransformSettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(transform = transform) }
    }

    fun rotateClip90(clipId: String) {
        updateClipById(clipId) { c ->
            c.copy(transform = c.transform.copy(rotationDeg = (c.transform.rotationDeg + 90f) % 360f))
        }
    }

    fun toggleClipFlipH(clipId: String) {
        updateClipById(clipId) { c ->
            c.copy(transform = c.transform.copy(flipHorizontal = !c.transform.flipHorizontal))
        }
    }

    fun toggleClipFlipV(clipId: String) {
        updateClipById(clipId) { c ->
            c.copy(transform = c.transform.copy(flipVertical = !c.transform.flipVertical))
        }
    }

    fun updateClipChromaKey(clipId: String, settings: ChromaKeySettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(chromaKey = settings) }
    }

    fun updateClipMask(clipId: String, settings: ClipMaskSettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(mask = settings) }
    }

    fun updateClipCutout(clipId: String, settings: BackgroundCutoutSettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(cutout = settings) }
    }

    fun updateClipStabilization(clipId: String, strength: Float, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(stabilizationStrength = strength.coerceIn(0f, 1f)) }
    }

    fun updateClipBeauty(clipId: String, beauty: BeautySettings, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(beauty = beauty) }
    }

    fun updateClipOpacityAndBlend(clipId: String, opacity: Float, blendMode: String, recordHistory: Boolean = true) {
        updateClipById(clipId, recordHistory) { it.copy(opacity = opacity.coerceIn(0.05f, 1f), blendMode = blendMode) }
    }

    fun updatePipPosition(clipId: String, x: Float, y: Float, scale: Float, recordHistory: Boolean = false) {
        updateClipById(clipId, recordHistory) {
            it.copy(pipX = x.coerceIn(0.05f, 0.95f), pipY = y.coerceIn(0.05f, 0.95f), pipScale = scale.coerceIn(0.12f, 1.0f))
        }
    }

    fun animatePhotoClip(clipId: String, motionStyle: String) {
        val clip = findClipById(clipId) ?: return
        val kfs = montagePlanner.buildMotionKeyframes(motionStyle, clip.effectiveDurationMs)
        updateClipById(clipId) { it.copy(keyframes = kfs) }
        _statusBanner.value = "تم تطبيق حركة ديناميكية ($motionStyle) على المقطع."
    }

    fun autoEnhanceClip(clipId: String, useCloudAi: Boolean = false) {
        val proj = _activeProject.value
        val clip = findClipById(clipId) ?: return
        val localMs = computeLocalMsForClip(proj, clip)
        viewModelScope.launch {
            _isAiBusy.value = true
            val (graded, usedCloud) = withContext(Dispatchers.IO) {
                val frame = renderer.extractRawClipFrame(clip, localMs, 320, 180)
                montagePlanner.enhanceClipColorWithAi(frame, clip.colorGrading, useCloudAi)
            }
            updateClipGrading(clipId, graded)
            _statusBanner.value = if (usedCloud) "تم تحسين الألوان عبر Gemini Vision."
            else "تم تحسين الألوان والتباين تلقائياً (تحليل محلي)."
            _isAiBusy.value = false
        }
    }

    // --- Keyframes (Clip / PIP / Text / Sticker) ---
    fun addOrUpdateKeyframeAtPlayhead(
        clipId: String,
        scale: Float,
        rotationDeg: Float,
        opacity: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        easing: KeyframeEasing = KeyframeEasing.EASE_IN_OUT,
        bezierX1: Float = 0.42f,
        bezierY1: Float = 0f,
        bezierX2: Float = 0.58f,
        bezierY2: Float = 1f
    ) {
        val proj = _activeProject.value
        val clip = findClipById(clipId) ?: return
        val localMs = computeLocalMsForClip(proj, clip)
        val kf = VideoKeyframe(
            timeOffsetMs = localMs,
            offsetX = offsetX.coerceIn(-0.6f, 0.6f),
            offsetY = offsetY.coerceIn(-0.6f, 0.6f),
            scale = scale.coerceIn(0.3f, 3.0f),
            rotationDeg = rotationDeg.coerceIn(-180f, 180f),
            opacity = opacity.coerceIn(0.05f, 1f),
            easing = easing,
            bezierX1 = bezierX1.coerceIn(0f, 1f),
            bezierY1 = bezierY1.coerceIn(-0.5f, 1.5f),
            bezierX2 = bezierX2.coerceIn(0f, 1f),
            bezierY2 = bezierY2.coerceIn(-0.5f, 1.5f)
        )
        updateClipById(clipId) { c ->
            val filtered = c.keyframes.filterNot { abs(it.timeOffsetMs - localMs) < 120L }
            c.copy(keyframes = (filtered + kf).sortedBy { it.timeOffsetMs })
        }
        _statusBanner.value = "تم حفظ Keyframe عند ${String.format("%.1f", localMs / 1000f)}ث."
    }

    fun deleteKeyframe(clipId: String, keyframeId: String) {
        updateClipById(clipId) { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == keyframeId }) }
    }

    fun clearKeyframes(clipId: String) {
        updateClipById(clipId) { it.copy(keyframes = emptyList()) }
    }

    fun addTextKeyframeAtPlayhead(textId: String, offsetX: Float = 0f, offsetY: Float = 0f, scale: Float = 1f, rotationDeg: Float = 0f, opacity: Float = 1f) {
        upsertKeyframeForTarget(TimelineSelection.Text(textId), scale, rotationDeg, opacity, offsetX, offsetY, KeyframeEasing.EASE_IN_OUT)
    }

    fun addStickerKeyframeAtPlayhead(stickerId: String, offsetX: Float = 0f, offsetY: Float = 0f, scale: Float = 1f, rotationDeg: Float = 0f, opacity: Float = 1f) {
        upsertKeyframeForTarget(TimelineSelection.Sticker(stickerId), scale, rotationDeg, opacity, offsetX, offsetY, KeyframeEasing.EASE_IN_OUT)
    }

    fun copyKeyframe(kf: VideoKeyframe) {
        _copiedKeyframe.value = kf
        _statusBanner.value = "تم نسخ الإطار المفتاحي."
    }

    fun toggleKeyframeAtPlayheadForSelection() {
        val sel = resolveKeyframeTarget(_selection.value) ?: return
        val (kfs, startMs, durMs) = readKeyframesForTarget(sel) ?: return
        val localMs = (_playheadMs.value - startMs).coerceIn(0L, durMs)
        val existing = kfs.firstOrNull { abs(it.timeOffsetMs - localMs) < 120L }
        if (existing != null) {
            deleteKeyframeForTarget(sel, existing.id)
            _statusBanner.value = "تم حذف الإطار المفتاحي عند المؤشر."
        } else {
            val ev = KeyframeInterpolator.evaluate(kfs, localMs)
            upsertKeyframeForTarget(sel, ev.scale, ev.rotationDeg, ev.opacity, ev.offsetX, ev.offsetY, KeyframeEasing.EASE_IN_OUT)
        }
    }

    fun upsertKeyframeForTarget(
        selection: TimelineSelection,
        scale: Float,
        rot: Float,
        opacity: Float,
        offX: Float,
        offY: Float,
        easing: KeyframeEasing,
        bx1: Float = 0.42f,
        by1: Float = 0f,
        bx2: Float = 0.58f,
        by2: Float = 1f
    ) {
        val target = resolveKeyframeTarget(selection) ?: return
        val (_, startMs, durMs) = readKeyframesForTarget(target) ?: return
        val localMs = (_playheadMs.value - startMs).coerceIn(0L, durMs)
        val kf = VideoKeyframe(
            timeOffsetMs = localMs,
            offsetX = offX.coerceIn(-0.6f, 0.6f),
            offsetY = offY.coerceIn(-0.6f, 0.6f),
            scale = scale.coerceIn(0.3f, 3.0f),
            rotationDeg = rot.coerceIn(-180f, 180f),
            opacity = opacity.coerceIn(0.05f, 1f),
            easing = easing,
            bezierX1 = bx1.coerceIn(0f, 1f),
            bezierY1 = by1.coerceIn(-0.5f, 1.5f),
            bezierX2 = bx2.coerceIn(0f, 1f),
            bezierY2 = by2.coerceIn(-0.5f, 1.5f)
        )
        mutateKeyframesForTarget(target) { list ->
            (list.filterNot { abs(it.timeOffsetMs - localMs) < 100L } + kf).sortedBy { it.timeOffsetMs }
        }
        _statusBanner.value = "تم حفظ Keyframe عند ${String.format("%.2f", localMs / 1000f)}ث."
    }

    fun deleteKeyframeForTarget(selection: TimelineSelection, kfId: String) {
        val target = resolveKeyframeTarget(selection) ?: return
        mutateKeyframesForTarget(target) { list -> list.filterNot { it.id == kfId } }
    }

    fun clearKeyframesForTarget(selection: TimelineSelection) {
        val target = resolveKeyframeTarget(selection) ?: return
        mutateKeyframesForTarget(target) { emptyList() }
    }

    fun moveKeyframeForTarget(selection: TimelineSelection, kfId: String, newOffsetMs: Long) {
        val target = resolveKeyframeTarget(selection) ?: return
        val (_, _, durMs) = readKeyframesForTarget(target) ?: return
        val clamped = newOffsetMs.coerceIn(0L, durMs)
        mutateKeyframesForTarget(target) { list ->
            list.map { if (it.id == kfId) it.copy(timeOffsetMs = clamped) else it }.sortedBy { it.timeOffsetMs }
        }
    }

    fun pasteKeyframeForTarget(selection: TimelineSelection) {
        val src = _copiedKeyframe.value ?: return
        val target = resolveKeyframeTarget(selection) ?: return
        val (_, startMs, durMs) = readKeyframesForTarget(target) ?: return
        val localMs = (_playheadMs.value - startMs).coerceIn(0L, durMs)
        val pasted = KeyframeInterpolator.copyAtOffset(src, localMs)
        mutateKeyframesForTarget(target) { list ->
            (list.filterNot { abs(it.timeOffsetMs - localMs) < 100L } + pasted).sortedBy { it.timeOffsetMs }
        }
        _statusBanner.value = "تم لصق الإطار المفتاحي."
    }

    fun scaleKeyframesForTarget(selection: TimelineSelection, factor: Float) {
        val target = resolveKeyframeTarget(selection) ?: return
        val (_, _, durMs) = readKeyframesForTarget(target) ?: return
        mutateKeyframesForTarget(target) { list -> KeyframeInterpolator.scaleTiming(list, factor, durMs) }
    }

    fun applyKeyframeMotionPresetForTarget(selection: TimelineSelection, style: String) {
        val target = resolveKeyframeTarget(selection) ?: return
        val (_, _, durMs) = readKeyframesForTarget(target) ?: return
        val kfs = montagePlanner.buildMotionKeyframes(style, durMs)
        mutateKeyframesForTarget(target) { kfs }
        _statusBanner.value = "تم تطبيق حركة تلقائية ($style)."
    }

    private fun resolveKeyframeTarget(selection: TimelineSelection): TimelineSelection? = when (selection) {
        is TimelineSelection.Clip, is TimelineSelection.Text, is TimelineSelection.Sticker -> selection
        else -> {
            val proj = _activeProject.value
            val clip = proj.clipTimeRanges().firstOrNull { _playheadMs.value in it.second }?.first ?: proj.clips.firstOrNull()
            clip?.let { TimelineSelection.Clip(it.id, it.isOverlayPip) }
        }
    }

    private fun readKeyframesForTarget(selection: TimelineSelection): Triple<List<VideoKeyframe>, Long, Long>? {
        val proj = _activeProject.value
        return when (selection) {
            is TimelineSelection.Clip -> {
                val c = findClipById(selection.clipId) ?: return null
                val start = proj.clipTimeRanges().firstOrNull { it.first.id == c.id }?.second?.first ?: c.timelineStartMs
                Triple(c.keyframes, start, c.effectiveDurationMs.coerceAtLeast(100L))
            }
            is TimelineSelection.Text -> {
                val t = proj.textOverlays.firstOrNull { it.id == selection.textId } ?: return null
                Triple(t.keyframes, t.startMs, (t.endMs - t.startMs).coerceAtLeast(100L))
            }
            is TimelineSelection.Sticker -> {
                val s = proj.stickerOverlays.firstOrNull { it.id == selection.stickerId } ?: return null
                Triple(s.keyframes, s.startMs, (s.endMs - s.startMs).coerceAtLeast(100L))
            }
            else -> null
        }
    }

    private fun mutateKeyframesForTarget(selection: TimelineSelection, transform: (List<VideoKeyframe>) -> List<VideoKeyframe>) {
        when (selection) {
            is TimelineSelection.Clip -> updateClipById(selection.clipId) { it.copy(keyframes = transform(it.keyframes)) }
            is TimelineSelection.Text -> updateTextOverlay(selection.textId) { it.copy(keyframes = transform(it.keyframes)) }
            is TimelineSelection.Sticker -> updateStickerOverlay(selection.stickerId) { it.copy(keyframes = transform(it.keyframes)) }
            else -> Unit
        }
    }

    // --- Motion Tracking ---
    fun runMotionTracking(clipId: String, targetX: Float, targetY: Float, boxSize: Float) {
        val clip = findClipById(clipId) ?: return
        if (_isTrackingMotion.value) return
        viewModelScope.launch {
            _isTrackingMotion.value = true
            val data = withContext(Dispatchers.IO) {
                MotionTrackEngine.trackVideoClip(appContext, clip, targetX, targetY, boxSize)
            }
            _motionTrackOverlay.value = data
            updateClipById(clipId) { it.copy(motionTrack = data) }
            _isTrackingMotion.value = false
            _statusBanner.value = "اكتمل تتبع الحركة (${data.samples.size} نقطة)."
        }
    }

    fun bindMotionTrackToOverlay(clipId: String, kind: String, overlayId: String) {
        val clip = findClipById(clipId) ?: return
        val track = clip.motionTrack ?: return
        val proj = _activeProject.value
        when (kind) {
            "text" -> {
                val t = proj.textOverlays.firstOrNull { it.id == overlayId } ?: return
                val kfs = MotionTrackEngine.toOverlayKeyframes(track, t.xNorm, t.yNorm, 1f, t.rotationDeg, t.opacity)
                updateTextOverlay(t.id) { it.copy(keyframes = kfs) }
                _statusBanner.value = "تم ربط مسار التتبع بالنص «${t.text.take(16)}»."
            }
            "sticker" -> {
                val s = proj.stickerOverlays.firstOrNull { it.id == overlayId } ?: return
                val kfs = MotionTrackEngine.toOverlayKeyframes(track, s.xNorm, s.yNorm, s.scale, s.rotationDeg, s.opacity)
                updateStickerOverlay(s.id) { it.copy(keyframes = kfs) }
                _statusBanner.value = "تم ربط مسار التتبع بالملصق ${s.emojiOrSymbol}."
            }
            "pip" -> {
                val pip = proj.overlayClips.firstOrNull { it.id == overlayId } ?: return
                val kfs = MotionTrackEngine.toOverlayKeyframes(track, pip.pipX, pip.pipY, 1f, pip.transform.rotationDeg, pip.opacity)
                updateClipById(pip.id) { it.copy(keyframes = kfs) }
                _statusBanner.value = "تم ربط مسار التتبع بطبقة PIP."
            }
        }
    }

    fun moveClip(clipId: String, delta: Int) {
        val list = _activeProject.value.clips.toMutableList()
        val idx = list.indexOfFirst { it.id == clipId }
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        updateProject { it.copy(clips = list) }
    }

    fun duplicateClip(clipId: String) {
        val list = _activeProject.value.clips
        val src = list.firstOrNull { it.id == clipId } ?: return
        val copy = src.copy(id = UUID.randomUUID().toString(), title = "${src.title} (نسخة)")
        val next = list.flatMap { if (it.id == clipId) listOf(it, copy) else listOf(it) }
        updateProject { it.copy(clips = next) }
        _selection.value = TimelineSelection.Clip(copy.id, false)
    }

    fun deleteSelectedItem() {
        when (val sel = _selection.value) {
            TimelineSelection.None -> Unit
            is TimelineSelection.Clip -> {
                updateProject { proj ->
                    if (sel.isPip) proj.copy(overlayClips = proj.overlayClips.filterNot { it.id == sel.clipId })
                    else proj.copy(clips = proj.clips.filterNot { it.id == sel.clipId })
                }
            }
            is TimelineSelection.Text -> updateProject { p -> p.copy(textOverlays = p.textOverlays.filterNot { it.id == sel.textId }) }
            is TimelineSelection.Sticker -> updateProject { p -> p.copy(stickerOverlays = p.stickerOverlays.filterNot { it.id == sel.stickerId }) }
            is TimelineSelection.Effect -> updateProject { p -> p.copy(appliedEffects = p.appliedEffects.filterNot { it.id == sel.layerId }) }
            is TimelineSelection.Audio -> updateProject { p -> p.copy(audioClips = p.audioClips.filterNot { it.id == sel.audioId }) }
        }
        _selection.value = TimelineSelection.None
    }

    // --- Text, Sticker, Audio ---
    fun addTextOverlay(
        text: String,
        animation: TextAnimationStyle = TextAnimationStyle.FADE_UP,
        fontKey: String = "CAIRO"
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val start = _playheadMs.value
        val end = (start + 2800L).coerceAtLeast(start + 800L)
        val item = TextOverlayItem(
            text = clean,
            startMs = start,
            endMs = end,
            animation = animation,
            fontKey = fontKey.ifBlank { "CAIRO" }
        )
        updateProject { it.copy(textOverlays = it.textOverlays + item) }
        _selection.value = TimelineSelection.Text(item.id)
    }

    fun applyTextTemplate(template: TextStyleTemplate, updateSelectedIfAny: Boolean = true) {
        val selectedId = (_selection.value as? TimelineSelection.Text)?.textId
        if (updateSelectedIfAny && selectedId != null) {
            updateTextOverlay(selectedId) { cur ->
                cur.copy(
                    text = cur.text.ifBlank { if (_studioLanguage.value == StudioLanguage.EN) template.sampleTextEn else template.sampleTextAr },
                    fontKey = template.fontKey,
                    animation = template.animation,
                    textColorHex = template.textColorHex,
                    bgColorHex = template.bgColorHex,
                    strokeColorHex = template.strokeColorHex,
                    strokeWidth = template.strokeWidth,
                    shadowColorHex = template.shadowColorHex,
                    shadowRadius = template.shadowRadius,
                    animSpeed = template.animSpeed,
                    fontSizeSp = template.fontSizeSp,
                    letterSpacing = template.letterSpacing,
                    isBold = template.isBold
                )
            }
            _statusBanner.value = "تم تطبيق قالب «${template.nameAr}»."
        } else {
            val start = _playheadMs.value
            val dur = template.durationMs.coerceIn(800L, 12_000L)
            val item = TextOverlayItem(
                text = if (_studioLanguage.value == StudioLanguage.EN) template.sampleTextEn else template.sampleTextAr,
                startMs = start,
                endMs = start + dur,
                fontKey = template.fontKey,
                animation = template.animation,
                textColorHex = template.textColorHex,
                bgColorHex = template.bgColorHex,
                strokeColorHex = template.strokeColorHex,
                strokeWidth = template.strokeWidth,
                shadowColorHex = template.shadowColorHex,
                shadowRadius = template.shadowRadius,
                animSpeed = template.animSpeed,
                fontSizeSp = template.fontSizeSp,
                letterSpacing = template.letterSpacing,
                isBold = template.isBold
            )
            updateProject { it.copy(textOverlays = it.textOverlays + item) }
            _selection.value = TimelineSelection.Text(item.id)
            _statusBanner.value = "تمت إضافة قالب «${template.nameAr}» القابل للتعديل."
        }
    }

    fun updateTextOverlay(textId: String, recordHistory: Boolean = true, transform: (TextOverlayItem) -> TextOverlayItem) {
        updateProject(recordHistory) { p ->
            p.copy(textOverlays = p.textOverlays.map { if (it.id == textId) transform(it) else it })
        }
    }

    fun addStickerOverlay(emoji: String, label: String) {
        val start = _playheadMs.value
        val end = start + 2500L
        val st = StickerOverlayItem(emojiOrSymbol = emoji, label = label, startMs = start, endMs = end)
        updateProject { it.copy(stickerOverlays = it.stickerOverlays + st) }
        _selection.value = TimelineSelection.Sticker(st.id)
    }

    fun updateStickerOverlay(stickerId: String, recordHistory: Boolean = true, transform: (StickerOverlayItem) -> StickerOverlayItem) {
        updateProject(recordHistory) { p ->
            p.copy(stickerOverlays = p.stickerOverlays.map { if (it.id == stickerId) transform(it) else it })
        }
    }

    fun addAudioClip(title: String, waveStyle: SfxWaveStyle, durationMs: Long = 1500L, customPath: String = "") {
        val clip = AudioTrackClip(
            title = title,
            sourcePathOrUri = customPath,
            sfxWaveStyle = waveStyle,
            startMs = _playheadMs.value,
            durationMs = durationMs
        )
        updateProject { it.copy(audioClips = it.audioClips + clip) }
        _selection.value = TimelineSelection.Audio(clip.id)
    }

    fun updateAudioClipSettings(audioId: String, volume: Float, muted: Boolean) {
        updateProject { proj ->
            proj.copy(audioClips = proj.audioClips.map { a ->
                if (a.id == audioId) a.copy(volume = volume.coerceIn(0f, 1.5f), muted = muted) else a
            })
        }
    }

    fun updateAudioClipAdvanced(
        audioId: String,
        recordHistory: Boolean = true,
        transform: (AudioTrackClip) -> AudioTrackClip
    ) {
        updateProject(recordHistory) { proj ->
            proj.copy(audioClips = proj.audioClips.map { if (it.id == audioId) transform(it) else it })
        }
    }

    fun previewAudioClip(audio: AudioTrackClip) {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        viewModelScope.launch {
            runCatching {
                audioPreviewPlayer?.release()
                audioPreviewPlayer = null
                val file = withContext(Dispatchers.IO) {
                    val existing = audio.sourcePathOrUri.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                    if (existing != null) existing
                    else if (audio.sfxWaveStyle != SfxWaveStyle.CUSTOM_FILE) {
                        val preset = effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == audio.sfxWaveStyle }
                        preset?.let { effectsRepo.getOrCreateAudioSfxFile(it) }
                    } else null
                } ?: return@launch
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setVolume(audio.volume.coerceIn(0f, 1f), audio.volume.coerceIn(0f, 1f))
                    setOnCompletionListener { it.release(); if (audioPreviewPlayer === it) audioPreviewPlayer = null }
                    prepare()
                    start()
                }
                audioPreviewPlayer = mp
            }
        }
    }

    // --- Effects Library Actions ---
    fun toggleSfxPreview() {
        _sfxPreviewEnabled.value = !_sfxPreviewEnabled.value
    }

    private fun previewPairedSfx(preset: EffectPreset) {
        if (!_sfxPreviewEnabled.value) return
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        if (preset.pairedSfxStyle == null && preset.sfxWaveStyle == null) return
        viewModelScope.launch {
            runCatching {
                val file = effectsRepo.getOrCreatePairedSfxFile(preset) ?: return@launch
                audioPreviewPlayer?.release()
                audioPreviewPlayer = null
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setVolume(0.72f, 0.72f)
                    setOnCompletionListener { it.release(); if (audioPreviewPlayer === it) audioPreviewPlayer = null }
                    prepare()
                    start()
                }
                audioPreviewPlayer = mp
            }
        }
    }

    fun attachPairedSfx(preset: EffectPreset) {
        val start = _playheadMs.value
        val style = preset.pairedSfxStyle ?: preset.sfxWaveStyle ?: return
        viewModelScope.launch {
            val file = runCatching { effectsRepo.getOrCreatePairedSfxFile(preset) }.getOrNull()
            val clip = AudioTrackClip(
                title = "صوت: ${preset.titleAr}",
                sourcePathOrUri = file?.absolutePath.orEmpty(),
                sfxWaveStyle = style,
                startMs = start,
                durationMs = 900L,
                pitchFactor = preset.pairedSfxPitch.coerceIn(0.6f, 1.8f)
            )
            updateProject { it.copy(audioClips = it.audioClips + clip) }
            _selection.value = TimelineSelection.Audio(clip.id)
            _statusBanner.value = "تمت إضافة الصوت المرافق لـ «${preset.titleAr}»."
            if (_sfxPreviewEnabled.value) previewAudioClip(clip)
        }
    }

    private fun mapTextRendererToAnimation(rendererKey: String): TextAnimationStyle = when (rendererKey) {
        "text_rtl_slide" -> TextAnimationStyle.SLIDE_RTL
        "text_typewriter" -> TextAnimationStyle.TYPEWRITER
        "text_bounce_pop" -> TextAnimationStyle.BOUNCE_POP
        "text_fade_up" -> TextAnimationStyle.FADE_UP
        "text_neon_glow" -> TextAnimationStyle.NEON_GLOW
        "text_word_pop" -> TextAnimationStyle.WORD_BY_WORD
        "text_letter_fly" -> TextAnimationStyle.LETTER_FLY
        "text_3d_extrude" -> TextAnimationStyle.THREE_D_EXTRUDE
        "text_wave_float" -> TextAnimationStyle.WAVE_FLOAT
        "text_glitch" -> TextAnimationStyle.GLITCH_TEXT
        "text_cinematic_title" -> TextAnimationStyle.CINEMATIC_TITLE
        "text_fire" -> TextAnimationStyle.FIRE_TEXT
        "text_ice" -> TextAnimationStyle.ICE_TEXT
        "text_explode" -> TextAnimationStyle.EXPLODE_SCATTER
        "ar_gold_leaf" -> TextAnimationStyle.GOLD_METALLIC
        "ar_diwani_ribbon", "ar_naskh_underline" -> TextAnimationStyle.HANDWRITING
        "ar_thuluth_arch", "ar_manuscript_border" -> TextAnimationStyle.CINEMATIC_TRACKING
        "ar_kufic_grid", "ar_damascus_star" -> TextAnimationStyle.GLOW_SHADOW
        "ar_crescent_glow" -> TextAnimationStyle.FADE_IN_OUT
        else -> TextAnimationStyle.FADE_UP
    }

    fun toggleEffectFavorite(presetId: String) {
        viewModelScope.launch { _favoriteEffectIds.value = effectsRepo.toggleFavorite(presetId) }
    }

    fun downloadEffectOffline(preset: EffectPreset) {
        viewModelScope.launch {
            effectsRepo.cachePresetOffline(preset)
                .onSuccess {
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    _statusBanner.value = "تم تنزيل «${preset.titleAr}» للاستخدام بدون إنترنت."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun downloadCategoryPack(category: EffectCategory) {
        if (_downloadingPackKey.value != null) return
        viewModelScope.launch {
            _downloadingPackKey.value = category.key
            effectsRepo.cacheCategoryPackOffline(category)
                .onSuccess { count ->
                    _downloadedPackKeys.value = effectsRepo.loadDownloadedPackKeys()
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    _statusBanner.value = "تم تنزيل حزمة «${category.arabicTitle}» ($count مؤثر أوفلاين)."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر تنزيل الحزمة." }
            _downloadingPackKey.value = null
        }
    }

    fun importCustomEffectUri(uri: Uri) {
        viewModelScope.launch {
            effectsRepo.importCustomAssetFromUri(uri)
                .onSuccess { preset ->
                    _allEffects.value = effectsRepo.getAllPresets()
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    _officialPacks.value = effectsRepo.loadOfficialPacks()
                    refreshSuggestedEffects()
                    _statusBanner.value = "تم استيراد «${preset.titleAr}» وحفظه محلياً."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر استيراد الملف." }
        }
    }

    fun importOfficialPackUri(uri: Uri, customTitle: String = "", licenseNote: String = "") {
        if (_downloadingPackKey.value != null) return
        viewModelScope.launch {
            _downloadingPackKey.value = "official_zip"
            effectsRepo.importOfficialPackFromUri(uri, customTitle, licenseNote)
                .onSuccess { (pack, items) ->
                    _officialPacks.value = effectsRepo.loadOfficialPacks()
                    _allEffects.value = effectsRepo.getAllPresets()
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    refreshSuggestedEffects()
                    _statusBanner.value = "تم استيراد الحزمة «${pack.title}» (${items.size} أصل رسمي محلياً)."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذر استيراد الحزمة الرسمية." }
            _downloadingPackKey.value = null
        }
    }

    fun deleteOfficialPack(packId: String) {
        viewModelScope.launch {
            effectsRepo.deleteOfficialPack(packId)
            _officialPacks.value = effectsRepo.loadOfficialPacks()
            _allEffects.value = effectsRepo.getAllPresets()
            refreshSuggestedEffects()
            _statusBanner.value = "تم حذف الحزمة المستوردة وأصولها من الجهاز."
        }
    }

    fun setOnlyOfficialEffectsMode(enabled: Boolean) {
        _onlyOfficialEffectsMode.value = enabled
        viewModelScope.launch {
            effectsRepo.setOnlyOfficialMode(enabled)
            refreshSuggestedEffects()
        }
    }

    fun refreshSuggestedEffects() {
        _suggestedEffects.value = montagePlanner.suggestEffectsForProject(
            project = _activeProject.value,
            allPresets = _allEffects.value,
            onlyOfficial = _onlyOfficialEffectsMode.value
        )
    }

    fun generateAiEffect(prompt: String) {
        viewModelScope.launch {
            _isAiBusy.value = true
            effectsRepo.generateAiEffectPreset(prompt, container.aiRepository)
                .onSuccess { preset ->
                    _allEffects.value = effectsRepo.getAllPresets()
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    applyEffectPreset(preset, preset.defaultTweaks)
                    _statusBanner.value = "تم توليد وتطبيق «${preset.titleAr}»."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isAiBusy.value = false
        }
    }

    fun applyEffectPreset(preset: EffectPreset, customTweaks: EffectTweakParams = preset.defaultTweaks) {
        val start = _playheadMs.value
        val dur = customTweaks.durationMs.coerceIn(400L, 10000L)
        viewModelScope.launch { _recentEffectIds.value = effectsRepo.recordRecentEffect(preset.id) }
        when (preset.category) {
            EffectCategory.AUDIO_SFX, EffectCategory.AUDIO_VOICE_FX -> {
                val isVoiceFx = preset.category == EffectCategory.AUDIO_VOICE_FX
                viewModelScope.launch {
                    val file = runCatching { effectsRepo.getOrCreateAudioSfxFile(preset) }.getOrNull()
                    val mappedFilter = when (preset.rendererKey) {
                        "voice_studio" -> "studio"
                        "voice_podcast" -> "podcast"
                        "voice_radio" -> "radio"
                        "voice_deep" -> "deep"
                        "voice_high" -> "high"
                        "voice_echo_hall" -> "voice_fx"
                        "voice_reverb" -> "reverb"
                        "voice_robot" -> "robot"
                        "voice_megaphone" -> "megaphone"
                        "voice_warm_bass" -> "warm_bass"
                        "voice_clarity" -> "clarity_pro"
                        else -> if (isVoiceFx) "voice_fx" else "none"
                    }
                    val clip = AudioTrackClip(
                        title = preset.titleAr,
                        sourcePathOrUri = file?.absolutePath.orEmpty(),
                        sfxWaveStyle = preset.sfxWaveStyle ?: SfxWaveStyle.WHOOSH,
                        startMs = start,
                        durationMs = dur,
                        pitchFactor = customTweaks.speed.coerceIn(0.5f, 2.0f),
                        echoEnabled = isVoiceFx && mappedFilter == "voice_fx",
                        audioFilter = mappedFilter,
                        reversed = customTweaks.reversed
                    )
                    updateProject { it.copy(audioClips = it.audioClips + clip) }
                    _selection.value = TimelineSelection.Audio(clip.id)
                    _downloadedEffectIds.value = effectsRepo.loadDownloadedIds()
                    if (_sfxPreviewEnabled.value) previewAudioClip(clip)
                }
            }
            EffectCategory.TRANSITION -> {
                val proj = _activeProject.value
                val ranges = proj.clipTimeRanges()
                val activeClip = ranges.firstOrNull { start in it.second }?.first ?: proj.clips.lastOrNull()
                val targetClip = if (proj.clips.size >= 2 && activeClip?.id == proj.clips.first().id) {
                    proj.clips[1]
                } else activeClip
                val trType = VideoTransitionType.fromKey(preset.rendererKey)
                if (targetClip != null) {
                    val trDur = dur.coerceIn(200L, 1500L)
                    updateClipTransition(targetClip.id, trType)
                    updateClipTransitionDuration(targetClip.id, trDur, recordHistory = false)
                    _statusBanner.value = "تم تطبيق انتقال «${preset.titleAr}»."
                    if (!_isPlaying.value) {
                        val updated = _activeProject.value
                        val clipStart = updated.clipTimeRanges().firstOrNull { it.first.id == targetClip.id }?.second?.first
                        val maxMs = updated.totalDurationMs().coerceAtLeast(1L)
                        if (clipStart != null) {
                            renderFrameAt((clipStart + trDur / 2L).coerceIn(0L, maxMs))
                        }
                    }
                    previewPairedSfx(preset)
                }
            }
            EffectCategory.FILTER_LUT -> {
                val proj = _activeProject.value
                val targetClip = proj.clipTimeRanges().firstOrNull { start in it.second }?.first ?: proj.clips.firstOrNull()
                val layer = AppliedEffectLayer(
                    presetId = preset.id,
                    titleAr = preset.titleAr,
                    category = preset.category,
                    rendererKey = preset.rendererKey,
                    startMs = start,
                    endMs = start + dur,
                    tweaks = customTweaks,
                    customAssetPath = preset.customAssetPath
                )
                updateProject { p ->
                    val nextClips = if (targetClip != null) {
                        p.clips.map { if (it.id == targetClip.id) it.copy(colorGrading = it.colorGrading.copy(lutPresetKey = preset.rendererKey)) else it }
                    } else p.clips
                    p.copy(clips = nextClips, appliedEffects = p.appliedEffects + layer)
                }
                _selection.value = TimelineSelection.Effect(layer.id)
                if (!_isPlaying.value) {
                    val updated = _activeProject.value
                    val maxMs = updated.totalDurationMs().coerceAtLeast(1L)
                    renderFrameAt((start + (dur * 0.35f).toLong().coerceIn(140L, 550L)).coerceIn(0L, maxMs))
                }
                previewPairedSfx(preset)
            }
            else -> {
                val layer = AppliedEffectLayer(
                    presetId = preset.id,
                    titleAr = preset.titleAr,
                    category = preset.category,
                    rendererKey = preset.rendererKey,
                    startMs = start,
                    endMs = start + dur,
                    tweaks = customTweaks,
                    customAssetPath = preset.customAssetPath
                )
                val isTextAnim = preset.category == EffectCategory.TEXT_ANIM || preset.category == EffectCategory.ARABIC_LETTERS
                val selectedTextId = (_selection.value as? TimelineSelection.Text)?.textId
                updateProject { p ->
                    val nextTexts = if (isTextAnim && p.textOverlays.isNotEmpty()) {
                        val targetId = selectedTextId
                            ?: p.textOverlays.firstOrNull { start in it.startMs..it.endMs }?.id
                            ?: p.textOverlays.lastOrNull()?.id
                        val anim = mapTextRendererToAnimation(preset.rendererKey)
                        p.textOverlays.map { if (it.id == targetId) it.copy(animation = anim) else it }
                    } else p.textOverlays
                    p.copy(textOverlays = nextTexts, appliedEffects = p.appliedEffects + layer)
                }
                _selection.value = TimelineSelection.Effect(layer.id)
                if (!_isPlaying.value) {
                    val updated = _activeProject.value
                    val maxMs = updated.totalDurationMs().coerceAtLeast(1L)
                    renderFrameAt((start + (dur * 0.35f).toLong().coerceIn(140L, 550L)).coerceIn(0L, maxMs))
                }
                previewPairedSfx(preset)
            }
        }
    }

    fun updateEffectLayer(layerId: String, recordHistory: Boolean = true, transform: (AppliedEffectLayer) -> AppliedEffectLayer) {
        updateProject(recordHistory) { proj ->
            proj.copy(appliedEffects = proj.appliedEffects.map { if (it.id == layerId) transform(it) else it })
        }
        if (!_isPlaying.value) {
            val updated = _activeProject.value
            val layer = updated.appliedEffects.firstOrNull { it.id == layerId }
            if (layer != null) {
                val ph = _playheadMs.value
                val dur = (layer.endMs - layer.startMs).coerceAtLeast(300L)
                if (ph < layer.startMs + 120L || ph > layer.endMs) {
                    val maxMs = updated.totalDurationMs().coerceAtLeast(1L)
                    renderFrameAt((layer.startMs + (dur * 0.35f).toLong().coerceIn(140L, 550L)).coerceIn(0L, maxMs))
                }
            }
        }
    }

    fun replaceEffectLayer(layerId: String, preset: EffectPreset, customTweaks: EffectTweakParams = preset.defaultTweaks) {
        val existing = _activeProject.value.appliedEffects.firstOrNull { it.id == layerId } ?: run {
            applyEffectPreset(preset, customTweaks)
            return
        }
        if (preset.category == EffectCategory.AUDIO_SFX || preset.category == EffectCategory.AUDIO_VOICE_FX || preset.category == EffectCategory.TRANSITION) {
            applyEffectPreset(preset, customTweaks)
            return
        }
        viewModelScope.launch { _recentEffectIds.value = effectsRepo.recordRecentEffect(preset.id) }
        val replaced = existing.copy(
            presetId = preset.id,
            titleAr = preset.titleAr,
            category = preset.category,
            rendererKey = preset.rendererKey,
            tweaks = customTweaks.copy(durationMs = (existing.endMs - existing.startMs).coerceAtLeast(400L)),
            customAssetPath = preset.customAssetPath
        )
        updateProject { proj ->
            proj.copy(appliedEffects = proj.appliedEffects.map { if (it.id == layerId) replaced else it })
        }
        _selection.value = TimelineSelection.Effect(layerId)
        _statusBanner.value = "تم استبدال التأثير بـ «${preset.titleAr}»."
        if (!_isPlaying.value) {
            val updated = _activeProject.value
            val dur = (replaced.endMs - replaced.startMs).coerceAtLeast(300L)
            val maxMs = updated.totalDurationMs().coerceAtLeast(1L)
            renderFrameAt((replaced.startMs + (dur * 0.35f).toLong().coerceIn(140L, 550L)).coerceIn(0L, maxMs))
        }
        previewPairedSfx(preset)
    }

    fun toggleEffectVisibility(layerId: String) {
        updateEffectLayer(layerId) { it.copy(isVisible = !it.isVisible) }
    }

    fun moveEffectLayer(layerId: String, delta: Int) {
        val list = _activeProject.value.appliedEffects.toMutableList()
        val idx = list.indexOfFirst { it.id == layerId }
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return
        val item = list.removeAt(idx)
        list.add(target, item)
        updateProject { it.copy(appliedEffects = list) }
    }

    fun updateEffectOpacity(layerId: String, opacity: Float) {
        updateEffectLayer(layerId) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
    }

    fun saveCurrentEffectsAsTemplate(title: String) {
        val layers = _activeProject.value.appliedEffects
        if (layers.isEmpty()) {
            _statusBanner.value = "لا توجد مؤثرات مطبّقة لحفظها كقالب."
            return
        }
        viewModelScope.launch {
            _chainTemplates.value = effectsRepo.saveChainTemplate(title, layers)
            _statusBanner.value = "تم حفظ قالب المؤثرات «${title.trim().ifBlank { "قالب مؤثرات" }}»."
        }
    }

    fun applyEffectChainTemplate(template: EffectChainTemplate) {
        if (template.layers.isEmpty()) return
        val cloned = template.layers.map { it.copy(id = UUID.randomUUID().toString()) }
        updateProject { it.copy(appliedEffects = it.appliedEffects + cloned) }
        _statusBanner.value = "تم تطبيق قالب «${template.titleAr}» (${cloned.size} طبقات)."
    }

    fun deleteEffectChainTemplate(templateId: String) {
        viewModelScope.launch { _chainTemplates.value = effectsRepo.deleteChainTemplate(templateId) }
    }

    // --- AI Studio Actions (Real Gemini + Honest Offline) ---
    fun generateAiImageIntoTimeline(
        prompt: String,
        style: ShamImageStyle = ShamImageStyle.AUTO,
        asPipOverlay: Boolean = false,
        animateMotion: Boolean = false
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val proj = _activeProject.value
        val imgRatio = mapAspectToImageRatio(proj.aspectRatio)
        viewModelScope.launch {
            _aiImageState.value = StudioAiTaskState.Loading("جارٍ توليد الصورة عبر Gemini…")
            container.aiRepository.generateOrEditImage(
                prompt = clean,
                sourceBitmap = null,
                aspectRatio = imgRatio,
                style = style
            ).onSuccess { bmp ->
                val file = repo.saveBitmapToMedia(bmp, "ai_gen")
                val dur = 4000L
                val kfs = if (animateMotion) montagePlanner.buildMotionKeyframes("zoom_in", dur) else emptyList()
                val clip = VideoTrackClip(
                    sourceUri = file.absolutePath,
                    title = clean.take(18),
                    sourceType = VideoClipSourceType.IMAGE,
                    trimStartMs = 0L,
                    trimEndMs = dur,
                    sourceDurationMs = dur,
                    isOverlayPip = asPipOverlay,
                    timelineStartMs = if (asPipOverlay) _playheadMs.value else 0L,
                    keyframes = kfs
                )
                updateProject { p ->
                    if (asPipOverlay) p.copy(overlayClips = p.overlayClips + clip)
                    else p.copy(clips = p.clips + clip)
                }
                _selection.value = TimelineSelection.Clip(clip.id, asPipOverlay)
                _aiImageState.value = StudioAiTaskState.Success("تم توليد الصورة وإضافتها للخط الزمني.")
                _statusBanner.value = "تمت إضافة الصورة المولّدة بالذكاء الاصطناعي."
            }.onFailure { err ->
                _aiImageState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر توليد الصورة.")
            }
        }
    }

    fun removeClipBackgroundAi(clipId: String) {
        val proj = _activeProject.value
        val clip = findClipById(clipId) ?: return
        val localMs = computeLocalMsForClip(proj, clip)
        viewModelScope.launch {
            _aiCutoutState.value = StudioAiTaskState.Loading("جارٍ عزل الخلفية بالذكاء الاصطناعي…")
            val frame = withContext(Dispatchers.IO) {
                renderer.extractRawClipFrame(clip, localMs, 640, 360)
            }
            val editPrompt = "Keep only the main foreground subject with crisp natural edges and exact colors/lighting. " +
                "Replace the entire background with a completely flat, uniform pure bright green chroma-key screen (#00FF00) with no shadows or gradients."
            container.aiRepository.generateOrEditImage(
                prompt = editPrompt,
                sourceBitmap = frame,
                aspectRatio = mapAspectToImageRatio(proj.aspectRatio),
                style = ShamImageStyle.AUTO
            ).onSuccess { resultBmp ->
                val file = repo.saveBitmapToMedia(resultBmp, "ai_cutout")
                updateClipById(clipId) { c ->
                    c.copy(
                        cutout = BackgroundCutoutSettings(mode = CutoutMode.AI_CLOUD, processedImagePath = file.absolutePath),
                        chromaKey = ChromaKeySettings(enabled = true, keyColorHex = 0xFF00FF00L, intensity = 0.42f, shadow = 0.22f, feather = 0.16f)
                    )
                }
                val videoNote = if (clip.sourceType == VideoClipSourceType.VIDEO) " (طُبّق على الإطار الحالي؛ للفيديو المتحرك استخدم Chroma Key أو العزل المحلي)." else ""
                _aiCutoutState.value = StudioAiTaskState.Success("تم عزل الخلفية بنجاح$videoNote")
            }.onFailure { err ->
                _aiCutoutState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر عزل الخلفية.")
            }
        }
    }

    fun removeClipObjectAi(clipId: String, objectDescription: String) {
        val desc = objectDescription.trim()
        if (desc.isEmpty()) return
        val proj = _activeProject.value
        val clip = findClipById(clipId) ?: return
        val localMs = computeLocalMsForClip(proj, clip)
        viewModelScope.launch {
            _aiCutoutState.value = StudioAiTaskState.Loading("جارٍ إزالة «$desc» عبر Gemini…")
            val frame = withContext(Dispatchers.IO) {
                renderer.extractRawClipFrame(clip, localMs, 640, 360)
            }
            val editPrompt = "Remove $desc completely from this image and fill the area seamlessly to match the surrounding background, lighting, and texture. Keep everything else unchanged."
            container.aiRepository.generateOrEditImage(
                prompt = editPrompt,
                sourceBitmap = frame,
                aspectRatio = mapAspectToImageRatio(proj.aspectRatio),
                style = ShamImageStyle.AUTO
            ).onSuccess { resultBmp ->
                val file = repo.saveBitmapToMedia(resultBmp, "ai_clean")
                updateClipById(clipId) { c ->
                    c.copy(
                        cutout = c.cutout.copy(mode = CutoutMode.AI_CLOUD, processedImagePath = file.absolutePath)
                    )
                }
                val videoNote = if (clip.sourceType == VideoClipSourceType.VIDEO) " (طُبّق على الإطار الملتقط)." else ""
                _aiCutoutState.value = StudioAiTaskState.Success("تمت إزالة العنصر بنجاح$videoNote")
            }.onFailure { err ->
                _aiCutoutState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر إزالة العنصر.")
            }
        }
    }

    fun generateAutoCaptionsFromUri(uri: Uri, languageHint: String = _studioLanguage.value.code) {
        viewModelScope.launch {
            _aiCaptionState.value = StudioAiTaskState.Loading("جارٍ تفريغ الصوت وتوليد الترجمة…")
            repo.readUriBytesLimited(uri, 18L * 1024L * 1024L)
                .onFailure { err ->
                    _aiCaptionState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر قراءة الملف.")
                }
                .onSuccess { (bytes, mime) ->
                    container.aiRepository.transcribeMediaForCaptions(bytes, mime, languageHint)
                        .onSuccess { segments ->
                            val offset = _playheadMs.value
                            val overlays = segments.map { seg ->
                                TextOverlayItem(
                                    text = seg.text,
                                    startMs = offset + seg.startMs,
                                    endMs = offset + seg.endMs,
                                    yNorm = 0.84f,
                                    fontSizeSp = 22f,
                                    animation = TextAnimationStyle.FADE_UP
                                )
                            }
                            updateProject { it.copy(textOverlays = it.textOverlays + overlays) }
                            _aiCaptionState.value = StudioAiTaskState.Success("تمت إضافة ${overlays.size} عبارة ترجمة للخط الزمني.")
                            _statusBanner.value = "تم توليد ${overlays.size} ترجمة تلقائية."
                        }
                        .onFailure { err ->
                            _aiCaptionState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر توليد الترجمة.")
                        }
                }
        }
    }

    fun generateAutoCaptionsFromScript(script: String) {
        val clean = script.trim()
        if (clean.isEmpty()) return
        val proj = _activeProject.value
        val items = montagePlanner.buildAutoCaptionsFromScript(
            script = clean,
            startMs = _playheadMs.value,
            totalDurationMs = (proj.totalDurationMs() - _playheadMs.value).coerceAtLeast(3000L)
        )
        if (items.isEmpty()) return
        updateProject { it.copy(textOverlays = it.textOverlays + items) }
        _aiCaptionState.value = StudioAiTaskState.Success("تم تقسيم النص وإضافة ${items.size} ترجمة (أوفلاين).")
        _statusBanner.value = "تمت إضافة ${items.size} عبارة ترجمة من النص."
    }

    fun generateAiMontage(inputs: List<AiMontageMediaInput>, prompt: String, style: MontageStylePreset) {
        viewModelScope.launch {
            _isAiBusy.value = true
            montagePlanner.buildMontageProject(
                inputs = inputs,
                prompt = prompt,
                style = style,
                aspectRatio = _activeProject.value.aspectRatio,
                currentTitle = _activeProject.value.title
            ).onSuccess { result ->
                clearHistory()
                _projects.value = repo.listProjects()
                _activeProject.value = result.project
                _selection.value = TimelineSelection.None
                seekTo(0L)
                _statusBanner.value = result.summaryMessage
            }.onFailure { err ->
                _statusBanner.value = "تعذر إنشاء المونتاج: ${err.localizedMessage}"
            }
            _isAiBusy.value = false
        }
    }

    fun sendMontageChatCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty() || _isAiBusy.value) return
        _montageChatHistory.value = _montageChatHistory.value + MontageChatMessage(isUser = true, text = clean)
        viewModelScope.launch {
            _isAiBusy.value = true
            val current = _activeProject.value
            val result = runCatching { montagePlanner.applyConversationalCommand(current, clean, _playheadMs.value) }
                .getOrElse { AiMontageResult(current, false, "تعذر تنفيذ الأمر: ${it.localizedMessage ?: "خطأ غير متوقع"}") }
            if (result.project != current) {
                updateProject { result.project }
                refreshSuggestedEffects()
            }
            _montageChatHistory.value = _montageChatHistory.value + MontageChatMessage(isUser = false, text = result.summaryMessage)
            _statusBanner.value = result.summaryMessage
            _isAiBusy.value = false
        }
    }

    // --- Audio Extraction, TTS, Beat Sync & AI Auto Arrange / Analyze ---
    fun extractAudioFromClip(clipId: String) {
        val clip = findClipById(clipId) ?: return
        if (clip.sourceType != VideoClipSourceType.VIDEO || clip.sourceUri.isBlank()) {
            _statusBanner.value = "استخراج الصوت متاح لمقاطع الفيديو التي تحتوي على صوت."
            return
        }
        val audioDir = File(appContext.filesDir, "studio_audio").apply { mkdirs() }
        val outWav = File(audioDir, "extracted_${System.currentTimeMillis()}.wav")
        viewModelScope.launch {
            _statusBanner.value = "جارٍ استخراج الصوت من المقطع…"
            val res = withContext(Dispatchers.IO) {
                AudioDspAndMixer.extractAudioFromVideoToWav(appContext, clip.sourceUri, outWav)
            }
            res.onSuccess { (file, durMs) ->
                val startMs = _activeProject.value.clipTimeRanges().firstOrNull { it.first.id == clip.id }?.second?.first ?: clip.timelineStartMs
                val audio = AudioTrackClip(
                    title = "صوت: ${clip.title}",
                    sourcePathOrUri = file.absolutePath,
                    sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                    startMs = startMs,
                    durationMs = durMs.coerceIn(300L, 180_000L)
                )
                updateProject { it.copy(audioClips = it.audioClips + audio) }
                updateClipById(clip.id, recordHistory = false) { it.copy(muted = true) }
                _selection.value = TimelineSelection.Audio(audio.id)
                _statusBanner.value = "تم استخراج الصوت وإضافته كمسار مستقل (تم كتم صوت المقطع الأصلي)."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "تعذر استخراج الصوت (قد لا يحتوي الفيديو على مسار صوتي)."
            }
        }
    }

    fun generateTtsIntoTimeline(text: String, preset: StudioTtsVoicePreset) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val audioDir = File(appContext.filesDir, "studio_audio").apply { mkdirs() }
        val outWav = File(audioDir, "tts_${System.currentTimeMillis()}.wav")
        viewModelScope.launch {
            _ttsState.value = StudioAiTaskState.Loading("جارٍ توليد التعليق الصوتي…")
            StudioTtsHelper.synthesizeToWav(appContext, clean, preset, outWav)
                .onSuccess { file ->
                    val durMs = withContext(Dispatchers.IO) {
                        val pcm = AudioDspAndMixer.readWavPcm16Mono(file)
                        if (pcm != null && pcm.second > 0) ((pcm.first.size.toLong() * 1000L) / pcm.second).coerceIn(500L, 180_000L)
                        else ((clean.length * 85L).coerceIn(1200L, 30_000L))
                    }
                    val clip = AudioTrackClip(
                        title = "تعليق: ${clean.take(16)}",
                        sourcePathOrUri = file.absolutePath,
                        sfxWaveStyle = SfxWaveStyle.CUSTOM_FILE,
                        startMs = _playheadMs.value,
                        durationMs = durMs
                    )
                    updateProject { it.copy(audioClips = it.audioClips + clip) }
                    _selection.value = TimelineSelection.Audio(clip.id)
                    _ttsState.value = StudioAiTaskState.Success("تم توليد الصوت وإضافته إلى الخط الزمني.")
                    _statusBanner.value = "تمت إضافة التعليق الصوتي (${preset.labelAr})."
                }
                .onFailure { err ->
                    _ttsState.value = StudioAiTaskState.Error(err.localizedMessage ?: "تعذر توليد الصوت.")
                }
        }
    }

    fun autoArrangeClips() {
        val clips = _activeProject.value.clips
        if (clips.size < 2) {
            _statusBanner.value = "أضف مقطعين على الأقل لترتيبهما تلقائياً."
            return
        }
        val transitions = listOf(
            VideoTransitionType.CROSSFADE,
            VideoTransitionType.SLIDE_LEFT,
            VideoTransitionType.ZOOM_IN,
            VideoTransitionType.GLITCH_CUT,
            VideoTransitionType.FLASH_WHITE
        )
        val arranged = clips
            .sortedWith(compareBy<VideoTrackClip> { if (it.sourceType == VideoClipSourceType.IMAGE) 1 else 0 }.thenBy { it.effectiveDurationMs })
            .mapIndexed { idx, c ->
                if (idx == 0) c.copy(transitionIn = VideoTransitionType.NONE)
                else c.copy(transitionIn = transitions[idx % transitions.size], transitionDurationMs = 450L)
            }
        updateProject { it.copy(clips = arranged) }
        _statusBanner.value = "تم ترتيب ${arranged.size} مقاطع تلقائياً مع انتقالات متوازنة."
    }

    fun syncClipsToAudioBeats(audioId: String) {
        val proj = _activeProject.value
        val audio = proj.audioClips.firstOrNull { it.id == audioId } ?: return
        if (proj.clips.isEmpty()) return
        viewModelScope.launch {
            _statusBanner.value = "جارٍ تحليل إيقاع الصوت…"
            val beats = withContext(Dispatchers.IO) {
                val sampleRate = 22050
                val solo = proj.copy(audioClips = listOf(audio.copy(muted = false)))
                val pcm = AudioDspAndMixer.mixProjectAudioPcm(solo, effectsRepo, (audio.startMs + audio.durationMs).coerceAtLeast(1000L), sampleRate)
                if (pcm != null) AudioDspAndMixer.detectBeatTimestampsMs(pcm, sampleRate) else emptyList()
            }
            if (beats.size < 2) {
                _statusBanner.value = "لم يتم اكتشاف إيقاعات واضحة كافية في هذا المسار الصوتي."
                return@launch
            }
            val updatedClips = proj.clips.mapIndexed { idx, clip ->
                val targetStart = if (idx == 0) 0L else beats[idx.coerceAtMost(beats.lastIndex - 1)]
                val targetEnd = beats[(idx + 1).coerceAtMost(beats.lastIndex)]
                val desiredDur = (targetEnd - targetStart).coerceIn(400L, clip.sourceDurationMs.coerceAtLeast(400L))
                clip.copy(
                    trimEndMs = (clip.trimStartMs + desiredDur).coerceAtMost(clip.sourceDurationMs.coerceAtLeast(clip.trimStartMs + 400L)),
                    speedCurvePreset = SpeedCurvePreset.NONE
                )
            }
            updateProject { it.copy(clips = updatedClips) }
            _statusBanner.value = "تمت مزامنة ${updatedClips.size} مقاطع مع ${beats.size} ضربة إيقاع!"
        }
    }

    fun analyzeProjectContentWithAi() {
        val proj = _activeProject.value
        refreshSuggestedEffects()
        val suggestions = _suggestedEffects.value.take(3).joinToString("، ") { it.preset.titleAr }
        val totalSec = String.format("%.1f", proj.totalDurationMs() / 1000f)
        val tips = buildString {
            append("تحليل المشروع «${proj.title}»: المدة ${totalSec}ث • ${proj.clips.size} مقاطع • ${proj.textOverlays.size} نصوص • ${proj.audioClips.size} صوتيات.\n")
            if (proj.clips.size >= 2 && proj.clips.drop(1).all { it.transitionIn == VideoTransitionType.NONE }) {
                append("• يُنصح بإضافة انتقالات سلسة أو استخدام «ترتيب تلقائي».\n")
            }
            if (proj.audioClips.isEmpty()) {
                append("• أضف موسيقى خلفية أو تعليقاً صوتياً TTS لزيادة التفاعل.\n")
            }
            if (proj.clips.all { it.keyframes.isEmpty() } && proj.textOverlays.all { it.keyframes.isEmpty() }) {
                append("• جرّب إضافة Keyframes للتقريب أو تحريك العناوين.\n")
            }
            if (suggestions.isNotBlank()) {
                append("• مؤثرات مقترحة: $suggestions.")
            }
        }
        _montageChatHistory.value = _montageChatHistory.value + MontageChatMessage(isUser = false, text = tips)
        _statusBanner.value = "تم تحليل المشروع وإضافة الاقتراحات في محادثة المساعد."
    }

    // --- Real H.264 + AAC MP4 Export (continues across screens via VideoExportManager) ---
    fun exportMp4(quality: ExportQualityPreset) = exportMp4(
        ExportConfig.fromPreset(quality, includeWatermark = _exportConfig.value.includeWatermark)
    )

    fun exportMp4(config: ExportConfig) {
        if (container.videoExportManager.isExporting) return
        val proj = _activeProject.value
        updateExportConfig(config)
        val outFile = File(repo.exportsDir, "sham_export_${System.currentTimeMillis()}.mp4")
        container.videoExportManager.startExport(
            projectTitle = proj.title,
            initialLabel = "جارٍ تجهيز مسارات التصدير…"
        ) { onProgress ->
            exporter.exportProjectToMp4(proj, config, outFile, onProgress)
                .fold(
                    onSuccess = { res ->
                        VideoExportState.Completed(
                            filePath = res.internalFile.absolutePath,
                            galleryUriString = res.galleryUriString,
                            durationMs = res.durationMs,
                            includedAudio = res.includedAudio,
                            fileSizeBytes = res.fileSizeBytes,
                            includedWatermark = res.includedWatermark,
                            statusNote = res.statusNote
                        )
                    },
                    onFailure = { err ->
                        VideoExportState.Failed(err.localizedMessage ?: "فشل تصدير ملف MP4 على هذا الجهاز.")
                    }
                )
        }
    }

    fun shareExportedMp4(filePath: String) {
        val file = File(filePath)
        if (file.exists()) DocumentProcessor.shareFile(container.appContext, file, "video/mp4")
    }

    fun cancelExport() {
        container.videoExportManager.cancelExport()
    }

    fun resetExportState() {
        container.videoExportManager.resetIfFinished()
    }

    private fun findClipById(clipId: String): VideoTrackClip? {
        val p = _activeProject.value
        return p.clips.firstOrNull { it.id == clipId } ?: p.overlayClips.firstOrNull { it.id == clipId }
    }

    private fun computeLocalMsForClip(proj: VideoProject, clip: VideoTrackClip): Long {
        val range = proj.clipTimeRanges().firstOrNull { it.first.id == clip.id }
        return if (range != null) {
            (_playheadMs.value - range.second.first).coerceIn(0L, clip.effectiveDurationMs)
        } else {
            (_playheadMs.value - clip.timelineStartMs).coerceIn(0L, clip.effectiveDurationMs)
        }
    }

    private fun mapAspectToImageRatio(aspect: VideoAspectRatio): ShamImageAspectRatio = when (aspect) {
        VideoAspectRatio.LANDSCAPE_16_9, VideoAspectRatio.CINEMA_21_9 -> ShamImageAspectRatio.LANDSCAPE_16_9
        VideoAspectRatio.PORTRAIT_9_16 -> ShamImageAspectRatio.PORTRAIT_9_16
        VideoAspectRatio.LANDSCAPE_4_3 -> ShamImageAspectRatio.LANDSCAPE_4_3
        VideoAspectRatio.PORTRAIT_3_4, VideoAspectRatio.PORTRAIT_4_5 -> ShamImageAspectRatio.PORTRAIT_3_4
        VideoAspectRatio.SQUARE_1_1 -> ShamImageAspectRatio.SQUARE_1_1
    }

    private fun updateClipById(clipId: String, recordHistory: Boolean = true, transform: (VideoTrackClip) -> VideoTrackClip) {
        updateProject(recordHistory) { proj ->
            proj.copy(
                clips = proj.clips.map { if (it.id == clipId) transform(it) else it },
                overlayClips = proj.overlayClips.map { if (it.id == clipId) transform(it) else it }
            )
        }
    }

    private fun updateProject(recordHistory: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _activeProject.value
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        if (recordHistory) {
            undoStack.addLast(current)
            while (undoStack.size > maxHistorySize) undoStack.removeFirst()
            redoStack.clear()
            syncHistoryFlags()
        }
        _activeProject.value = updated
        renderFrameAt(_playheadMs.value)
        viewModelScope.launch {
            repo.saveProject(updated)
            _projects.value = repo.listProjects()
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        renderJob?.cancel()
        // Intentionally do NOT cancel container.videoExportManager so export finishes across screens.
        runCatching { audioPreviewPlayer?.release() }
        audioPreviewPlayer = null
    }
}
