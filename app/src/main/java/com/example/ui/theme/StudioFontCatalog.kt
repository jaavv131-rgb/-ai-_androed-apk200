package com.example.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class StudioFontCategory(
    val key: String,
    val arabicName: String,
    val englishName: String,
    val isArabic: Boolean
) {
    AR_MODERN("ar_modern", "عربية حديثة", "Modern Arabic", true),
    AR_CLASSIC("ar_classic", "عربية كلاسيكية", "Classic Arabic", true),
    AR_ORNATE("ar_ornate", "عربية مزخرفة", "Ornate Arabic", true),
    AR_BOLD("ar_bold", "عربية عريضة", "Bold Arabic", true),
    AR_CINEMATIC("ar_cinematic", "عربية سينمائية", "Cinematic Arabic", true),
    EN_PRO("en_pro", "إنجليزية احترافية", "Pro English", false),
    GAMING("gaming", "خطوط Gaming", "Gaming", false),
    TECH_FUTURE("tech_future", "تقنية ومستقبلية", "Tech & Future", false),
    HANDWRITTEN("handwritten", "يدوية وفنية", "Handwritten", false),
    THREE_D("three_d", "ثلاثية الأبعاد", "3D Display", false),
    LUXURY_AD("luxury_ad", "فخمة وإعلانية", "Luxury & Ad", false);

    fun label(isEnglish: Boolean): String = if (isEnglish) englishName else arabicName

    companion object {
        fun fromKey(key: String?): StudioFontCategory? = entries.firstOrNull { it.key == key }
    }
}

data class StudioFontEntry(
    val key: String,
    val displayNameAr: String,
    val displayNameEn: String,
    val category: StudioFontCategory,
    @FontRes val fontResId: Int? = null,
    val customFilePath: String? = null,
    val supportsTashkeel: Boolean = false,
    val sampleAr: String = "شام AI — بِسْمِ اللَّهِ — إبداعٌ لا حدودَ له",
    val sampleEn: String = "SHAM AI — Cinematic Studio 2026"
) {
    val isCustom: Boolean get() = customFilePath != null
    val defaultSample: String get() = if (category.isArabic || isCustom) sampleAr else sampleEn
    fun label(isEnglish: Boolean): String = if (isEnglish) displayNameEn else displayNameAr
}

/**
 * Unified offline font catalog combining all 28 bundled Google Fonts across the 11 requested
 * categories plus user-imported .ttf/.otf fonts from [CustomFontStore].
 */
object StudioFontCatalog {
    private const val PREFS_NAME = "sham_studio_font_prefs"
    private const val KEY_FAVORITES = "favorite_font_keys"

