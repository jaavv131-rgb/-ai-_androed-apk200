package com.example.video

enum class TextTemplateCategory(
    val key: String,
    val arabicName: String,
    val englishName: String
) {
    CINEMATIC("cinematic", "سينمائية", "Cinematic"),
    GOLD_SILVER("gold_silver", "ذهبية وفضية", "Gold & Silver"),
    NEON_GLOW("neon_glow", "نيون مضيئة", "Neon Glow"),
    THREE_D("three_d", "ثلاثية الأبعاد 3D", "3D Text"),
    FIRE_SMOKE("fire_smoke", "نارية ودخانية", "Fire & Smoke"),
    ANIMATED("animated", "كتابة متحركة", "Animated"),
    LUXURY_ROYAL("luxury_royal", "فخمة وملكية", "Luxury & Royal"),
    GAMING("gaming", "Gaming وألعاب", "Gaming"),
    MUSIC_LYRICS("music_lyrics", "أغاني وموسيقى", "Music & Lyrics"),
    SUBTITLES("subtitles", "ترجمة Subtitles", "Subtitles"),
    INTRO_TITLES("intro_titles", "عناوين افتتاحية", "Intro Titles"),
    NAMES_LOGOS("names_logos", "أسماء وشعارات", "Names & Logos"),
    ORNATE_ARABIC("ornate_arabic", "عربية مزخرفة", "Ornate Arabic"),
    PRO_ENGLISH("pro_english", "إنجليزية احترافية", "Pro English"),
    SOCIAL_MEDIA("social_media", "سوشيال ميديا", "Social Media"),
    QUOTES("quotes", "اقتباسات وعبارات", "Quotes"),
    LIGHT_EFFECT("light_effect", "بتأثيرات ضوئية", "Light Effects"),
    THREE_D_ANIMATED("three_d_animated", "متحركة 3D", "3D Animated"),
    FILM_ADS("film_ads", "أفلام وإعلانات", "Film & Ads"),
    BEAT_SYNC("beat_sync", "متزامنة مع الموسيقى", "Beat Sync");

    fun label(isEnglish: Boolean): String = if (isEnglish) englishName else arabicName

    companion object {
        fun fromKey(key: String?): TextTemplateCategory? = entries.firstOrNull { it.key == key }
    }
}

/**
 * CapCut-style editable text template library with 100 distinct styled text objects across
 * all 20 requested categories. Preserves the original 12 template IDs (`tpl_cinema`..`tpl_rtl_promo`).
 * Every template produces a real editable [TextOverlayItem], never a static image.
 */
object TextTemplateCatalog {
    private fun tpl(
        id: String,
        cat: TextTemplateCategory,
        ar: String,
        en: String,
        sampleAr: String,
        sampleEn: String,
        font: String,
        anim: TextAnimationStyle,
        fg: Long,
        bg: Long,
        stroke: Long = 0xFF000000L,
        strokeW: Float = 0f,
        size: Float = 26f,
        spacing: Float = 0f,
        bold: Boolean = true,
        shadow: Long = 0xCC000000L,
        shadowR: Float = 4f,
        animSpeed: Float = 1f,
        durMs: Long = 3000L,
        beatSync: Boolean = false
    ) = TextStyleTemplate(
        id = id,
        nameAr = ar,
        nameEn = en,
        sampleTextAr = sampleAr,
        fontKey = font,
        animation = anim,
        textColorHex = fg,
        bgColorHex = bg,
        strokeColorHex = stroke,
        strokeWidth = strokeW,
        fontSizeSp = size,
        letterSpacing = spacing,
        isBold = bold,
        category = cat,
        sampleTextEn = sampleEn,
        shadowColorHex = shadow,
        shadowRadius = shadowR,
        animSpeed = animSpeed,
        durationMs = durMs,
        isBeatSynced = beatSync
    )

