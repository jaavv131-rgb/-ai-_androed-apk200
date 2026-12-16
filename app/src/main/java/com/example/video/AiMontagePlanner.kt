package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.ai.ShamAiRepository
import com.example.ai.ShamModelTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class AiMontageMediaInput(
    val sourceUri: Uri,
    val isVideo: Boolean
)

data class AiMontageResult(
    val project: VideoProject,
    val usedCloudAi: Boolean,
    val summaryMessage: String
)

data class MontageChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String
)

enum class MontageStylePreset(val key: String, val arabicLabel: String, val clipDurationMs: Long, val defaultLut: String) {
    CINEMATIC("cinematic", "سينمائي هادئ", 3600L, "lut_damascus_gold"),
    FAST_REELS("fast_reels", "ريلز سريع وحماسي", 1900L, "lut_cyber_emerald"),
    VINTAGE_MEMORY("vintage", "ذكريات كلاسيكية", 3200L, "lut_teal_orange"),
    DOCUMENTARY("documentary", "وثائقي احترافي", 4000L, "lut_noir_bw")
}

class AiMontagePlanner(
    private val context: Context,
    private val videoRepo: VideoStudioRepository,
    private val effectsRepo: EffectsLibraryRepository,
    private val aiRepository: ShamAiRepository
) {
    private val appContext = context.applicationContext

    suspend fun buildMontageProject(
        inputs: List<AiMontageMediaInput>,
        prompt: String,
        style: MontageStylePreset,
        aspectRatio: VideoAspectRatio,
        currentTitle: String
    ): Result<AiMontageResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(inputs.isNotEmpty()) { "يرجى اختيار صورة أو مقطع فيديو واحد على الأقل." }

            val copiedClips = mutableListOf<Triple<File, Long, Boolean>>()
            val sampleBitmaps = mutableListOf<Bitmap>()

            inputs.forEachIndexed { idx, input ->
                val fallbackExt = if (input.isVideo) "mp4" else "jpg"
                val (localFile, durationMs) = videoRepo.copyMediaUriLocally(input.sourceUri, fallbackExt).getOrThrow()
                copiedClips.add(Triple(localFile, durationMs, input.isVideo))
                if (sampleBitmaps.size < 4) {
                    extractSampleThumb(localFile, input.isVideo)?.let { sampleBitmaps.add(it) }
                }
            }

            val aiInstruction = """
                أنت مخرج مونتاج محترف في تطبيق Sham AI.
                سيُبنى مشروع فيديو بالنمط: ${style.arabicLabel}
                طلب المستخدم: ${prompt.ifBlank { "مونتاج عربي أنيق متناسق" }}
                عدد الوسائط المرفقة: ${copiedClips.size} (الترتيب من 0 إلى ${copiedClips.lastIndex})
                أرجع خطة JSON فقط دون نص إضافي:
                {
                  "projectTitle": "عنوان عربي أنيق",
                  "notes": "ملخص فني للمونتاج",
                  "lutKey": "lut_teal_orange | lut_damascus_gold | lut_noir_bw | lut_cyber_emerald",
                  "effectId": "pt_golden_sparks | pt_bokeh_lights | ll_sunset_flare | vfx_emerald_pulse | fr_cinema_bars",
                  "sfxId": "sfx_whoosh | sfx_boom | sfx_chime",
                  "clips": [
                    { "index": 0, "durationMs": 3000, "transition": "crossfade | zoom_in | slide_left | flash_white | glitch_cut", "captionAr": "ترجمة أو تعليق عربي قصير للمقطع" }
                  ]
                }
            """.trimIndent()

            val aiRaw = aiRepository.generateSingleShot(
                tier = ShamModelTier.SHAM_PRO,
                prompt = aiInstruction,
                bitmaps = sampleBitmaps,
                allowOfflineFallback = false
            ).getOrNull()
            val parsedJson = aiRaw?.let(::extractJson)
            val hasCloudPlan = parsedJson != null && (parsedJson.optJSONArray("clips")?.length() ?: 0) > 0

            val builtResult = if (hasCloudPlan) {
                assembleFromAiJson(parsedJson, copiedClips, style, aspectRatio, currentTitle)
            } else {
                assembleDeterministicFallback(copiedClips, prompt, style, aspectRatio, currentTitle)
            }

            // Ensure selected SFX audio asset is cached offline
            builtResult.project.audioClips.forEach { audio ->
                val preset = effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == audio.sfxWaveStyle }
                if (preset != null) {
                    runCatching { effectsRepo.getOrCreateAudioSfxFile(preset) }
                }
            }

            val savedProject = videoRepo.saveProject(builtResult.project)
            builtResult.copy(project = savedProject)
        }
    }

    /**
     * Executes conversational Arabic/English editing commands on an existing [VideoProject].
     * Handles common edits deterministically offline; falls back to Gemini JSON action extraction
     * when online and no deterministic rule matched, returning an honest summary either way.
     */
    suspend fun applyConversationalCommand(
        project: VideoProject,
        command: String,
        playheadMs: Long = 0L
    ): AiMontageResult = withContext(Dispatchers.IO) {
        val clean = command.trim()
        if (clean.isEmpty()) {
            return@withContext AiMontageResult(project, false, "اكتب أمر تعديل مثل: «خليه ريلز 9:16» أو «بدي نص: مرحباً» أو «ضبطلي الألوان».")
        }
        val lower = normalizeArabic(clean.lowercase())
        var updated = project
        val changes = mutableListOf<String>()
        val totalDur = project.totalDurationMs().coerceAtLeast(3000L)

        // 0. Effect suggestions (Syrian / Arabic / English)
        if (containsAny(lower, "اقترحلي", "اقترح تاثيرات", "اقترحلي تاثيرات", "شو بيناسب", "شو حطلو", "شو بركب", "شو بتقترح", "suggest effect", "recommend")) {
            val suggestions = suggestEffectsForProject(updated, effectsRepo.getAllPresets(), onlyOfficial = false).take(4)
            if (suggestions.isNotEmpty()) {
                val lines = suggestions.joinToString("\n") { "• ${it.preset.titleAr}: ${it.reasonAr}" }
                return@withContext AiMontageResult(
                    project = updated,
                    usedCloudAi = false,
                    summaryMessage = "أقترح لمشروعك الحالي (${updated.aspectRatio.label} • ${updated.clips.size} مقاطع):\n$lines\nيمكنك تطبيق أي منها بنقرة واحدة من بطاقة الاقتراحات أو كتابة اسمه."
                )
            }
        }

        // 1. Clear / hide / show / remove last effect
        when {
            containsAny(lower, "مسح التاثيرات", "حذف التاثيرات", "ازاله التاثيرات", "ازالة التاثيرات", "ازل التاثيرات", "امسح التاثيرات", "شيل التاثيرات", "شيل المؤثرات", "امسح المؤثرات", "مسح المؤثرات", "حذف المؤثرات", "clear effects", "remove effects") -> {
                updated = updated.copy(appliedEffects = emptyList())
                changes += "مسح جميع طبقات المؤثرات"
            }
            containsAny(lower, "حذف اخر تاثير", "امسح اخر تاثير", "شيل اخر تاثير", "حذف اخر مؤثر", "remove last effect") -> {
                if (updated.appliedEffects.isNotEmpty()) {
                    val dropped = updated.appliedEffects.last()
                    updated = updated.copy(appliedEffects = updated.appliedEffects.dropLast(1))
                    changes += "حذف آخر تأثير «${dropped.titleAr}»"
                }
            }
            containsAny(lower, "اخفاء المؤثرات", "اخفاء التاثيرات", "خبي التاثيرات", "hide effects") -> {
                updated = updated.copy(appliedEffects = updated.appliedEffects.map { it.copy(isVisible = false) })
                changes += "إخفاء المؤثرات مؤقتاً"
            }
            containsAny(lower, "اظهار المؤثرات", "اظهار التاثيرات", "فرجيني التاثيرات", "طلع التاثيرات", "show effects") -> {
                updated = updated.copy(appliedEffects = updated.appliedEffects.map { it.copy(isVisible = true) })
                changes += "إظهار جميع المؤثرات"
            }
        }

        // 2. Aspect ratio (including Syrian colloquial)
        val newRatio = when {
            containsAny(lower, "9:16", "9_16", "ريلز", "تيك توك", "عمودي", "طولي", "بالطول", "ستوري", "شورتس", "reels", "tiktok", "vertical", "portrait") -> VideoAspectRatio.PORTRAIT_9_16
            containsAny(lower, "16:9", "16_9", "يوتيوب", "افقي", "عرضي", "بالعرض", "youtube", "landscape", "widescreen") -> VideoAspectRatio.LANDSCAPE_16_9
            containsAny(lower, "1:1", "1_1", "مربع", "انستا", "square") -> VideoAspectRatio.SQUARE_1_1
            containsAny(lower, "4:5", "4_5") -> VideoAspectRatio.PORTRAIT_4_5
            containsAny(lower, "21:9", "2.35", "سينمائي عريض") -> VideoAspectRatio.CINEMA_21_9
            else -> null
        }
        if (newRatio != null) {
            updated = updated.copy(aspectRatio = newRatio)
            changes += "تغيير المقاس إلى ${newRatio.label}"
        }

        // 3. Speed (including Syrian colloquial)
        val speedMatch = Regex("""(\d+(?:\.\d+)?)\s*[x×]""").find(lower)
        val explicitSpeed = speedMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?: Regex("""(?:سرعه|السرعه|سرعة|السرعة|speed)\s*[:=]?\s*(\d+(?:\.\d+)?)""").find(lower)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val targetSpeed = when {
            explicitSpeed != null -> explicitSpeed.coerceIn(0.25f, 4.0f)
            containsAny(lower, "بطء", "بطئ", "ابطا", "بطيء", "بطئو", "ساوي بطيء", "اعملو بطيء", "خليه بطيء", "سلو مو", "slow") -> 0.5f
            containsAny(lower, "اسرع", "سرع", "سرعو", "خليه سريع", "faster", "speed up") -> 1.5f
            else -> null
        }
        if (targetSpeed != null && updated.clips.isNotEmpty()) {
            updated = updated.copy(clips = updated.clips.map { it.copy(speed = targetSpeed, speedCurvePreset = SpeedCurvePreset.NONE) })
            changes += "ضبط سرعة المقاطع إلى ${targetSpeed}x"
        }

        // 4. Add text / title / subtitle (including Syrian colloquial)
        if (containsAny(lower, "اضف نص", "اكتب", "اكتبلي", "بدي نص", "حطلي نص", "حط نص", "ضيف نص", "ضيفلي نص", "اضف عنوان", "حطلي عنوان", "ضيفلي عنوان", "عنوان:", "نص:", "ترجمه:", "add text", "add title")) {
            val extracted = extractCommandTextPayload(clean)
            if (extracted.isNotBlank()) {
                val anim = when {
                    containsAny(lower, "كاتبة", "typewriter") -> TextAnimationStyle.TYPEWRITER
                    containsAny(lower, "قفز", "bounce") -> TextAnimationStyle.BOUNCE_POP
                    containsAny(lower, "نيون", "neon") -> TextAnimationStyle.NEON_GLOW
                    containsAny(lower, "ذهبي", "gold") -> TextAnimationStyle.GOLD_METALLIC
                    else -> TextAnimationStyle.SLIDE_RTL
                }
                val item = TextOverlayItem(
                    text = extracted.take(80),
                    startMs = 0L,
                    endMs = totalDur.coerceIn(1500L, 4500L),
                    animation = anim
                )
                updated = updated.copy(textOverlays = updated.textOverlays + item)
                changes += "إضافة نص «${item.text}»"
            }
        }

        // 5. Color LUT / filter
        val lutPresetId = when {
            containsAny(lower, "ابيض واسود", "رمادي", "نوار", "noir", "black and white", "b&w") -> "lut_noir_bw"
            containsAny(lower, "فلتر ذهبي", "ذهب دمشقي", "دافئ", "دفي الالوان", "الوان دافئه", "دمشقي", "damascus", "warm filter", "gold filter") -> "lut_damascus_gold"
            containsAny(lower, "سايبر", "فلتر نيون", "فلتر زمردي", "cyber") -> "lut_cyber_emerald"
            containsAny(lower, "سينمائي", "فلتر سينما", "اعملو سينمائي", "ساويه سينمائي", "خليه سينمائي", "teal", "cinematic") -> "lut_cinematic_teal"
            else -> null
        }
        if (lutPresetId != null) {
            val preset = effectsRepo.findBuiltInById(lutPresetId)
            val lutKey = preset?.rendererKey ?: lutPresetId
            updated = updated.copy(
                clips = updated.clips.map { it.copy(colorGrading = it.colorGrading.copy(lutPresetKey = lutKey)) }
            )
            if (preset != null) {
                updated = appendEffectLayer(updated, preset, totalDur)
            }
            changes += "تطبيق فلتر ${preset?.titleAr ?: lutKey}"
        }

        // 6. Transitions
        val transitionMentioned = containsAny(lower, "انتقال", "انتقالات", "نقله", "نقلات", "transition")
        val targetTransition = when {
            containsAny(lower, "تلاشي", "دمج ناعم", "انتقال ناعم", "crossfade", "fade") -> VideoTransitionType.CROSSFADE
            containsAny(lower, "تقريب", "زوم داخلي", "zoom in", "zoom") -> VideoTransitionType.ZOOM_IN
            containsAny(lower, "تبعيد", "zoom out") -> VideoTransitionType.ZOOM_OUT
            containsAny(lower, "انزلاق يمين", "slide right") -> VideoTransitionType.SLIDE_RIGHT
            containsAny(lower, "انزلاق", "slide") -> VideoTransitionType.SLIDE_LEFT
            containsAny(lower, "دوران", "spin") -> VideoTransitionType.SPIN_360
            containsAny(lower, "ومضه", "فلاش", "flash") -> VideoTransitionType.FLASH_WHITE
            containsAny(lower, "مسح افقي", "wipe") -> VideoTransitionType.WIPE_RIGHT
            transitionMentioned && containsAny(lower, "جليتش", "غليتش", "خلل", "glitch") -> VideoTransitionType.GLITCH_CUT
            transitionMentioned && containsAny(lower, "دخان", "smoke") -> VideoTransitionType.SMOKE_SWEEP
            transitionMentioned && containsAny(lower, "ضباب", "blur") -> VideoTransitionType.BLUR_DISSOLVE
            containsAny(lower, "انتقال حلو", "نقله حلوه", "انتقال سريع", "حطلي انتقال", "ضيف انتقال") -> VideoTransitionType.ZOOM_IN
            else -> null
        }
        if (targetTransition != null && updated.clips.isNotEmpty()) {
            updated = updated.copy(
                clips = updated.clips.mapIndexed { idx, c ->
                    if (idx > 0 || updated.clips.size == 1) c.copy(transitionIn = targetTransition) else c
                }
            )
            changes += "تطبيق انتقال «${targetTransition.arabicLabel}»"
        }

        // 7. Visual effect presets
        val matchedEffects = mutableListOf<EffectPreset>()
        fun pickById(id: String) { effectsRepo.findBuiltInById(id)?.let { matchedEffects += it } }
        fun pickByRenderer(key: String) {
            effectsRepo.builtInCatalog.firstOrNull { it.rendererKey == key }?.let { matchedEffects += it }
        }
        if (containsAny(lower, "شرار", "شراره", "spark")) pickById("pt_golden_sparks")
        if (containsAny(lower, "ثلج", "snow")) pickById("pt_snow_drift")
        if (containsAny(lower, "بوكيه", "bokeh")) pickById("pt_bokeh_lights")
        if (containsAny(lower, "جليتش", "غليتش", "خلل رقمي", "glitch") && !transitionMentioned) pickById("vfx_chromatic_glitch")
        if (containsAny(lower, "vhs", "شريط قديم", "كلاسيكي")) pickById("vfx_vhs_retro")
        if (containsAny(lower, "اشرطه سينما", "شريط سينما", "حواف سينما", "cinema bars", "letterbox")) pickById("fr_cinema_bars")
        if (containsAny(lower, "اطار زمردي", "اطار شام")) pickById("fr_emerald_glow")
        if (containsAny(lower, "غروب", "تسرب ضوء", "flare", "sunset")) pickById("ll_sunset_flare")
        if (containsAny(lower, "برق", "صاعق", "lightning")) pickByRenderer("fx_lightning_bolt")
        if (containsAny(lower, "دخان", "ضباب", "smoke") && !transitionMentioned) pickByRenderer("fx_smoke_mist")
        if (containsAny(lower, "مطر", "امطار", "rain") && !containsAny(lower, "صوت مطر", "صوت المطر")) pickByRenderer("fx_rain_drops")
        if (containsAny(lower, "كونفيتي", "احتفال", "confetti")) pickByRenderer("fx_confetti")
        if (containsAny(lower, "نجوم", "starfield", "stars")) pickByRenderer("fx_starfield")
        if (containsAny(lower, "نار", "لهب", "fire", "embers")) pickByRenderer("fx_fire_embers")
        if (containsAny(lower, "شعاع نيون", "تاثير نيون", "حطلي نيون", "ضيف نيون")) pickById("ll_neon_sweep")

        matchedEffects.distinctBy { it.id }.forEach { preset ->
            updated = appendEffectLayer(updated, preset, totalDur)
            changes += "إضافة تأثير «${preset.titleAr}»"
        }

        // 8. Audio SFX
        val sfxPreset = when {
            containsAny(lower, "هواء", "ووش", "whoosh") -> effectsRepo.findBuiltInById("sfx_whoosh")
            containsAny(lower, "ضربة", "بوم", "باس", "boom") -> effectsRepo.findBuiltInById("sfx_boom")
            containsAny(lower, "رنّة", "رنة", "جرس", "chime") -> effectsRepo.findBuiltInById("sfx_chime")
            containsAny(lower, "انفجار", "explosion") -> effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == SfxWaveStyle.EXPLOSION }
            containsAny(lower, "صوت مطر", "صوت المطر", "rain sfx") -> effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == SfxWaveStyle.RAIN }
            containsAny(lower, "ليزر", "laser") -> effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == SfxWaveStyle.LASER }
            containsAny(lower, "رعد", "thunder") -> effectsRepo.builtInCatalog.firstOrNull { it.sfxWaveStyle == SfxWaveStyle.THUNDER }
            else -> null
        }
        if (sfxPreset != null && sfxPreset.sfxWaveStyle != null) {
            val wavFile = runCatching { effectsRepo.getOrCreateAudioSfxFile(sfxPreset) }.getOrNull()
            updated = updated.copy(
                audioClips = updated.audioClips + AudioTrackClip(
                    title = sfxPreset.titleAr,
                    sourcePathOrUri = wavFile?.absolutePath.orEmpty(),
                    sfxWaveStyle = sfxPreset.sfxWaveStyle,
                    startMs = 0L,
                    durationMs = sfxPreset.defaultTweaks.durationMs.coerceIn(400L, 3000L)
                )
            )
            changes += "إضافة مؤثر صوتي «${sfxPreset.titleAr}»"
        }

        // 8b. Pro clip transforms, Syrian dialect & timeline actions
        if (updated.clips.isNotEmpty()) {
            if (containsAny(lower, "عكس", "اعكس", "بالعكس", "شغلو بالعكس", "رجعو لورا", "reverse")) {
                updated = updated.copy(clips = updated.clips.map { it.copy(reversed = !it.reversed) })
                changes += "عكس اتجاه تشغيل المقاطع"
            }
            if (containsAny(lower, "تدوير", "دور", "دورو", "لفو", "rotate") && !transitionMentioned && !containsAny(lower, "دوران")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(transform = c.transform.copy(rotationDeg = (c.transform.rotationDeg + 90f) % 360f))
                })
                changes += "تدوير المقاطع 90°"
            }
            if (containsAny(lower, "اقلب", "اقلبو", "مراه", "مرايا", "flip", "mirror")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(transform = c.transform.copy(flipHorizontal = !c.transform.flipHorizontal))
                })
                changes += "قلب أفقي للمقاطع"
            }
            if (containsAny(lower, "كروما", "شاشه خضراء", "chroma", "green screen")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(chromaKey = c.chromaKey.copy(enabled = true, keyColorHex = 0xFF00FF00L))
                })
                changes += "تفعيل Chroma Key للخلفية الخضراء"
            }
            val requestedMask = when {
                containsAny(lower, "قناع دائري", "قناع دائره", "circle mask") -> MaskShapeType.CIRCLE
                containsAny(lower, "قناع قلب", "heart mask") -> MaskShapeType.HEART
                containsAny(lower, "قناع نجمه", "star mask") -> MaskShapeType.STAR
                containsAny(lower, "قناع مستطيل", "rectangle mask") -> MaskShapeType.RECTANGLE
                containsAny(lower, "قناع معين", "diamond mask") -> MaskShapeType.DIAMOND
                containsAny(lower, "قناع انقسام", "split mask") -> MaskShapeType.SPLIT
                containsAny(lower, "قناع شريط", "filmstrip mask") -> MaskShapeType.FILMSTRIP
                else -> null
            }
            if (requestedMask != null && !transitionMentioned) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(mask = c.mask.copy(shape = requestedMask))
                })
                changes += "تطبيق قناع «${requestedMask.arabicLabel}»"
            }
            if (containsAny(lower, "ازاله الخلفيه", "عزل الخلفيه", "شيل الخلفيه", "امسح الخلفيه", "قص الخلفيه", "فرغ الخلفيه", "remove background", "cutout")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(cutout = c.cutout.copy(mode = CutoutMode.SMART_BORDER))
                })
                changes += "تفعيل العزل المحلي الذكي للخلفية"
            }
            if (containsAny(lower, "تثبيت", "ثبت", "ثبتلي", "ثبتو", "stabilize", "stabilization")) {
                updated = updated.copy(clips = updated.clips.map { it.copy(stabilizationStrength = 0.7f) })
                changes += "تفعيل تثبيت الفيديو (70%)"
            }
            if (containsAny(lower, "تجميل", "بشره", "البشره", "زبطلي الوش", "نعم البشره", "صفي البشره", "beauty", "retouch")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(beauty = BeautySettings(smoothness = 0.45f, brighten = 0.2f, warmGlow = 0.15f, rosy = 0.08f))
                })
                changes += "تفعيل تحسين البشرة والإضاءة"
            }
            val requestedCurve = when {
                containsAny(lower, "منحنى مونتاج", "منحني مونتاج", "speed montage") -> SpeedCurvePreset.MONTAGE
                containsAny(lower, "منحنى بطولي", "منحني بطولي", "hero curve") -> SpeedCurvePreset.HERO
                containsAny(lower, "منحنى رصاصه", "منحني رصاصه", "bullet curve") -> SpeedCurvePreset.BULLET
                containsAny(lower, "منحنى قفزه", "منحني قفزه", "jump cut") -> SpeedCurvePreset.JUMP_CUT
                containsAny(lower, "منحنى سرعه", "منحني سرعه", "speed curve", "speed ramp") -> SpeedCurvePreset.MONTAGE
                else -> null
            }
            if (requestedCurve != null) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(speedCurvePreset = requestedCurve, speedCurvePoints = requestedCurve.defaultPoints)
                })
                changes += "تطبيق منحنى سرعة «${requestedCurve.arabicLabel}»"
            }
            if (containsAny(lower, "حسن الالوان", "تحسين الالوان", "ضبطلي الالوان", "زبطلي الالوان", "زبط الالوان", "حسن الفيديو", "ضبط الفيديو", "auto enhance", "enhance color", "enhance video")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(colorGrading = c.colorGrading.copy(contrast = 1.18f, saturation = 1.16f, shadows = 0.10f, sharpen = 0.25f))
                })
                changes += "تحسين تلقائي للألوان والتباين"
            }
            if (containsAny(lower, "زيد السطوع", "فتحو", "فتح الفيديو", "نورو", "brighter", "increase brightness")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(colorGrading = c.colorGrading.copy(brightness = (c.colorGrading.brightness + 0.14f).coerceIn(-0.5f, 0.5f)))
                })
                changes += "زيادة سطوع الفيديو"
            } else if (containsAny(lower, "عتمو", "غمقو", "قلل السطوع", "darker", "decrease brightness")) {
                updated = updated.copy(clips = updated.clips.map { c ->
                    c.copy(colorGrading = c.colorGrading.copy(brightness = (c.colorGrading.brightness - 0.14f).coerceIn(-0.5f, 0.5f)))
                })
                changes += "تعتيم سطوع الفيديو"
            }
            if (containsAny(lower, "كتم الصوت", "اكتم", "اكتمو", "كتم الفيديو", "اسكت", "بلا صوت", "شيل الصوت", "طفي الصوت", "mute")) {
                updated = updated.copy(clips = updated.clips.map { it.copy(muted = true) })
                changes += "كتم صوت المقاطع الرئيسية"
            }
            // Split clip at playhead (or midpoint when near start)
            if (containsAny(lower, "قصو من هون", "قص من هون", "قص هون", "اقسمو", "اقسم المقطع", "قص المقطع", "split clip", "split here") && !containsAny(lower, "خلفيه")) {
                val splitRes = splitClipInProject(updated, playheadMs)
                if (splitRes != null) {
                    updated = splitRes
                    changes += "قص المقطع إلى جزأين على الخط الزمني"
                }
            }
        }

        // 8c. Enhance audio (Syrian / Arabic / English)
        if (containsAny(lower, "زبط الصوت", "زبطلي الصوت", "ضبط الصوت", "ضبطلي الصوت", "حسن الصوت", "نقي الصوت", "شيل الضوضاء", "شيل التشويش", "enhance audio", "denoise")) {
            if (updated.audioClips.isNotEmpty()) {
                updated = updated.copy(
                    audioClips = updated.audioClips.map { a ->
                        a.copy(noiseReduction = true, voiceEnhance = true, audioFilter = "studio")
                    }
                )
                changes += "تحسين الصوت وتقليل الضوضاء (${updated.audioClips.size} مسارات)"
            } else {
                changes += "لا يوجد مسار صوتي مضاف حالياً (أضف صوتاً من «+ إضافة صوت»)"
            }
        }

        // 8d. Add new scene / intro / outro
        if (containsAny(lower, "ضيف مشهد", "اضف مشهد", "مشهد جديد", "ضيف خاتمه", "اضف خاتمه", "ضيف مقدمه", "add scene", "add intro", "add outro")) {
            val isOutro = containsAny(lower, "خاتمه", "outro")
            val isIntro = containsAny(lower, "مقدمه", "intro")
            val sceneTitle = when {
                isIntro -> "مقدمة Sham AI"
                isOutro -> "خاتمة — شكراً للمشاهدة"
                else -> "مشهد ${updated.clips.size + 1}"
            }
            val newScene = VideoTrackClip(
                title = sceneTitle,
                sourceType = VideoClipSourceType.COLOR_CARD,
                trimStartMs = 0L,
                trimEndMs = 3000L,
                sourceDurationMs = 3000L,
                transitionIn = VideoTransitionType.CROSSFADE,
                accentColorHex = if (updated.clips.size % 2 == 0) 0xFF00E676L else 0xFF3B82F6L
            )
            updated = if (isIntro) updated.copy(clips = listOf(newScene) + updated.clips)
            else updated.copy(clips = updated.clips + newScene)
            changes += "إضافة «$sceneTitle» للخط الزمني"
        }

        if (changes.isNotEmpty()) {
            return@withContext AiMontageResult(
                project = updated.copy(updatedAt = System.currentTimeMillis()),
                usedCloudAi = false,
                summaryMessage = "تم التنفيذ: ${changes.joinToString(" • ")}."
            )
        }

        // 9. Online AI fallback with FULL project & timeline context (understands Arabic, Syrian dialect & English)
        val projectSummary = buildString {
            append("العنوان: ${updated.title} | المقاس: ${updated.aspectRatio.label} | المدة: ${updated.totalDurationMs()}ms | موضع المؤشر: ${playheadMs}ms\n")
            append("المقاطع (${updated.clips.size}): ${updated.clips.take(6).joinToString(", ") { "${it.title}(${it.effectiveDurationMs}ms, speed=${it.speed})" }}\n")
            append("المؤثرات المطبّقة (${updated.appliedEffects.size}): ${updated.appliedEffects.take(6).joinToString(", ") { it.titleAr }}\n")
            append("النصوص (${updated.textOverlays.size}) | الصوتيات (${updated.audioClips.size})")
        }
        val aiPrompt = """
            أنت مساعد مونتاج فيديو ذكي داخل Sham AI تفهم العربية الفصحى واللهجة السورية العامية والإنجليزية، وتعرف حالة المشروع الحالية.
            حالة المشروع:
            $projectSummary
            حوّل طلب المستخدم إلى كائن JSON واحد فقط بالحقول الاختيارية المناسبة (احذف غير المطلوب):
            {
              "aspectRatio": "16_9 | 9_16 | 1_1 | 4_5 | 21_9",
              "speed": 1.0,
              "addText": "نص عربي قصير",
              "lutId": "lut_cinematic_teal | lut_damascus_gold | lut_noir_bw | lut_cyber_emerald",
              "transition": "crossfade | zoom_in | zoom_out | slide_left | spin_360 | flash_white | glitch_cut | wipe_right",
              "effectId": "pt_golden_sparks | pt_snow_drift | pt_bokeh_lights | vfx_chromatic_glitch | vfx_vhs_retro | fr_cinema_bars | fr_emerald_glow | ll_sunset_flare | ll_neon_sweep",
              "sfxId": "sfx_whoosh | sfx_boom | sfx_chime | sfx_glitch_spark",
              "reverse": false,
              "enhanceColor": false,
              "enhanceAudio": false,
              "stabilize": false,
              "beauty": false,
              "mute": false,
              "splitAtPlayhead": false,
              "addSceneTitle": "",
              "replyAr": "ملخص ودي قصير بالعربية للتعديل المنفذ"
            }
            طلب المستخدم: $clean
        """.trimIndent()
        val aiRaw = runCatching {
            aiRepository.generateSingleShot(
                tier = ShamModelTier.SHAM_PRO,
                prompt = aiPrompt,
                allowOfflineFallback = false
            ).getOrNull()
        }.getOrNull()
        val obj = aiRaw?.let(::extractJson)
        if (obj != null) {
            obj.optString("aspectRatio").takeIf { it.isNotBlank() }?.let { key ->
                val r = VideoAspectRatio.fromKey(key)
                updated = updated.copy(aspectRatio = r)
                changes += "تغيير المقاس إلى ${r.label}"
            }
            if (obj.has("speed")) {
                val sp = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.25f, 4.0f)
                if (updated.clips.isNotEmpty() && sp != 1.0f) {
                    updated = updated.copy(clips = updated.clips.map { it.copy(speed = sp, speedCurvePreset = SpeedCurvePreset.NONE) })
                    changes += "السرعة ${sp}x"
                }
            }
            obj.optString("addText").trim().takeIf { it.isNotBlank() }?.let { txt ->
                updated = updated.copy(
                    textOverlays = updated.textOverlays + TextOverlayItem(
                        text = txt.take(80),
                        startMs = playheadMs.coerceAtLeast(0L),
                        endMs = playheadMs.coerceAtLeast(0L) + totalDur.coerceIn(1500L, 4500L),
                        animation = TextAnimationStyle.SLIDE_RTL
                    )
                )
                changes += "إضافة نص «${txt.take(30)}»"
            }
            obj.optString("lutId").takeIf { it.isNotBlank() }?.let { id ->
                effectsRepo.findBuiltInById(id)?.let { p ->
                    updated = updated.copy(clips = updated.clips.map { it.copy(colorGrading = it.colorGrading.copy(lutPresetKey = p.rendererKey)) })
                    updated = appendEffectLayer(updated, p, totalDur)
                    changes += "فلتر ${p.titleAr}"
                }
            }
            obj.optString("transition").takeIf { it.isNotBlank() }?.let { key ->
                val tr = VideoTransitionType.fromKey(key)
                if (tr != VideoTransitionType.NONE && updated.clips.isNotEmpty()) {
                    updated = updated.copy(clips = updated.clips.mapIndexed { idx, c -> if (idx > 0 || updated.clips.size == 1) c.copy(transitionIn = tr) else c })
                    changes += "انتقال ${tr.arabicLabel}"
                }
            }
            obj.optString("effectId").takeIf { it.isNotBlank() }?.let { id ->
                effectsRepo.findBuiltInById(id)?.let { p ->
                    updated = appendEffectLayer(updated, p, totalDur)
                    changes += "تأثير ${p.titleAr}"
                }
            }
            obj.optString("sfxId").takeIf { it.isNotBlank() }?.let { id ->
                effectsRepo.findBuiltInById(id)?.takeIf { it.sfxWaveStyle != null }?.let { p ->
                    val wav = runCatching { effectsRepo.getOrCreateAudioSfxFile(p) }.getOrNull()
                    updated = updated.copy(
                        audioClips = updated.audioClips + AudioTrackClip(
                            title = p.titleAr,
                            sourcePathOrUri = wav?.absolutePath.orEmpty(),
                            sfxWaveStyle = p.sfxWaveStyle!!,
                            startMs = playheadMs.coerceAtLeast(0L),
                            durationMs = p.defaultTweaks.durationMs.coerceIn(400L, 3000L)
                        )
                    )
                    changes += "صوت ${p.titleAr}"
                }
            }
            if (obj.optBoolean("reverse", false) && updated.clips.isNotEmpty()) {
                updated = updated.copy(clips = updated.clips.map { it.copy(reversed = !it.reversed) })
                changes += "عكس التشغيل"
            }
            if (obj.optBoolean("enhanceColor", false) && updated.clips.isNotEmpty()) {
                updated = updated.copy(clips = updated.clips.map { it.copy(colorGrading = it.colorGrading.copy(contrast = 1.18f, saturation = 1.15f, shadows = 0.1f, sharpen = 0.25f)) })
                changes += "تحسين الألوان"
            }
            if (obj.optBoolean("enhanceAudio", false) && updated.audioClips.isNotEmpty()) {
                updated = updated.copy(audioClips = updated.audioClips.map { it.copy(noiseReduction = true, voiceEnhance = true, audioFilter = "studio") })
                changes += "تحسين الصوت"
            }
            if (obj.optBoolean("stabilize", false) && updated.clips.isNotEmpty()) {
                updated = updated.copy(clips = updated.clips.map { it.copy(stabilizationStrength = 0.7f) })
                changes += "تثبيت الفيديو"
            }
            if (obj.optBoolean("beauty", false) && updated.clips.isNotEmpty()) {
                updated = updated.copy(clips = updated.clips.map { it.copy(beauty = BeautySettings(0.45f, 0.2f, 0.15f, 0.08f)) })
                changes += "تحسين البشرة"
            }
            if (obj.optBoolean("mute", false) && updated.clips.isNotEmpty()) {
                updated = updated.copy(clips = updated.clips.map { it.copy(muted = true) })
                changes += "كتم الصوت"
            }
            if (obj.optBoolean("splitAtPlayhead", false)) {
                splitClipInProject(updated, playheadMs)?.let { updated = it; changes += "قص المقطع" }
            }
            obj.optString("addSceneTitle").trim().takeIf { it.isNotBlank() }?.let { title ->
                updated = updated.copy(clips = updated.clips + VideoTrackClip(title = title.take(32), sourceType = VideoClipSourceType.COLOR_CARD, trimEndMs = 3000L, sourceDurationMs = 3000L, accentColorHex = 0xFF00E676L))
                changes += "إضافة مشهد «${title.take(24)}»"
            }
            if (changes.isNotEmpty()) {
                val reply = obj.optString("replyAr").ifBlank { "تم التنفيذ: ${changes.joinToString(" • ")}." }
                return@withContext AiMontageResult(updated.copy(updatedAt = System.currentTimeMillis()), true, reply)
            }
        }

        AiMontageResult(
            project = project,
            usedCloudAi = false,
            summaryMessage = "لم أتعرف على أمر تعديل محدد. جرّب: «أضف نص: عنوانك»، «مقاس 9:16»، «فلتر سينمائي»، «أضف شرار ذهبي»، «سرعة 1.5x»، «انتقال تقريب»، «أضف صوت هواء»، أو «إخفاء المؤثرات»."
        )
    }

    private fun appendEffectLayer(project: VideoProject, preset: EffectPreset, totalDur: Long): VideoProject {
        val layer = AppliedEffectLayer(
            presetId = preset.id,
            titleAr = preset.titleAr,
            category = preset.category,
            rendererKey = preset.rendererKey,
            startMs = 0L,
            endMs = totalDur.coerceAtLeast(1500L),
            tweaks = preset.defaultTweaks,
            customAssetPath = preset.customAssetPath
        )
        return project.copy(appliedEffects = project.appliedEffects + layer)
    }

    /**
     * Offline script-to-captions splitter producing evenly balanced, readable subtitle items.
     */
    fun buildAutoCaptionsFromScript(
        script: String,
        startMs: Long = 0L,
        totalDurationMs: Long = 6000L
    ): List<TextOverlayItem> {
        val cleaned = script.trim()
        if (cleaned.isEmpty()) return emptyList()
        val rawSegments = cleaned
            .split(Regex("[\\n.!؟?،,؛;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap { sentence ->
                val words = sentence.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.size <= 6) listOf(sentence)
                else words.chunked(5).map { it.joinToString(" ") }
            }
        if (rawSegments.isEmpty()) return emptyList()

        val safeSpan = totalDurationMs.coerceAtLeast(rawSegments.size * 900L)
        val totalChars = rawSegments.sumOf { it.length.coerceAtLeast(4) }.toDouble()
        var cursor = startMs.coerceAtLeast(0L)
        return rawSegments.map { seg ->
            val share = (seg.length.coerceAtLeast(4) / totalChars)
            val dur = (safeSpan * share).toLong().coerceIn(850L, 4200L)
            val item = TextOverlayItem(
                text = seg,
                startMs = cursor,
                endMs = cursor + dur,
                yNorm = 0.84f,
                fontSizeSp = 22f,
                animation = TextAnimationStyle.FADE_UP
            )
            cursor += dur
            item
        }
    }

    /**
     * Generates smooth motion-clip keyframes (Ken Burns & dynamic styles) to animate still images.
     */
    fun buildMotionKeyframes(style: String, durationMs: Long): List<VideoKeyframe> {
        val dur = durationMs.coerceAtLeast(800L)
        val mid = dur / 2L
        return when (style.lowercase()) {
            "zoom_out" -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.24f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.0f, easing = KeyframeEasing.EASE_IN_OUT)
            )
            "pan_left" -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.18f, offsetX = 0.08f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.18f, offsetX = -0.08f, easing = KeyframeEasing.EASE_IN_OUT)
            )
            "pan_right" -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.18f, offsetX = -0.08f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.18f, offsetX = 0.08f, easing = KeyframeEasing.EASE_IN_OUT)
            )
            "dramatic_spin" -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.12f, rotationDeg = -6f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = mid, scale = 1.22f, rotationDeg = 3f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.16f, rotationDeg = 0f, easing = KeyframeEasing.EASE_IN_OUT)
            )
            "pulse" -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.0f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = mid, scale = 1.14f, easing = KeyframeEasing.OVERSHOOT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.04f, easing = KeyframeEasing.EASE_IN_OUT)
            )
            else -> listOf(
                VideoKeyframe(timeOffsetMs = 0L, scale = 1.0f, easing = KeyframeEasing.EASE_IN_OUT),
                VideoKeyframe(timeOffsetMs = dur, scale = 1.20f, easing = KeyframeEasing.EASE_IN_OUT)
            )
        }
    }

    /**
     * Auto-enhances color grading via Gemini Vision when online (and requested), or using the
     * real offline histogram analyzer in VideoPixelProcessor.
     */
    suspend fun enhanceClipColorWithAi(
        frame: Bitmap,
        existing: ColorGradingSettings,
        useCloudAi: Boolean = true
    ): Pair<ColorGradingSettings, Boolean> = withContext(Dispatchers.IO) {
        if (useCloudAi) {
            val prompt = """
                Analyze this video frame's exposure, contrast, color balance, and saturation.
                Return ONLY a JSON object with subtle cinematic grading adjustments:
                {"brightness": 0.0, "contrast": 1.15, "saturation": 1.12, "warmth": 0.05, "exposure": 0.0, "shadows": 0.08, "highlights": -0.05, "sharpen": 0.2}
                Keep values natural: brightness -0.25..0.25, contrast 0.8..1.45, saturation 0.7..1.45, warmth -0.25..0.25, exposure -0.25..0.25, shadows -0.2..0.3, highlights -0.3..0.2, sharpen 0..0.5.
            """.trimIndent()
            val raw = runCatching {
                aiRepository.generateSingleShot(
                    tier = ShamModelTier.SHAM_PRO,
                    prompt = prompt,
                    bitmaps = listOf(frame),
                    allowOfflineFallback = false
                ).getOrNull()
            }.getOrNull()
            val obj = raw?.let(::extractJson)
            if (obj != null) {
                val aiGraded = existing.copy(
                    brightness = obj.optDouble("brightness", existing.brightness.toDouble()).toFloat().coerceIn(-0.25f, 0.25f),
                    contrast = obj.optDouble("contrast", 1.12).toFloat().coerceIn(0.8f, 1.45f),
                    saturation = obj.optDouble("saturation", 1.10).toFloat().coerceIn(0.7f, 1.45f),
                    warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
                    exposure = obj.optDouble("exposure", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
                    shadows = obj.optDouble("shadows", 0.06).toFloat().coerceIn(-0.2f, 0.3f),
                    highlights = obj.optDouble("highlights", -0.04).toFloat().coerceIn(-0.3f, 0.2f),
                    sharpen = obj.optDouble("sharpen", 0.2).toFloat().coerceIn(0f, 0.5f)
                )
                return@withContext aiGraded to true
            }
        }
        VideoPixelProcessor.analyzeAutoEnhance(frame, existing) to false
    }

    fun suggestEffectsForProject(
        project: VideoProject,
        allPresets: List<EffectPreset>,
        onlyOfficial: Boolean = false
    ): List<SuggestedEffectItem> {
        val pool = if (onlyOfficial) allPresets.filter { it.isOfficialImported } else allPresets
        if (pool.isEmpty()) return emptyList()
        val appliedIds = project.appliedEffects.map { it.presetId }.toSet()
        val out = mutableListOf<SuggestedEffectItem>()

        fun pickById(id: String, reasonAr: String, reasonEn: String) {
            if (id in appliedIds) return
            pool.firstOrNull { it.id == id }?.let { out += SuggestedEffectItem(it, reasonAr, reasonEn) }
        }

        // Prioritize user's imported official presets first when available
        pool.filter { it.isOfficialImported && it.id !in appliedIds }.take(2).forEach { p ->
            out += SuggestedEffectItem(p, "من حزمك الرسمية المستوردة", "From your imported official pack")
        }

        if (!onlyOfficial) {
            if (project.aspectRatio == VideoAspectRatio.PORTRAIT_9_16) {
                pickById("ll_neon_sweep", "مثالي لانتقالات الريلز السريعة", "Great for dynamic vertical Reels")
                pickById("pt_golden_sparks", "يضيف لمعاناً جذاباً للقطات الطولية", "Adds eye-catching motion to vertical clips")
                pickById("vfx_chromatic_glitch", "إيقاع رقمي عصري لمقاطع تيك توك", "Modern punchy glitch for short-form edits")
            } else {
                pickById("lut_cinematic_teal", "يمنح تبايناً سينمائياً متوازناً", "Balanced cinematic teal-and-orange grade")
                pickById("fr_cinema_bars", "إطار أفلام عريض للمشاهد الأفقية", "Widescreen 2.39:1 cinematic framing")
                pickById("ll_sunset_flare", "دفء ضوئي ناعم للمشاهد الخارجية", "Warm organic lens flare glow")
            }
            if (project.audioClips.isEmpty()) {
                pickById("sfx_whoosh", "أضف صوت انتقال سريع لرفع الاحترافية", "Add a crisp whoosh sound to your cut")
            }
            if (project.clips.size >= 2) {
                pickById("tr_flash_boom", "انتقال خاطف يربط بين مقاطعك", "Clean energetic transition between clips")
            }
            pickById("lut_damascus_gold", "طابع دمشقي ذهبي دافئ", "Warm golden Damascus grading")
        }
        return out.distinctBy { it.preset.id }.take(5)
    }

    private fun splitClipInProject(project: VideoProject, playheadMs: Long): VideoProject? {
        val ranges = project.clipTimeRanges()
        val match = ranges.firstOrNull { playheadMs in (it.second.first + 250L)..(it.second.last - 250L) }
            ?: ranges.firstOrNull { (it.first.trimEndMs - it.first.trimStartMs) >= 700L }
            ?: return null
        val (target, range) = match
        val rawSpan = (target.trimEndMs - target.trimStartMs).coerceAtLeast(600L)
        val local = if (playheadMs in (range.first + 250L)..(range.last - 250L)) {
            playheadMs - range.first
        } else {
            target.effectiveDurationMs / 2L
        }
        val mapped = SpeedCurveEvaluator.mapTimelineToSourceOffsetMs(local, rawSpan, target.speed, target.speedCurvePreset, target.speedCurvePoints)
        val splitPoint = (if (target.reversed) target.trimEndMs - mapped else target.trimStartMs + mapped)
            .coerceIn(target.trimStartMs + 250L, target.trimEndMs - 250L)
        val first = target.copy(trimEndMs = splitPoint, speedCurvePreset = SpeedCurvePreset.NONE, speedCurvePoints = emptyList())
        val second = target.copy(
            id = UUID.randomUUID().toString(),
            trimStartMs = splitPoint,
            transitionIn = VideoTransitionType.NONE,
            keyframes = emptyList(),
            speedCurvePreset = SpeedCurvePreset.NONE,
            speedCurvePoints = emptyList()
        )
        return project.copy(clips = project.clips.flatMap { if (it.id == target.id) listOf(first, second) else listOf(it) })
    }

    private fun normalizeArabic(input: String): String = input
        .replace(Regex("[\u064B-\u065F\u0670]"), "") // strip diacritics (shadda, fatha, etc.)
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(normalizeArabic(it.lowercase())) }

    private fun extractCommandTextPayload(command: String): String {
        Regex("""["«]([^"»]+)["»]""").find(command)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val colonIdx = command.indexOf(':')
        if (colonIdx >= 0 && colonIdx + 1 < command.length) {
            return command.substring(colonIdx + 1).trim()
        }
        val stripped = command.replace(
            Regex("""^(?:أضف|اضف|ضيف|ضيفلي|حط|حطلي|بدي|اكتب|اكتبلي|ضع|add)\s*(?:لي\s*)?(?:نص|عنوان|ترجمة|ترجمه|كلمة|جملة|كتابة|text|title)\s*(?:بعنوان|هو|باسم)?\s*""", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        return if (stripped.equals(command.trim(), ignoreCase = true)) "" else stripped
    }

    private fun assembleFromAiJson(
        json: JSONObject,
        copied: List<Triple<File, Long, Boolean>>,
        style: MontageStylePreset,
        aspectRatio: VideoAspectRatio,
        fallbackTitle: String
    ): AiMontageResult {
        val title = json.optString("projectTitle").ifBlank { fallbackTitle }
        val notes = json.optString("notes", "مونتاج تلقائي بواسطة Gemini AI")
        val lutKey = json.optString("lutKey", style.defaultLut)
        val effectId = json.optString("effectId", "fr_cinema_bars")
        val sfxId = json.optString("sfxId", "sfx_whoosh")
        val clipsArr = json.optJSONArray("clips") ?: JSONArray()

        val builtClips = mutableListOf<VideoTrackClip>()
        val builtTexts = mutableListOf<TextOverlayItem>()
        var cursorMs = 0L

        val usedIndices = mutableSetOf<Int>()
        for (i in 0 until clipsArr.length()) {
            val item = clipsArr.optJSONObject(i) ?: continue
            val idx = item.optInt("index", i).coerceIn(0, copied.lastIndex)
            usedIndices.add(idx)
            val (file, srcDur, isVid) = copied[idx]
            val targetDur = item.optLong("durationMs", style.clipDurationMs)
                .coerceIn(1200L, if (isVid) srcDur.coerceAtLeast(1500L) else 6000L)
            val trans = VideoTransitionType.fromKey(item.optString("transition"))
            builtClips.add(
                VideoTrackClip(
                    sourceUri = file.absolutePath,
                    title = "مشهد ${builtClips.size + 1}",
                    sourceType = if (isVid) VideoClipSourceType.VIDEO else VideoClipSourceType.IMAGE,
                    trimStartMs = 0L,
                    trimEndMs = targetDur,
                    sourceDurationMs = if (isVid) srcDur else targetDur,
                    transitionIn = if (builtClips.isEmpty()) VideoTransitionType.NONE else trans,
                    colorGrading = ColorGradingSettings(lutPresetKey = lutKey, vignette = 0.25f),
                    keyframes = listOf(
                        VideoKeyframe(timeOffsetMs = 0L, scale = 1.0f),
                        VideoKeyframe(timeOffsetMs = targetDur, scale = 1.08f)
                    )
                )
            )
            val cap = item.optString("captionAr").trim()
            if (cap.isNotBlank()) {
                builtTexts.add(
                    TextOverlayItem(
                        text = cap,
                        startMs = cursorMs + 200L,
                        endMs = cursorMs + targetDur - 150L,
                        animation = TextAnimationStyle.SLIDE_RTL
                    )
                )
            }
            cursorMs += targetDur
        }

        // Ensure any remaining user-selected media are also included
        copied.forEachIndexed { idx, (file, srcDur, isVid) ->
            if (idx !in usedIndices) {
                val targetDur = style.clipDurationMs.coerceAtMost(if (isVid) srcDur.coerceAtLeast(1500L) else 5000L)
                builtClips.add(
                    VideoTrackClip(
                        sourceUri = file.absolutePath,
                        title = "مشهد ${builtClips.size + 1}",
                        sourceType = if (isVid) VideoClipSourceType.VIDEO else VideoClipSourceType.IMAGE,
                        trimStartMs = 0L,
                        trimEndMs = targetDur,
                        sourceDurationMs = if (isVid) srcDur else targetDur,
                        transitionIn = if (builtClips.isEmpty()) VideoTransitionType.NONE else VideoTransitionType.CROSSFADE,
                        colorGrading = ColorGradingSettings(lutPresetKey = lutKey, vignette = 0.2f)
                    )
                )
                cursorMs += targetDur
            }
        }

        val fxPreset = effectsRepo.findBuiltInById(effectId)
        val fxLayers = if (fxPreset != null) {
            listOf(
                AppliedEffectLayer(
                    presetId = fxPreset.id,
                    titleAr = fxPreset.titleAr,
                    category = fxPreset.category,
                    rendererKey = fxPreset.rendererKey,
                    startMs = 0L,
                    endMs = cursorMs.coerceAtLeast(2000L),
                    tweaks = fxPreset.defaultTweaks
                )
            )
        } else emptyList()

        val sfxPreset = effectsRepo.findBuiltInById(sfxId)
        val audioClips = if (sfxPreset != null && sfxPreset.sfxWaveStyle != null) {
            listOf(
                AudioTrackClip(
                    title = sfxPreset.titleAr,
                    sfxWaveStyle = sfxPreset.sfxWaveStyle,
                    startMs = 0L,
                    durationMs = sfxPreset.defaultTweaks.durationMs
                )
            )
        } else emptyList()

        val proj = VideoProject(
            title = title,
            aspectRatio = aspectRatio,
            clips = builtClips,
            textOverlays = builtTexts,
            audioClips = audioClips,
            appliedEffects = fxLayers,
            aiMontageNotes = notes
        )
        return AiMontageResult(
            project = proj,
            usedCloudAi = true,
            summaryMessage = "تم إنشاء مونتاج ذكي عبر Gemini Vision (${builtClips.size} مقاطع) مع حرية التعديل الكامل."
        )
    }

    private fun assembleDeterministicFallback(
        copied: List<Triple<File, Long, Boolean>>,
        prompt: String,
        style: MontageStylePreset,
        aspectRatio: VideoAspectRatio,
        currentTitle: String
    ): AiMontageResult {
        val transitions = listOf(
            VideoTransitionType.CROSSFADE,
            VideoTransitionType.ZOOM_IN,
            VideoTransitionType.SLIDE_LEFT,
            VideoTransitionType.FLASH_WHITE
        )
        val builtClips = mutableListOf<VideoTrackClip>()
        val builtTexts = mutableListOf<TextOverlayItem>()
        var cursorMs = 0L

        copied.forEachIndexed { idx, (file, srcDur, isVid) ->
            val targetDur = if (isVid) srcDur.coerceIn(1500L, style.clipDurationMs) else style.clipDurationMs
            builtClips.add(
                VideoTrackClip(
                    sourceUri = file.absolutePath,
                    title = "مشهد ${idx + 1}",
                    sourceType = if (isVid) VideoClipSourceType.VIDEO else VideoClipSourceType.IMAGE,
                    trimStartMs = 0L,
                    trimEndMs = targetDur,
                    sourceDurationMs = if (isVid) srcDur else targetDur,
                    transitionIn = if (idx == 0) VideoTransitionType.NONE else transitions[idx % transitions.size],
                    colorGrading = ColorGradingSettings(lutPresetKey = style.defaultLut, vignette = 0.22f),
                    keyframes = listOf(
                        VideoKeyframe(timeOffsetMs = 0L, scale = 1.0f),
                        VideoKeyframe(timeOffsetMs = targetDur, scale = 1.07f)
                    )
                )
            )
            if (idx == 0 && prompt.isNotBlank()) {
                builtTexts.add(
                    TextOverlayItem(
                        text = prompt.take(36),
                        startMs = 200L,
                        endMs = (targetDur - 150L).coerceAtLeast(800L),
                        animation = TextAnimationStyle.FADE_UP
                    )
                )
            }
            cursorMs += targetDur
        }

        val fxPreset = effectsRepo.findBuiltInById("fr_emerald_glow")
            ?: effectsRepo.builtInCatalog.firstOrNull { it.category == EffectCategory.FRAME_OVERLAY }
            ?: effectsRepo.builtInCatalog.firstOrNull()
        val fallbackLayers = if (fxPreset != null) {
            listOf(
                AppliedEffectLayer(
                    presetId = fxPreset.id,
                    titleAr = fxPreset.titleAr,
                    category = fxPreset.category,
                    rendererKey = fxPreset.rendererKey,
                    startMs = 0L,
                    endMs = cursorMs.coerceAtLeast(1500L),
                    tweaks = fxPreset.defaultTweaks
                )
            )
        } else emptyList()
        val proj = VideoProject(
            title = if (prompt.isNotBlank()) prompt.take(28) else currentTitle,
            aspectRatio = aspectRatio,
            clips = builtClips,
            textOverlays = builtTexts,
            audioClips = listOf(
                AudioTrackClip(title = "رنّة زمردية ناعمة", sfxWaveStyle = SfxWaveStyle.EMERALD_CHIME, startMs = 0L, durationMs = 1000L)
            ),
            appliedEffects = fallbackLayers,
            aiMontageNotes = "مونتاج محلي تلقائي (${style.arabicLabel}) — جميع المقاطع قابلة للتعديل يدوياً."
        )
        return AiMontageResult(
            project = proj,
            usedCloudAi = false,
            summaryMessage = "تم ترتيب ${builtClips.size} مقاطع بالمحرك المحلي (${style.arabicLabel})؛ يمكنك تعديل كل جزء يدوياً."
        )
    }

    private fun extractSampleThumb(file: File, isVideo: Boolean): Bitmap? = runCatching {
        if (isVideo) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(file.absolutePath)
                r.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                    Bitmap.createScaledBitmap(it, 320, 180, true)
                }
            } finally {
                runCatching { r.release() }
            }
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.let {
                Bitmap.createScaledBitmap(it, 320, 180, true)
            }
        }
    }.getOrNull()

    private fun extractJson(raw: String): JSONObject? = runCatching {
        val first = raw.indexOf('{')
        val last = raw.lastIndexOf('}')
        if (first < 0 || last <= first) null
        else JSONObject(raw.substring(first, last + 1)).takeIf { it.length() > 0 }
    }.getOrNull()
}
