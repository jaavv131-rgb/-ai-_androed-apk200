package com.example.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R

enum class ArabicFontOption(
    val key: String,
    val arabicName: String,
    val styleSubtitle: String,
    val samplePreview: String,
    val fontResId: Int,
    val supportsTashkeel: Boolean = true,
    val recommendedLineMultiplier: Float = 1.5f
) {
    THULUTH(
        key = "THULUTH",
        arabicName = "خط الثلث",
        styleSubtitle = "الخط الهويّاتي لشام AI — للعناوين والشعارات واللمسات الجمالية",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.rakkas,
        recommendedLineMultiplier = 1.55f
    ),
    NASKH(
        key = "NASKH",
        arabicName = "خط النسخ",
        styleSubtitle = "أصالة الطباعة العربية ووضوح التشكيل في النصوص الطويلة",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.amiri,
        recommendedLineMultiplier = 1.55f
    ),
    RUQAH(
        key = "RUQAH",
        arabicName = "خط الرقعة",
        styleSubtitle = "خط يومي أنيق مستوحى من الكتابة الشامية اليدوية",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.aref_ruqaa,
        recommendedLineMultiplier = 1.55f
    ),
    DIWANI(
        key = "DIWANI",
        arabicName = "خط الديواني",
        styleSubtitle = "انسيابية خطية رفيعة للمحتوى الإبداعي والمراسلات",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.mirza,
        recommendedLineMultiplier = 1.5f
    ),
    KUFI(
        key = "KUFI",
        arabicName = "خط الكوفي",
        styleSubtitle = "هندسة عربية حديثة متناسقة مع واجهات الذكاء الاصطناعي",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.reem_kufi,
        recommendedLineMultiplier = 1.48f
    ),
    CAIRO(
        key = "CAIRO",
        arabicName = "خط القاهرة الحديث",
        styleSubtitle = "واضح وسريع القراءة للقوائم والأزرار والمحادثات اليومية",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.cairo,
        recommendedLineMultiplier = 1.45f
    ),
    TAJAWAL(
        key = "TAJAWAL",
        arabicName = "خط تجوّل",
        styleSubtitle = "خط عربي عصري خفيف ومريح للعين في القراءة المطوّلة",
        samplePreview = "بِسْمِ اللَّهِ — شام AI ذكاءٌ سوريٌّ أصيلٌ يجمعُ العراقةَ والحداثة",
        fontResId = R.font.tajawal,
        recommendedLineMultiplier = 1.45f
    );

    private val cachedFamily: FontFamily by lazy {
        FontFamily(Font(fontResId, FontWeight.Normal))
    }

    fun toFontFamily(): FontFamily = cachedFamily

    companion object {
        fun fromKey(key: String?): ArabicFontOption =
            entries.firstOrNull { it.key == key } ?: THULUTH
    }
}

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)
