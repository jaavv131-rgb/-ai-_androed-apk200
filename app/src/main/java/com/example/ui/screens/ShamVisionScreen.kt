package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.ScreenShare
import androidx.compose.material.icons.outlined.StopScreenShare
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.ShamVisionService
import com.example.service.ShamVisionStateHolder
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.utils.PhoneControlHelper
import com.example.viewmodel.MainAppViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShamVisionScreen(
    viewModel: MainAppViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isSharing by ShamVisionStateHolder.isSharing.collectAsStateWithLifecycle()
    val latestFrame by ShamVisionStateHolder.latestFrame.collectAsStateWithLifecycle()
    val analysisText by viewModel.visionAnalysis.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isVisionAnalyzing.collectAsStateWithLifecycle()

    var customPrompt by remember { mutableStateOf("اقرأ النصوص الظاهرة واشرح لي الخطوة التالية.") }

    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) engine?.language = Locale("ar", "SY")
        }
        engine
    }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svcIntent = Intent(context, ShamVisionService::class.java).apply {
                action = ShamVisionService.ACTION_START
                putExtra(ShamVisionService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ShamVisionService.EXTRA_DATA_INTENT, result.data)
            }
            ContextCompat.startForegroundService(context, svcIntent)
            viewModel.logAudit("privacy", "بدء مشاركة الشاشة Sham Vision", "منح المستخدم موافقة Android الرسمية على التقاط الشاشة.")
        }
    }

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
            Text("Sham Vision — الرؤية الذكية للشاشة", style = MaterialTheme.typography.headlineMedium, color = ShamSilverBright)
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "مشاركة الشاشة تتم فقط بموافقة Android الرسمية، ويمكنك إيقافها فوراً في أي لحظة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isSharing) {
                        Button(
                            onClick = {
                                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("start_screen_share_button")
                        ) {
                            Icon(Icons.Outlined.ScreenShare, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("مشاركة الشاشة")
                        }
                    } else {
                        Button(
                            onClick = {
                                context.startService(Intent(context, ShamVisionService::class.java).apply {
                                    action = ShamVisionService.ACTION_STOP
                                })
                                viewModel.logAudit("privacy", "إيقاف مشاركة الشاشة", "أوقف المستخدم مشاركة الشاشة فوراً.")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = ShamSilverBright),
                            modifier = Modifier.weight(1f).testTag("stop_screen_share_button")
                        ) {
                            Icon(Icons.Outlined.StopScreenShare, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إيقاف المشاركة فوراً")
                        }
                    }
                }

                OutlinedButton(
                    onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_VOICE_INPUT_SETTINGS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Assistant, contentDescription = null, tint = ShamEmerald)
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار Sham AI كمساعد افتراضي في إعدادات النظام")
                }
            }
        }

        latestFrame?.let { bmp ->
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("لقطة الشاشة الحالية (معالجة فقط عند طلبك):", style = MaterialTheme.typography.labelMedium, color = ShamEmerald)
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "معاينة الشاشة المشاركة",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { customPrompt = it },
                        label = { Text("ماذا تريد من Sham Vision؟") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { viewModel.analyzeScreenBitmap(bmp, "اقرأ جميع النصوص والعناصر الظاهرة على الشاشة.") }, label = { Text("قراءة النصوص") })
                        AssistChip(onClick = { viewModel.analyzeScreenBitmap(bmp, "أرشدني داخل هذا التطبيق خطوة بخطوة.") }, label = { Text("إرشاد خطوة بخطوة") })
                        AssistChip(onClick = { viewModel.analyzeScreenBitmap(bmp, "ترجم ولخص المحتوى الظاهر بالعربية.") }, label = { Text("ترجمة وتلخيص") })
                        AssistChip(onClick = { viewModel.analyzeScreenBitmap(bmp, "ساعدني في حل المشكلة الظاهرة على شاشة الهاتف.") }, label = { Text("حل مشكلة") })
                    }
                    Button(
                        onClick = { viewModel.analyzeScreenBitmap(bmp, customPrompt) },
                        enabled = !isAnalyzing,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                        modifier = Modifier.fillMaxWidth().testTag("analyze_screen_button")
                    ) {
                        if (isAnalyzing) CircularProgressIndicator(modifier = Modifier.height(20.dp), color = ShamSilverBright)
                        else Text("تحليل الشاشة الآن")
                    }
                }
            }
        }

        if (analysisText.isNotBlank()) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("تحليل Sham Vision", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        IconButton(onClick = { tts.speak(analysisText, TextToSpeech.QUEUE_FLUSH, null, "vision_tts") }) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "قراءة صوتية", tint = ShamEmerald)
                        }
                    }
                    Text(analysisText, style = MaterialTheme.typography.bodyLarge, color = ShamSilverBright)
                }
            }
        }
    }
}
