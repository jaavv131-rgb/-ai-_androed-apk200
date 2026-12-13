package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.LocalOfflineEngine
import com.example.ai.ShamModelTier
import com.example.di.ShamContainer
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.utils.DocumentProcessor
import com.example.utils.MediaStudioProcessor
import com.example.viewmodel.ToolsWorkspaceViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyToolsScreen(
    viewModel: ToolsWorkspaceViewModel,
    container: ShamContainer,
    onOpenFilesScreen: () -> Unit,
    onOpenMediaCompressor: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val passwords by viewModel.passwords.collectAsStateWithLifecycle()
    val clipboardItems by viewModel.clipboardItems.collectAsStateWithLifecycle()

    val toolTabs = listOf(
        "الملاحظات",
        "التذكيرات والمنبه",
        "التقويم",
        "الحاسبة",
        "ماسح المستندات",
        "الحافظة",
        "المصروفات",
        "خزنة كلمات المرور",
        "قارئ PDF والضغط"
    )
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("daily_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("الأدوات اليومية الشاملة", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(toolTabs) { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag("daily_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> { // Notes
                var title by remember { mutableStateOf("") }
                var body by remember { mutableStateOf("") }
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إضافة ملاحظة", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("المحتوى") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                viewModel.saveNote(title, body)
                                title = ""
                                body = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ الملاحظة")
                        }
                    }
                }
                notes.forEach { n ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text(n.body, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                            }
                            IconButton(onClick = { viewModel.deleteNote(n.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            1 -> { // Reminders & Alarm
                var remTitle by remember { mutableStateOf("") }
                var remMins by remember { mutableStateOf("15") }
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("تذكير ومنبه مجدول", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        OutlinedTextField(value = remTitle, onValueChange = { remTitle = it }, label = { Text("عنوان التذكير") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = remMins, onValueChange = { remMins = it.filter(Char::isDigit) }, label = { Text("التنبيه بعد (دقيقة)") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                viewModel.addReminder(remTitle, remMins.toIntOrNull() ?: 15)
                                remTitle = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("جدولة التنبيه")
                        }
                    }
                }
                reminders.forEach { rem ->
                    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            IconButton(onClick = { viewModel.toggleReminder(rem) }) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = "إنجاز", tint = if (rem.completed) ShamEmerald else ShamSilverMuted)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(rem.title, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text("موعده: ${fmt.format(Date(rem.triggerAtMillis))}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                            }
                            IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            2 -> { // Calendar
                val cal = remember { Calendar.getInstance() }
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val today = cal.get(Calendar.DAY_OF_MONTH)
                val monthTitle = SimpleDateFormat("MMMM yyyy", Locale("ar")).format(cal.time)
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = ShamEmerald)
                            Text(monthTitle, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (day in 1..daysInMonth) {
                                val isToday = day == today
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isToday) ShamEmerald else ShamSurfaceElevated)
                                ) {
                                    Text(
                                        "$day",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isToday) ShamObsidian else ShamSilverBright,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        Text("التذكيرات النشطة هذا الشهر: ${reminders.count { !it.completed }}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                    }
                }
            }

            3 -> { // Calculator
                var expr by remember { mutableStateOf("") }
                var calcOut by remember { mutableStateOf("0") }
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Calculate, contentDescription = null, tint = ShamEmerald)
                            Text("الحاسبة العلمية السريعة", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        OutlinedTextField(
                            value = expr,
                            onValueChange = { expr = it },
                            label = { Text("العملية الحسابية") },
                            placeholder = { Text("مثال: (250 * 4) + 150 / 2") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("النتيجة: $calcOut", style = MaterialTheme.typography.headlineMedium, color = ShamEmerald)
                        Button(
                            onClick = {
                                val res = container.localOfflineEngine.evaluateSimpleMath(expr)
                                calcOut = res?.toString() ?: "صيغة غير صالحة"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("احسب") }
                    }
                }
            }

            4 -> { // Document Scanner (Photo + Gemini OCR)
                var scannedBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var ocrText by remember { mutableStateOf("") }
                var isOcrBusy by remember { mutableStateOf(false) }

                val cameraSnap = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
                    if (bmp != null) {
                        scannedBitmap = bmp
                        isOcrBusy = true
                        scope.launch {
                            container.aiRepository.generateSingleShot(
                                ShamModelTier.SHAM_PRO,
                                "استخرج جميع النصوص من هذا المستند المصور بدقة وحافظ على التنسيق:",
                                listOf(bmp)
                            ).onSuccess { ocrText = it }.onFailure { ocrText = it.localizedMessage.orEmpty() }
                            isOcrBusy = false
                        }
                    }
                }
                val galleryScan = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) {
                        scope.launch {
                            val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri)
                            if (bmp != null) {
                                scannedBitmap = bmp
                                isOcrBusy = true
                                container.aiRepository.generateSingleShot(
                                    ShamModelTier.SHAM_PRO,
                                    "استخرج جميع النصوص والأرقام من صورة المستند هذه بدقة:",
                                    listOf(bmp)
                                ).onSuccess { ocrText = it }.onFailure { ocrText = it.localizedMessage.orEmpty() }
                                isOcrBusy = false
                            }
                        }
                    }
                }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("ماسح المستندات الذكي (OCR)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { cameraSnap.launch(null) },
                                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصوير مستند")
                            }
                            OutlinedButton(
                                onClick = { galleryScan.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) { Text("من المعرض") }
                        }
                        scannedBitmap?.let {
                            Image(bitmap = it.asImageBitmap(), contentDescription = "مستند ممسوح", modifier = Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Fit)
                        }
                        if (isOcrBusy) Text("جارٍ استخراج النص…", color = ShamBlue)
                        if (ocrText.isNotBlank()) {
                            Text(ocrText, color = ShamSilverBright)
                            OutlinedButton(onClick = { viewModel.saveNote("مستند ممسوح", ocrText, "مسح ضوئي") }) {
                                Text("حفظ النص كملاحظة")
                            }
                        }
                    }
                }
            }

            5 -> { // Clipboard Manager
                var clipInput by remember { mutableStateOf("") }
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("مدير الحافظة", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val current = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (current.isNotBlank()) viewModel.addClipboardItem(current)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد النص الحالي من حافظة النظام")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = clipInput, onValueChange = { clipInput = it }, label = { Text("أو أضف نصاً") }, modifier = Modifier.weight(1f))
                            Button(onClick = {
                                viewModel.addClipboardItem(clipInput)
                                clipInput = ""
                            }) { Text("إضافة") }
                        }
                    }
                }
                clipboardItems.forEach { item ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.content, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.toggleClipboardPin(item) }) {
                                Icon(Icons.Outlined.PushPin, contentDescription = "تثبيت", tint = if (item.pinned) ShamEmerald else ShamSilverMuted)
                            }
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Sham Clip", item.content))
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ", tint = ShamEmerald)
                            }
                            IconButton(onClick = { viewModel.deleteClipboardItem(item.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            6 -> { // Expenses Tracker
                var expTitle by remember { mutableStateOf("") }
                var expAmount by remember { mutableStateOf("") }
                var expCurrency by remember { mutableStateOf("ل.س") }
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("متتبع المصروفات", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        OutlinedTextField(value = expTitle, onValueChange = { expTitle = it }, label = { Text("البيان") }, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = expAmount, onValueChange = { expAmount = it }, label = { Text("المبلغ") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = expCurrency, onValueChange = { expCurrency = it }, label = { Text("العملة") }, modifier = Modifier.width(96.dp))
                        }
                        Button(
                            onClick = {
                                val amt = expAmount.toDoubleOrNull() ?: 0.0
                                viewModel.addExpense(expTitle, amt, expCurrency, "شخصي")
                                expTitle = ""
                                expAmount = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.AttachMoney, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تسجيل مصروف")
                        }
                    }
                }
                expenses.forEach { exp ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(exp.title, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text("${exp.amount} ${exp.currency} • ${exp.category}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                            IconButton(onClick = { viewModel.deleteExpense(exp.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            7 -> { // Encrypted Password Vault
                var svc by remember { mutableStateOf("") }
                var user by remember { mutableStateOf("") }
                var pass by remember { mutableStateOf("") }
                var revealedId by remember { mutableStateOf<String?>(null) }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamEmerald)
                            Text("خزنة كلمات المرور المشفرة (AES-256 Keystore)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        OutlinedTextField(value = svc, onValueChange = { svc = it }, label = { Text("الخدمة أو الموقع") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("اسم المستخدم / البريد") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("كلمة المرور") }, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                viewModel.saveEncryptedPassword(svc, user, pass)
                                svc = ""
                                user = ""
                                pass = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تشفير وحفظ") }
                    }
                }
                passwords.forEach { p ->
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.serviceName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                Text(p.username, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                if (revealedId == p.id) {
                                    Text("كلمة المرور: ${viewModel.decryptPassword(p.encryptedSecret)}", style = MaterialTheme.typography.bodyMedium, color = ShamEmerald)
                                }
                            }
                            IconButton(onClick = { revealedId = if (revealedId == p.id) null else p.id }) {
                                Icon(Icons.Outlined.Visibility, contentDescription = "إظهار/إخفاء", tint = ShamEmerald)
                            }
                            IconButton(onClick = { viewModel.deletePassword(p.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = ShamSilverMuted)
                            }
                        }
                    }
                }
            }

            else -> { // PDF Reader & Media Compressor shortcuts
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("قارئ PDF وضغط الصور والفيديو", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        Button(
                            onClick = onOpenFilesScreen,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح قارئ ومحلل PDF والمستندات")
                        }
                        OutlinedButton(
                            onClick = onOpenMediaCompressor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح أداة ضغط الصور وقص الفيديو")
                        }
                    }
                }
            }
        }
    }
}
