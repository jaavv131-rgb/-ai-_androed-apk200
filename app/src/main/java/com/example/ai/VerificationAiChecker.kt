package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class VerificationAiResult(
    val hasRealPerson: Boolean,
    val clearAndWellLit: Boolean,
    val likelyLiveNotScreen: Boolean,
    val appropriate: Boolean,
    val qualityScore: Int,
    val summaryAr: String,
    val issuesAr: List<String>
) {
    val passedPreliminaryCheck: Boolean
        get() = hasRealPerson && clearAndWellLit && likelyLiveNotScreen && appropriate && qualityScore >= 60
}

/**
 * Advisory AI quality/appropriateness checker for live-camera verification selfies.
 * IMPORTANT: This helper NEVER grants verification and does NOT prove legal identity;
 * final approval is strictly performed by the platform owner.
 */
class VerificationAiChecker {

    private val responseSchema = Schema.obj(
        mapOf(
            "hasRealPerson" to Schema.boolean("True if a single real human face is clearly visible."),
            "clearAndWellLit" to Schema.boolean("True if the photo is focused, sharp, and adequately lit."),
            "likelyLiveNotScreen" to Schema.boolean("True if it looks like a live camera selfie rather than a photo of another screen, printed photo, cartoon, or AI avatar."),
            "appropriate" to Schema.boolean("True if the image is appropriate and contains no explicit, violent, or abusive content."),
            "qualityScore" to Schema.integer("Overall selfie quality score from 0 to 100."),
            "summaryAr" to Schema.string("Short, neutral Arabic summary (1-2 sentences) describing clarity and lighting without claiming legal identity verification."),
            "issuesAr" to Schema.array(Schema.string("Concise Arabic issue note if any."), "List of detected issues in Arabic, empty if none.")
        )
    )

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                temperature = 0.1f
                responseMimeType = "application/json"
                responseSchema = this@VerificationAiChecker.responseSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.1f
                responseMimeType = "application/json"
                responseSchema = this@VerificationAiChecker.responseSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    suspend fun inspectSelfie(bitmap: Bitmap): Result<VerificationAiResult> = withContext(Dispatchers.IO) {
        val prompt = """
            Inspect this live-camera selfie strictly for preliminary technical quality and appropriateness before a human owner reviews a verification badge request.
            Do NOT claim to verify the person's real-world identity or legal documents.
            Evaluate:
            1) Is a real human face clearly visible?
            2) Is it clear, focused, and well-lit?
            3) Does it appear to be a live selfie (not a photo of a screen/monitor, printed paper, or illustration)?
            4) Is it appropriate and safe?
            Return strict JSON matching the schema with Arabic summaryAr and issuesAr.
        """.trimIndent()
        val input = content {
            image(bitmap)
            text(prompt)
        }
        try {
            val raw = try {
                withTimeout(25_000L) { primaryModel.generateContent(input).text.orEmpty() }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                withTimeout(35_000L) { fallbackModel.generateContent(input).text.orEmpty() }
            }
            Result.success(parseResultJson(raw))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parseResultJson(raw: String): VerificationAiResult {
        val clean = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val obj = JSONObject(clean)
        val issuesArr = obj.optJSONArray("issuesAr")
        val issues = buildList {
            if (issuesArr != null) {
                for (i in 0 until issuesArr.length()) {
                    val s = issuesArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        return VerificationAiResult(
            hasRealPerson = obj.optBoolean("hasRealPerson", false),
            clearAndWellLit = obj.optBoolean("clearAndWellLit", false),
            likelyLiveNotScreen = obj.optBoolean("likelyLiveNotScreen", false),
            appropriate = obj.optBoolean("appropriate", false),
            qualityScore = obj.optInt("qualityScore", 0).coerceIn(0, 100),
            summaryAr = obj.optString("summaryAr").ifBlank { "تم إكمال الفحص الأولي للصورة." },
            issuesAr = issues
        )
    }

    companion object {
        const val MAX_SELFIE_BASE64_LEN = 320_000

        /**
         * Scales and JPEG-compresses a captured bitmap so its Base64 stays safely below Firestore limits.
         */
        fun encodeSelfieBase64(bitmap: Bitmap, maxDim: Int = 720): String {
            val longest = max(bitmap.width, bitmap.height).coerceAtLeast(1)
            val scaled = if (longest > maxDim) {
                val ratio = maxDim.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap
            var quality = 78
            var encoded: String
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                quality -= 12
            } while (encoded.length > MAX_SELFIE_BASE64_LEN && quality >= 28)
            if (scaled !== bitmap) scaled.recycle()
            return encoded
        }
    }
}
