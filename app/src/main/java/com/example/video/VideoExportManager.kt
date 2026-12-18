package com.example.video

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Application-scoped manager holding active MP4 export jobs so exports safely continue
 * while the user navigates between app sections (Chat, Settings, Maps, Profile, etc.).
 */
class VideoExportManager(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val _state = MutableStateFlow<VideoExportState>(VideoExportState.Idle)
    val state: StateFlow<VideoExportState> = _state.asStateFlow()

    private val _activeProjectTitle = MutableStateFlow("")
    val activeProjectTitle: StateFlow<String> = _activeProjectTitle.asStateFlow()

    private val runCounter = java.util.concurrent.atomic.AtomicLong(0L)

    @Volatile
    private var activeJob: Job? = null

    val isExporting: Boolean
        get() = _state.value is VideoExportState.Exporting

    fun startExport(
        projectTitle: String,
        initialLabel: String = "جارٍ تجهيز التصدير…",
        runner: suspend (onProgress: (Float, String) -> Unit) -> VideoExportState
    ) {
        if (isExporting) return
        val runId = runCounter.incrementAndGet()
        _activeProjectTitle.value = projectTitle
        _state.value = VideoExportState.Exporting(0.01f, initialLabel)
        activeJob = scope.launch {
            val outcome = try {
                runner { progress, label ->
                    if (runCounter.get() == runId) {
                        _state.value = VideoExportState.Exporting(progress.coerceIn(0f, 1f), label)
                    }
                }
            } catch (ce: CancellationException) {
                VideoExportState.Failed("تم إلغاء التصدير.")
            } catch (t: Throwable) {
                VideoExportState.Failed(t.message ?: "فشل تصدير الفيديو.")
            }
            if (runCounter.get() == runId) {
                _state.value = outcome
                activeJob = null
            }
        }
    }

    fun cancelExport() {
        runCounter.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        if (_state.value is VideoExportState.Exporting) {
            _state.value = VideoExportState.Failed("تم إلغاء التصدير.")
        }
    }

    fun resetIfFinished() {
        if (_state.value !is VideoExportState.Exporting) {
            runCounter.incrementAndGet()
            _state.value = VideoExportState.Idle
            _activeProjectTitle.value = ""
        }
    }
}