    private val composeFamilyCache = ConcurrentHashMap<String, FontFamily>()
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    val bundledFonts: List<StudioFontEntry> = listOf(
        // 1. Arabic Modern
        StudioFontEntry("CAIRO", "القاهرة الحديث", "Cairo", StudioFontCategory.AR_MODERN, R.font.cairo, supportsTashkeel = true),
        StudioFontEntry("TAJAWAL", "تجوّل العصري", "Tajawal", StudioFontCategory.AR_MODERN, R.font.tajawal, supportsTashkeel = true),
        StudioFontEntry("ALMARAI", "المراعي الواضح", "Almarai", StudioFontCategory.AR_MODERN, R.font.almarai, supportsTashkeel = true),
        StudioFontEntry("READEX_PRO", "ريدكس برو", "Readex Pro", StudioFontCategory.AR_MODERN, R.font.readex_pro, supportsTashkeel = true),
        StudioFontEntry("IBM_PLEX_AR", "آي بي إم عربي", "IBM Plex Arabic", StudioFontCategory.AR_MODERN, R.font.ibm_plex_sans_arabic, supportsTashkeel = true),

        // 2. Arabic Classic
        StudioFontEntry("NASKH", "النسخ الأميري", "Amiri Naskh", StudioFontCategory.AR_CLASSIC, R.font.amiri, supportsTashkeel = true),
        StudioFontEntry("SCHEHERAZADE", "شهرزاد الكلاسيكي", "Scheherazade New", StudioFontCategory.AR_CLASSIC, R.font.scheherazade_new, supportsTashkeel = true),
        StudioFontEntry("LATEEF", "لطيف التقليدي", "Lateef", StudioFontCategory.AR_CLASSIC, R.font.lateef, supportsTashkeel = true),

        // 3. Arabic Ornate
        StudioFontEntry("THULUTH", "الثلث المزخرف", "Rakkas Thuluth", StudioFontCategory.AR_ORNATE, R.font.rakkas, supportsTashkeel = true),
        StudioFontEntry("DIWANI", "الديواني الفني", "Mirza Diwani", StudioFontCategory.AR_ORNATE, R.font.mirza, supportsTashkeel = true),
        StudioFontEntry("RUQAH", "الرقعة الشامية", "Aref Ruqaa", StudioFontCategory.AR_ORNATE, R.font.aref_ruqaa, supportsTashkeel = true),

        // 4. Arabic Bold
        StudioFontEntry("LALEZAR", "لاليزار العريض", "Lalezar", StudioFontCategory.AR_BOLD, R.font.lalezar, supportsTashkeel = false),
        StudioFontEntry("CHANGA", "شانغا القوي", "Changa", StudioFontCategory.AR_BOLD, R.font.changa, supportsTashkeel = true),
        StudioFontEntry("MARHEY", "مرحي الجريء", "Marhey", StudioFontCategory.AR_BOLD, R.font.marhey, supportsTashkeel = false),

        // 5. Arabic Cinematic
        StudioFontEntry("EL_MESSIRI", "المسيري السينمائي", "El Messiri", StudioFontCategory.AR_CINEMATIC, R.font.el_messiri, supportsTashkeel = true),
        StudioFontEntry("KUFI", "ريم كوفي", "Reem Kufi", StudioFontCategory.AR_CINEMATIC, R.font.reem_kufi, supportsTashkeel = true),

        // 6. Pro English
        StudioFontEntry("MONTSERRAT", "مونتسيرات", "Montserrat", StudioFontCategory.EN_PRO, R.font.montserrat),
        StudioFontEntry("SPACE_GROTESK", "سبيس غروتيسك", "Space Grotesk", StudioFontCategory.EN_PRO, R.font.space_grotesk),
        StudioFontEntry("BEBAS_NEUE", "بيباس نوي", "Bebas Neue", StudioFontCategory.EN_PRO, R.font.bebas_neue),

        // 7. Gaming
        StudioFontEntry("BANGERS", "بانغرز ألعاب", "Bangers", StudioFontCategory.GAMING, R.font.bangers, sampleEn = "LEVEL UP • VICTORY!"),
        StudioFontEntry("PERMANENT_MARKER", "ماركر حماسي", "Permanent Marker", StudioFontCategory.GAMING, R.font.permanent_marker, sampleEn = "HEADSHOT • GG WP"),

        // 8. Tech & Futuristic
        StudioFontEntry("ORBITRON", "أوربيترون مستقبلي", "Orbitron", StudioFontCategory.TECH_FUTURE, R.font.orbitron, sampleEn = "SHAM AI // V4.0"),
        StudioFontEntry("AUDIOWIDE", "أوديووايد تقني", "Audiowide", StudioFontCategory.TECH_FUTURE, R.font.audiowide, sampleEn = "CYBER MATRIX 2099"),
        StudioFontEntry("JETBRAINS_MONO", "جيت برينز برمجي", "JetBrains Mono", StudioFontCategory.TECH_FUTURE, R.font.jetbrains_mono, sampleEn = "render(4K, 60fps);"),

        // 9. Handwritten & Artistic
        StudioFontEntry("PACIFICO", "باسيفيكو يدوي", "Pacifico", StudioFontCategory.HANDWRITTEN, R.font.pacifico, sampleEn = "Golden Memories"),

        // 10. 3D Display
        StudioFontEntry("BUNGEE_SHADE", "بانجي ثلاثي 3D", "Bungee Shade", StudioFontCategory.THREE_D, R.font.bungee_shade, sampleEn = "EPIC 3D TITLE"),

        // 11. Luxury & Advertising
        StudioFontEntry("CINZEL", "سينزل ملكي", "Cinzel", StudioFontCategory.LUXURY_AD, R.font.cinzel, sampleEn = "ROYAL COLLECTION"),
        StudioFontEntry("PLAYFAIR", "بلاي فير فاخر", "Playfair Display", StudioFontCategory.LUXURY_AD, R.font.playfair_display, sampleEn = "Luxury Premiere")
    )

