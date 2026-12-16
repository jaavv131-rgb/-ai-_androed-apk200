package com.example.video

import java.util.UUID

data class VideoProjectTemplate(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val aspectRatio: VideoAspectRatio,
    val accentColorHex: Long,
    val build: (String?) -> VideoProject
)

/**
 * Six ready-made editable video project templates with transitions, LUT grading,
 * subtle zoom keyframes, RTL Arabic animated text overlays, visual effects, and SFX.
 */
object VideoProjectTemplates {

    val all: List<VideoProjectTemplate> = listOf(
        VideoProjectTemplate(
            id = "tpl_cinematic_intro",
            titleAr = "مقدمة سينمائية",
            subtitleAr = "أشرطة سينما، ذهب دمشقي، وعناوين بطيئة فخمة",
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            accentColorHex = 0xFFF59E0BL,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "مقدمة سينمائية",
                    aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
                    clips = listOf(
                        clip("المشهد الأول", 3000L, 0xFF0F172AL, VideoTransitionType.NONE, "lut_damascus_gold", 1.0f, 1.08f),
                        clip("المشهد الثاني", 3200L, 0xFF1E293BL, VideoTransitionType.CROSSFADE, "lut_damascus_gold", 1.04f, 1.12f),
                        clip("ذروة العنوان", 3400L, 0xFF0B1F1AL, VideoTransitionType.LIGHT_BURN, "lut_teal_orange", 1.0f, 1.10f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "في عالم من الإبداع",
                            startMs = 350L,
                            endMs = 2700L,
                            yNorm = 0.50f,
                            fontSizeSp = 28f,
                            textColorHex = 0xFFFDE68AL,
                            bgColorHex = 0x66000000L,
                            animation = TextAnimationStyle.CINEMATIC_TRACKING,
                            fontKey = "THULUTH"
                        ),
                        TextOverlayItem(
                            text = "عنوانك الرئيسي هنا",
                            startMs = 6400L,
                            endMs = 9300L,
                            yNorm = 0.50f,
                            fontSizeSp = 34f,
                            textColorHex = 0xFFFFFFFFL,
                            bgColorHex = 0x88061014L,
                            animation = TextAnimationStyle.GOLD_METALLIC,
                            fontKey = "CAIRO"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "fr_cinema_bars",
                            titleAr = "أشرطة سينما 2.39:1",
                            category = EffectCategory.FRAME_OVERLAY,
                            rendererKey = "frame_cinema",
                            startMs = 0L,
                            endMs = 9600L,
                            tweaks = EffectTweakParams(0.85f, 1.0f, 0xFF000000L, 0f, 9600L)
                        ),
                        AppliedEffectLayer(
                            presetId = "pt_golden_sparks",
                            titleAr = "شرارات ذهبية متصاعدة",
                            category = EffectCategory.PARTICLES,
                            rendererKey = "particles_sparks",
                            startMs = 5800L,
                            endMs = 9600L,
                            tweaks = EffectTweakParams(0.75f, 0.9f, 0xFFFACC15L, 270f, 3800L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "تصاعد تشويقي", sfxWaveStyle = SfxWaveStyle.BASS_RISER, startMs = 0L, durationMs = 2800L, volume = 0.75f),
                        AudioTrackClip(title = "ضربة سينمائية عميقة", sfxWaveStyle = SfxWaveStyle.BOOM_IMPACT, startMs = 6200L, durationMs = 1400L, volume = 0.9f)
                    ),
                    aiMontageNotes = "قالب مقدمة سينمائية جاهز — استبدل بطاقات الألوان بمقاطعك وعدّل النصوص بحرية."
                )
            }
        ),
        VideoProjectTemplate(
            id = "tpl_fast_reels",
            titleAr = "ريلز سريع",
            subtitleAr = "إيقاع عمودي خاطف مع انتقالات تقريب وومضة",
            aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
            accentColorHex = 0xFF10B981L,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "ريلز سريع",
                    aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
                    clips = listOf(
                        clip("لقطة خاطفة 1", 1800L, 0xFF064E3BL, VideoTransitionType.NONE, "lut_cyber_emerald", 1.0f, 1.12f),
                        clip("لقطة خاطفة 2", 1800L, 0xFF0F172AL, VideoTransitionType.ZOOM_IN, "lut_cyber_emerald", 1.0f, 1.14f),
                        clip("لقطة خاطفة 3", 2000L, 0xFF1E3A8AL, VideoTransitionType.FLASH_WHITE, "lut_teal_orange", 1.0f, 1.12f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "شاهد حتى النهاية!",
                            startMs = 150L,
                            endMs = 1700L,
                            yNorm = 0.42f,
                            fontSizeSp = 30f,
                            textColorHex = 0xFF34D399L,
                            animation = TextAnimationStyle.BOUNCE_POP,
                            fontKey = "CAIRO"
                        ),
                        TextOverlayItem(
                            text = "3 خطوات سريعة للنتيجة",
                            startMs = 1950L,
                            endMs = 3500L,
                            yNorm = 0.72f,
                            fontSizeSp = 24f,
                            animation = TextAnimationStyle.WORD_BY_WORD,
                            fontKey = "TAJAWAL"
                        ),
                        TextOverlayItem(
                            text = "احفظ الفيديو الآن ✨",
                            startMs = 3750L,
                            endMs = 5450L,
                            yNorm = 0.50f,
                            fontSizeSp = 28f,
                            textColorHex = 0xFFFDE68AL,
                            animation = TextAnimationStyle.NEON_GLOW,
                            fontKey = "CAIRO"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "vfx_emerald_pulse",
                            titleAr = "نبض ضوئي ديناميكي",
                            category = EffectCategory.VISUAL_FX,
                            rendererKey = "vfx_pulse",
                            startMs = 0L,
                            endMs = 5600L,
                            tweaks = EffectTweakParams(0.7f, 1.35f, 0xFF10B981L, 0f, 5600L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "هواء انتقالي 1", sfxWaveStyle = SfxWaveStyle.WHOOSH, startMs = 1600L, durationMs = 700L),
                        AudioTrackClip(title = "هواء انتقالي 2", sfxWaveStyle = SfxWaveStyle.WHOOSH, startMs = 3400L, durationMs = 700L),
                        AudioTrackClip(title = "رنّة زمردية", sfxWaveStyle = SfxWaveStyle.EMERALD_CHIME, startMs = 3750L, durationMs = 900L)
                    ),
                    aiMontageNotes = "قالب ريلز عمودي سريع 9:16."
                )
            }
        ),
        VideoProjectTemplate(
            id = "tpl_promo_ad",
            titleAr = "إعلان تجاري جذاب",
            subtitleAr = "بريق ذهبي، كشاف منتج، وشريط عرض ترويجي",
            aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
            accentColorHex = 0xFF3B82F6L,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "إعلان تجاري",
                    aspectRatio = VideoAspectRatio.PORTRAIT_9_16,
                    clips = listOf(
                        clip("تقديم المنتج", 2400L, 0xFF1E3A8AL, VideoTransitionType.NONE, "lut_teal_orange", 1.0f, 1.08f),
                        clip("أبرز المزايا", 2600L, 0xFF0F172AL, VideoTransitionType.SLIDE_LEFT, "lut_damascus_gold", 1.0f, 1.08f),
                        clip("العرض والسعر", 2800L, 0xFF065F46L, VideoTransitionType.ZOOM_IN, "lut_cyber_emerald", 1.0f, 1.10f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "وصل حديثاً",
                            startMs = 200L,
                            endMs = 2200L,
                            yNorm = 0.28f,
                            fontSizeSp = 30f,
                            textColorHex = 0xFFFBBF24L,
                            animation = TextAnimationStyle.BOUNCE_POP,
                            fontKey = "CAIRO"
                        ),
                        TextOverlayItem(
                            text = "جودة عالية • تصميم عصري",
                            startMs = 2600L,
                            endMs = 4800L,
                            yNorm = 0.74f,
                            fontSizeSp = 24f,
                            animation = TextAnimationStyle.SLIDE_RTL,
                            fontKey = "TAJAWAL"
                        ),
                        TextOverlayItem(
                            text = "خصم 30% لفترة محدودة",
                            startMs = 5200L,
                            endMs = 7600L,
                            yNorm = 0.50f,
                            fontSizeSp = 28f,
                            textColorHex = 0xFFFFFFFFL,
                            bgColorHex = 0xCC10B981L,
                            animation = TextAnimationStyle.GOLD_METALLIC,
                            fontKey = "CAIRO"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "tpl_fx_shimmer",
                            titleAr = "بريق ذهبي فاخر",
                            category = EffectCategory.ADS_PROMO,
                            rendererKey = "fx_gold_shimmer",
                            startMs = 0L,
                            endMs = 7800L,
                            tweaks = EffectTweakParams(0.68f, 1.0f, 0xFFF59E0BL, 0f, 7800L)
                        ),
                        AppliedEffectLayer(
                            presetId = "tpl_fx_promo_badge",
                            titleAr = "شريط عرض ترويجي",
                            category = EffectCategory.ADS_PROMO,
                            rendererKey = "fx_promo_badge",
                            startMs = 5000L,
                            endMs = 7800L,
                            tweaks = EffectTweakParams(0.8f, 1.0f, 0xFF10B981L, 0f, 2800L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "صوت انبثاق", sfxWaveStyle = SfxWaveStyle.CARTOON_POP, startMs = 200L, durationMs = 500L),
                        AudioTrackClip(title = "هواء انتقالي", sfxWaveStyle = SfxWaveStyle.WHOOSH, startMs = 4800L, durationMs = 800L)
                    ),
                    aiMontageNotes = "قالب إعلان تجاري عمودي جاهز للمنتجات والعروض."
                )
            }
        ),
        VideoProjectTemplate(
            id = "tpl_youtube_outro",
            titleAr = "نهاية يوتيوب",
            subtitleAr = "شاشة ختامية أنيقة للاشتراك ومشاهدة المزيد",
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            accentColorHex = 0xFFEF4444L,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "نهاية يوتيوب",
                    aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
                    clips = listOf(
                        clip("شكر المشاهدين", 3500L, 0xFF0F172AL, VideoTransitionType.NONE, "lut_cyber_emerald", 1.0f, 1.06f),
                        clip("شاشة الاشتراك", 4500L, 0xFF111827L, VideoTransitionType.CROSSFADE, "lut_cyber_emerald", 1.02f, 1.08f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "شكراً على المشاهدة!",
                            startMs = 250L,
                            endMs = 3300L,
                            yNorm = 0.50f,
                            fontSizeSp = 32f,
                            textColorHex = 0xFF34D399L,
                            animation = TextAnimationStyle.FADE_UP,
                            fontKey = "CAIRO"
                        ),
                        TextOverlayItem(
                            text = "اشترك في القناة وفعّل الجرس 🔔",
                            startMs = 3700L,
                            endMs = 7800L,
                            yNorm = 0.24f,
                            fontSizeSp = 24f,
                            animation = TextAnimationStyle.SLIDE_RTL,
                            fontKey = "TAJAWAL"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "fr_emerald_glow",
                            titleAr = "إطار شام الزمردي",
                            category = EffectCategory.FRAME_OVERLAY,
                            rendererKey = "frame_sham_emerald",
                            startMs = 0L,
                            endMs = 8000L,
                            tweaks = EffectTweakParams(0.8f, 1.0f, 0xFF10B981L, 0f, 8000L)
                        ),
                        AppliedEffectLayer(
                            presetId = "pt_bokeh_lights",
                            titleAr = "دوائر بوكيه سينمائية",
                            category = EffectCategory.PARTICLES,
                            rendererKey = "particles_bokeh",
                            startMs = 0L,
                            endMs = 8000L,
                            tweaks = EffectTweakParams(0.55f, 0.75f, 0xFF60A5FAL, 0f, 8000L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "تنبيه جرس ناعم", sfxWaveStyle = SfxWaveStyle.NOTIFICATION, startMs = 3800L, durationMs = 1000L)
                    ),
                    aiMontageNotes = "قالب نهاية يوتيوب 16:9."
                )
            }
        ),
        VideoProjectTemplate(
            id = "tpl_warm_memory",
            titleAr = "قصة ذكريات دافئة",
            subtitleAr = "تنسيق مربع 1:1 مع تسرب غروب وخط عربي كلاسيكي",
            aspectRatio = VideoAspectRatio.SQUARE_1_1,
            accentColorHex = 0xFFFB923CL,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "ذكريات دافئة",
                    aspectRatio = VideoAspectRatio.SQUARE_1_1,
                    clips = listOf(
                        clip("لحظة 1", 3200L, 0xFF451A03L, VideoTransitionType.NONE, "lut_damascus_gold", 1.0f, 1.06f),
                        clip("لحظة 2", 3200L, 0xFF292524L, VideoTransitionType.BLUR_DISSOLVE, "lut_damascus_gold", 1.02f, 1.08f),
                        clip("لحظة 3", 3400L, 0xFF1C1917L, VideoTransitionType.CROSSFADE, "lut_damascus_gold", 1.0f, 1.06f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "ذكريات لا تُنسى",
                            startMs = 400L,
                            endMs = 3000L,
                            yNorm = 0.78f,
                            fontSizeSp = 28f,
                            textColorHex = 0xFFFEF3C7L,
                            animation = TextAnimationStyle.HANDWRITING,
                            fontKey = "DIWANI"
                        ),
                        TextOverlayItem(
                            text = "أجمل الأيام تبقى في القلب",
                            startMs = 6600L,
                            endMs = 9500L,
                            yNorm = 0.50f,
                            fontSizeSp = 26f,
                            textColorHex = 0xFFFDE68AL,
                            animation = TextAnimationStyle.FADE_UP,
                            fontKey = "NASKH"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "ll_sunset_flare",
                            titleAr = "تسرب غروب الشمس",
                            category = EffectCategory.LIGHT_LEAK,
                            rendererKey = "leak_sunset",
                            startMs = 0L,
                            endMs = 9800L,
                            tweaks = EffectTweakParams(0.65f, 0.85f, 0xFFFB923CL, 35f, 9800L)
                        ),
                        AppliedEffectLayer(
                            presetId = "tpl_fx_grain",
                            titleAr = "حبيبات فيلم ناعمة",
                            category = EffectCategory.CINEMATIC,
                            rendererKey = "fx_film_grain",
                            startMs = 0L,
                            endMs = 9800L,
                            tweaks = EffectTweakParams(0.45f, 1.0f, 0xFFE2E8F0L, 0f, 9800L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "رنّة دافئة", sfxWaveStyle = SfxWaveStyle.EMERALD_CHIME, startMs = 400L, durationMs = 1100L, volume = 0.65f, pitchFactor = 0.85f, echoEnabled = true)
                    ),
                    aiMontageNotes = "قالب ذكريات مربع 1:1 بألوان دافئة."
                )
            }
        ),
        VideoProjectTemplate(
            id = "tpl_neon_tech",
            titleAr = "عرض تقني نيون",
            subtitleAr = "جليتش رقمي، مسح ليزر، وخط كوفي هندسي عصري",
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            accentColorHex = 0xFFA855F7L,
            build = { customTitle ->
                VideoProject(
                    id = UUID.randomUUID().toString(),
                    title = customTitle?.trim()?.ifBlank { null } ?: "عرض تقني نيون",
                    aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
                    clips = listOf(
                        clip("افتتاحية رقمية", 2400L, 0xFF090D16L, VideoTransitionType.NONE, "lut_cyber_emerald", 1.0f, 1.09f),
                        clip("استعراض الميزة", 2800L, 0xFF1E1B4BL, VideoTransitionType.GLITCH_CUT, "lut_cyber_emerald", 1.0f, 1.11f),
                        clip("المستقبل هنا", 2800L, 0xFF042F2EL, VideoTransitionType.SPIN_360, "lut_teal_orange", 1.0f, 1.08f)
                    ),
                    textOverlays = listOf(
                        TextOverlayItem(
                            text = "الجيل الجديد من التقنية",
                            startMs = 200L,
                            endMs = 2200L,
                            yNorm = 0.50f,
                            fontSizeSp = 28f,
                            textColorHex = 0xFF22D3EEL,
                            animation = TextAnimationStyle.TYPEWRITER,
                            fontKey = "KUFI"
                        ),
                        TextOverlayItem(
                            text = "سرعة • ذكاء • ابتكار",
                            startMs = 2600L,
                            endMs = 5000L,
                            yNorm = 0.50f,
                            fontSizeSp = 30f,
                            textColorHex = 0xFFC084FCL,
                            animation = TextAnimationStyle.NEON_GLOW,
                            fontKey = "CAIRO"
                        ),
                        TextOverlayItem(
                            text = "اكتشف التجربة الآن",
                            startMs = 5400L,
                            endMs = 7800L,
                            yNorm = 0.50f,
                            fontSizeSp = 30f,
                            textColorHex = 0xFF34D399L,
                            animation = TextAnimationStyle.THREE_D_EXTRUDE,
                            fontKey = "KUFI"
                        )
                    ),
                    appliedEffects = listOf(
                        AppliedEffectLayer(
                            presetId = "tpl_fx_laser",
                            titleAr = "مسح ليزر رقمي",
                            category = EffectCategory.VISUAL_FX,
                            rendererKey = "vfx_scan_laser",
                            startMs = 0L,
                            endMs = 8000L,
                            tweaks = EffectTweakParams(0.65f, 1.2f, 0xFF22D3EEL, 0f, 8000L)
                        ),
                        AppliedEffectLayer(
                            presetId = "vfx_chromatic_glitch",
                            titleAr = "اهتزاز RGB الرقمي",
                            category = EffectCategory.VISUAL_FX,
                            rendererKey = "vfx_glitch",
                            startMs = 2200L,
                            endMs = 3100L,
                            tweaks = EffectTweakParams(0.75f, 1.4f, 0xFFA855F7L, 0f, 900L)
                        )
                    ),
                    audioClips = listOf(
                        AudioTrackClip(title = "طاقة خيال علمي", sfxWaveStyle = SfxWaveStyle.SCIFI_ENERGY, startMs = 0L, durationMs = 1500L),
                        AudioTrackClip(title = "شرارة رقمية", sfxWaveStyle = SfxWaveStyle.GLITCH_SPARK, startMs = 2300L, durationMs = 700L)
                    ),
                    aiMontageNotes = "قالب عرض تقني نيون 16:9."
                )
            }
        )
    )

    fun findById(id: String): VideoProjectTemplate? = all.firstOrNull { it.id == id }

    private fun clip(
        title: String,
        durationMs: Long,
        accentHex: Long,
        transition: VideoTransitionType,
        lutKey: String,
        startScale: Float,
        endScale: Float
    ): VideoTrackClip = VideoTrackClip(
        title = title,
        sourceType = VideoClipSourceType.COLOR_CARD,
        trimStartMs = 0L,
        trimEndMs = durationMs,
        sourceDurationMs = durationMs,
        transitionIn = transition,
        accentColorHex = accentHex,
        colorGrading = ColorGradingSettings(lutPresetKey = lutKey, vignette = 0.22f),
        keyframes = listOf(
            VideoKeyframe(timeOffsetMs = 0L, scale = startScale),
            VideoKeyframe(timeOffsetMs = durationMs, scale = endScale)
        )
    )
}
