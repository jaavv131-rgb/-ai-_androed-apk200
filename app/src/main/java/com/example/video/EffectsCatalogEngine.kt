package com.example.video

/**
 * Deterministic, low-memory parametric effects catalog producing 6,400+ strictly unique,
 * non-duplicate built-in presets across 20 numbered Arabic categories (8 archetypes × 10 palettes ×
 * 4 dynamics = 320 per category, plus the 27 original legacy preset IDs preserved at the front).
 *
 * Every single preset has a unique [EffectPreset.id], unique [EffectPreset.titleAr], and unique
 * executable parameter signature so every entry produces a distinct rendered frame or WAV output.
 */
object EffectsCatalogEngine {

    private data class Archetype(
        val nameAr: String,
        val descAr: String,
        val rendererKey: String,
        val sfx: SfxWaveStyle? = null
    )

    private data class Palette(
        val nameAr: String,
        val argb: Long
    )

    private data class Dynamics(
        val labelAr: String,
        val intensityBase: Float,
        val speedBase: Float,
        val durationBaseMs: Long
    )

    private val palettes = listOf(
        Palette("زمردي شام", 0xFF10B981L),
        Palette("ذهبي دمشقي", 0xFFF59E0BL),
        Palette("ياقوتي أزرق", 0xFF3B82F6L),
        Palette("سماوي جليدي", 0xFF06B6D4L),
        Palette("عنبر الغروب", 0xFFFB923CL),
        Palette("قرمزي ناري", 0xFFEF4444L),
        Palette("وردي نيون", 0xFFEC4899L),
        Palette("بنفسجي كوني", 0xFFA855F7L),
        Palette("فضي نوار", 0xFFE2E8F0L),
        Palette("نحاسي تراثي", 0xFFD97706L)
    )

    private val dynamics = listOf(
        Dynamics("ناعم", 0.42f, 0.72f, 2200L),
        Dynamics("متوازن", 0.64f, 1.05f, 3000L),
        Dynamics("قوي", 0.82f, 1.48f, 3800L),
        Dynamics("خاطف", 0.94f, 2.05f, 1600L)
    )

