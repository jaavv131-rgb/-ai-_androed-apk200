package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.storage.DeviceStorageSnapshot
import com.example.storage.ModuleProgressEvent
import com.example.storage.SmartStorageEngine
import com.example.storage.SmartStorageModuleEntity
import com.example.storage.StorageModuleStatus
import com.example.storage.formatStorageBytesAr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SmartStorageFilter(val labelAr: String) {
    ALL("الكل"),
    INSTALLED("مثبّت"),
    COMPRESSED("مضغوط"),
    AVAILABLE("غير محمّل")
}

class SmartStorageViewModel(
    private val engine: SmartStorageEngine
) : ViewModel() {

    val modules: StateFlow<List<SmartStorageModuleEntity>> = engine.observeModules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val snapshot: StateFlow<DeviceStorageSnapshot> = engine.snapshot
    val progress: StateFlow<Map<String, ModuleProgressEvent>> = engine.progress

    private val _selectedFilter = MutableStateFlow(SmartStorageFilter.ALL)
    val selectedFilter: StateFlow<SmartStorageFilter> = _selectedFilter.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { engine.initialize() }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذّر تهيئة التخزين الذكي" }
        }
    }

    fun selectFilter(filter: SmartStorageFilter) {
        _selectedFilter.value = filter
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { engine.initialize() }
        }
    }

    fun downloadOrInstall(moduleId: String, unpackImmediately: Boolean = true) {
        viewModelScope.launch {
            engine.downloadOrBuildModule(moduleId, unpackImmediately)
                .onSuccess { mod ->
                    _statusBanner.value = if (mod.status == StorageModuleStatus.INSTALLED) {
                        "تم تجهيز وتثبيت «${mod.titleAr}» بنجاح."
                    } else {
                        "تم حفظ «${mod.titleAr}» مضغوطاً لتوفير المساحة."
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "تعذّر تحميل الحزمة."
                }
        }
    }

    fun pauseDownload(moduleId: String) {
        engine.pauseModuleDownload(moduleId)
        _statusBanner.value = "تم إيقاف التحميل مؤقتاً."
    }

    fun unpack(moduleId: String) {
        viewModelScope.launch {
            engine.unpackModule(moduleId)
                .onSuccess { _statusBanner.value = "تم فك ضغط «${it.titleAr}» وأصبحت جاهزة." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذّر فك الضغط." }
        }
    }

    fun recompress(moduleId: String) {
        viewModelScope.launch {
            engine.recompressModule(moduleId)
                .onSuccess { _statusBanner.value = "تمت إعادة ضغط «${it.titleAr}» وتوفير المساحة دون حذف ملفاتك." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذّرت إعادة الضغط." }
        }
    }

    fun deleteModule(moduleId: String) {
        viewModelScope.launch {
            engine.deleteModule(moduleId)
                .onSuccess { _statusBanner.value = "تم حذف الحزمة «${it.titleAr}». مشاريعك وملفاتك محفوظة بالكامل." }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "تعذّر حذف الحزمة." }
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val reclaimed = engine.clearTempFilesSafely()
            _statusBanner.value = if (reclaimed > 0L) {
                "تم تنظيف ${formatStorageBytesAr(reclaimed)} من الملفات المؤقتة بأمان."
            } else {
                "لا توجد ملفات مؤقتة لتنظيفها حالياً."
            }
        }
    }
}
