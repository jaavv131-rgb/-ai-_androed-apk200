package com.example.ai

import android.content.Context
import com.example.data.local.ShamDao
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

data class DeviceOfflineCapability(
    val totalRamGb: Double,
    val cpuCores: Int,
    val localProfileName: String,
    val supportsLocalInference: Boolean,
    val freeStorageMb: Long = 0L
)

class LocalOfflineEngine(
    private val context: Context,
    private val dao: ShamDao,
    val modelManager: LocalModelManager = LocalModelManager(context)
) : AiProviderAdapter {
    override val providerName: String = "محرك شام المحلي (Offline)"
    override val isCloudProvider: Boolean = false

    fun inspectDeviceCapability(): DeviceOfflineCapability {
        val hw = modelManager.inspectHardware()
        return DeviceOfflineCapability(
            totalRamGb = hw.totalRamGb,
            cpuCores = hw.cpuCores,
            localProfileName = hw.recommendedProfileName,
            supportsLocalInference = true,
            freeStorageMb = hw.freeStorageMb
        )
    }

    suspend fun respondOffline(
        prompt: String,
        historyPairs: List<Pair<String, String>> = emptyList(),
        attachedDocumentText: String? = null
    ): String {
        val cap = inspectDeviceCapability()
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()

        // 0. Shared location handling
        if ("[بيانات موقع مشارك" in trimmed) {
            val locBlock = trimmed.substringAfter("[بيانات موقع مشارك").take(500)
            return buildString {
                appendLine("تم استلام الموقع محلياً بدون إنترنت عبر ${cap.localProfileName}:")
                appendLine(locBlock.trim())
                append("\nعند عودة الإنترنت يمكنني البحث عن المعالم القريبة وحساب المسارات المفصلة.")
            }
        }

        // 1. Greetings / conversational context
        if (listOf("مرحبا", "اهلا", "هلا", "شلونك", "كيفك", "السلام عليكم", "hello", "hi").any { lower == it || (lower.startsWith(it) && lower.length < 24) }) {
            val installedCount = modelManager.refreshCatalogSync().count { it.isInstalled }
            return "أهلاً فيك! أنا معك بالوضع المحلي (${cap.localProfileName} • $installedCount حزم مفعّلة) دون الحاجة للإنترنت. أستطيع مساعدتك في التلخيص المحلي، العمليات الحسابية وتحويل الوحدات، فحص الأكواد، البحث في ملاحظاتك ومشاريعك، وتشغيل المونتاج واستوديو البرمجة محلياً."
        }

        // 2. Arithmetic evaluation
        val cleanedMath = trimmed
            .replace("احسب", "")
            .replace("كم يساوي", "")
            .replace("=", "")
            .trim()
        val mathMatch = Regex("""^\s*([0-9+\-*/().\s]+)\s*$""").find(cleanedMath)
        if (mathMatch != null && cleanedMath.any { it in "+-*/" }) {
            val result = evaluateSimpleMath(cleanedMath)
            if (result != null) {
                return "النتيجة المحلية: **$result**\n\n_(تم الحساب عبر محرك شام المحلي دون إنترنت)_"
            }
        }

        // 3. Unit conversion offline
        convertUnitOffline(trimmed)?.let { conversion ->
            return conversion
        }

        // 4. Document or long-text extractive summarization
        val wantsSummary = Regex("""(?:^|[\s،.:])(?:لخص|لخّص|تلخيص|summarize|summary)\b""").containsMatchIn(lower)
        val sourceForSummary = when {
            !attachedDocumentText.isNullOrBlank() -> attachedDocumentText
            wantsSummary && trimmed.length > 80 ->
                trimmed.substringAfter(":").ifBlank { trimmed }
            else -> null
        }
        if (sourceForSummary != null && (wantsSummary || !attachedDocumentText.isNullOrBlank())) {
            val arabicPack = modelManager.choosePackForTask(LocalModelTaskType.GENERAL_QA)
            val payload = modelManager.loadPackPayloadLazy(arabicPack.id)
            val extraStops = buildSet<String> {
                val arr = payload?.optJSONArray("stopWords")
                if (arr != null) for (i in 0 until arr.length()) add(arr.getString(i))
            }
            val summary = summarizeExtractive(sourceForSummary, extraStops)
            return buildString {
                appendLine("**ملخص محلي استخلاصي (${arabicPack.nameAr}):**\n")
                appendLine(summary)
                append("\n_(تحليل محلي لأكثر الجمل أهمية في النص بدون إنترنت)_")
            }
        }

        // 5. Offline coding help / quick analysis
        if (listOf("كود", "برمجة", "html", "css", "javascript", "kotlin", "python", "خطأ", "صحح").any { it in lower }) {
            val codePack = modelManager.choosePackForTask(LocalModelTaskType.CODING_ANALYSIS)
            modelManager.loadPackPayloadLazy(codePack.id)
            val snippet = buildOfflineCodeHelp(trimmed, lower)
            if (snippet != null) {
                return "$snippet\n\n_(بواسطة ${codePack.nameAr} — يمكنك فتح «استوديو البرمجة» للمعاينة الحية وتشخيص جميع الملفات محلياً)_"
            }
        }

        // 6. Search local Room stores (notes, products, reminders, expenses, conversations)
        val notes = dao.observeNotes().first().filter {
            trimmed.length >= 2 && (it.title.contains(trimmed, ignoreCase = true) || it.body.contains(trimmed, ignoreCase = true))
        }
        val products = dao.observeMerchantProducts().first().filter {
            trimmed.length >= 2 && (it.name.contains(trimmed, ignoreCase = true) || it.barcode.contains(trimmed, ignoreCase = true))
        }
        val reminders = dao.observeReminders().first().filter { !it.completed }
        val expenses = dao.observeExpenses().first()

        val sb = StringBuilder()
        sb.appendLine("الوضع المحلي النشط — **${cap.localProfileName}**")

        if (historyPairs.isNotEmpty() && ("أكمل" in lower || "متابعة" in lower || "السابق" in lower)) {
            val lastModelTurn = historyPairs.lastOrNull { it.first == "model" }?.second?.take(220)
            if (!lastModelTurn.isNullOrBlank()) {
                sb.appendLine("\n**سياق المحادثة الأخير:**\n$lastModelTurn")
            }
        }

        if (notes.isNotEmpty()) {
            sb.appendLine("\n**نتائج من ملاحظاتك المحلية:**")
            notes.take(4).forEach { sb.appendLine("• ${it.title}: ${it.body.take(140)}") }
        }
        if (products.isNotEmpty()) {
            sb.appendLine("\n**نتائج من مخزون التاجر:**")
            products.take(4).forEach { sb.appendLine("• ${it.name} — السعر: ${it.sellPrice} | الكمية: ${it.stockQuantity}") }
        }
        if ("تذكير" in lower || "مهام" in lower || "موعد" in lower) {
            sb.appendLine("\n**تذكيراتك القادمة (${reminders.size}):**")
            if (reminders.isEmpty()) sb.appendLine("• لا توجد تذكيرات معلقة حالياً.")
            else reminders.take(5).forEach { sb.appendLine("• ${it.title}") }
        }
        if ("مصروف" in lower || "مصاريف" in lower || "ميزانية" in lower) {
            val totalExp = expenses.sumOf { it.amount }
            sb.appendLine("\n**ملخص المصاريف المحلية:** ${expenses.size} عمليات بإجمالي ${"%.2f".format(totalExp)}")
        }
        if (notes.isEmpty() && products.isEmpty() && "تذكير" !in lower && "مصروف" !in lower) {
            sb.appendLine("\n**القدرات المتاحة الآن دون إنترنت:**")
            sb.appendLine("• الحسابات الرياضية وتحويل الوحدات (مثال: `120 km to m` أو `احسب (25+15)*3`).")
            sb.appendLine("• التلخيص المحلي لأي نص طويل أو مستند مرفق (اكتب `لخّص: ...`).")
            sb.appendLine("• استوديو البرمجة (HTML/CSS/JS)، استوديو المونتاج وتأثيرات الفيديو، والبحث داخل ملاحظاتك ومخزون التاجر.")
            sb.append("\nملاحظة صريحة: الأسئلة الموسوعية المفتوحة وتوليد الصور بالذكاء السحابي تتطلب الاتصال بالإنترنت.")
        }
        return sb.toString().trim()
    }

    internal fun summarizeExtractive(rawText: String, extraStopWords: Set<String> = emptySet()): String {
        val clean = rawText.replace(Regex("\\s+"), " ").trim()
        if (clean.length <= 180) return clean
        val sentences = clean.split(Regex("(?<=[.!؟\\n])\\s+")).map { it.trim() }.filter { it.length > 15 }
        if (sentences.size <= 3) return sentences.joinToString("\n• ", prefix = "• ")

        val defaultStops = setOf(
            "في", "من", "على", "إلى", "عن", "مع", "هذا", "هذه", "the", "and", "is", "are", "of", "to", "in"
        ) + extraStopWords
        val freq = mutableMapOf<String, Int>()
        clean.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in defaultStops }.forEach { w ->
            freq[w] = (freq[w] ?: 0) + 1
        }
        val scored = sentences.mapIndexed { idx, s ->
            val words = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
            val score = words.sumOf { freq[it] ?: 0 }.toDouble() / words.size.coerceAtLeast(1) + if (idx == 0) 0.5 else 0.0
            Triple(idx, score, s)
        }
        val top = scored.sortedByDescending { it.second }.take(4).sortedBy { it.first }
        return top.joinToString("\n") { "• ${it.third}" }
    }

    private fun convertUnitOffline(input: String): String? {
        val m = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(km|كم|m|م|cm|سم|kg|كغ|g|غ|mb|gb|c|f)\s*(?:to|الى|إلى|لـ|->)\s*(km|كم|m|م|cm|سم|kg|كغ|g|غ|mb|gb|c|f)""", RegexOption.IGNORE_CASE)
            .find(input) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = normalizeUnit(m.groupValues[2])
        val to = normalizeUnit(m.groupValues[3])
        val out = when (from to to) {
            "km" to "m" -> value * 1000.0
            "m" to "km" -> value / 1000.0
            "m" to "cm" -> value * 100.0
            "cm" to "m" -> value / 100.0
            "km" to "cm" -> value * 100_000.0
            "kg" to "g" -> value * 1000.0
            "g" to "kg" -> value / 1000.0
            "gb" to "mb" -> value * 1024.0
            "mb" to "gb" -> value / 1024.0
            "c" to "f" -> (value * 9.0 / 5.0) + 32.0
            "f" to "c" -> (value - 32.0) * 5.0 / 9.0
            else -> return null
        }
        val formatted = ((out * 10000.0).roundToInt() / 10000.0).toString()
        return "التحويل المحلي: **$value $from = $formatted $to**"
    }

    private fun normalizeUnit(raw: String): String = when (raw.lowercase()) {
        "كم", "km" -> "km"
        "م", "m" -> "m"
        "سم", "cm" -> "cm"
        "كغ", "kg" -> "kg"
        "غ", "g" -> "g"
        "mb" -> "mb"
        "gb" -> "gb"
        "c" -> "c"
        "f" -> "f"
        else -> raw.lowercase()
    }

    private fun buildOfflineCodeHelp(raw: String, lower: String): String? {
        if ("{" in raw || "<" in raw) {
            val openCurly = raw.count { it == '{' }
            val closeCurly = raw.count { it == '}' }
            val openParen = raw.count { it == '(' }
            val closeParen = raw.count { it == ')' }
            return buildString {
                appendLine("**نتيجة الفحص البرمجي المحلي السريع:**")
                appendLine("• الأقواس المتعرجة `{}`: فتح $openCurly / إغلاق $closeCurly ${if (openCurly == closeCurly) "(متطابقة)" else "(تحقق من عدم توازن!)"}")
                appendLine("• الأقواس الدائرية `()`: فتح $openParen / إغلاق $closeParen ${if (openParen == closeParen) "(متطابقة)" else "(تحقق من عدم توازن!)"}")
            }
        }
        if ("صفحة" in lower || "موقع" in lower || "html" in lower) {
            return """
                قالب HTML5 سريع جاهز للاستخدام:
                ```html
                <!DOCTYPE html>
                <html lang="ar" dir="rtl">
                <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Sham Page</title></head>
                <body><h1>مرحباً بك في Sham AI</h1></body>
                </html>
                ```
            """.trimIndent()
        }
        return null
    }

    fun evaluateSimpleMath(expr: String): Double? = runCatching {
        MathParser(expr.replace(" ", "")).parseExpr()
    }.getOrNull()

    private class MathParser(private val tokens: String) {
        private var pos = 0

        fun parseExpr(): Double {
            var x = parseTerm()
            while (pos < tokens.length) {
                when (tokens[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < tokens.length) {
                when (tokens[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> { pos++; val d = parseFactor(); if (d == 0.0) error("div0"); x /= d }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < tokens.length && tokens[pos] == '(') {
                pos++
                val x = parseExpr()
                if (pos < tokens.length && tokens[pos] == ')') pos++
                return x
            }
            val start = pos
            if (pos < tokens.length && (tokens[pos] == '-' || tokens[pos] == '+')) pos++
            while (pos < tokens.length && (tokens[pos].isDigit() || tokens[pos] == '.')) pos++
            return tokens.substring(start, pos).toDouble()
        }
    }
}
