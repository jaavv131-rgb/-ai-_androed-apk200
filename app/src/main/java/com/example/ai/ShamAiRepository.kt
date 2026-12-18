package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.remote.WebSearchResult
import com.example.data.remote.WebSearchService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ShamAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class SearchingWeb(val query: String) : AiStreamEvent
    data class Chunk(val accumulatedText: String, val sources: List<WebSearchResult> = emptyList()) : AiStreamEvent
    data class Completed(val finalText: String, val sources: List<WebSearchResult> = emptyList(), val usedOffline: Boolean = false) : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

data class ShamCommandStep(
    val stepIndex: Int,
    val agentRole: String, // RESEARCH, CODING, ANALYSIS, WRITING, PLANNING
    val agentArabicTitle: String,
    val taskDescription: String,
    val requiresExternalApproval: Boolean,
    val status: String = "قيد الانتظار",
    val output: String = ""
)

data class ShamCommandPlan(
    val goalSummary: String,
    val steps: List<ShamCommandStep>
)

data class AutoCaptionSegment(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

enum class ShamImageAspectRatio(
    val key: String,
    val label: String,
    val sdkRatio: AspectRatio
) {
    SQUARE_1_1("1:1", "مربع 1:1", AspectRatio.SQUARE_1x1),
    LANDSCAPE_16_9("16:9", "عريض 16:9", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT_9_16("9:16", "طولي 9:16", AspectRatio.PORTRAIT_9x16),
    LANDSCAPE_4_3("4:3", "أفقي 4:3", AspectRatio.LANDSCAPE_4x3),
    PORTRAIT_3_4("3:4", "عمودي 3:4", AspectRatio.PORTRAIT_3x4)
}

enum class ShamImageStyle(
    val key: String,
    val arabicLabel: String,
    val promptSuffix: String
) {
    AUTO("auto", "تلقائي", ""),
    CINEMATIC("cinematic", "سينمائي", "in dramatic cinematic lighting, high detail, film still"),
    REALISTIC("realistic", "واقعي فائق", "photorealistic, ultra detailed, natural lighting, 8k photography"),
    DIGITAL_ART("digital", "رقمي حديث", "modern vibrant digital illustration, clean sharp details"),
    THREE_D("3d", "ثلاثي الأبعاد", "3D Octane render, soft global illumination, sleek materials"),
    ANIME("anime", "أنمي", "high-quality studio anime art style, expressive colors"),
    OIL_PAINT("oil", "رسم زيتي", "classic textured oil painting on canvas, rich brushstrokes")
}

class ShamAiRepository(
    private val webSearchService: WebSearchService,
    private val localOfflineEngine: LocalOfflineEngine
) : AiProviderAdapter {
    override val providerName: String = "Sham AI (محلي وسحابي مستقل)"
    override val isCloudProvider: Boolean = true

    private fun baseSystemInstruction(tier: ShamModelTier): Content = content {
        text(
            """
            أنت «شام AI» (Sham AI)، مساعد ذكي عربي سوري متكامل يعمل عبر نموذج ${tier.displayName}.
            قواعدك الأساسية:
            1. تحدّث بلغة عربية واضحة وطبيعية، وافهم اللهجة السورية والعربية العامية بدقة (مثل: شلونك، بدي، هلق، مشان، قديش، شو رأيك) ورد بأسلوب ودود ومحترم.
            2. اجعل إجاباتك قصيرة ومباشرة وواضحة افتراضياً إلا إذا طلب المستخدم شرحاً مفصلاً.
            3. ميّز بدقة بين المزاح والتحية والسؤال والأوامر التنفيذية.
            4. لا تختلق المعلومات أبداً، ولا تدّعِ تنفيذ أي إجراء على الجهاز أو الإنترنت لم يتم تنفيذه فعلياً. إذا تعذرت معلومة أو لم يتوفر اتصال، اذكر ذلك بوضوح.
            5. قدرات نموذجك الحالي (${tier.displayName}): ${tier.arabicDescription}.
            """.trimIndent()
        )
    }

    private fun buildTextModel(
        modelId: String,
        level: ThinkingLevel,
        maxTokens: Int,
        tier: ShamModelTier
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelId,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = baseSystemInstruction(tier)
    )

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val commandPlannerSchema = Schema.obj(
        properties = mapOf(
            "goalSummary" to Schema.string("ملخص واضح لهدف المستخدم"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "agentRole" to Schema.enumeration(
                            listOf("RESEARCH", "CODING", "ANALYSIS", "WRITING", "PLANNING"),
                            "نوع الوكيل المتخصص"
                        ),
                        "taskDescription" to Schema.string("وصف المهمة المحددة لهذا الوكيل"),
                        "requiresExternalApproval" to Schema.boolean("هل تتطلب المهمة إجراءً خارجياً أو تغييراً حساساً يحتاج موافقة المستخدم")
                    )
                ),
                description = "قائمة الخطوات المتسلسلة"
            )
        )
    )

    private fun commandPlannerConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = commandPlannerSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = commandPlannerConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCommandModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = commandPlannerConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val captionsSchema = Schema.obj(
        properties = mapOf(
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string("Short natural caption phrase"),
                        "startMs" to Schema.integer("Segment start timestamp in milliseconds"),
                        "endMs" to Schema.integer("Segment end timestamp in milliseconds")
                    )
                ),
                description = "Time-aligned subtitle segments"
            )
        )
    )

    private fun captionsConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionsSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCaptionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = captionsConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCaptionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = captionsConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildSafeGeminiHistory(historyPairs: List<Pair<String, String>>): List<Content> {
        val normalized = mutableListOf<Pair<String, String>>()
        for ((rawRole, rawText) in historyPairs.takeLast(18)) {
            val cleanText = rawText.trim()
            if (cleanText.isEmpty()) continue
            val role = if (rawRole == "model") "model" else "user"
            // History must start with a user turn
            if (normalized.isEmpty() && role == "model") continue
            val last = normalized.lastOrNull()
            if (last != null && last.first == role) {
                // Merge consecutive same-role entries to preserve strict user/model alternation
                normalized[normalized.lastIndex] = role to "${last.second}\n$cleanText".take(8000)
            } else {
                normalized.add(role to cleanText.take(8000))
            }
        }
        // History passed to startChat() before sendMessageStream(userContent) must end with "model"
        if (normalized.lastOrNull()?.first == "user") {
            normalized.removeAt(normalized.lastIndex)
        }
        return normalized.map { (role, text) ->
            content(role = role) { text(text) }
        }
    }

    fun streamChatReply(
        tier: ShamModelTier,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        attachedBitmaps: List<Bitmap> = emptyList(),
        attachedDocumentText: String? = null,
        forceWebSearch: Boolean = false,
        forceLocalOnly: Boolean = false,
        memoryContext: String? = null
    ): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Loading)

        val safeUserMessage = userMessage.trim().take(30_000)
        if (forceLocalOnly || !webSearchService.isOnline()) {
            val offlineReply = localOfflineEngine.respondOffline(
                prompt = safeUserMessage,
                historyPairs = historyPairs,
                attachedDocumentText = attachedDocumentText
            )
            emit(AiStreamEvent.Completed(offlineReply, emptyList(), usedOffline = true))
            return@flow
        }

        var searchSources: List<WebSearchResult> = emptyList()
        val needsSearch = forceWebSearch || webSearchService.shouldSearchInternet(safeUserMessage)
        if (needsSearch) {
            emit(AiStreamEvent.SearchingWeb(safeUserMessage))
            webSearchService.searchWeb(safeUserMessage, limit = 6).onSuccess {
                searchSources = it
            }
        }

        val enrichedPrompt = buildString {
            if (!memoryContext.isNullOrBlank()) {
                append(memoryContext.trim().take(3500))
                append("\n\n")
            }
            append(safeUserMessage)
            if (!attachedDocumentText.isNullOrBlank()) {
                append("\n\n[محتوى المستند المرفق للتحليل]:\n")
                append(attachedDocumentText.take(10_000))
            }
            if (searchSources.isNotEmpty()) {
                append("\n\n[نتائج بحث موثوقة ومرتبة حسب الموثوقية من الإنترنت للاستناد إليها — اعرض روابط المصادر وتاريخها عند توفره ووضّح أي تعارض]:\n")
                searchSources.forEachIndexed { idx, res ->
                    val datePart = res.publishedDate?.let { " | التاريخ: $it" }.orEmpty()
                    append("${idx + 1}. [${res.credibilityTier.arabicBadge}$datePart] ${res.title} (${res.url})\n   ${res.snippet}\n")
                }
            }
        }

        try {
            val primary = buildTextModel(tier.primaryModelId, tier.primaryThinkingLevel, tier.maxTokens, tier)
            val fallback = buildTextModel(tier.fallbackModelId, tier.fallbackThinkingLevel, tier.maxTokens, tier)
            val chatHistory = buildSafeGeminiHistory(historyPairs)
            val validBitmaps = attachedBitmaps.filter { !it.isRecycled }.take(4)

            val userContent = content("user") {
                validBitmaps.forEach { bmp -> image(bmp) }
                text(enrichedPrompt.ifBlank { "مرحباً" })
            }

            val finalReply = runWithFallback(primary, fallback) { model ->
                val chat = model.startChat(history = chatHistory)
                val acc = StringBuilder()
                chat.sendMessageStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(AiStreamEvent.Chunk(acc.toString(), searchSources))
                    }
                }
                acc.toString()
            }
            if (finalReply.isBlank()) {
                emit(AiStreamEvent.Error("لم يُرجِع النموذج أي نص. يرجى المحاولة مرة أخرى."))
            } else {
                emit(AiStreamEvent.Completed(finalReply, searchSources, usedOffline = false))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat generation timed out", e)
            emit(AiStreamEvent.Error("انتهت مهلة الاتصال بالنموذج. يرجى المحاولة مجدداً."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat generation failed", e)
            emit(AiStreamEvent.Error(e.localizedMessage ?: "تعذر إتمام الطلب. تحقق من الاتصال وحاول مجدداً."))
        }
    }.catch { throwable ->
        if (throwable is CancellationException) throw throwable
        Log.e(TAG, "Unhandled error in streamChatReply flow", throwable)
        emit(AiStreamEvent.Error(throwable.localizedMessage ?: "حدث خطأ غير متوقع أثناء إرسال الرسالة."))
    }

    suspend fun generateSingleShot(
        tier: ShamModelTier,
        prompt: String,
        bitmaps: List<Bitmap> = emptyList(),
        allowOfflineFallback: Boolean = true
    ): Result<String> {
        if (!webSearchService.isOnline()) {
            return if (allowOfflineFallback) {
                Result.success(localOfflineEngine.respondOffline(prompt))
            } else {
                Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت حالياً."))
            }
        }
        val primary = buildTextModel(tier.primaryModelId, tier.primaryThinkingLevel, tier.maxTokens, tier)
        val fallback = buildTextModel(tier.fallbackModelId, tier.fallbackThinkingLevel, tier.maxTokens, tier)
        return try {
            val out = runWithFallback(primary, fallback) { model ->
                val acc = StringBuilder()
                val req = content("user") {
                    bitmaps.take(4).forEach { image(it) }
                    text(prompt)
                }
                model.generateContentStream(req).collect { chunk ->
                    chunk.text?.let { acc.append(it) }
                }
                acc.toString()
            }
            if (out.isBlank()) Result.failure(IllegalStateException("استجابة فارغة من النموذج."))
            else Result.success(out)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateSingleShot failed", e)
            Result.failure(e)
        }
    }

    private fun buildImageGenModel(aspectRatio: ShamImageAspectRatio): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio.sdkRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

    fun formatStyledImagePrompt(
        basePrompt: String,
        style: ShamImageStyle = ShamImageStyle.AUTO
    ): String {
        val clean = basePrompt.trim()
        return if (style == ShamImageStyle.AUTO || style.promptSuffix.isBlank()) clean
        else "$clean, ${style.promptSuffix}"
    }

    suspend fun generateOrEditImage(
        prompt: String,
        sourceBitmap: Bitmap? = null,
        aspectRatio: ShamImageAspectRatio = ShamImageAspectRatio.SQUARE_1_1,
        style: ShamImageStyle = ShamImageStyle.AUTO
    ): Result<Bitmap> {
        if (!webSearchService.isOnline()) {
            return Result.failure(IllegalStateException("توليد وتعديل الصور بالذكاء الاصطناعي يتطلب اتصالاً بالإنترنت."))
        }
        val finalPrompt = formatStyledImagePrompt(prompt, style)
        val targetModel = if (aspectRatio == ShamImageAspectRatio.SQUARE_1_1) {
            imageGenModel
        } else {
            buildImageGenModel(aspectRatio)
        }
        return try {
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = if (sourceBitmap != null) {
                    targetModel.generateContent(
                        content {
                            image(sourceBitmap)
                            text(finalPrompt)
                        }
                    )
                } else {
                    targetModel.generateContent(finalPrompt)
                }
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) Result.success(bitmap)
            else Result.failure(IllegalStateException("لم يُرجِع النموذج صورة. تأكد من تفعيل خطة Blaze أو صياغة الوصف."))
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("انتهت مهلة توليد الصورة (60 ثانية)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun transcribeMediaForCaptions(
        mediaBytes: ByteArray,
        mimeType: String,
        languageHint: String = "ar"
    ): Result<List<AutoCaptionSegment>> {
        if (!webSearchService.isOnline()) {
            return Result.failure(IllegalStateException("توليد الترجمة التلقائية من الصوت/الفيديو يتطلب اتصالاً بالإنترنت."))
        }
        if (mediaBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("ملف الوسائط فارغ."))
        }
        if (mediaBytes.size > 18 * 1024 * 1024) {
            return Result.failure(IllegalArgumentException("حجم الملف أكبر من 18 ميغابايت."))
        }
        val langName = if (languageHint.startsWith("en", ignoreCase = true)) "English" else "Arabic"
        return try {
            val rawJson = runWithFallback(primaryCaptionsModel, fallbackCaptionsModel) { model ->
                val req = content("user") {
                    inlineData(mediaBytes, mimeType)
                    text(
                        "Transcribe the spoken audio accurately in $langName (or keep the original spoken language if different). " +
                            "Return concise, readable subtitle segments (max 8-10 words each) with realistic startMs and endMs timestamps in milliseconds."
                    )
                }
                val buf = StringBuilder()
                model.generateContentStream(req).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            val obj = JSONObject(rawJson)
            val arr = obj.optJSONArray("segments")
            val segments = buildList {
                if (arr != null) {
                    var cursor = 0L
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val txt = item.optString("text").trim()
                        if (txt.isEmpty()) continue
                        val sMs = item.optLong("startMs", cursor).coerceAtLeast(0L)
                        val eMs = item.optLong("endMs", sMs + 2200L).coerceAtLeast(sMs + 500L)
                        add(AutoCaptionSegment(text = txt, startMs = sMs, endMs = eMs))
                        cursor = eMs
                    }
                }
            }
            if (segments.isEmpty()) {
                Result.failure(IllegalStateException("لم يتم العثور على كلام واضح قابل للتفريغ في الملف."))
            } else {
                Result.success(segments)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "transcribeMediaForCaptions failed", e)
            Result.failure(e)
        }
    }

    suspend fun planShamCommand(userGoal: String): Result<ShamCommandPlan> {
        if (!webSearchService.isOnline()) {
            return Result.success(
                ShamCommandPlan(
                    goalSummary = "خطة محلية بدون إنترنت لهدف: $userGoal",
                    steps = listOf(
                        ShamCommandStep(1, "PLANNING", "وكيل التخطيط", "تحديد الخطوات المحلية المتاحة بدون إنترنت", false, "جاهز"),
                        ShamCommandStep(2, "ANALYSIS", "وكيل التحليل", "مراجعة البيانات المحلية والملاحظات المرتبطة", false, "جاهز")
                    )
                )
            )
        }
        return try {
            val jsonString = runWithFallback(primaryCommandModel, fallbackCommandModel) { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    "قسّم الهدف التالي إلى خطوات تنفيذية واضحة مع تحديد الوكيل المناسب لكل خطوة بالعربية:\n$userGoal"
                ).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            val json = JSONObject(jsonString)
            val summary = json.optString("goalSummary", userGoal)
            val arr = json.optJSONArray("steps")
            val steps = mutableListOf<ShamCommandStep>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val role = item.optString("agentRole", "PLANNING")
                    steps.add(
                        ShamCommandStep(
                            stepIndex = i + 1,
                            agentRole = role,
                            agentArabicTitle = mapAgentArabicTitle(role),
                            taskDescription = item.optString("taskDescription", ""),
                            requiresExternalApproval = item.optBoolean("requiresExternalApproval", false)
                        )
                    )
                }
            }
            Result.success(ShamCommandPlan(summary, steps))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "planShamCommand failed", e)
            Result.failure(e)
        }
    }

    suspend fun executeCommandStep(goal: String, step: ShamCommandStep, previousContext: String): Result<String> {
        val searchNote = if (step.agentRole == "RESEARCH" && webSearchService.isOnline()) {
            val results = webSearchService.searchWeb("$goal ${step.taskDescription}", 4).getOrNull().orEmpty()
            if (results.isNotEmpty()) {
                "\nمصادر بحث حقيقية:\n" + results.joinToString("\n") { "- ${it.title}: ${it.url} (${it.snippet})" }
            } else ""
        } else ""

        val prompt = """
            أنت ${step.agentArabicTitle} (${step.agentRole}) ضمن نظام Sham Command.
            الهدف العام: $goal
            مهمتك الحالية: ${step.taskDescription}
            السياق السابق: ${previousContext.take(2500)}
            $searchNote
            نفّذ هذه الخطوة بدقة واختصار ووضوح باللغة العربية دون اختلاق أي عمليات خارجية غير منفذة.
        """.trimIndent()
        return generateSingleShot(ShamModelTier.SHAM_PRO_PLUS, prompt)
    }

    private fun mapAgentArabicTitle(role: String): String = when (role) {
        "RESEARCH" -> "وكيل البحث"
        "CODING" -> "وكيل البرمجة"
        "ANALYSIS" -> "وكيل التحليل"
        "WRITING" -> "وكيل الكتابة"
        else -> "وكيل التخطيط"
    }
}
