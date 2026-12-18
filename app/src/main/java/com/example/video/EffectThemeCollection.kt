package com.example.video

/**
 * The 30 curated effect themes explicitly organized to match the user's requested library layout,
 * backed strictly by the unique native [EffectPreset] entries (zero duplicated effects!).
 * Keeps the core 20 [EffectCategory] enum intact for full backward compatibility.
 */
data class EffectThemeCollection(
    val number: Int,
    val key: String,
    val titleAr: String,
    val titleEn: String,
    val categories: Set<EffectCategory> = emptySet(),
    val keywords: Set<String> = emptySet()
) {
    fun label(isEnglish: Boolean): String = if (isEnglish) "$number. $titleEn" else "$number. $titleAr"

    fun matches(preset: EffectPreset): Boolean {
        if (preset.category in categories) {
            if (keywords.isEmpty()) return true
            val hay = "${preset.id} ${preset.rendererKey} ${preset.titleAr} ${preset.englishTitle} ${preset.subtitleAr}".lowercase()
            if (keywords.any { hay.contains(it) }) return true
        }
        if (keywords.isNotEmpty()) {
            val hay = "${preset.id} ${preset.rendererKey} ${preset.titleAr} ${preset.englishTitle} ${preset.subtitleAr}".lowercase()
            if (keywords.any { hay.contains(it) }) return true
        }
        return false
    }

    companion object {
        val all30: List<EffectThemeCollection> = listOf(
            EffectThemeCollection(1, "cinematic", "مؤثرات سينمائية", "Cinematic", setOf(EffectCategory.CINEMATIC), setOf("cinem", "film", "anamorph", "letterbox", "سينما", "فيلم", "noir", "teal")),
            EffectThemeCollection(2, "luxury", "فخمة واحترافية", "Luxury & Pro", setOf(EffectCategory.ADS_PROMO, EffectCategory.LIGHT_LEAK), setOf("gold", "royal", "lux", "sparkle", "diamond", "ذهب", "فخم", "بريق", "crown", "velvet")),
            EffectThemeCollection(3, "neon", "الإضاءة والنيون", "Lighting & Neon", setOf(EffectCategory.LIGHT_LEAK), setOf("neon", "glow", "light", "laser", "نيون", "توهج", "إضاءة", "ضوء")),
            EffectThemeCollection(4, "glitch", "Glitch والتشويش", "Glitch & Noise", setOf(EffectCategory.GLITCH_DIGITAL), setOf("glitch", "static", "scan", "tv", "pixel", "noise", "تشويش", "جليتش")),
            EffectThemeCollection(5, "blur", "Blur والتمويه", "Blur & Focus", setOf(EffectCategory.VISUAL_FX, EffectCategory.CAMERA_ZOOM), setOf("blur", "bokeh", "defocus", "soft", "tilt", "ضباب", "تمويه", "بوكيه")),
            EffectThemeCollection(6, "three_d", "3D وعمق الصورة", "3D & Depth", setOf(EffectCategory.THREE_D)),
            EffectThemeCollection(7, "motion_shake", "الحركة والاهتزاز", "Motion & Shake", setOf(EffectCategory.MOTION_SHAKE)),
            EffectThemeCollection(8, "speed_slow", "السرعة والحركة البطيئة", "Speed & Slow-Mo", setOf(EffectCategory.MOTION_SHAKE, EffectCategory.TRANSITION), setOf("speed", "rush", "slow", "trail", "echo", "strobe", "freeze", "سرعة", "بطيء", "اندفاع")),
            EffectThemeCollection(9, "transitions", "انتقالات المشاهد", "Transitions", setOf(EffectCategory.TRANSITION)),
            EffectThemeCollection(10, "color_grading", "الألوان والتدرجات", "Color & Grading", setOf(EffectCategory.FILTER_LUT)),
            EffectThemeCollection(11, "rgb_split", "RGB وفصل الألوان", "RGB Split", setOf(EffectCategory.GLITCH_DIGITAL, EffectCategory.VIDEO_FX), setOf("rgb", "chroma", "aberr", "split", "prism", "فصل", "لوني")),
            EffectThemeCollection(12, "vhs_old", "VHS والأفلام القديمة", "VHS & Old Film", setOf(EffectCategory.CINEMATIC, EffectCategory.GLITCH_DIGITAL), setOf("vhs", "tape", "8mm", "sepia", "vintage", "grain", "crt", "قديم", "شريط")),
            EffectThemeCollection(13, "smoke_fire", "الدخان والنار والشرارات", "Smoke, Fire & Sparks", setOf(EffectCategory.FIRE_SMOKE_LIGHTNING), setOf("fire", "flame", "smoke", "spark", "ember", "lava", "نار", "دخان", "شرار", "لهب")),
            EffectThemeCollection(14, "rain_snow", "المطر والثلج", "Rain & Snow", setOf(EffectCategory.FIRE_SMOKE_LIGHTNING, EffectCategory.PARTICLES), setOf("rain", "snow", "frost", "ice", "storm", "thunder", "drop", "مطر", "ثلج", "عاصفة", "جليد")),
            EffectThemeCollection(15, "particles", "الجسيمات والنجوم", "Particles & Stars", setOf(EffectCategory.PARTICLES)),
            EffectThemeCollection(16, "lens_flare", "Lens Flare", "Lens Flare", setOf(EffectCategory.LIGHT_LEAK, EffectCategory.CAMERA_ZOOM), setOf("flare", "lens", "sun", "ray", "beam", "halo", "وهج", "شعاع", "عدسة")),
            EffectThemeCollection(17, "shadows", "الظلال والانعكاسات", "Shadows & Reflections", setOf(EffectCategory.CINEMATIC, EffectCategory.THREE_D), setOf("shadow", "vignette", "mirror", "reflect", "dark", "shade", "ظل", "انعكاس", "مرآة")),
            EffectThemeCollection(18, "distortion", "التشوه والتحولات", "Distortion & Morph", setOf(EffectCategory.VIDEO_FX)),
            EffectThemeCollection(19, "cinema_cam", "الكاميرا السينمائية", "Cinematic Camera", setOf(EffectCategory.CAMERA_ZOOM)),
            EffectThemeCollection(20, "gaming", "مؤثرات Gaming", "Gaming & Anime", setOf(EffectCategory.ANIME_GAMING)),
            EffectThemeCollection(21, "face_portrait", "الوجه والصورة", "Face & Portrait", setOf(EffectCategory.PHOTO_FX)),
            EffectThemeCollection(22, "frames", "الإطارات والحدود", "Frames & Borders", setOf(EffectCategory.FRAME_OVERLAY)),
            EffectThemeCollection(23, "trans_3d", "الانتقالات ثلاثية الأبعاد", "3D Transitions", setOf(EffectCategory.THREE_D, EffectCategory.TRANSITION), setOf("3d", "flip", "cube", "spin", "zoom", "rotate", "دوران", "قلب", "ثلاثي")),
            EffectThemeCollection(24, "text_titles", "النصوص والعناوين", "Text & Titles", setOf(EffectCategory.TEXT_ANIM, EffectCategory.ARABIC_LETTERS)),
            EffectThemeCollection(25, "ai_fx", "مؤثرات الذكاء الاصطناعي", "AI Effects", setOf(EffectCategory.VISUAL_FX, EffectCategory.PHOTO_FX), setOf("ai", "neon", "holo", "cyber", "aura", "depth", "sketch", "oil", "cartoon", "anime", "هالة", "ذكي")),
            EffectThemeCollection(26, "light_reflect", "الضوء والانعكاس", "Light & Reflection", setOf(EffectCategory.LIGHT_LEAK, EffectCategory.VISUAL_FX), setOf("leak", "prism", "glint", "shine", "bloom", "flash", "تسرب", "لمعان", "انعكاس")),
            EffectThemeCollection(27, "reverse_motion", "الحركة العكسية", "Reverse Motion", setOf(EffectCategory.MOTION_SHAKE, EffectCategory.TRANSITION), setOf("reverse", "rewind", "out", "pull", "back", "echo", "عكس", "ترجيع", "تبعيد")),
            EffectThemeCollection(28, "shake_pulse", "الاهتزاز والنبض", "Shake & Pulse", setOf(EffectCategory.MOTION_SHAKE, EffectCategory.ADS_PROMO), setOf("shake", "pulse", "beat", "pump", "bounce", "tremor", "اهتزاز", "نبض", "إيقاع")),
            EffectThemeCollection(29, "retro", "الطابع القديم Retro", "Retro & Vintage", setOf(EffectCategory.CINEMATIC, EffectCategory.FILTER_LUT), setOf("retro", "vintage", "old", "sepia", "polaroid", "kodak", "fuji", "warm", "ريترو", "كلاسيك", "قديم")),
            EffectThemeCollection(30, "adv_cinema_motion", "الحركة السينمائية المتقدمة", "Advanced Cinema Motion", setOf(EffectCategory.CAMERA_ZOOM, EffectCategory.THREE_D, EffectCategory.MOTION_SHAKE), setOf("whip", "pan", "dolly", "orbit", "pendulum", "parallax", "swing", "drift", "سحب", "كاميرا", "عمق"))
        )

        fun resolvePresets(theme: EffectThemeCollection, allPresets: List<EffectPreset>): List<EffectPreset> {
            val matched = allPresets.filter { theme.matches(it) }
            if (matched.size >= 4) return matched
            // Fallback to its primary category list without duplicating any item
            return (matched + allPresets.filter { it.category in theme.categories }).distinctBy { it.id }
        }
    }
}