    private val aliasMap: Map<String, String> = mapOf(
        "AMIRI" to "NASKH",
        "RAKKAS" to "THULUTH",
        "MIRZA" to "DIWANI",
        "AREF_RUQAA" to "RUQAH",
        "REEM_KUFI" to "KUFI",
        "IBM_PLEX_SANS_ARABIC" to "IBM_PLEX_AR",
        "PLAYFAIR_DISPLAY" to "PLAYFAIR",
        "SCHEHERAZADE_NEW" to "SCHEHERAZADE"
    )

    fun allFonts(context: Context): List<StudioFontEntry> {
        val custom = CustomFontStore.listFonts(context).map { c ->
            StudioFontEntry(
                key = c.fontKey,
                displayNameAr = c.displayName,
                displayNameEn = c.displayName,
                category = StudioFontCategory.AR_MODERN,
                customFilePath = c.filePath,
                supportsTashkeel = true
            )
        }
        return custom + bundledFonts
    }

    fun findBundled(fontKey: String?): StudioFontEntry? {
        if (fontKey.isNullOrBlank()) return null
        val norm = fontKey.trim().uppercase()
        val canonical = aliasMap[norm] ?: norm
        return bundledFonts.firstOrNull { it.key == canonical }
    }

    fun resolveComposeFontFamily(fontKey: String?): FontFamily {
        if (fontKey.isNullOrBlank()) return ArabicFontOption.CAIRO.toFontFamily()
        return composeFamilyCache.getOrPut(fontKey) {
            if (fontKey.startsWith("custom:")) {
                val file = File(fontKey.removePrefix("custom:"))
                if (file.isFile) {
                    runCatching { FontFamily(Typeface.createFromFile(file)) }
                        .getOrDefault(ArabicFontOption.CAIRO.toFontFamily())
                } else {
                    ArabicFontOption.CAIRO.toFontFamily()
                }
            } else {
                val bundled = findBundled(fontKey)
                val resId = bundled?.fontResId ?: R.font.cairo
                FontFamily(Font(resId, FontWeight.Normal))
            }
        }
    }

    fun resolveAndroidTypeface(context: Context, fontKey: String?, isBold: Boolean): Typeface {
        val cacheKey = "${fontKey.orEmpty()}|$isBold"
        return typefaceCache.getOrPut(cacheKey) {
            val base: Typeface? = when {
                !fontKey.isNullOrBlank() && fontKey.startsWith("custom:") -> {
                    val f = File(fontKey.removePrefix("custom:"))
                    if (f.isFile) runCatching { Typeface.createFromFile(f) }.getOrNull() else null
                }
                else -> {
                    val resId = findBundled(fontKey)?.fontResId ?: R.font.cairo
                    runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
                }
            }
            val safe = base ?: Typeface.DEFAULT
            if (isBold) Typeface.create(safe, Typeface.BOLD) else safe
        }
    }

    fun getFavoriteKeys(context: Context): Set<String> =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FAVORITES, emptySet())
            ?.toSet()
            .orEmpty()

    fun toggleFavorite(context: Context, fontKey: String): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = getFavoriteKeys(context).toMutableSet()
        if (!updated.add(fontKey)) updated.remove(fontKey)
        prefs.edit().putStringSet(KEY_FAVORITES, updated).apply()
        return updated
    }

    fun filterFonts(
        all: List<StudioFontEntry>,
        query: String,
        category: StudioFontCategory?,
        favoritesOnly: Boolean,
        customOnly: Boolean,
        favoriteKeys: Set<String>
    ): List<StudioFontEntry> {
        val q = query.trim().lowercase()
        return all.filter { entry ->
            val catOk = when {
                favoritesOnly -> entry.key in favoriteKeys
                customOnly -> entry.isCustom
                category != null -> entry.category == category
                else -> true
            }
            val qOk = q.isEmpty() ||
                entry.displayNameAr.lowercase().contains(q) ||
                entry.displayNameEn.lowercase().contains(q) ||
                entry.key.lowercase().contains(q) ||
                entry.category.arabicName.lowercase().contains(q) ||
                entry.category.englishName.lowercase().contains(q)
            catOk && qOk
        }
    }
}