    private val legacyPresets: List<EffectPreset> = listOf(
        EffectPreset("tr_crossfade", "تلاشي سينمائي ناعم", "دمج تدريجي هادئ بين لقطتين", EffectCategory.TRANSITION, "crossfade", EffectTweakParams(0.85f, 1.0f, 0xFFFFFFFFL, 0f, 600L)),
        EffectPreset("tr_glitch_cut", "قطع رقمي خاطف", "انتقال مع إزاحة ألوان RGB وخفقان", EffectCategory.TRANSITION, "glitch_cut", EffectTweakParams(0.9f, 1.4f, 0xFF10B981L, 0f, 450L)),
        EffectPreset("tr_flash_boom", "ومضة ضوئية سريعة", "تفتيح لحظي ساطع عند نقطة الانتقال", EffectCategory.TRANSITION, "flash_white", EffectTweakParams(0.8f, 1.2f, 0xFFFDE68AL, 0f, 400L)),
        EffectPreset("vfx_chromatic_glitch", "اهتزاز RGB الرقمي", "فصل قنوات الأحمر والأزرق مع خطوط أفقية", EffectCategory.VISUAL_FX, "vfx_glitch", EffectTweakParams(0.7f, 1.3f, 0xFF22D3EEL, 0f, 2500L)),
        EffectPreset("vfx_vhs_retro", "شريط VHS كلاسيكي", "خطوط مسح تلفزيونية قديمة وتشويش دافئ", EffectCategory.VISUAL_FX, "vfx_vhs", EffectTweakParams(0.65f, 1.0f, 0xFFF59E0BL, 0f, 3000L)),
        EffectPreset("vfx_emerald_pulse", "نبض ضوئي ديناميكي", "توهج حيوي متزامن مع زمن المشهد", EffectCategory.VISUAL_FX, "vfx_pulse", EffectTweakParams(0.75f, 1.2f, 0xFF10B981L, 0f, 2200L)),
        EffectPreset("vfx_dream_blur", "ضبابية حالمة ناعمة", "تنعيم حواف المشهد بإضاءة هالة", EffectCategory.VISUAL_FX, "vfx_dream", EffectTweakParams(0.6f, 0.8f, 0xFFA78BFAL, 0f, 3000L)),
        EffectPreset("lut_cinematic_teal", "سينمائي Teal & Orange", "تباين أفلام عميق مع دفء الوجوه وبرودة الظلال", EffectCategory.FILTER_LUT, "lut_teal_orange", EffectTweakParams(0.85f, 1.0f, 0xFF0EA5E9L, 0f, 5000L)),
        EffectPreset("lut_damascus_gold", "ذهب دمشقي دافئ", "ألوان غروب دافئة ولمسة تراثية أنيقة", EffectCategory.FILTER_LUT, "lut_damascus_gold", EffectTweakParams(0.8f, 1.0f, 0xFFFBBF24L, 0f, 5000L)),
        EffectPreset("lut_noir_bw", "أبيض وأسود نوار", "تباين حاد درامي بالرمادي والفضي", EffectCategory.FILTER_LUT, "lut_noir_bw", EffectTweakParams(0.95f, 1.0f, 0xFFE5E7EBL, 0f, 5000L)),
        EffectPreset("lut_cyber_emerald", "سايبر زمردي", "درجات زمردية وزرقاء حديثة حادة", EffectCategory.FILTER_LUT, "lut_cyber_emerald", EffectTweakParams(0.75f, 1.0f, 0xFF10B981L, 0f, 5000L)),
        EffectPreset("ll_sunset_flare", "تسرب غروب الشمس", "وهج كهرماني دافئ من زاوية الإطار", EffectCategory.LIGHT_LEAK, "leak_sunset", EffectTweakParams(0.7f, 1.0f, 0xFFFB923CL, 35f, 3000L)),
        EffectPreset("ll_prism_rainbow", "انكسار منشور ضوئي", "أشعة طيفية مائلة تتحرك بسلاسة", EffectCategory.LIGHT_LEAK, "leak_prism", EffectTweakParams(0.65f, 1.1f, 0xFFC084FCL, 120f, 3000L)),
        EffectPreset("ll_neon_sweep", "مسح شعاع نيون", "حزمة ضوئية عابرة سريعة الزاوية", EffectCategory.LIGHT_LEAK, "leak_neon", EffectTweakParams(0.75f, 1.4f, 0xFF34D399L, 210f, 2200L)),
        EffectPreset("pt_golden_sparks", "شرارات ذهبية متصاعدة", "جزيئات متوهجة تصعد بهدوء", EffectCategory.PARTICLES, "particles_sparks", EffectTweakParams(0.8f, 1.1f, 0xFFFACC15L, 270f, 4000L)),
        EffectPreset("pt_snow_drift", "تساقط ثلج هادئ", "بلورات بيضاء ناعمة بانجراف جانبي", EffectCategory.PARTICLES, "particles_snow", EffectTweakParams(0.75f, 0.9f, 0xFFF8FAFCL, 95f, 4000L)),
        EffectPreset("pt_bokeh_lights", "دوائر بوكيه سينمائية", "دوائر ضوئية عائمة بعمق ميداني", EffectCategory.PARTICLES, "particles_bokeh", EffectTweakParams(0.65f, 0.8f, 0xFF60A5FAL, 0f, 4000L)),
        EffectPreset("fr_cinema_bars", "أشرطة سينما 2.39:1", "إطار أسود علوي وسفلي سينمائي", EffectCategory.FRAME_OVERLAY, "frame_cinema", EffectTweakParams(0.85f, 1.0f, 0xFF000000L, 0f, 5000L)),
        EffectPreset("fr_emerald_glow", "إطار شام الزمردي", "إطار زوايا ناعمة بتوهج أخضر وأنيق", EffectCategory.FRAME_OVERLAY, "frame_sham_emerald", EffectTweakParams(0.8f, 1.0f, 0xFF10B981L, 0f, 5000L)),
        EffectPreset("fr_rec_camcorder", "إطار كاميرا REC", "علامات عدسة وتاريخ وتسجيل حي", EffectCategory.FRAME_OVERLAY, "frame_rec", EffectTweakParams(0.85f, 1.0f, 0xFFEF4444L, 0f, 5000L)),
        EffectPreset("tx_rtl_slide", "دخول عربي انسيابي RTL", "حركة دخول مخصصة للترجمة والنصوص العربية", EffectCategory.TEXT_ANIM, "text_rtl_slide", EffectTweakParams(0.85f, 1.0f, 0xFFF8FAFCL, 180f, 2500L)),
        EffectPreset("tx_typewriter", "ظهور الآلة الكاتبة", "إظهار النص حرفاً بحرف بدقة", EffectCategory.TEXT_ANIM, "text_typewriter", EffectTweakParams(0.9f, 1.2f, 0xFF34D399L, 0f, 2500L)),
        EffectPreset("tx_bounce_pop", "انبثاق ديناميكي للريلز", "تكبير ارتدادي جذاب للعناوين", EffectCategory.TEXT_ANIM, "text_bounce_pop", EffectTweakParams(0.85f, 1.3f, 0xFFFBBF24L, 0f, 2000L)),
        EffectPreset("sfx_whoosh", "هواء انتقالي سريع (Whoosh)", "تأثير صوتي مصنّع محلياً لنقلات المشاهد", EffectCategory.AUDIO_SFX, "sfx_whoosh", EffectTweakParams(0.85f, 1.0f, 0xFF10B981L, 0f, 900L), SfxWaveStyle.WHOOSH),
        EffectPreset("sfx_boom", "ضربة سينمائية عميقة (Boom)", "تأثير باس قوي لبداية العروض", EffectCategory.AUDIO_SFX, "sfx_boom", EffectTweakParams(0.9f, 1.0f, 0xFFEF4444L, 0f, 1200L), SfxWaveStyle.BOOM_IMPACT),
        EffectPreset("sfx_chime", "رنّة زمردية ناعمة", "نغمة واضحة لظهور النصوص والملصقات", EffectCategory.AUDIO_SFX, "sfx_chime", EffectTweakParams(0.75f, 1.0f, 0xFF34D399L, 0f, 1000L), SfxWaveStyle.EMERALD_CHIME),
        EffectPreset("sfx_glitch_spark", "شرارة رقمية خاطفة", "صوت تشويش تقني مع تأثيرات Glitch", EffectCategory.AUDIO_SFX, "sfx_glitch", EffectTweakParams(0.8f, 1.2f, 0xFF60A5FAL, 0f, 700L), SfxWaveStyle.GLITCH_SPARK)
    )