    val templates: List<TextStyleTemplate> = listOf(
        // 1. CINEMATIC (5)
        tpl("tpl_cinema", TextTemplateCategory.CINEMATIC, "عنوان سينمائي", "Cinema Title", "بداية القصة", "THE BEGINNING", "CAIRO", TextAnimationStyle.CINEMATIC_TITLE, 0xFFF8FAFCL, 0x00000000L, 0xFF000000L, 0.8f, 30f, 0.14f, shadowR = 10f),
        tpl("tpl_cinema_wide", TextTemplateCategory.CINEMATIC, "شاشة عريضة", "Widescreen", "الفصل الأول", "CHAPTER ONE", "EL_MESSIRI", TextAnimationStyle.CINEMATIC_TRACKING, 0xFFE2E8F0L, 0x00000000L, 0xFF020617L, 0.5f, 28f, 0.24f, shadowR = 12f),
        tpl("tpl_cinema_noir", TextTemplateCategory.CINEMATIC, "نوار داكن", "Noir Credit", "في الظلال", "IN THE SHADOWS", "CINZEL", TextAnimationStyle.FADE_IN_OUT, 0xFFF1F5F9L, 0xCC020617L, 0xFF334155L, 0.6f, 26f, 0.18f, shadowR = 8f),
        tpl("tpl_cinema_epic", TextTemplateCategory.CINEMATIC, "ملحمي درامي", "Epic Drama", "رحلة المجد", "EPIC JOURNEY", "KUFI", TextAnimationStyle.GLOW_SHADOW, 0xFFFEF3C7L, 0x00000000L, 0xFF451A03L, 1.1f, 32f, 0.12f, shadow = 0xDD000000L, shadowR = 14f),
        tpl("tpl_cinema_doc", TextTemplateCategory.CINEMATIC, "وثائقي أنيق", "Documentary", "دمشق • 2026", "DAMASCUS • 2026", "IBM_PLEX_AR", TextAnimationStyle.FADE_UP, 0xFFFFFFFFL, 0x99090D16L, 0xFF10B981L, 0.4f, 22f, 0.16f, bold = false, shadowR = 4f),

        // 2. GOLD & SILVER (5)
        tpl("tpl_3d_gold", TextTemplateCategory.GOLD_SILVER, "مجسّم ذهبي 3D", "3D Gold", "شام الإبداع", "GOLDEN ERA", "NASKH", TextAnimationStyle.THREE_D_EXTRUDE, 0xFFFBBF24L, 0x00000000L, 0xFF78350FL, 1.4f, 32f, shadow = 0xEE451A03L, shadowR = 10f),
        tpl("tpl_gold_metal", TextTemplateCategory.GOLD_SILVER, "ذهب معدني", "Metallic Gold", "النسخة الذهبية", "GOLD EDITION", "EL_MESSIRI", TextAnimationStyle.GOLD_METALLIC, 0xFFFDE68AL, 0x551C1404L, 0xFF92400EL, 1.2f, 30f, shadow = 0xCCF59E0BL, shadowR = 12f),
        tpl("tpl_silver_chrome", TextTemplateCategory.GOLD_SILVER, "فضي كروم", "Chrome Silver", "أناقة فضية", "SILVER LINE", "MONTSERRAT", TextAnimationStyle.GLOW_SHADOW, 0xFFE2E8F0L, 0x440F172AL, 0xFF475569L, 1.3f, 29f, 0.12f, shadow = 0xCC94A3B8L, shadowR = 10f),
        tpl("tpl_rose_gold", TextTemplateCategory.GOLD_SILVER, "ذهب وردي", "Rose Gold", "لمسة ناعمة", "ROSE GOLD", "PLAYFAIR", TextAnimationStyle.FADE_IN_OUT, 0xFFFBCFE8L, 0x442A0F1CL, 0xFF9D174DL, 1.0f, 28f, 0.08f, shadow = 0xCCF472B6L, shadowR = 10f),
        tpl("tpl_platinum", TextTemplateCategory.GOLD_SILVER, "بلاتيني لامع", "Platinum", "بريميوم", "PLATINUM VIP", "CINZEL", TextAnimationStyle.CINEMATIC_TRACKING, 0xFFF8FAFCL, 0x66111827L, 0xFFCBD5E1L, 0.9f, 27f, 0.2f, shadow = 0xBBE2E8F0L, shadowR = 11f),

        // 3. NEON GLOW (5)
        tpl("tpl_neon", TextTemplateCategory.NEON_GLOW, "نيون متوهج", "Neon Glow", "عرض خاص", "SHAM NEON", "CAIRO", TextAnimationStyle.NEON_GLOW, 0xFF34D399L, 0x6606211AL, 0xFF064E3BL, 1.0f, 28f, shadow = 0xFF00E676L, shadowR = 16f),
        tpl("tpl_neon_cyan", TextTemplateCategory.NEON_GLOW, "نيون سماوي", "Cyber Cyan", "بث مباشر", "LIVE NOW", "ORBITRON", TextAnimationStyle.NEON_GLOW, 0xFF22D3EEL, 0x55041B24L, 0xFF0891B2L, 1.1f, 28f, 0.1f, shadow = 0xFF06B6D4L, shadowR = 16f),
        tpl("tpl_neon_pink", TextTemplateCategory.NEON_GLOW, "نيون وردي", "Laser Pink", "ليلة المدينة", "NIGHT VIBE", "AUDIOWIDE", TextAnimationStyle.NEON_GLOW, 0xFFF472B6L, 0x55220518L, 0xFFBE185DL, 1.0f, 28f, 0.08f, shadow = 0xFFEC4899L, shadowR = 16f),
        tpl("tpl_neon_lime", TextTemplateCategory.NEON_GLOW, "نيون أخضر فاقع", "Acid Emerald", "طاقة قصوى", "MAX POWER", "CHANGA", TextAnimationStyle.BOUNCE_POP, 0xFF00E676L, 0x77021A0EL, 0xFF004D29L, 1.3f, 30f, shadow = 0xFF00E676L, shadowR = 18f),
        tpl("tpl_neon_violet", TextTemplateCategory.NEON_GLOW, "نيون بنفسجي", "Electric Violet", "أجواء سهرة", "SYNTHWAVE", "SPACE_GROTESK", TextAnimationStyle.GLOW_SHADOW, 0xFFC084FCL, 0x5518062EL, 0xFF6B21A8L, 1.1f, 28f, 0.08f, shadow = 0xFFA855F7L, shadowR = 16f),

        // 4. THREE D (5)
        tpl("tpl_3d_block", TextTemplateCategory.THREE_D, "كتلة ثلاثية", "3D Block", "قوة التصميم", "3D BLOCK", "LALEZAR", TextAnimationStyle.THREE_D_EXTRUDE, 0xFFFFFFFFL, 0x00000000L, 0xFF0F172AL, 2.4f, 34f, shadow = 0xFF10B981L, shadowR = 6f),
        tpl("tpl_3d_shade", TextTemplateCategory.THREE_D, "ظل هندسي 3D", "Bungee 3D", "عنوان بارز", "MEGA TITLE", "BUNGEE_SHADE", TextAnimationStyle.THREE_D_EXTRUDE, 0xFF38BDF8L, 0x00000000L, 0xFF0C4A6EL, 1.2f, 30f, shadow = 0xFF020617L, shadowR = 8f),
        tpl("tpl_3d_red", TextTemplateCategory.THREE_D, "أحمر مجسّم", "Crimson 3D", "تحذير مهم", "WATCH OUT", "CHANGA", TextAnimationStyle.THREE_D_EXTRUDE, 0xFFEF4444L, 0x00000000L, 0xFF450A0AL, 2.2f, 32f, shadow = 0xFF000000L, shadowR = 10f),
        tpl("tpl_3d_emerald", TextTemplateCategory.THREE_D, "زمردي ثلاثي", "Emerald 3D", "شام ستوديو", "SHAM 3D", "KUFI", TextAnimationStyle.THREE_D_EXTRUDE, 0xFF10B981L, 0x00000000L, 0xFF022C22L, 2.0f, 31f, shadow = 0xFF000000L, shadowR = 10f),
        tpl("tpl_3d_yellow", TextTemplateCategory.THREE_D, "أصفر بارز", "Bold Yellow 3D", "مفاجأة اليوم", "BIG DROP", "BEBAS_NEUE", TextAnimationStyle.THREE_D_EXTRUDE, 0xFFFACC15L, 0x00000000L, 0xFF1E293BL, 2.5f, 34f, 0.06f, shadow = 0xFF000000L, shadowR = 8f),

        // 5. FIRE & SMOKE (5)
        tpl("tpl_fire", TextTemplateCategory.FIRE_SMOKE, "عنوان ناري", "Fire Title", "لحظة حماس", "ON FIRE", "CAIRO", TextAnimationStyle.FIRE_TEXT, 0xFFFB923CL, 0x00000000L, 0xFF7F1D1DL, 1.6f, 30f, shadow = 0xFFEA580CL, shadowR = 16f),
        tpl("tpl_fire_blaze", TextTemplateCategory.FIRE_SMOKE, "لهب مشتعل", "Inferno Blaze", "طاقة نارية", "INFERNO", "LALEZAR", TextAnimationStyle.FIRE_TEXT, 0xFFFDE047L, 0x00000000L, 0xFF991B1BL, 2.2f, 34f, shadow = 0xFFDC2626L, shadowR = 18f),
        tpl("tpl_smoke_mist", TextTemplateCategory.FIRE_SMOKE, "دخان غامض", "Smoke Mist", "وسط الضباب", "INTO SMOKE", "EL_MESSIRI", TextAnimationStyle.FADE_IN_OUT, 0xFFD1D5DBL, 0x44111827L, 0xFF374151L, 0.8f, 28f, 0.14f, shadow = 0xCC9CA3AFL, shadowR = 16f),
        tpl("tpl_ember_glow", TextTemplateCategory.FIRE_SMOKE, "جمر متوهج", "Glowing Ember", "شرارة البداية", "FIRST SPARK", "CHANGA", TextAnimationStyle.GLOW_SHADOW, 0xFFFDBA74L, 0x551F0904L, 0xFF7C2D12L, 1.4f, 29f, shadow = 0xFFF97316L, shadowR = 14f),
        tpl("tpl_ice", TextTemplateCategory.FIRE_SMOKE, "عنوان جليدي", "Ice Title", "شتاء هادئ", "FROZEN MIST", "ALMARAI", TextAnimationStyle.ICE_TEXT, 0xFFBAE6FDL, 0x440C4A6EL, 0xFF0369A1L, 1.0f, 28f, shadow = 0xFF38BDF8L, shadowR = 14f),

        // 6. ANIMATED (5)
        tpl("tpl_typewriter", TextTemplateCategory.ANIMATED, "آلة كاتبة", "Typewriter", "اكتب فكرتك هنا...", "Type your story...", "TAJAWAL", TextAnimationStyle.TYPEWRITER, 0xFFF8FAFCL, 0xCC0F172AL, 0xFF10B981L, 0.4f, 22f, shadowR = 4f),
        tpl("tpl_wave", TextTemplateCategory.ANIMATED, "موجة ناعمة", "Wave Float", "ذكريات جميلة", "Sweet Dreams", "NASKH", TextAnimationStyle.WAVE_FLOAT, 0xFFFCE7F3L, 0x00000000L, 0xFF831843L, 0.9f, 26f, shadow = 0xCCF472B6L, shadowR = 10f),
        tpl("tpl_glitch", TextTemplateCategory.ANIMATED, "نص جليتش", "Glitch Text", "تحديث جديد", "SYSTEM GLITCH", "CAIRO", TextAnimationStyle.GLITCH_TEXT, 0xFFF8FAFCL, 0x99020617L, 0xFF06B6D4L, 1.2f, 27f, shadow = 0xFFEF4444L, shadowR = 8f),
        tpl("tpl_letter_fly", TextTemplateCategory.ANIMATED, "تطاير الحروف", "Letter Fly", "أهلاً بكم", "WELCOME ALL", "READEX_PRO", TextAnimationStyle.LETTER_FLY, 0xFFA7F3D0L, 0x00000000L, 0xFF064E3BL, 1.0f, 29f, animSpeed = 1.2f),
        tpl("tpl_burst", TextTemplateCategory.ANIMATED, "انفجار حيوي", "Burst Pop", "مفاجأة!", "SURPRISE!", "MARHEY", TextAnimationStyle.EXPLODE_SCATTER, 0xFFFDE047L, 0x00000000L, 0xFF000000L, 2.0f, 32f, animSpeed = 1.3f),

        // 7. LUXURY & ROYAL (5)
        tpl("tpl_royal_crown", TextTemplateCategory.LUXURY_ROYAL, "تاج ملكي", "Royal Crown", "مجموعة ملكية", "ROYAL SUITE", "THULUTH", TextAnimationStyle.GOLD_METALLIC, 0xFFFCD34DL, 0x88140E02L, 0xFF78350FL, 1.0f, 34f, shadow = 0xDDF59E0BL, shadowR = 12f),
        tpl("tpl_luxury_serif", TextTemplateCategory.LUXURY_ROYAL, "فاخر كلاسيكي", "Haute Serif", "إصدار محدود", "LIMITED EDITION", "PLAYFAIR", TextAnimationStyle.CINEMATIC_TRACKING, 0xFFFEF9C3L, 0x9908080AL, 0xFFD4AF37L, 0.7f, 28f, 0.16f, shadowR = 8f),
        tpl("tpl_velvet_emerald", TextTemplateCategory.LUXURY_ROYAL, "زمرد مخملي", "Velvet Emerald", "الفخامة الشامية", "ELITE CLASS", "EL_MESSIRI", TextAnimationStyle.FADE_IN_OUT, 0xFFFDE68AL, 0xCC022C22L, 0xFF10B981L, 0.8f, 27f, 0.08f, shadowR = 8f),
        tpl("tpl_obsidian_vip", TextTemplateCategory.LUXURY_ROYAL, "أوبسيديان VIP", "Obsidian VIP", "حصرياً للأعضاء", "VIP ACCESS", "CINZEL", TextAnimationStyle.GLOW_SHADOW, 0xFFFFFFFFL, 0xDD09090BL, 0xFFFBBF24L, 1.1f, 26f, 0.22f, shadow = 0x88FBBF24L, shadowR = 10f),
        tpl("tpl_marble_chic", TextTemplateCategory.LUXURY_ROYAL, "رخامي راقي", "Chic Marble", "ذوق رفيع", "SIGNATURE", "SCHEHERAZADE", TextAnimationStyle.FADE_UP, 0xFF0F172AL, 0xEEF8FAFCL, 0xFF94A3B8L, 0.5f, 30f, shadowR = 3f),

        // 8. GAMING (5)
        tpl("tpl_game_victory", TextTemplateCategory.GAMING, "نصر الأبطال", "Victory Banner", "انتصار ساحق!", "VICTORY ROYALE", "BANGERS", TextAnimationStyle.BOUNCE_POP, 0xFFFACC15L, 0xAA1E1B4BL, 0xFF000000L, 2.8f, 34f, 0.05f, shadow = 0xFFF97316L, shadowR = 10f),
        tpl("tpl_game_kill", TextTemplateCategory.GAMING, "لقطة أسطورية", "Clutch Highlight", "لقطة خرافية!", "INSANE CLUTCH", "PERMANENT_MARKER", TextAnimationStyle.GLITCH_TEXT, 0xFF00E676L, 0x00000000L, 0xFF000000L, 2.6f, 32f, shadow = 0xFF00E676L, shadowR = 12f),
        tpl("tpl_game_cyber", TextTemplateCategory.GAMING, "سايبر ألعاب", "Cyber HUD", "المستوى التالي", "NEXT LEVEL", "ORBITRON", TextAnimationStyle.NEON_GLOW, 0xFF38BDF8L, 0xBB020617L, 0xFF06B6D4L, 1.2f, 27f, 0.12f, shadow = 0xFF06B6D4L, shadowR = 14f),
        tpl("tpl_game_stream", TextTemplateCategory.GAMING, "شعار ستريمر", "Streamer Tag", "بث يومي", "LIVE STREAM", "AUDIOWIDE", TextAnimationStyle.WORD_BY_WORD, 0xFFFFFFFFL, 0xCC7C3AEDL, 0xFF000000L, 1.5f, 25f, shadow = 0xFFA855F7L, shadowR = 12f),
        tpl("tpl_game_ko", TextTemplateCategory.GAMING, "ضربة قاضية", "K.O. Impact", "الضربة القاضية", "K.O.!!", "LALEZAR", TextAnimationStyle.EXPLODE_SCATTER, 0xFFEF4444L, 0x00000000L, 0xFFFDE047L, 2.4f, 36f, shadow = 0xFF000000L, shadowR = 12f),

        // 9. MUSIC & LYRICS (5)
        tpl("tpl_lyric_soft", TextTemplateCategory.MUSIC_LYRICS, "كلمات ناعمة", "Soft Lyrics", "يا ليل يا عين…", "Lost in the melody…", "LATEEF", TextAnimationStyle.FADE_IN_OUT, 0xFFF8FAFCL, 0x00000000L, 0xFF0F172AL, 0.6f, 30f, bold = false, shadow = 0xCC000000L, shadowR = 10f),
        tpl("tpl_lyric_karaoke", TextTemplateCategory.MUSIC_LYRICS, "كاريوكي حيوي", "Karaoke Pop", "غني مع اللحن", "Sing along now", "CAIRO", TextAnimationStyle.WORD_BY_WORD, 0xFFFDE047L, 0x88090D16L, 0xFF000000L, 1.8f, 26f, shadowR = 6f, beatSync = true),
        tpl("tpl_lyric_neon", TextTemplateCategory.MUSIC_LYRICS, "أغنية نيون", "Neon Verse", "صوتك يملي المكان", "Feel the rhythm", "TAJAWAL", TextAnimationStyle.NEON_GLOW, 0xFFF472B6L, 0x00000000L, 0xFF831843L, 0.8f, 27f, shadow = 0xFFEC4899L, shadowR = 14f),
        tpl("tpl_lyric_wave", TextTemplateCategory.MUSIC_LYRICS, "مقطع طربي", "Tarab Wave", "على أوتار العود", "Acoustic soul", "RUQAH", TextAnimationStyle.WAVE_FLOAT, 0xFFFEF3C7L, 0x00000000L, 0xFF451A03L, 0.7f, 29f, shadowR = 8f),
        tpl("tpl_lyric_minimal", TextTemplateCategory.MUSIC_LYRICS, "سبوتيفاي بسيط", "Minimal Lyric", "نفس الشعور كل يوم", "Same vibe every day", "READEX_PRO", TextAnimationStyle.FADE_UP, 0xFFFFFFFFL, 0x66000000L, 0x00000000L, 0f, 22f, shadowR = 4f),

        // 10. SUBTITLES (5)
        tpl("tpl_fade_sub", TextTemplateCategory.SUBTITLES, "ترجمة ناعمة", "Soft Sub", "ترجمة احترافية واضحة", "Clean readable subtitle", "TAJAWAL", TextAnimationStyle.FADE_IN_OUT, 0xFFFFFFFFL, 0xAA090D16L, 0xFF000000L, 0f, 20f, bold = false, shadowR = 3f),
        tpl("tpl_sub_yellow", TextTemplateCategory.SUBTITLES, "ترجمة سينما صفراء", "Cinema Yellow Sub", "كما لم ترَ من قبل", "Like never before", "ALMARAI", TextAnimationStyle.NONE, 0xFFFDE047L, 0x00000000L, 0xFF000000L, 2.0f, 22f, shadowR = 6f),
        tpl("tpl_sub_box", TextTemplateCategory.SUBTITLES, "صندوق ترجمة داكن", "Boxed Caption", "أهلاً بكم في الفيديو", "Welcome to the video", "IBM_PLEX_AR", TextAnimationStyle.FADE_UP, 0xFFF8FAFCL, 0xDD020617L, 0xFF1E293BL, 0.4f, 19f, bold = false, shadowR = 0f),
        tpl("tpl_sub_hormozi", TextTemplateCategory.SUBTITLES, "ترجمة ريلز بارزة", "Creator Bold Sub", "ركز على هذه النقطة!", "FOCUS ON THIS!", "CHANGA", TextAnimationStyle.WORD_BY_WORD, 0xFF00E676L, 0x00000000L, 0xFF000000L, 3.0f, 26f, shadowR = 8f),
        tpl("tpl_sub_white_pill", TextTemplateCategory.SUBTITLES, "شريط أبيض نقي", "White Pill Sub", "شرح خطوة بخطوة", "Step by step guide", "CAIRO", TextAnimationStyle.BOUNCE_POP, 0xFF090D16L, 0xEEFFFFFFL, 0x00000000L, 0f, 20f, shadowR = 2f),

        // 11. INTRO TITLES (5)
        tpl("tpl_intro_clean", TextTemplateCategory.INTRO_TITLES, "افتتاحية نظيفة", "Clean Intro", "أهلاً في قناتي", "WELCOME BACK", "READEX_PRO", TextAnimationStyle.SLIDE_RTL, 0xFFFFFFFFL, 0x00000000L, 0xFF00E676L, 0.8f, 32f, shadowR = 10f),
        tpl("tpl_intro_emerald", TextTemplateCategory.INTRO_TITLES, "افتتاحية شام", "Sham Intro", "فيديو جديد اليوم", "NEW EPISODE", "CAIRO", TextAnimationStyle.CINEMATIC_TITLE, 0xFF00E676L, 0xCC061014L, 0xFF10B981L, 0.8f, 30f, 0.1f, shadow = 0xFF00E676L, shadowR = 14f),
        tpl("tpl_intro_vlog", TextTemplateCategory.INTRO_TITLES, "مقدمة فلوق", "Vlog Intro", "يومي في دمشق", "A DAY WITH ME", "MARHEY", TextAnimationStyle.BOUNCE_POP, 0xFFFFFFFFL, 0x00000000L, 0xFFF59E0BL, 2.2f, 31f, shadowR = 8f),
        tpl("tpl_intro_tech", TextTemplateCategory.INTRO_TITLES, "مقدمة تقنية", "Tech Intro", "مراجعة شاملة", "FULL REVIEW", "SPACE_GROTESK", TextAnimationStyle.GLITCH_TEXT, 0xFF38BDF8L, 0x99020617L, 0xFF0284C7L, 1.0f, 29f, 0.08f, shadowR = 10f),
        tpl("tpl_intro_impact", TextTemplateCategory.INTRO_TITLES, "دخول قوي", "Punch Intro", "هل أنت مستعد؟", "ARE YOU READY?", "BEBAS_NEUE", TextAnimationStyle.EXPLODE_SCATTER, 0xFFFACC15L, 0x00000000L, 0xFF000000L, 2.8f, 36f, 0.08f, shadowR = 10f),

        // 12. NAMES & LOGOS (5)
        tpl("tpl_name_lower", TextTemplateCategory.NAMES_LOGOS, "بطاقة اسم", "Lower Third", "أحمد الشامي", "AHMAD AL-SHAMI", "CAIRO", TextAnimationStyle.SLIDE_RTL, 0xFFFFFFFFL, 0xCC064E3BL, 0xFF00E676L, 0.7f, 22f, shadowR = 4f),
        tpl("tpl_name_handle", TextTemplateCategory.NAMES_LOGOS, "معرّف حساب", "Social Handle", "@sham_ai_studio", "@sham_ai_studio", "JETBRAINS_MONO", TextAnimationStyle.TYPEWRITER, 0xFF34D399L, 0xAA080A0DL, 0xFF10B981L, 0.5f, 20f, shadowR = 4f),
        tpl("tpl_name_sig", TextTemplateCategory.NAMES_LOGOS, "توقيع فني", "Artist Signature", "Sham Studio", "Sham Studio", "PACIFICO", TextAnimationStyle.HANDWRITING, 0xFFFFFFFFL, 0x00000000L, 0xFF000000L, 0.6f, 30f, shadowR = 8f),
        tpl("tpl_name_brand", TextTemplateCategory.NAMES_LOGOS, "شعار علامة", "Brand Mark", "SHAM AI", "SHAM AI", "KUFI", TextAnimationStyle.CINEMATIC_TRACKING, 0xFFF8FAFCL, 0x00000000L, 0xFF00E676L, 0.6f, 32f, 0.2f, shadow = 0xAA00E676L, shadowR = 12f),
        tpl("tpl_name_credit", TextTemplateCategory.NAMES_LOGOS, "توقيع مخرج", "Directed By", "إخراج: شام AI", "DIRECTED BY SHAM", "MONTSERRAT", TextAnimationStyle.FADE_IN_OUT, 0xFFE2E8F0L, 0x00000000L, 0x00000000L, 0f, 18f, 0.26f, bold = false, shadowR = 4f),

        // 13. ORNATE ARABIC (5)
        tpl("tpl_ar_thuluth", TextTemplateCategory.ORNATE_ARABIC, "ثلث أصيل", "Royal Thuluth", "رمضان كريم", "رمضان كريم", "THULUTH", TextAnimationStyle.GOLD_METALLIC, 0xFFFCD34DL, 0x00000000L, 0xFF78350FL, 1.2f, 36f, shadow = 0xCCF59E0BL, shadowR = 12f),
        tpl("tpl_ar_diwani", TextTemplateCategory.ORNATE_ARABIC, "ديواني شامي", "Sham Diwani", "يا شامنا الجميلة", "يا شامنا الجميلة", "DIWANI", TextAnimationStyle.FADE_UP, 0xFFFEF3C7L, 0x00000000L, 0xFF451A03L, 0.8f, 34f, shadowR = 10f),
        tpl("tpl_ar_ruqaa", TextTemplateCategory.ORNATE_ARABIC, "رقعة أنيقة", "Classic Ruqaa", "كل عام وأنتم بخير", "كل عام وأنتم بخير", "RUQAH", TextAnimationStyle.HANDWRITING, 0xFFFFFFFFL, 0x6606211AL, 0xFF10B981L, 0.6f, 32f, shadowR = 8f),
        tpl("tpl_ar_kufi", TextTemplateCategory.ORNATE_ARABIC, "كوفي هندسي", "Geometric Kufi", "أصالة وإبداع", "أصالة وإبداع", "KUFI", TextAnimationStyle.CINEMATIC_TITLE, 0xFF34D399L, 0x00000000L, 0xFF022C22L, 1.2f, 33f, shadow = 0xAA00E676L, shadowR = 10f),
        tpl("tpl_ar_naskh", TextTemplateCategory.ORNATE_ARABIC, "نسخ بالتشكيل", "Calligraphy Naskh", "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", "SCHEHERAZADE", TextAnimationStyle.FADE_IN_OUT, 0xFFFDE68AL, 0x88090D16L, 0xFF78350FL, 0.6f, 30f, shadowR = 8f),

        // 14. PRO ENGLISH (5)
        tpl("tpl_en_bebas", TextTemplateCategory.PRO_ENGLISH, "عنوان مجلة", "Magazine Bold", "BEBOLD NOW", "BE BOLD NOW", "BEBAS_NEUE", TextAnimationStyle.CINEMATIC_TITLE, 0xFFFFFFFFL, 0x00000000L, 0xFF000000L, 1.5f, 36f, 0.1f, shadowR = 8f),
        tpl("tpl_en_mont", TextTemplateCategory.PRO_ENGLISH, "عصري نظيف", "Modern Clean", "CREATE MORE", "CREATE MORE", "MONTSERRAT", TextAnimationStyle.FADE_UP, 0xFFF8FAFCL, 0x00000000L, 0xFF0F172AL, 0.6f, 28f, 0.18f, shadowR = 6f),
        tpl("tpl_en_editorial", TextTemplateCategory.PRO_ENGLISH, "تحريري فاخر", "Editorial Chic", "Timeless Style", "Timeless Style", "PLAYFAIR", TextAnimationStyle.FADE_IN_OUT, 0xFFFEF9C3L, 0x00000000L, 0x00000000L, 0f, 31f, 0.05f, shadowR = 8f),
        tpl("tpl_en_grotesk", TextTemplateCategory.PRO_ENGLISH, "ستارت أب تقني", "Startup Grotesk", "BUILD FAST", "BUILD FAST", "SPACE_GROTESK", TextAnimationStyle.WORD_BY_WORD, 0xFF00E676L, 0xBB080A0DL, 0xFF00E676L, 0.5f, 27f, 0.08f, shadowR = 6f),
        tpl("tpl_en_script", TextTemplateCategory.PRO_ENGLISH, "كتابة ناعمة", "Brush Script", "Stay Inspired", "Stay Inspired", "PACIFICO", TextAnimationStyle.WAVE_FLOAT, 0xFFFBCFE8L, 0x00000000L, 0xFF831843L, 0.8f, 30f, shadowR = 8f),

        // 15. SOCIAL MEDIA (5)
        tpl("tpl_reels_pop", TextTemplateCategory.SOCIAL_MEDIA, "ريلز حيوي", "Reels Pop", "شاهد للنهاية!", "WATCH TILL END!", "CAIRO", TextAnimationStyle.BOUNCE_POP, 0xFFFDE047L, 0x00000000L, 0xFF000000L, 2.8f, 30f, shadowR = 8f),
        tpl("tpl_rtl_promo", TextTemplateCategory.SOCIAL_MEDIA, "بطاقة RTL", "RTL Banner", "اكتشف المزيد الآن", "LEARN MORE NOW", "ALMARAI", TextAnimationStyle.SLIDE_RTL, 0xFF0F172AL, 0xEE10B981L, 0xFF064E3BL, 0f, 24f, shadowR = 2f),
        tpl("tpl_social_follow", TextTemplateCategory.SOCIAL_MEDIA, "دعوة للمتابعة", "Follow CTA", "لا تنسَ المتابعة ❤️", "FOLLOW FOR MORE", "CHANGA", TextAnimationStyle.BOUNCE_POP, 0xFFFFFFFFL, 0xDDE11D48L, 0x00000000L, 0f, 23f, shadowR = 4f),
        tpl("tpl_social_pov", TextTemplateCategory.SOCIAL_MEDIA, "ستوري POV", "POV Tag", "لما تفتح شام AI:", "POV: Editing fast", "READEX_PRO", TextAnimationStyle.FADE_UP, 0xFF090D16L, 0xF2FFFFFFL, 0x00000000L, 0f, 21f, shadowR = 2f),
        tpl("tpl_social_save", TextTemplateCategory.SOCIAL_MEDIA, "احفظ الفيديو", "Save Reminder", "احفظه لوقت لاحق 🔖", "SAVE THIS POST", "TAJAWAL", TextAnimationStyle.WORD_BY_WORD, 0xFF00E676L, 0xDD0A0F12L, 0xFF00E676L, 0.8f, 22f, shadowR = 4f),

        // 16. QUOTES (5)
        tpl("tpl_quote_classic", TextTemplateCategory.QUOTES, "اقتباس أدبي", "Literary Quote", "«العلم نورٌ يضيء الدروب»", "“Knowledge lights the way”", "NASKH", TextAnimationStyle.FADE_IN_OUT, 0xFFF8FAFCL, 0x66020617L, 0x00000000L, 0f, 24f, bold = false, shadowR = 8f),
        tpl("tpl_quote_minimal", TextTemplateCategory.QUOTES, "حكمة بسيطة", "Minimal Quote", "ابدأ الآن، لا تنتظر الغد.", "Start today, not tomorrow.", "IBM_PLEX_AR", TextAnimationStyle.TYPEWRITER, 0xFFE2E8F0L, 0x00000000L, 0xFF000000L, 0.6f, 22f, shadowR = 6f),
        tpl("tpl_quote_gold", TextTemplateCategory.QUOTES, "اقتباس ذهبي", "Gold Wisdom", "«من سار على الدرب وصل»", "“Keep moving forward”", "EL_MESSIRI", TextAnimationStyle.GOLD_METALLIC, 0xFFFDE68AL, 0x77140E02L, 0xFF78350FL, 0.5f, 25f, shadowR = 8f),
        tpl("tpl_quote_poem", TextTemplateCategory.QUOTES, "بيت شعر", "Arabic Poetry", "وما نيلُ المطالبِ بالتمنّي", "Dream big, act bold", "LATEEF", TextAnimationStyle.FADE_UP, 0xFFFEF3C7L, 0x00000000L, 0xFF1E293BL, 0.6f, 30f, shadowR = 10f),
        tpl("tpl_quote_card", TextTemplateCategory.QUOTES, "بطاقة إلهام", "Inspire Card", "اصنع فرقاً كل يوم", "Make a difference daily", "TAJAWAL", TextAnimationStyle.FADE_IN_OUT, 0xFFFFFFFFL, 0xBB064E3BL, 0xFF34D399L, 0.6f, 22f, shadowR = 4f),

        // 17. LIGHT EFFECT (5)
        tpl("tpl_shadow", TextTemplateCategory.LIGHT_EFFECT, "ظل وتوهج", "Glow Shadow", "خبر عاجل", "BREAKING NEWS", "CAIRO", TextAnimationStyle.GLOW_SHADOW, 0xFFFFFFFFL, 0xCC991B1BL, 0xFF000000L, 0.6f, 25f, shadowR = 10f),
        tpl("tpl_light_sun", TextTemplateCategory.LIGHT_EFFECT, "شعاع شمس", "Sunbeam Glow", "صباح الأمل", "GOLDEN HOUR", "EL_MESSIRI", TextAnimationStyle.GLOW_SHADOW, 0xFFFEF08AL, 0x00000000L, 0xFFD97706L, 0.6f, 30f, shadow = 0xFFFBBF24L, shadowR = 18f),
        tpl("tpl_light_halo", TextTemplateCategory.LIGHT_EFFECT, "هالة ضوئية", "White Halo", "لحظة صفاء", "PURE LIGHT", "READEX_PRO", TextAnimationStyle.NEON_GLOW, 0xFFFFFFFFL, 0x00000000L, 0xFFCBD5E1L, 0.5f, 29f, 0.14f, shadow = 0xFFFFFFFFL, shadowR = 18f),
        tpl("tpl_light_aurora", TextTemplateCategory.LIGHT_EFFECT, "شفق قطبي", "Aurora Text", "جمال الطبيعة", "AURORA GLOW", "ALMARAI", TextAnimationStyle.NEON_GLOW, 0xFF6EE7B7L, 0x33042F2EL, 0xFF0EA5E9L, 0.8f, 28f, shadow = 0xFF2DD4BFL, shadowR = 16f),
        tpl("tpl_light_flash", TextTemplateCategory.LIGHT_EFFECT, "وميض فلاش", "Flash Bloom", "انطلاق!", "FLASH IN", "BEBAS_NEUE", TextAnimationStyle.EXPLODE_SCATTER, 0xFFFFFFFFL, 0x00000000L, 0xFF38BDF8L, 1.0f, 34f, 0.12f, shadow = 0xFFFFFFFFL, shadowR = 20f),

        // 18. THREE D ANIMATED (5)
        tpl("tpl_3da_spin", TextTemplateCategory.THREE_D_ANIMATED, "قفزة ثلاثية 3D", "3D Bounce", "عرض مذهل", "EPIC 3D", "LALEZAR", TextAnimationStyle.THREE_D_EXTRUDE, 0xFF00E676L, 0x00000000L, 0xFF022C22L, 2.2f, 34f, shadow = 0xFF000000L, shadowR = 10f, animSpeed = 1.4f),
        tpl("tpl_3da_fly", TextTemplateCategory.THREE_D_ANIMATED, "حروف 3D طائرة", "3D Fly In", "المستقبل الآن", "FUTURE 3D", "ORBITRON", TextAnimationStyle.LETTER_FLY, 0xFF38BDF8L, 0x00000000L, 0xFF0C4A6EL, 2.0f, 30f, 0.08f, shadow = 0xFF020617L, shadowR = 12f, animSpeed = 1.3f),
        tpl("tpl_3da_gold_wave", TextTemplateCategory.THREE_D_ANIMATED, "ذهبي 3D عائم", "3D Gold Float", "تميز بلا حدود", "TOP TIER", "BUNGEE_SHADE", TextAnimationStyle.WAVE_FLOAT, 0xFFFBBF24L, 0x00000000L, 0xFF78350FL, 1.2f, 30f, shadow = 0xFF000000L, shadowR = 10f, animSpeed = 1.2f),
        tpl("tpl_3da_pop", TextTemplateCategory.THREE_D_ANIMATED, "كوميك 3D", "Comic 3D Pop", "رائع جداً!", "AWESOME!", "BANGERS", TextAnimationStyle.BOUNCE_POP, 0xFFFB7185L, 0x00000000L, 0xFF000000L, 2.6f, 35f, shadow = 0xFFFDE047L, shadowR = 6f, animSpeed = 1.4f),
        tpl("tpl_3da_glitch", TextTemplateCategory.THREE_D_ANIMATED, "جليتش 3D", "3D Glitch", "وضع احترافي", "PRO MODE", "AUDIOWIDE", TextAnimationStyle.GLITCH_TEXT, 0xFFF8FAFCL, 0x00000000L, 0xFF10B981L, 2.0f, 30f, shadow = 0xFFEC4899L, shadowR = 10f, animSpeed = 1.5f),

        // 19. FILM & ADS (5)
        tpl("tpl_ad_sale", TextTemplateCategory.FILM_ADS, "تخفيضات كبرى", "Mega Sale", "خصم 50% اليوم", "50% OFF TODAY", "LALEZAR", TextAnimationStyle.BOUNCE_POP, 0xFFFFFFFFL, 0xEEDC2626L, 0xFFFDE047L, 1.6f, 31f, shadowR = 6f),
        tpl("tpl_ad_soon", TextTemplateCategory.FILM_ADS, "قريباً في السينما", "Coming Soon", "قريباً جداً", "COMING SOON", "CINZEL", TextAnimationStyle.CINEMATIC_TRACKING, 0xFFFFFFFFL, 0x00000000L, 0xFF000000L, 0.8f, 29f, 0.28f, shadowR = 12f),
        tpl("tpl_ad_product", TextTemplateCategory.FILM_ADS, "إعلان منتج", "Product Launch", "الإصدار الجديد", "THE NEW LAUNCH", "MONTSERRAT", TextAnimationStyle.FADE_UP, 0xFF090D16L, 0xEE00E676L, 0x00000000L, 0f, 25f, 0.1f, shadowR = 4f),
        tpl("tpl_ad_trailer", TextTemplateCategory.FILM_ADS, "تريلر فيلم", "Film Trailer", "قصة لا تُنسى", "AN EPIC TALE", "EL_MESSIRI", TextAnimationStyle.CINEMATIC_TITLE, 0xFFFBBF24L, 0x00000000L, 0xFF000000L, 1.4f, 32f, 0.18f, shadowR = 14f),
        tpl("tpl_ad_order", TextTemplateCategory.FILM_ADS, "اطلب الآن", "Order Now", "اطلب الآن — توصيل مجاني", "ORDER NOW", "CAIRO", TextAnimationStyle.SLIDE_RTL, 0xFFFFFFFFL, 0xEE047857L, 0xFFFDE047L, 0.8f, 22f, shadowR = 4f),

        // 20. BEAT SYNC (5)
        tpl("tpl_beat_drop", TextTemplateCategory.BEAT_SYNC, "ضربة إيقاع", "Beat Drop", "1 • 2 • 3 انطلق!", "DROP THE BEAT", "BEBAS_NEUE", TextAnimationStyle.BOUNCE_POP, 0xFF00E676L, 0x00000000L, 0xFF000000L, 2.8f, 36f, 0.06f, shadow = 0xFF00E676L, shadowR = 14f, animSpeed = 1.6f, durMs = 1500L, beatSync = true),
        tpl("tpl_beat_flash", TextTemplateCategory.BEAT_SYNC, "نبضة سريعة", "Pulse Flash", "إيقاع!", "FEEL IT!", "CHANGA", TextAnimationStyle.EXPLODE_SCATTER, 0xFFFFFFFFL, 0x00000000L, 0xFFEC4899L, 2.2f, 33f, shadow = 0xFFEC4899L, shadowR = 16f, animSpeed = 1.8f, durMs = 1200L, beatSync = true),
        tpl("tpl_beat_word", TextTemplateCategory.BEAT_SYNC, "كلمة مع الإيقاع", "Beat Word", "سريع • قوي • احترافي", "FAST • BOLD • PRO", "READEX_PRO", TextAnimationStyle.WORD_BY_WORD, 0xFFFDE047L, 0x00000000L, 0xFF000000L, 2.4f, 29f, shadowR = 8f, animSpeed = 1.5f, durMs = 2000L, beatSync = true),
        tpl("tpl_beat_bass", TextTemplateCategory.BEAT_SYNC, "باس نيون", "Bass Neon", "ارفع الصوت 🔊", "TURN IT UP", "AUDIOWIDE", TextAnimationStyle.NEON_GLOW, 0xFF22D3EEL, 0x55020617L, 0xFF06B6D4L, 1.4f, 30f, shadow = 0xFF06B6D4L, shadowR = 16f, animSpeed = 1.7f, durMs = 1600L, beatSync = true),
        tpl("tpl_beat_glitch", TextTemplateCategory.BEAT_SYNC, "إيقاع جليتش", "Sync Glitch", "بوم!", "BOOM!", "PERMANENT_MARKER", TextAnimationStyle.GLITCH_TEXT, 0xFFFB923CL, 0x00000000L, 0xFF000000L, 2.6f, 35f, shadow = 0xFFEF4444L, shadowR = 12f, animSpeed = 1.8f, durMs = 1200L, beatSync = true)
    )

    fun byCategory(category: TextTemplateCategory?): List<TextStyleTemplate> =
        if (category == null) templates else templates.filter { it.category == category }

    fun search(query: String, category: TextTemplateCategory? = null): List<TextStyleTemplate> {
        val base = byCategory(category)
        val q = query.trim().lowercase()
        if (q.isEmpty()) return base
        return base.filter {
            it.nameAr.lowercase().contains(q) ||
                it.nameEn.lowercase().contains(q) ||
                it.sampleTextAr.lowercase().contains(q) ||
                it.sampleTextEn.lowercase().contains(q) ||
                it.category.arabicName.lowercase().contains(q) ||
                it.category.englishName.lowercase().contains(q)
        }
    }
}
