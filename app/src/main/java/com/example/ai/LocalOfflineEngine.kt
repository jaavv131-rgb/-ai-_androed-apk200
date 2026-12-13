package com.example.ai

import android.app.ActivityManager
import android.content.Context
import com.example.data.local.ShamDao
import kotlinx.coroutines.flow.first

data class DeviceOfflineCapability(
    val totalRamGb: Double,
    val cpuCores: Int,
    val localProfileName: String,
    val supportsLocalInference: Boolean
)

class LocalOfflineEngine(
    private val context: Context,
    private val dao: ShamDao
) : AiProviderAdapter {
    override val providerName: String = "محرك شام المحلي (Offline)"
    override val isCloudProvider: Boolean = false

    fun inspectDeviceCapability(): DeviceOfflineCapability {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val cores = Runtime.getRuntime().availableProcessors()
        val profile = when {
            totalRamGb >= 6.0 -> "Sham Local Pro (ذاكرة عالية ${"%.1f".format(totalRamGb)} GB)"
            totalRamGb >= 3.0 -> "Sham Local Balanced (متوسط ${"%.1f".format(totalRamGb)} GB)"
            else -> "Sham Local Lite (خفيف للأجهزة الاقتصادية)"
        }
        return DeviceOfflineCapability(
            totalRamGb = totalRamGb,
            cpuCores = cores,
            localProfileName = profile,
            supportsLocalInference = true
        )
    }

    suspend fun respondOffline(prompt: String): String {
        val cap = inspectDeviceCapability()
        val lower = prompt.trim().lowercase()

        // 0. Handle shared location context offline
        if ("[بيانات موقع مشارك" in prompt) {
            val locBlock = prompt.substringAfter("[بيانات موقع مشارك").take(500)
            return buildString {
                appendLine("تم استلام الموقع محلياً بدون اتصال بالإنترنت عبر ${cap.localProfileName}:")
                appendLine(locBlock.trim())
                append("\nعند عودة الإنترنت يمكنني البحث عن الخدمات والمعالم القريبة من هذه الإحداثيات أو حساب المسارات البرية المفصلة.")
            }
        }

        // 1. Greetings / casual Syrian dialect
        if (listOf("مرحبا", "اهلا", "هلا", "شلونك", "كيفك", "السلام عليكم").any { it in lower }) {
            return "أهلاً فيك! أنا معك بالوضع المحلي (${cap.localProfileName}) بدون إنترنت. بقدر ساعدك حالياً بالملاحظات، التذكيرات، الحسابات، الملفات المخزنة، أو بيانات التاجر، ولما يرجع النت رح تتزامن البيانات تلقائياً."
        }

        // 2. Arithmetic evaluation
        val cleanedMath = prompt.replace("احسب", "").replace("كم يساوي", "").trim()
        val mathMatch = Regex("""^\s*([0-9+\-*/().\s]+)\s*$""").find(cleanedMath)
        if (mathMatch != null && cleanedMath.any { it in "+-*/" }) {
            val result = evaluateSimpleMath(cleanedMath)
            if (result != null) {
                return "النتيجة المحلية: **$result**\n\n_(تم الحساب محلياً دون اتصال بالإنترنت)_"
            }
        }

        // 3. Search local notes, conversations, and merchant inventory
        val notes = dao.observeNotes().first().filter {
            it.title.contains(prompt, ignoreCase = true) || it.body.contains(prompt, ignoreCase = true)
        }
        val products = dao.observeMerchantProducts().first().filter {
            it.name.contains(prompt, ignoreCase = true) || it.barcode.contains(prompt, ignoreCase = true)
        }
        val reminders = dao.observeReminders().first().filter { !it.completed }

        val sb = StringBuilder()
        sb.appendLine("أنت تعمل الآن في **الوضع غير المتصل** عبر ${cap.localProfileName}.")
        if (notes.isNotEmpty()) {
            sb.appendLine("\n**نتائج من ملاحظاتك المحلية:**")
            notes.take(3).forEach { sb.appendLine("• ${it.title}: ${it.body.take(120)}") }
        }
        if (products.isNotEmpty()) {
            sb.appendLine("\n**نتائج من مخزون التاجر:**")
            products.take(3).forEach { sb.appendLine("• ${it.name} — السعر: ${it.sellPrice} | الكمية: ${it.stockQuantity}") }
        }
        if ("تذكير" in lower || "مهام" in lower || "موعد" in lower) {
            sb.appendLine("\n**تذكيراتك القادمة (${reminders.size}):**")
            reminders.take(4).forEach { sb.appendLine("• ${it.title}") }
        }
        if (notes.isEmpty() && products.isEmpty() && "تذكير" !in lower) {
            sb.appendLine("\nيمكنني الآن تنفيذ العمليات المحلية (الحسابات، الملاحظات، الكاشير، وإدارة الملفات). للمحادثة السحابية المتقدمة أو البحث على الإنترنت، يرجى إعادة الاتصال بالشبكة.")
        }
        return sb.toString().trim()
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