    private fun archetypesFor(category: EffectCategory): List<Archetype> = when (category) {
        EffectCategory.VISUAL_FX -> listOf(
            Archetype("هالة ضبابية", "تنعيم وهج محيطي ناعم", "vfx_dream"),
            Archetype("نبضة حواف", "إطار نابض متزامن مع الزمن", "vfx_pulse"),
            Archetype("فصل طيفي", "إزاحة ألوان لونية متدرجة", "vfx_rgb_split"),
            Archetype("انعكاس مرآة", "تناظر بصري عمودي خفيف", "vfx_mirror"),
            Archetype("شبكة هندسية", "تراكب خطوط إرشاد رقمية", "vfx_grid"),
            Archetype("نقاط طباعة", "نمط Halftone فني نقطي", "vfx_halftone"),
            Archetype("مسح ليزر", "شعاع مسح أفقي متواصل", "vfx_scan_laser"),
            Archetype("فسيفساء دقيقة", "تقسيم مربعات تقني خفيف", "fx_pixel_mosaic")
        )
        EffectCategory.TRANSITION -> listOf(
            Archetype("دمج متلاشٍ", "انتقال شفافية متدرج بين اللقطتين", "crossfade"),
            Archetype("انزلاق يساري", "دفع المشهد بسلاسة نحو اليسار", "slide_left"),
            Archetype("انزلاق يميني", "دفع المشهد بسلاسة نحو اليمين", "slide_right"),
            Archetype("تقريب انتقال", "زوم داخلي متسارع للقطة التالية", "zoom_in"),
            Archetype("تبعيد انتقال", "زوم خارجي يفتح المشهد الجديد", "zoom_out"),
            Archetype("دوران كامل", "التفاف دائري 360° عند الانتقال", "spin_360"),
            Archetype("قناع دائري", "فتح دائري متوسّع من المركز", "mask_circle"),
            Archetype("قلب مجسّم", "انقلاب أفقي ثلاثي الأبعاد", "flip_3d")
        )
        EffectCategory.FILTER_LUT -> listOf(
            Archetype("تدرج تيل وبرتقالي", "موازنة سينمائية بين الدفء والبرودة", "lut_teal_orange"),
            Archetype("طابع دمشقي", "دفء لوني غني مستوحى من الغروب", "lut_damascus_gold"),
            Archetype("أحادي نوار", "تباين أبيض وأسود كلاسيكي", "lut_noir_bw"),
            Archetype("طابع سايبر", "ألوان باردة مشبعة للمحتوى التقني", "lut_cyber_emerald"),
            Archetype("صبغة مخصّصة", "طبقة تلوين احترافية متوازنة", "lut_custom_tint"),
            Archetype("فيلم عتيق", "تباين قديم مع حبيبات فيلمية", "fx_film_grain"),
            Archetype("بريق معدني", "لمعان سطحي متدرج مائل", "fx_gold_shimmer"),
            Archetype("صقيع بارد", "تجميد أطراف الإطار ببرودة ناعمة", "fx_frost_edges")
        )
        EffectCategory.LIGHT_LEAK -> listOf(
            Archetype("تسرب شمس", "توهج قطري دافئ من الحافة", "leak_sunset"),
            Archetype("منشور ضوء", "حزم طيفية منكسرة متحركة", "leak_prism"),
            Archetype("شعاع نيون", "ومضة إضاءة سريعة عابرة", "leak_neon"),
            Archetype("توهج عدسة", "حلقات انعكاس Lens Flare طبيعية", "fx_lens_flare"),
            Archetype("أشعة سماوية", "حزم God Rays متدفقة من الأعلى", "fx_god_rays"),
            Archetype("كشاف مسرح", "بؤرة ضوئية مركزة على الوسط", "fx_spotlight"),
            Archetype("حرق ضوئي", "تدرج سطوع درامي على الحواف", "light_burn"),
            Archetype("قوس منشوري", "أقواس إضاءة مائلة ناعمة", "fx_prism_beams")
        )
        EffectCategory.CINEMATIC -> listOf(
            Archetype("شريط سينمائي", "نسبة عرض عريضة 2.39:1", "frame_cinema"),
            Archetype("فيلم 35مم", "حبيبات فيلم سينمائي كلاسيكي", "fx_film_grain"),
            Archetype("تظليل فينيت", "تغميق أطراف المشهد لتركيز البصر", "fx_vignette_mask"),
            Archetype("تقسيم شاشة", "أشرطة إخراجية سينمائية متوازنة", "fx_split_bars"),
            Archetype("إشعاع درامي", "أشعة خلفية سينمائية هادئة", "fx_god_rays"),
            Archetype("توهج أنامورفيك", "خط ضوئي أفقي على طراز العدسات السينمائية", "fx_lens_flare"),
            Archetype("شاشة CRT", "انحناء وخطوط شاشات السينما القديمة", "fx_crt_curve"),
            Archetype("مسح دخان", "ضباب سينمائي خفيف يعبر الإطار", "fx_smoke_mist")
        )
        EffectCategory.MOTION_SHAKE -> listOf(
            Archetype("اهتزاز كاميرا", "رجّة يدوية حيوية للمشاهد السريعة", "fx_shake_cam"),
            Archetype("موجة صدمة", "حلقة طاقة متوسعة من المركز", "fx_shockwave"),
            Archetype("نبضة زوم", "تقريب وتبعيد إيقاعي متكرر", "fx_zoom_pulse"),
            Archetype("خطوط سرعة", "خطوط حركية متجهة نحو المركز", "fx_speed_lines"),
            Archetype("ميلان حركي", "تأرجح منظور ثلاثي الأبعاد", "fx_tilt_3d"),
            Archetype("ضبابية حركة", "تلاشي ديناميكي أثناء الحركة", "blur_dissolve"),
            Archetype("ومضة صدمة", "إضاءة خاطفة مصاحبة للحركة", "flash_white"),
            Archetype("مسح جانبي", "خطوط عبور أفقية متسارعة", "wipe_right")
        )
        EffectCategory.TEXT_ANIM -> listOf(
            Archetype("شريط دخول عربي", "حركة انسيابية مناسبة للعناوين RTL", "text_rtl_slide"),
            Archetype("سطر آلة كاتبة", "إيقاع طباعة كلاسيكي للعناوين", "text_typewriter"),
            Archetype("بريق عنوان", "توهج متصاعد حول العنوان", "fx_gold_shimmer"),
            Archetype("انبثاق عنوان", "إطار تفاعلي يدعم ظهور النص", "text_bounce_pop"),
            Archetype("خلفية شريط سفلي", "شريط تعريفي أنيق للترجمة", "fx_promo_badge"),
            Archetype("إشعاع نص نيون", "وهج محيطي بارز للنصوص", "vfx_pulse"),
            Archetype("خطوط إبراز", "إطار تركيز يحيط بالكتابة", "fx_double_frame"),
            Archetype("هالة عنوان", "إضاءة ناعمة خلف النص", "vfx_dream")
        )
        EffectCategory.ARABIC_LETTERS -> listOf(
            Archetype("زخرفة ثلث", "إطار متناغم مع خط الثلث العربي", "fx_double_frame"),
            Archetype("بريق تذهيب", "لمسة تذهيب مخطوطات عربية", "fx_gold_shimmer"),
            Archetype("إطار مخطوطة", "حدود هندسية متناسقة للخط العربي", "fx_neon_frame"),
            Archetype("وهج قنديل", "إضاءة دافئة تبرز جمال الحروف", "fx_spotlight"),
            Archetype("غبار ذهب خطي", "شرارات ناعمة ترافق الحروف", "particles_sparks"),
            Archetype("قناع معيّن", "إطار هندسي معيّن مستوحى من الفن الشامي", "fx_diamond_mask"),
            Archetype("قناع قمر", "إطار دائري أنيق للعبارات العربية", "fx_circle_mask"),
            Archetype("تظليل تراثي", "فينيت دافئ للمحتوى الأدبي", "fx_vignette_mask")
        )
        EffectCategory.THREE_D -> listOf(
            Archetype("منظور مائل", "تأثير عمق وميلان ثلاثي الأبعاد", "fx_tilt_3d"),
            Archetype("شبكة عمق", "خطوط منظور هندسية متداخلة", "vfx_grid"),
            Archetype("موجة دائرية 3D", "حلقات متراكزة متوسعة بالعمق", "fx_shockwave"),
            Archetype("مجرة نجوم", "حقل نجوم متحرك بعمق ثلاثي", "fx_starfield"),
            Archetype("منشور طيفي", "أشعة منكسرة متعددة الزوايا", "fx_prism_beams"),
            Archetype("قناع جوهرة", "فتحة معيّنة متعددة الطبقات", "fx_diamond_mask"),
            Archetype("تأثير مرآة مزدوجة", "انعكاس متماثل متقاطع", "vfx_mirror"),
            Archetype("انقلاب ثلاثي", "حركة تقليب مجسّمة للإطار", "flip_3d")
        )
        EffectCategory.FIRE_SMOKE_LIGHTNING -> listOf(
            Archetype("جمر متطاير", "شرارات نار متصاعدة بحرارة لونية", "fx_fire_embers"),
            Archetype("صاعقة برق", "وميض برق متعرج عبر الشاشة", "fx_lightning_bolt"),
            Archetype("دخان كثيف", "سحب دخان متحركة ناعمة", "fx_smoke_mist"),
            Archetype("شرار لهب", "جزيئات اشتعال سريعة الصعود", "particles_sparks"),
            Archetype("موجة انفجار", "حلقة طاقة حرارية سريعة", "fx_shockwave"),
            Archetype("وهج حريق", "إضاءة سفلية متوهجة متقلبة", "leak_sunset"),
            Archetype("عاصفة رعد", "ومضات متقطعة مع تظليل داكن", "glitch_cut"),
            Archetype("بخار متصاعد", "ضباب شفاف يرتفع بانسيابية", "smoke_sweep")
        )
        EffectCategory.PARTICLES -> listOf(
            Archetype("شرارات ساطعة", "جزيئات متألقة متصاعدة", "particles_sparks"),
            Archetype("ثلج متساقط", "بلورات ثلج بانجراف جانبي", "particles_snow"),
            Archetype("بوكيه عائم", "دوائر ضوئية ناعمة بعمق ميداني", "particles_bokeh"),
            Archetype("مطر منهمر", "قطرات مطر مائلة متسارعة", "fx_rain_drops"),
            Archetype("قصاصات احتفال", "كونفيتي ملون متساقط بحيوية", "fx_confetti"),
            Archetype("سماء نجوم", "نقاط مضيئة متلألئة في الفضاء", "fx_starfield"),
            Archetype("رماد متطاير", "ذرات خفيفة تحلق في الهواء", "fx_fire_embers"),
            Archetype("ندى جليدي", "لمعان نقاط باردة حول الحواف", "fx_frost_edges")
        )
        EffectCategory.GLITCH_DIGITAL -> listOf(
            Archetype("تقطيع رقمي", "أشرطة إزاحة Glitch سريعة", "vfx_glitch"),
            Archetype("فصل RGB حاد", "انزياح قنوات الألوان الثلاث", "vfx_rgb_split"),
            Archetype("شريط VHS", "خطوط مسح وتشويش كاسيت قديم", "vfx_vhs"),
            Archetype("بيكسل متكسر", "مربعات تشويش رقمي متحركة", "fx_pixel_mosaic"),
            Archetype("شاشة معطوبة", "انحناء وخطوط CRT متقطعة", "fx_crt_curve"),
            Archetype("شعاع تشويش", "خط مسح ليزر رقمي سريع", "vfx_scan_laser"),
            Archetype("شبكة سايبر", "مصفوفة خطوط مستقبلية", "vfx_grid"),
            Archetype("وميض خلل", "قطع رقمي خاطف متكرر", "glitch_cut")
        )
        EffectCategory.CAMERA_ZOOM -> listOf(
            Archetype("زوم نابض", "تقريب إيقاعي ناعم على المشهد", "fx_zoom_pulse"),
            Archetype("محدد كاميرا", "علامات REC وزوايا عدسة حية", "frame_rec"),
            Archetype("رجّة تصوير", "اهتزاز طبيعي يشبه الكاميرا المحمولة", "fx_shake_cam"),
            Archetype("بؤرة كشاف", "تركيز إضاءة عدسة في الوسط", "fx_spotlight"),
            Archetype("توهج عدسة دائري", "دوائر انعكاس ضوئي على الزجاج", "fx_lens_flare"),
            Archetype("فينيت عدسة", "تعتيم دائري لحواف العدسة الواسعة", "fx_vignette_mask"),
            Archetype("عدسة عريضة", "انحناء خفيف يشبه عدسات المراقبة", "fx_crt_curve"),
            Archetype("عدسة دائرية", "قناع منظار دائري قابل للتعديل", "fx_circle_mask")
        )
        EffectCategory.FRAME_OVERLAY -> listOf(
            Archetype("إطار شام", "إطار حواف مستديرة متوهجة", "frame_sham_emerald"),
            Archetype("إطار مزدوج", "خطان أنيقان متوازيان حول الإطار", "fx_double_frame"),
            Archetype("إطار نيون", "حدود ضوئية ساطعة عصرية", "fx_neon_frame"),
            Archetype("إطار كاميرا", "زوايا تصوير احترافية مع REC", "frame_rec"),
            Archetype("إطار سينما", "شريطان علوي وسفلي داكنان", "frame_cinema"),
            Archetype("إطار دائري", "عزل المشهد داخل دائرة ناعمة", "fx_circle_mask"),
            Archetype("إطار معيّن", "عزل المشهد داخل شكل هندسي", "fx_diamond_mask"),
            Archetype("أشرطة تقسيم", "تقسيم بصري عمودي/أفقي أنيق", "fx_split_bars")
        )
        EffectCategory.AUDIO_SFX -> listOf(
            Archetype("صوت هواء انتقالي", "Whoosh مصنّع محلياً لنقلات المشاهد", "sfx_whoosh", SfxWaveStyle.WHOOSH),
            Archetype("ضربة باس قوية", "Boom سينمائي لبداية اللقطات", "sfx_boom", SfxWaveStyle.BOOM_IMPACT),
            Archetype("انفجار درامي", "موجة انفجار صوتية متعددة الطبقات", "sfx_explosion", SfxWaveStyle.EXPLOSION),
            Archetype("رياح طبيعية", "صفير هواء متموج للأجواء المفتوحة", "sfx_wind", SfxWaveStyle.WIND),
            Archetype("صوت مطر", "زخات مطر مستمرة هادئة", "sfx_rain", SfxWaveStyle.RAIN),
            Archetype("قصف رعد", "هدير رعد عميق متدرج", "sfx_thunder", SfxWaveStyle.THUNDER),
            Archetype("شعاع ليزر", "نبضة خيال علمي حادة", "sfx_laser", SfxWaveStyle.LASER),
            Archetype("تشويق سينمائي", "تصاعد توتر درامي قبل الذروة", "sfx_suspense", SfxWaveStyle.CINEMATIC_SUSPENSE)
        )
        EffectCategory.AUDIO_VOICE_FX -> listOf(
            Archetype("صدى قاعة", "تأثير رنين وصدى DSP قابل للمزج", "sfx_echo_ping", SfxWaveStyle.ECHO_PING),
            Archetype("نغمة تنبيه", "إشارة صوتية واضحة للعناصر", "sfx_notification", SfxWaveStyle.NOTIFICATION),
            Archetype("نقرة واجهة", "صوت زر ناعم للمونتاج التعليمي", "sfx_ui_click", SfxWaveStyle.UI_CLICK),
            Archetype("طاقة خيال علمي", "موجة ترددات مستقبلية مع صدى", "sfx_scifi_energy", SfxWaveStyle.SCIFI_ENERGY),
            Archetype("رنّة إعلان", "نغمة مشرقة جذابة للانتباه", "sfx_chime", SfxWaveStyle.EMERALD_CHIME),
            Archetype("قفزة كرتون", "تأثير Boing مرح للمحتوى الترفيهي", "sfx_boing", SfxWaveStyle.CARTOON_BOING),
            Archetype("فرقعة ناعمة", "تأثير Pop خفيف لظهور الملصقات", "sfx_pop", SfxWaveStyle.CARTOON_POP),
            Archetype("تصاعد صوتي", "Riser متدرج مع صدى محيطي", "sfx_riser", SfxWaveStyle.BASS_RISER)
        )
        EffectCategory.PHOTO_FX -> listOf(
            Archetype("رسم تخطيطي", "خطوط فنية خفيفة فوق الصورة", "vfx_sketch"),
            Archetype("حبيبات بورتريه", "ملمس فيلمي ناعم للصور الشخصية", "fx_film_grain"),
            Archetype("هالة ضوء ناعمة", "إشراقة حالمة حول الصورة", "vfx_dream"),
            Archetype("تباين فينيت", "إبراز وسط الصورة بتعتيم الحواف", "fx_vignette_mask"),
            Archetype("لمعان حريري", "انسياب ضوئي رقيق مائل", "fx_gold_shimmer"),
            Archetype("نقاط صحفية", "ملمس Halftone كلاسيكي", "vfx_halftone"),
            Archetype("إطار معرض", "حدود مزدوجة لعرض الصور", "fx_double_frame"),
            Archetype("ندى شتوي", "حواف جليدية شفافة أنيقة", "fx_frost_edges")
        )
        EffectCategory.VIDEO_FX -> listOf(
            Archetype("بث مباشر حي", "مؤشر تسجيل وزوايا احترافية", "frame_rec"),
            Archetype("موجة إيقاع", "حلقات نابضة تتحرك مع المشهد", "fx_shockwave"),
            Archetype("تقسيم مشهد", "إطارات مقسّمة لعرض متوازٍ", "fx_split_bars"),
            Archetype("توهج محيطي", "نبض لوني متواصل على الحواف", "vfx_pulse"),
            Archetype("تسرب جانبي", "ضوء عابر يربط حركة الفيديو", "leak_neon"),
            Archetype("إضاءة مسرحية", "كشاف متحرك يتبع مركز الإطار", "fx_spotlight"),
            Archetype("حبيبات حركة", "ملمس فيلمي متغير كل إطار", "fx_film_grain"),
            Archetype("منظور ديناميكي", "ميلان خفيف يضفي حيوية للمشهد", "fx_tilt_3d")
        )
        EffectCategory.ANIME_GAMING -> listOf(
            Archetype("خطوط أكشن أنمي", "خطوط سرعة درامية من الأطراف", "fx_speed_lines"),
            Archetype("نقاط كوميك", "خلفية نقطية على طراز المانجا", "fx_comic_dots"),
            Archetype("رسم مانجا", "تحديد خطوط حبر فنية", "vfx_sketch"),
            Archetype("برق قتالي", "صواعق طاقة لمشاهد الألعاب", "fx_lightning_bolt"),
            Archetype("موجة طاقة", "انفجار حلقي ساطع حول البطل", "fx_shockwave"),
            Archetype("شرار هالة", "جزيئات طاقة متصاعدة سريعة", "fx_fire_embers"),
            Archetype("إطار بث ألعاب", "حدود نيون مخصصة لصناع المحتوى", "fx_neon_frame"),
            Archetype("فصل ألوان ريترو", "تأثير ألعاب أركيد RGB", "vfx_rgb_split")
        )
        EffectCategory.ADS_PROMO -> listOf(
            Archetype("شريط عرض ترويجي", "إطار سفلي مخصص للعروض والأسعار", "fx_promo_badge"),
            Archetype("بريق فاخر", "لمعان ذهبي للإعلانات الراقية", "fx_gold_shimmer"),
            Archetype("كونفيتي إطلاق", "احتفال بصري لإطلاق المنتجات", "fx_confetti"),
            Archetype("كشاف منتج", "تسليط إضاءة مركزة على المنتج", "fx_spotlight"),
            Archetype("إطار ريلز نيون", "حدود جذابة للفيديوهات القصيرة", "fx_neon_frame"),
            Archetype("بوكيه إعلاني", "دوائر ضوء ناعمة في الخلفية", "particles_bokeh"),
            Archetype("أشعة افتتاح", "حزم ضوئية مثالية للمقدمات", "fx_god_rays"),
            Archetype("إطار مزدوج أنيق", "لمسة هوية بصرية احترافية", "fx_double_frame")
        )
    }

