package com.example.coding

import android.graphics.Bitmap
import com.example.data.remote.WebSearchService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout

class StudioAiOrchestrator(
    private val webSearchService: WebSearchService,
    private val secretVault: StudioSecretVault,
    private val externalAiClient: ExternalAiClient = ExternalAiClient()
) {
    private val editPlanSchema = Schema.obj(
        properties = mapOf(
            "assistantReply" to Schema.string("شرح مختصر وواضح بالعربية للتغييرات أو الإجابة للمستخدم"),
            "summary" to Schema.string("عنوان قصير للنسخة والتعديل المنفذ"),
            "requiresApproval" to Schema.boolean("true فقط عند حذف ملفات أو تعديلات جذرية واسعة"),
            "approvalReason" to Schema.string("سبب طلب الموافقة إن وجد"),
            "fileOperations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "action" to Schema.enumeration(listOf("upsert", "delete"), "نوع العملية على الملف"),
                        "path" to Schema.string("المسار النسبي داخل مساحة المشروع مثل index.html أو app/src/main/java/com/sham/app/MainActivity.kt"),
                        "content" to Schema.string("المحتوى الكامل المحدّث للملف عند action=upsert")
                    )
                ),
                description = "قائمة الملفات المراد إنشاؤها أو تحديثها أو حذفها"
            )
        )
    )

    private fun buildShamCodingModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = editPlanSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryShamModel by lazy { buildShamCodingModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackShamModel by lazy { buildShamCodingModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    suspend fun generateProjectEdit(
        project: StudioProject,
        activeFilePath: String?,
        userInstruction: String,
        attachedBitmap: Bitmap?,
        attachedDocText: String?,
        externalConnection: ExternalAiConnection?
    ): Result<StudioAiEditPlan> {
        val isLoopbackExternal = externalConnection?.baseUrl?.let { url ->
            val lower = url.lowercase()
            lower.startsWith("http://127.0.0.1") || lower.startsWith("http://localhost")
        } == true

        if (!webSearchService.isOnline() && !isLoopbackExternal) {
            val diagnostics = CodeDiagnosticsAndDiff.analyzeProject(project.files)
            val reply = CodeDiagnosticsAndDiff.formatOfflineDiagnosticSummary(project.name, diagnostics)
            return Result.success(
                StudioAiEditPlan(
                    assistantReply = reply,
                    summary = "فحص محلي بدون إنترنت",
                    requiresApprovalByModel = false,
                    approvalReason = "",
                    operations = emptyList()
                )
            )
        }

        val systemInstruction = buildCodingSystemInstruction(project)
        val contextualPrompt = buildProjectContextPrompt(project, activeFilePath, userInstruction, attachedDocText)

        if (externalConnection != null) {
            if (!externalConnection.consentToSendProjectFiles) {
                return Result.failure(
                    IllegalStateException("يلزم منح الموافقة الصريحة قبل إرسال ملفات المشروع إلى المساعد (${externalConnection.displayName}).")
                )
            }
            val rawKey = if (externalConnection.encryptedApiKey.isBlank() && isLoopbackExternal) {
                ""
            } else {
                secretVault.decryptSecret(externalConnection.encryptedApiKey)
                    .getOrElse {
                        if (isLoopbackExternal) ""
                        else return Result.failure(IllegalStateException("تعذر فك تشفير مفتاح API للمزود. أعد إدخال المفتاح."))
                    }
            }
            return externalAiClient.generateCodingEdit(
                providerType = externalConnection.providerType,
                baseUrl = externalConnection.baseUrl,
                rawApiKey = rawKey,
                modelId = externalConnection.selectedModel,
                systemInstruction = systemInstruction,
                userPrompt = contextualPrompt,
                attachedBitmap = attachedBitmap
            )
        }

        // Built-in Sham AI (Firebase AI Logic structured JSON output)
        return try {
            val req = content("user") {
                if (attachedBitmap != null && !attachedBitmap.isRecycled) {
                    image(attachedBitmap)
                }
                text("$systemInstruction\n\n$contextualPrompt")
            }
            val rawJson = try {
                withTimeout(45_000L) {
                    primaryShamModel.generateContent(req).text.orEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                withTimeout(45_000L) {
                    fallbackShamModel.generateContent(req).text.orEmpty()
                }
            }
            if (rawJson.isBlank()) {
                Result.failure(IllegalStateException("لم يُرجِع Sham AI استجابة صالحة. حاول إعادة صياغة الطلب."))
            } else {
                Result.success(externalAiClient.parseAiEditPlan(rawJson))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildCodingSystemInstruction(project: StudioProject): String = """
        أنت مهندس برمجيات خبير داخل استوديو البرمجة في Sham AI.
        نوع المشروع الحالي: ${project.type.arabicLabel} (${project.type.subtitle}).
        قواعد صارمة:
        1. لا تعِد كتابة المشروع من الصفر ما لم يطلب المستخدم ذلك؛ حافظ على الملفات غير المتأثرة وعدّل فقط ما يلزم بدقة.
        2. عند تعديل أي ملف، اكتب محتواه الكامل النظيف في fileOperations مع المسار النسبي الصحيح.
        3. أجب دائماً بصيغة JSON صالحة مطابقة للبنية:
           {"assistantReply":"...","summary":"...","requiresApproval":false,"approvalReason":"","fileOperations":[{"action":"upsert","path":"...","content":"..."}]}
        4. إذا كان طلب المستخدم سؤالاً أو شرحاً فقط، اترك fileOperations مصفوفة فارغة [].
        5. لا تضع أي مفاتيح API حقيقية أو أسرار في الكود المُولّد.
    """.trimIndent()

    private fun buildProjectContextPrompt(
        project: StudioProject,
        activeFilePath: String?,
        userInstruction: String,
        attachedDocText: String?
    ): String = buildString {
        appendLine("اسم المشروع: ${project.name}")
        appendLine("الوصف: ${project.description}")
        if (!activeFilePath.isNullOrBlank()) {
            appendLine("الملف المفتوح حالياً: $activeFilePath")
        }
        appendLine("\n=== قائمة ملفات المشروع ومحتواها ===")
        // Never leak .env secrets or hidden tokens
        var remainingBudget = 24_000
        val sortedFiles = project.files
            .filterNot { it.path.endsWith(".env") }
            .sortedByDescending { it.path == activeFilePath }
        for (file in sortedFiles) {
            if (remainingBudget <= 0) {
                appendLine("- ${file.path} (${file.content.length} حرف - تم اختصاره لضبط السياق)")
                continue
            }
            val snippet = file.content.take(remainingBudget.coerceAtMost(7500))
            remainingBudget -= snippet.length
            appendLine("--- FILE: ${file.path} ---")
            appendLine(snippet)
        }

        val recentChat = project.chatHistory.takeLast(6)
        if (recentChat.isNotEmpty()) {
            appendLine("\n=== آخر رسائل المشروع ===")
            recentChat.forEach { t ->
                appendLine("[${t.role}]: ${t.text.take(400)}")
            }
        }
        if (!attachedDocText.isNullOrBlank()) {
            appendLine("\n=== محتوى ملف مرفق مع الطلب ===")
            appendLine(attachedDocText.take(4000))
        }
        appendLine("\n=== طلب المستخدم الحالي ===")
        appendLine(userInstruction.trim())
    }
}
