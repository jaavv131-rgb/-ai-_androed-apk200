package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ShamModelTier
import com.example.service.ShamVoiceService
import com.example.service.ShamVoiceServiceState
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.viewmodel.MainAppViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun VoiceAssistantScreen(
    viewModel: MainAppViewModel,
    onNavigateRoute: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isServiceRunning by ShamVoiceServiceState.isRunning.collectAsStateWithLifecycle()

    var isListening by remember { mutableStateOf(false) }
    var spokenText by remember { mutableStateOf("") }
    var assistantReply by remember { mutableStateOf("اضغط على زر التحدث لاستقبال أمر صوتي باللهجة السورية أو العربية.") }
    var statusText by remember { mutableStateOf("الميكروفون مغلق (لا يستمع خفية).") }

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale("ar", "SY")
            }
        }
        engine
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }

    DisposableEffect(Unit) {
        onDispose {
            recognizer?.destroy()
            tts.stop()
            tts.shutdown()
        }
    }

    fun handleVoiceCommand(command: String) {
        spokenText = command
        val lower = command.lowercase()
        when {
            "افتح المتصفح" in lower || "شغل المتصفح" in lower -> {
                assistantReply = "حاضر، جاري فتح المتصفح."
                tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_tts")
                onNavigateRoute("browser")
            }
            "افتح الدردشة" in lower || "شام شات" in lower || "الدردشات" in lower -> {
                assistantReply = "حاضر، جاري فتح Sham Chat."
                tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_tts")
                onNavigateRoute("sham_chat")
            }
            "مشاركة الشاشة" in lower || "شام فيجن" in lower -> {
                assistantReply = "حاضر، سأفتح لك مركز الرؤية الذكية للشاشة."
                tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_tts")
                onNavigateRoute("vision")
            }
            "الأدوات" in lower || "الملاحظات" in lower -> {
                assistantReply = "حاضر، جاري الانتقال للأدوات اليومية."
                tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_tts")
                onNavigateRoute("daily_tools")
            }
            else -> {
                assistantReply = "جارٍ التفكير…"
                viewModel.sendMessage(command)
                scope.launch {
                    assistantReply = "تم إرسال سؤالك «$command» إلى Sham AI. يمكنك سماع الرد أو متابعته في المحادثة."
                    tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_tts")
                }
            }
        }
    }

    fun startListening() {
        if (recognizer == null) {
            statusText = "خدمة التعرف الصوتي غير متوفرة على هذا الجهاز."
            return
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                statusText = "أستمع إليك الآن…"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
                statusText = "تمت المعالجة."
            }
            override fun onError(error: Int) {
                isListening = false
                statusText = "لم أتمكن من سماع الصوت بوضوح (رمز $error). حاول مرة أخرى."
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) handleVoiceCommand(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SY")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
        }
        recognizer.startListening(intent)
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening()
        else statusText = "تم رفض صلاحية الميكروفون. لا يمكن استخدام المساعد الصوتي دون موافقتك."
    }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("المساعد الصوتي Sham AI", style = MaterialTheme.typography.headlineMedium, color = ShamSilverBright)
        }

        ShamGlassCard {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ShamGlowIconBox(
                    icon = if (isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                    contentDescription = "تحدث مع شام AI",
                    boxSize = 84.dp,
                    iconTint = if (isListening) ShamError else ShamEmerald,
                    onClick = {
                        if (isListening) {
                            recognizer?.stopListening()
                            isListening = false
                            statusText = "تم إيقاف الاستماع."
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startListening()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )
                Text(statusText, style = MaterialTheme.typography.bodyMedium, color = ShamEmerald)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                startListening()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("voice_start_button")
                    ) {
                        Text("ابدأ التحدث")
                    }
                    OutlinedButton(onClick = {
                        tts.speak(assistantReply, TextToSpeech.QUEUE_FLUSH, null, "sham_replay")
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text(" قراءة الرد")
                    }
                }
            }
        }

        if (spokenText.isNotBlank()) {
            ShamGlassCard {
                Text("كلامك:", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                Spacer(Modifier.height(4.dp))
                Text(spokenText, style = MaterialTheme.typography.bodyLarge, color = ShamSilverBright)
            }
        }

        ShamGlassCard {
            Text("استجابة المساعد (${ShamModelTier.fromKey(settings.selectedModelKey).displayName}):", style = MaterialTheme.typography.labelMedium, color = ShamEmerald)
            Spacer(Modifier.height(4.dp))
            Text(assistantReply, style = MaterialTheme.typography.bodyLarge, color = ShamSilverBright)
        }

        ShamGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.weight(1f)) {
                    Text("خدمة الخلفية الرسمية للمساعد الصوتي", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        "تُظهر إشعاراً واضحاً أثناء التفعيل ولا تسجّل خفية أبداً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                val intent = Intent(context, ShamVoiceService::class.java).apply { action = ShamVoiceService.ACTION_START }
                                ContextCompat.startForegroundService(context, intent)
                                viewModel.setVoiceBackground(true)
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            context.startService(Intent(context, ShamVoiceService::class.java).apply { action = ShamVoiceService.ACTION_STOP })
                            viewModel.setVoiceBackground(false)
                        }
                    },
                    modifier = Modifier.testTag("voice_bg_switch")
                )
            }
        }
    }
}
