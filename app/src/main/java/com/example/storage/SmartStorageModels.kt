package com.example.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StorageModuleStatus(val key: String, val labelAr: String) {
    NOT_DOWNLOADED("not_downloaded", "غير محمّل"),
    DOWNLOADING("downloading", "جارٍ التحميل"),
    PAUSED("paused", "متوقف مؤقتاً"),
    COMPRESSED("compressed", "مضغوط (محفوظ)"),
    INSTALLED("installed", "مثبّت وجاهز"),
    UPDATE_AVAILABLE("update_available", "تحديث متاح"),
    ERROR("error", "تعذّر التحميل");

    companion object {
        fun fromKey(key: String): StorageModuleStatus =
            entries.firstOrNull { it.key == key } ?: NOT_DOWNLOADED
    }
}

enum class StorageModuleCategory(val key: String, val labelAr: String) {
    EFFECTS_PACK("effects_pack", "حزم المؤثرات"),
    AUDIO_PACK("audio_pack", "الصوت والمؤثرات الصوتية"),
    TEMPLATES("templates", "القوالب"),
    CODING_TEMPLATES("coding_templates", "قوالب البرمجة"),
    LOCAL_AI("local_ai", "الذكاء المحلي"),
    MAPS_CACHE("maps_cache", "الخرائط"),
    CUSTOM("custom", "مخصص");

    companion object {
        fun fromKey(key: String): StorageModuleCategory =
            entries.firstOrNull { it.key == key } ?: CUSTOM
    }
}

@Entity(tableName = "smart_storage_modules")
data class SmartStorageModuleEntity(
    @PrimaryKey val id: String,
    val titleAr: String,
    val descriptionAr: String,
    val categoryKey: String,
    val version: Int,
    val latestVersion: Int,
    val statusKey: String,
    val compressedBytes: Long,
    val unpackedBytes: Long,
    val estimatedCompressedBytes: Long,
    val estimatedUnpackedBytes: Long,
    val downloadedBytes: Long,
    val expectedSha256: String,
    val actualSha256: String,
    val downloadUrl: String,
    val linkedRoute: String,
    val lastError: String,
    val updatedAtMs: Long
) {
    val status: StorageModuleStatus get() = StorageModuleStatus.fromKey(statusKey)
    val category: StorageModuleCategory get() = StorageModuleCategory.fromKey(categoryKey)
}

@Entity(tableName = "smart_storage_blobs")
data class BlobRefEntity(
    @PrimaryKey val sha256: String,
    val filePath: String,
    val sizeBytes: Long,
    val refCount: Int,
    val updatedAtMs: Long
)

data class DeviceStorageSnapshot(
    val totalDeviceBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L,
    val baseApkBytes: Long = 0L,
    val compressedModulesBytes: Long = 0L,
    val installedModulesBytes: Long = 0L,
    val sharedBlobsBytes: Long = 0L,
    val dedupSavedBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val mapsCacheBytes: Long = 0L,
    val budgetLimitBytes: Long = DEFAULT_BUDGET_BYTES,
    val measuredAtMs: Long = 0L
) {
    val totalManagedAppBytes: Long
        get() = baseApkBytes + compressedModulesBytes + installedModulesBytes + sharedBlobsBytes + tempCacheBytes

    val budgetUsageFraction: Float
        get() = if (budgetLimitBytes <= 0L) 0f else (totalManagedAppBytes.toFloat() / budgetLimitBytes.toFloat()).coerceIn(0f, 1.5f)

    val isWithinBudget: Boolean
        get() = totalManagedAppBytes <= budgetLimitBytes

    companion object {
        const val DEFAULT_BUDGET_BYTES: Long = 800L * 1024L * 1024L
    }
}

data class ModuleProgressEvent(
    val moduleId: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val fraction: Float
)

fun formatStorageBytesAr(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        safe >= gb -> String.format("%.2f ج.ب", safe / gb)
        safe >= mb -> String.format("%.2f م.ب", safe / mb)
        safe >= kb -> String.format("%.1f ك.ب", safe / kb)
        else -> "$safe بايت"
    }
}
