package com.example.coding

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class ExternalTestResult(
    val connected: Boolean,
    val models: List<String>,
    val statusDetail: String
)

class ExternalAiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val allowLoopbackForTesting: Boolean = false
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun validateEndpointUrl(rawUrl: String): String {
        val clean = rawUrl.trim().trimEnd('/')
        require(!clean.contains("api.openai.com", ignoreCase = true) && !clean.contains("chatgpt.com", ignoreCase = true)) {
            "تم إلغاء ربط ChatGPT و OpenAI من Sham AI. استخدم المحرك المدمج أو نموذجاً محلياً مستقلاً."
        }
        val isHttps = clean.startsWith("https://", ignoreCase = true)
        val isLocalInference = clean.startsWith("http://127.0.0.1") || clean.startsWith("http://localhost")
        require(isHttps || isLocalInference) {
            "يجب استخدام رابط محلي (localhost / 127.0.0.1) أو رابط مشفر https://."
        }
        return clean
    }

    suspend fun testConnectionAndFetchModels(
        providerType: ExternalAiProviderType,
        baseUrl: String,
        rawApiKey: String
    ): Result<ExternalTestResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = validateEndpointUrl(baseUrl.ifBlank { providerType.defaultBaseUrl })
            val isLocal = cleanBase.startsWith("http://127.0.0.1") || cleanBase.startsWith("http://localhost")
            val key = rawApiKey.trim()
            if (!isLocal) {
                require(key.isNotEmpty()) { "يرجى إدخال مفتاح API صحيح قبل اختبار الاتصال." }
            }

            val request = when (providerType) {
                ExternalAiProviderType.GEMINI -> Request.Builder()
                    .url("$cleanBase/models?key=$key")
                    .get()
                    .build()

                ExternalAiProviderType.ANTHROPIC -> Request.Builder()
                    .url("$cleanBase/models")
                    .header("x-api-key", key)
                    .header("anthropic-version", "2023-06-01")
                    .get()
                    .build()

                ExternalAiProviderType.COMPATIBLE -> Request.Builder()
                    .url("$cleanBase/models")
                    .apply { if (key.isNotEmpty()) header("Authorization", "Bearer $key") }
                    .get()
                    .build()
            }

            httpClient.newCall(request).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = extractApiError(bodyStr).ifBlank { "HTTP ${resp.code}" }
                    return@runCatching ExternalTestResult(
                        connected = false,
                        models = emptyList(),
                        statusDetail = "فشل التحقق (${resp.code}): $errMsg"
                    )
                }
                val models = parseModelsResponse(providerType, bodyStr)
                ExternalTestResult(
                    connected = true,
                    models = models.ifEmpty { listOf(providerType.defaultModel) },
                    statusDetail = if (models.isNotEmpty()) {
                        "تم الاتصال بنجاح وجلب ${models.size} نموذج متاح."
                    } else {
                        "تم الاتصال بنجاح، سيتم استخدام النموذج الافتراضي ${providerType.defaultModel}."
                    }
                )
            }
        }
    }

    suspend fun generateCodingEdit(
        providerType: ExternalAiProviderType,
        baseUrl: String,
        rawApiKey: String,
        modelId: String,
        systemInstruction: String,
        userPrompt: String,
        attachedBitmap: Bitmap? = null
    ): Result<StudioAiEditPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = validateEndpointUrl(baseUrl.ifBlank { providerType.defaultBaseUrl })
            val isLocal = cleanBase.startsWith("http://127.0.0.1") || cleanBase.startsWith("http://localhost")
            val key = rawApiKey.trim()
            if (!isLocal) require(key.isNotEmpty()) { "مفتاح API غير مضبوط لهذا المزود." }
            val model = modelId.trim().ifBlank { providerType.defaultModel }
            val imgB64 = attachedBitmap?.let(::bitmapToJpegBase64)

            val rawResponseText = when (providerType) {
                ExternalAiProviderType.COMPATIBLE -> callCompatibleChatCompletions(cleanBase, key, model, systemInstruction, userPrompt, imgB64)
                ExternalAiProviderType.GEMINI -> callGeminiRest(cleanBase, key, model, systemInstruction, userPrompt, imgB64)
                ExternalAiProviderType.ANTHROPIC -> callAnthropicMessages(cleanBase, key, model, systemInstruction, userPrompt, imgB64)
            }
            parseAiEditPlan(rawResponseText)
        }
    }

    suspend fun generateGeneralChatReply(
        providerType: ExternalAiProviderType,
        baseUrl: String,
        rawApiKey: String,
        modelId: String,
        systemInstruction: String,
        historyPairs: List<Pair<String, String>>,
        userPrompt: String,
        attachedBitmaps: List<Bitmap> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = validateEndpointUrl(baseUrl.ifBlank { providerType.defaultBaseUrl })
            val isLocal = cleanBase.startsWith("http://127.0.0.1") || cleanBase.startsWith("http://localhost")
            val key = rawApiKey.trim()
            if (!isLocal) require(key.isNotEmpty()) { "مفتاح API غير مضبوط لهذا المزود." }
            val model = modelId.trim().ifBlank { providerType.defaultModel }
            val imgB64 = attachedBitmaps.firstOrNull { !it.isRecycled }?.let(::bitmapToJpegBase64)
            val contextPrompt = buildString {
                if (historyPairs.isNotEmpty()) {
                    append("سياق المحادثة السابقة:\n")
                    historyPairs.takeLast(8).forEach { (role, text) ->
                        val label = if (role == "model") "المساعد" else "المستخدم"
                        append("$label: ${text.take(1000)}\n")
                    }
                    append("\nالطلب الحالي:\n")
                }
                append(userPrompt)
            }
            when (providerType) {
                ExternalAiProviderType.COMPATIBLE ->
                    callCompatibleChatCompletions(cleanBase, key, model, systemInstruction, contextPrompt, imgB64)

                ExternalAiProviderType.GEMINI ->
                    callGeminiPlainText(cleanBase, key, model, systemInstruction, contextPrompt, imgB64)

                ExternalAiProviderType.ANTHROPIC ->
                    callAnthropicMessages(cleanBase, key, model, systemInstruction, contextPrompt, imgB64)
            }.trim().ifBlank { error("استجابة فارغة من النموذج المحدد.") }
        }
    }

    private fun callGeminiPlainText(
        cleanBase: String,
        key: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        imgB64: String?
    ): String {
        val parts = JSONArray().apply {
            if (imgB64 != null) {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", imgB64)
                    })
                })
            }
            put(JSONObject().apply { put("text", userPrompt) })
        }
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", systemInstruction) })
                })
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", parts)
                })
            })
        }
        val req = Request.Builder()
            .url("$cleanBase/models/$model:generateContent?key=$key")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("خطأ Gemini API (${resp.code}): ${extractApiError(body)}")
            }
            val json = JSONObject(body)
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun callCompatibleChatCompletions(
        cleanBase: String,
        key: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        imgB64: String?
    ): String {
        val userContent: Any = if (imgB64 != null) {
            JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", userPrompt)
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:image/jpeg;base64,$imgB64")
                    })
                })
            }
        } else {
            userPrompt
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userContent)
                })
            })
        }

        val req = Request.Builder()
            .url("$cleanBase/chat/completions")
            .apply { if (key.isNotEmpty()) header("Authorization", "Bearer $key") }
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("خطأ من الخادم (${resp.code}): ${extractApiError(body)}")
            }
            val json = JSONObject(body)
            return json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private fun callGeminiRest(
        cleanBase: String,
        key: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        imgB64: String?
    ): String {
        val parts = JSONArray().apply {
            if (imgB64 != null) {
                put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", imgB64)
                    })
                })
            }
            put(JSONObject().apply { put("text", userPrompt) })
        }
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", systemInstruction) })
                })
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", parts)
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }

        val req = Request.Builder()
            .url("$cleanBase/models/$model:generateContent?key=$key")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("خطأ Gemini API (${resp.code}): ${extractApiError(body)}")
            }
            val json = JSONObject(body)
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun callAnthropicMessages(
        cleanBase: String,
        key: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        imgB64: String?
    ): String {
        val contentArr = JSONArray().apply {
            if (imgB64 != null) {
                put(JSONObject().apply {
                    put("type", "image")
                    put("source", JSONObject().apply {
                        put("type", "base64")
                        put("media_type", "image/jpeg")
                        put("data", imgB64)
                    })
                })
            }
            put(JSONObject().apply {
                put("type", "text")
                put("text", userPrompt)
            })
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 8192)
            put("system", systemInstruction)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", contentArr)
                })
            })
        }
        val req = Request.Builder()
            .url("$cleanBase/messages")
            .header("x-api-key", key)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("خطأ Anthropic (${resp.code}): ${extractApiError(body)}")
            }
            val json = JSONObject(body)
            val blocks = json.getJSONArray("content")
            return buildString {
                for (i in 0 until blocks.length()) {
                    val b = blocks.getJSONObject(i)
                    if (b.optString("type") == "text") append(b.optString("text"))
                }
            }
        }
    }

    internal fun parseModelsResponse(providerType: ExternalAiProviderType, rawJson: String): List<String> = runCatching {
        val root = JSONObject(rawJson)
        when (providerType) {
            ExternalAiProviderType.GEMINI -> {
                val arr = root.optJSONArray("models") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name").removePrefix("models/")
                        val methods = obj.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                        if (name.isNotBlank() && (methods.isEmpty() || methods.contains("generateContent"))) {
                            add(name)
                        }
                    }
                }.take(30)
            }
            ExternalAiProviderType.ANTHROPIC,
            ExternalAiProviderType.COMPATIBLE -> {
                val arr = root.optJSONArray("data") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.getJSONObject(i).optString("id")
                        if (id.isNotBlank()) add(id)
                    }
                }.sorted().take(40)
            }
        }
    }.getOrDefault(emptyList())

    internal fun parseAiEditPlan(rawText: String): StudioAiEditPlan {
        val candidateJson = extractJsonObjectText(rawText)
        if (candidateJson != null) {
            runCatching {
                val obj = JSONObject(candidateJson)
                val opsArr = obj.optJSONArray("fileOperations")
                val ops = buildList {
                    if (opsArr != null) {
                        for (i in 0 until opsArr.length()) {
                            val item = opsArr.getJSONObject(i)
                            val path = item.optString("path").trim()
                            if (path.isBlank()) continue
                            val action = if (item.optString("action").equals("delete", ignoreCase = true)) {
                                StudioFileOpAction.DELETE
                            } else {
                                StudioFileOpAction.UPSERT
                            }
                            add(
                                StudioFileOp(
                                    action = action,
                                    path = path,
                                    content = item.optString("content", "")
                                )
                            )
                        }
                    }
                }
                return StudioAiEditPlan(
                    assistantReply = obj.optString("assistantReply").ifBlank { "تم تنفيذ التعديلات المطلوبة على المشروع." },
                    summary = obj.optString("summary", "تحديث ملفات المشروع"),
                    requiresApprovalByModel = obj.optBoolean("requiresApproval", false),
                    approvalReason = obj.optString("approvalReason", ""),
                    operations = ops
                )
            }
        }
        return StudioAiEditPlan(
            assistantReply = rawText.trim().ifBlank { "لم يصل رد واضح من المساعد." },
            summary = "رد محادثة دون تعديل ملفات",
            requiresApprovalByModel = false,
            approvalReason = "",
            operations = emptyList()
        )
    }

    private fun extractJsonObjectText(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val fenced = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)
        if (fenced != null) return fenced
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace in 0 until lastBrace) trimmed.substring(firstBrace, lastBrace + 1) else null
    }

    private fun extractApiError(body: String): String = runCatching {
        val obj = JSONObject(body)
        obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: obj.optString("message").takeIf { it.isNotBlank() }
            ?: body.take(180)
    }.getOrDefault(body.take(180))

    private fun bitmapToJpegBase64(bmp: Bitmap): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
