package com.example.video

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

data class StudioTtsVoicePreset(
    val key: String,
    val labelAr: String,
    val labelEn: String,
    val locale: Locale,
    val pitch: Float = 1.0f,
    val speechRate: Float = 1.0f
)

/**
 * On-device Android [TextToSpeech] synthesizer that renders narration directly to a local WAV file
 * for placement on the Montage Studio audio timeline. Requires zero permissions and works offline
 * whenever the selected language voice is installed on the device.
 */
object StudioTtsHelper {
    val presets: List<StudioTtsVoicePreset> = listOf(
        StudioTtsVoicePreset("ar_sy", "عربي (طبيعي)", "Arabic (Natural)", Locale("ar", "SY"), 1.0f, 1.0f),
        StudioTtsVoicePreset("ar_deep", "عربي (عميق سينمائي)", "Arabic (Deep)", Locale("ar", "SA"), 0.80f, 0.92f),
        StudioTtsVoicePreset("ar_soft", "عربي (ناعم)", "Arabic (Soft)", Locale("ar", "EG"), 1.18f, 0.98f),
        StudioTtsVoicePreset("ar_fast", "عربي (سريع للريلز)", "Arabic (Fast Reels)", Locale("ar", "SY"), 1.05f, 1.22f),
        StudioTtsVoicePreset("en_us", "إنجليزي (أمريكي)", "English (US)", Locale.US, 1.0f, 1.0f),
        StudioTtsVoicePreset("en_gb", "إنجليزي (بريطاني)", "English (UK)", Locale.UK, 0.96f, 0.96f),
        StudioTtsVoicePreset("fr_fr", "فرنسي", "French", Locale.FRENCH, 1.0f, 1.0f),
        StudioTtsVoicePreset("tr_tr", "تركي", "Turkish", Locale("tr", "TR"), 1.0f, 1.0f)
    )

    suspend fun synthesizeToWav(
        context: Context,
        text: String,
        preset: StudioTtsVoicePreset,
        outputFile: File,
        timeoutMs: Long = 20_000L
    ): Result<File> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("النص فارغ."))
        outputFile.parentFile?.mkdirs()

        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Result<File>> { cont ->
                var engine: TextToSpeech? = null
                val finish: (Result<File>) -> Unit = { res ->
                    runCatching { engine?.stop(); engine?.shutdown() }
                    engine = null
                    if (cont.isActive) cont.resume(res)
                }
                engine = TextToSpeech(context.applicationContext) { status ->
                    val tts = engine
                    if (status != TextToSpeech.SUCCESS || tts == null) {
                        finish(Result.failure(IllegalStateException("محرك تحويل النص إلى كلام غير متوفر على هذا الجهاز.")))
                        return@TextToSpeech
                    }
                    val langRes = tts.setLanguage(preset.locale)
                    if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        // Fallback to generic Arabic or device default without crashing
                        tts.setLanguage(Locale("ar"))
                    }
                    tts.setPitch(preset.pitch.coerceIn(0.5f, 1.8f))
                    tts.setSpeechRate(preset.speechRate.coerceIn(0.5f, 2.0f))

                    val utteranceId = "sham_tts_${UUID.randomUUID()}"
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            if (outputFile.isFile && outputFile.length() > 44L) {
                                finish(Result.success(outputFile))
                            } else {
                                finish(Result.failure(IllegalStateException("تعذر حفظ ملف الصوت المُولّد.")))
                            }
                        }

                        @Deprecated("Deprecated in Android API")
                        override fun onError(id: String?) {
                            finish(Result.failure(IllegalStateException("فشل توليد الصوت.")))
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            finish(Result.failure(IllegalStateException("فشل توليد الصوت (رمز $errorCode).")))
                        }
                    })

                    val params = Bundle().apply {
                        putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                    }
                    val code = tts.synthesizeToFile(cleaned, params, outputFile, utteranceId)
                    if (code != TextToSpeech.SUCCESS) {
                        finish(Result.failure(IllegalStateException("لم يتمكن محرك TTS من بدء التوليد.")))
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { engine?.stop(); engine?.shutdown() }
                    engine = null
                }
            }
        }
        return result ?: Result.failure(IllegalStateException("انتهت مهلة توليد التعليق الصوتي."))
    }
}
