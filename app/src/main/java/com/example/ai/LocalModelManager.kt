package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.SoftReference
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

enum class LocalModelTaskType(val arabicLabel: String) {
    GENERAL_QA("محادثة وتلخيص"),
    CODING_ANALYSIS("برمجة وتشخيص"),
    MEDIA_MONTAGE("مونتاج وسيناريو")
}

data class LocalModelPack(
    val id: String,
    val nameAr: String,
    val version: String,
    val sizeBytes: Long,
    val minRamGb: Double,
    val taskTypes: Set<LocalModelTaskType>,
    val isBuiltIn: Boolean,
    val isInstalled: Boolean,
    val hasUpdate: Boolean,
    val capabilitiesAr: String,
    val limitationsAr: String,
    val sha256: String = ""
)

data class DeviceHardwareStatus(
    val totalRamGb: Double,
    val availableRamMb: Long,
    val cpuCores: Int,
    val freeStorageMb: Long,
    val recommendedProfileName: String
)

class LocalModelManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "local_models").apply { mkdirs() }
    private val stateFile = File(modelsDir, "installed_packs.json")

    // Lazy SoftReference cache so only actively requested packs sit in memory (never load all at once)
    private val loadedPackCache = mutableMapOf<String, SoftReference<JSONObject>>()

    private val _packs = MutableStateFlow<List<LocalModelPack>>(emptyList())
    val packs: StateFlow<List<LocalModelPack>> = _packs.asStateFlow()

    private val _activePackId = MutableStateFlow("sham-core-embedded")
    val activePackId: StateFlow<String> = _activePackId.asStateFlow()

    init {
        refreshCatalogSync()
    }

    fun inspectHardware(): DeviceHardwareStatus {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)
        val cpuCores = Runtime.getRuntime().availableProcessors()
        val freeStorageMb = runCatching {
            val stat = StatFs(modelsDir.absolutePath)
            val fromStat = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)
            if (fromStat > 0L) fromStat else modelsDir.usableSpace / (1024L * 1024L)
        }.getOrDefault(modelsDir.usableSpace / (1024L * 1024L))

        val profile = when {
            totalRamGb >= 6.0 && cpuCores >= 6 -> "Sham Local Pro (${"%.1f".format(totalRamGb)} GB RAM • $cpuCores أنوية)"
            totalRamGb >= 3.0 -> "Sham Local Balanced (${"%.1f".format(totalRamGb)} GB RAM • $cpuCores أنوية)"
            else -> "Sham Local Lite (موفّر للذاكرة • ${"%.1f".format(totalRamGb)} GB)"
        }
        return DeviceHardwareStatus(
            totalRamGb = totalRamGb,
            availableRamMb = availableRamMb,
            cpuCores = cpuCores,
            freeStorageMb = freeStorageMb,
            recommendedProfileName = profile
        )
    }

    private fun catalogDefinitions(): List<LocalModelPack> = listOf(
        LocalModelPack(
            id = "sham-core-embedded",
            nameAr = "Sham Core المدمج (أساسي)",
            version = "2.0.0",
            sizeBytes = 0L,
            minRamGb = 1.0,
            taskTypes = setOf(LocalModelTaskType.GENERAL_QA, LocalModelTaskType.CODING_ANALYSIS, LocalModelTaskType.MEDIA_MONTAGE),
            isBuiltIn = true,
            isInstalled = true,
            hasUpdate = false,
            capabilitiesAr = "حسابات رياضية، تحويل وحدات، بحث شامل في بيانات الهاتف والملاحظات والمشاريع دون إنترنت.",
            limitationsAr = "محرك لغوي حتمي خفيف؛ للمعرفة الموسوعية الواسعة أو توليد الصور يُستخدم الاتصال السحابي."
        ),
        LocalModelPack(
            id = "sham-arabic-pro-pack",
            nameAr = "حزمة شام العربية والتلخيص المحلي",
            version = "2.1.0",
            sizeBytes = 64 * 1024L,
            minRamGb = 1.5,
            taskTypes = setOf(LocalModelTaskType.GENERAL_QA),
            isBuiltIn = false,
            isInstalled = false,
            hasUpdate = false,
            capabilitiesAr = "تلخيص استخلاصي للنصوص العربية والإنجليزية، قوالب كتابة رسائل وتقارير، وتحويل وحدات ومصطلحات محلياً.",
            limitationsAr = "تلخيص يعتمد على استخلاص الجمل الأهم وتحليل التكرار؛ لا يولّد نصوصاً إبداعية حرة مثل النماذج السحابية الكبيرة."
        ),
        LocalModelPack(
            id = "sham-code-engine-pack",
            nameAr = "حزمة المبرمج المحلي وفحص الأكواد",
            version = "2.1.0",
            sizeBytes = 58 * 1024L,
            minRamGb = 2.0,
            taskTypes = setOf(LocalModelTaskType.CODING_ANALYSIS),
            isBuiltIn = false,
            isInstalled = false,
            hasUpdate = false,
            capabilitiesAr = "تحليل أخطاء HTML/CSS/JS/Kotlin/Python/JSON، فحص الأقواس والوسوم غير المغلقة، وتوليد قوالب مشاريع جاهزة دون إنترنت.",
            limitationsAr = "فحص بنية وقواعد اللغات وتصحيح الأنماط الشائعة محلياً؛ ترجمة Android APK الكاملة تتطلب بيئة بناء خارجية."
        ),
        LocalModelPack(
            id = "sham-media-studio-pack",
            nameAr = "حزمة المونتاج والسيناريو المحلي",
            version = "2.0.0",
            sizeBytes = 46 * 1024L,
            minRamGb = 2.0,
            taskTypes = setOf(LocalModelTaskType.MEDIA_MONTAGE),
            isBuiltIn = false,
            isInstalled = false,
            hasUpdate = false,
            capabilitiesAr = "تنفيذ أوامر المونتاج العربية محلياً (إضافة نصوص، فلاتر ألوان، انتقالات، قص، مؤثرات صوتية) وتنسيق السيناريو.",
            limitationsAr = "تعمل على مشاريع المونتاج المحلي والمؤثرات المدمجة؛ توليد صور جديدة من النص يتطلب اتصالاً سحابياً."
        )
    )

    private fun loadStateMap(syncActiveState: Boolean = true): MutableMap<String, Pair<String, String>> {
        if (!stateFile.exists()) return mutableMapOf()
        return runCatching {
            val obj = JSONObject(stateFile.readText(StandardCharsets.UTF_8))
            if (syncActiveState) {
                _activePackId.value = obj.optString("activePackId", "sham-core-embedded")
            }
            val installedObj = obj.optJSONObject("installed") ?: JSONObject()
            val map = mutableMapOf<String, Pair<String, String>>()
            installedObj.keys().forEach { k ->
                val item = installedObj.getJSONObject(k)
                val f = File(modelsDir, "$k.json")
                if (f.exists()) {
                    map[k] = item.optString("version", "1.0.0") to item.optString("sha256", "")
                }
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun persistStateMap(installed: Map<String, Pair<String, String>>, activeId: String) {
        val root = JSONObject().apply {
            put("activePackId", activeId)
            put("installed", JSONObject().apply {
                installed.forEach { (id, verHash) ->
                    put(id, JSONObject().apply {
                        put("version", verHash.first)
                        put("sha256", verHash.second)
                    })
                }
            })
        }
        stateFile.writeText(root.toString(2), StandardCharsets.UTF_8)
    }

    fun refreshCatalogSync(): List<LocalModelPack> {
        val installed = loadStateMap()
        val list = catalogDefinitions().map { def ->
            if (def.isBuiltIn) {
                def.copy(isInstalled = true, hasUpdate = false)
            } else {
                val rec = installed[def.id]
                val file = File(modelsDir, "${def.id}.json")
                val exists = rec != null && file.exists()
                val updateAvail = exists && rec.first != def.version
                def.copy(
                    isInstalled = exists,
                    hasUpdate = updateAvail,
                    sizeBytes = if (exists) file.length() else def.sizeBytes,
                    sha256 = rec?.second.orEmpty()
                )
            }
        }
        _packs.value = list
        return list
    }

    suspend fun installOrUpdatePack(packId: String): Result<LocalModelPack> = withContext(Dispatchers.IO) {
        runCatching {
            val def = catalogDefinitions().firstOrNull { it.id == packId }
                ?: error("الحزمة غير موجودة")
            if (def.isBuiltIn) return@runCatching def

            val hw = inspectHardware()
            require(hw.freeStorageMb >= 2L) { "المساحة التخزينية المتاحة غير كافية لتثبيت الحزمة." }

            val payload = buildPackPayloadJson(def)
            val bytes = payload.toString(2).toByteArray(StandardCharsets.UTF_8)
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }

            val dest = File(modelsDir, "${def.id}.json")
            dest.writeBytes(bytes)

            val map = loadStateMap(syncActiveState = false)
            map[def.id] = def.version to digest
            persistStateMap(map, _activePackId.value)
            loadedPackCache.remove(def.id)
            refreshCatalogSync().first { it.id == def.id }
        }
    }

    suspend fun deletePack(packId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val def = catalogDefinitions().firstOrNull { it.id == packId } ?: return@runCatching
            require(!def.isBuiltIn) { "الحزمة الأساسية المدمجة لا يمكن حذفها." }
            File(modelsDir, "$packId.json").delete()
            loadedPackCache.remove(packId)
            val map = loadStateMap(syncActiveState = false)
            map.remove(packId)
            val nextActive = if (_activePackId.value == packId) "sham-core-embedded" else _activePackId.value
            _activePackId.value = nextActive
            persistStateMap(map, nextActive)
            refreshCatalogSync()
        }
    }

    suspend fun selectActivePack(packId: String) = withContext(Dispatchers.IO) {
        val list = refreshCatalogSync()
        if (list.any { it.id == packId && it.isInstalled }) {
            val map = loadStateMap(syncActiveState = false)
            _activePackId.value = packId
            persistStateMap(map, packId)
        }
    }

    /**
     * Picks the best installed pack for the requested task while respecting device RAM limits.
     */
    fun choosePackForTask(task: LocalModelTaskType): LocalModelPack {
        val hw = inspectHardware()
        val current = refreshCatalogSync()
        val preferred = current.firstOrNull {
            it.isInstalled && task in it.taskTypes && hw.totalRamGb >= it.minRamGb && !it.isBuiltIn
        }
        return preferred ?: current.first { it.isBuiltIn }
    }

    /**
     * Lazy-loads ONLY the requested pack's JSON knowledge index into a SoftReference.
     */
    suspend fun loadPackPayloadLazy(packId: String): JSONObject? = withContext(Dispatchers.IO) {
        loadedPackCache[packId]?.get()?.let { return@withContext it }
        val f = File(modelsDir, "$packId.json")
        if (!f.exists()) return@withContext null
        runCatching {
            val parsed = JSONObject(f.readText(StandardCharsets.UTF_8))
            // Keep max 2 packs in soft cache to minimize RAM footprint
            if (loadedPackCache.size >= 2) {
                val oldestKey = loadedPackCache.keys.firstOrNull { it != packId }
                if (oldestKey != null) loadedPackCache.remove(oldestKey)
            }
            loadedPackCache[packId] = SoftReference(parsed)
            parsed
        }.getOrNull()
    }

    fun getInstalledStorageBytes(): Long =
        modelsDir.listFiles()?.filter { it.extension == "json" && it.name != "installed_packs.json" }
            ?.sumOf { it.length() } ?: 0L

    private fun buildPackPayloadJson(def: LocalModelPack): JSONObject {
        val obj = JSONObject().apply {
            put("id", def.id)
            put("version", def.version)
            put("createdAt", System.currentTimeMillis())
        }
        when (def.id) {
            "sham-arabic-pro-pack" -> {
                obj.put(
                    "stopWords",
                    JSONArray(
                        listOf(
                            "في", "من", "على", "إلى", "عن", "مع", "هذا", "هذه", "التي", "الذي",
                            "أن", "إن", "كان", "كانت", "هو", "هي", "ما", "لا", "لم", "لن",
                            "the", "and", "is", "are", "of", "to", "in", "for", "with", "that", "this"
                        )
                    )
                )
                obj.put(
                    "writingTemplates",
                    JSONObject().apply {
                        put("email", "تحية طيبة وبعد،\nأرجو التكرم بالاطلاع على الموضوع التالي: [الموضوع].\nمع فائق الاحترام والتقدير.")
                        put("summary_header", "الخلاصة التنفيذية للنص:")
                    }
                )
            }
            "sham-code-engine-pack" -> {
                obj.put(
                    "rules",
                    JSONArray(
                        listOf(
                            "HTML: تحقق من وسم <meta name=\"viewport\"> وتكافؤ الوسوم",
                            "CSS: تحقق من إغلاق الأقواس المتعرجة والفواصل المنقوطة",
                            "JS: تحقق من let/const، الأقواس، وتفادي eval غير الآمن",
                            "Kotlin: تحقق من الدوال المعلقة وCompose Modifiers"
                        )
                    )
                )
            }
            "sham-media-studio-pack" -> {
                obj.put(
                    "montageTips",
                    JSONArray(
                        listOf(
                            "للريلز السريع: مدة كل مشهد 1.6-2.0 ثانية مع انتقال Zoom أو Glitch Cut",
                            "للمحتوى السينمائي: نسبة 16:9 مع أشرطة 2.39:1 وفلتر ذهب دمشقي",
                            "للنصوص العربية: خط الثلث أو القاهرة بحركة دخول RTL وتباين خلفية داكنة"
                        )
                    )
                )
            }
        }
        return obj
    }
}