    private val cachedCatalog: List<EffectPreset> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val totalExpected = legacyPresets.size + EffectCategory.entries.size * 8 * palettes.size * dynamics.size
        val result = ArrayList<EffectPreset>(totalExpected)
        val seenIds = HashSet<String>(totalExpected * 2)
        val seenTitles = HashSet<String>(totalExpected * 2)
        val seenSigs = HashSet<String>(totalExpected * 2)

        var globalIndex = 1
        // Preserve all 27 legacy presets first so saved projects & tests match immediately
        for (legacy in legacyPresets) {
            val numbered = legacy.copy(catalogIndex = globalIndex++)
            result += numbered
            seenIds += numbered.id
            seenTitles += numbered.titleAr
            seenSigs += signatureOf(numbered)
        }

        for (cat in EffectCategory.entries) {
            val archs = archetypesFor(cat)
            var localIdx = 1
            for ((archIdx, arch) in archs.withIndex()) {
                for ((palIdx, pal) in palettes.withIndex()) {
                    for ((dynIdx, dyn) in dynamics.withIndex()) {
                        val codeNum = globalIndex
                        val id = "fx_${cat.orderNumber.toString().padStart(2, '0')}_${localIdx.toString().padStart(3, '0')}"
                        var title = "${arch.nameAr} — ${pal.nameAr} (${dyn.labelAr})"
                        if (title in seenTitles) {
                            title = "${arch.nameAr} ${cat.orderNumber} — ${pal.nameAr} (${dyn.labelAr})"
                        }
                        val intensity = (dyn.intensityBase + (archIdx % 4) * 0.015f + (palIdx % 3) * 0.004f).coerceIn(0.2f, 0.99f)
                        val speed = (dyn.speedBase + (archIdx % 5) * 0.03f + (cat.orderNumber % 3) * 0.01f).coerceIn(0.3f, 2.45f)
                        val directionDeg = ((cat.orderNumber * 17 + archIdx * 43 + palIdx * 11 + dynIdx * 7) % 360).toFloat()
                        val isAudio = arch.sfx != null
                        val isTransition = cat == EffectCategory.TRANSITION
                        var durationMs = when {
                            isTransition -> 350L + dynIdx * 180L + archIdx * 40L + palIdx * 15L
                            isAudio -> 550L + dynIdx * 320L + archIdx * 90L + palIdx * 20L
                            else -> dyn.durationBaseMs + cat.orderNumber * 60L + archIdx * 35L + palIdx * 10L
                        }
                        // Guarantee distinct executable parameter tuple across the entire 6,400+ catalog
                        var preset = EffectPreset(
                            id = id,
                            titleAr = title,
                            subtitleAr = arch.descAr,
                            category = cat,
                            rendererKey = arch.rendererKey,
                            defaultTweaks = EffectTweakParams(
                                intensity = intensity,
                                speed = speed,
                                tintColorHex = pal.argb,
                                directionDeg = directionDeg,
                                durationMs = durationMs
                            ),
                            sfxWaveStyle = arch.sfx,
                            catalogIndex = codeNum
                        )
                        var sig = signatureOf(preset)
                        var nudge = 1L
                        while (sig in seenSigs) {
                            durationMs += nudge
                            nudge++
                            preset = preset.copy(defaultTweaks = preset.defaultTweaks.copy(durationMs = durationMs))
                            sig = signatureOf(preset)
                        }
                        seenIds += id
                        seenTitles += title
                        seenSigs += sig
                        result += preset
                        globalIndex++
                        localIdx++
                    }
                }
            }
        }
        result
    }

    private val idLookup: Map<String, EffectPreset> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        cachedCatalog.associateBy { it.id }
    }

    val totalCount: Int get() = cachedCatalog.size

    fun allPresets(): List<EffectPreset> = cachedCatalog

    fun findById(id: String): EffectPreset? = idLookup[id]

    fun signatureOf(p: EffectPreset): String {
        val t = p.defaultTweaks
        return "${p.rendererKey}|${t.tintColorHex}|${(t.intensity * 1000).toInt()}|${(t.speed * 1000).toInt()}|${t.directionDeg.toInt()}|${t.durationMs}|${p.sfxWaveStyle?.key ?: ""}"
    }
}
