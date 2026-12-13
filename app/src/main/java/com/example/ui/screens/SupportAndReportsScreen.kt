package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.SupportTicketDto
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.utils.QrCodeHelper
import com.example.viewmodel.ShamCommunityViewModel

@Composable
fun SupportAndReportsScreen(
    viewModel: ShamCommunityViewModel,
    initialTab: Int = 0, // 0 = Technical Support, 1 = Reports
    prefillReportTarget: Pair<String, String>? = null,
    onOpenAuthPortal: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val waUrl = stringResource(R.string.support_whatsapp_url)
    val waDisplay = stringResource(R.string.support_whatsapp_number)
    val uid = viewModel.currentUserId

    val tickets by viewModel.mySupportTickets.collectAsStateWithLifecycle()
    val reports by viewModel.myReports.collectAsStateWithLifecycle()
    val activeReplies by viewModel.activeTicketReplies.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var selectedTicket by remember { mutableStateOf<SupportTicketDto?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("support_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text("مركز الدعم الفني والبلاغات", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("تواصل مباشر عبر واتساب، تذاكر الدعم، وتتبع البلاغات", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
        }

        banner?.let { msg ->
            ShamGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearBanner) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = ShamSilverMuted)
                    }
                }
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الدعم الفني") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("البلاغات") })
        }

        if (selectedTab == 0) {
            // Direct WhatsApp Support + Scannable QR Code
            val qrBitmap = remember(waUrl) { QrCodeHelper.generateQrBitmap(waUrl, 480) }
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShamGlowIconBox(icon = Icons.Outlined.SupportAgent, contentDescription = "واتساب الدعم", boxSize = 42.dp)
                        Column(Modifier.weight(1f)) {
                            Text("التواصل الفوري مع الدعم الفني", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text("واتساب الرسمي: $waDisplay", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                        }
                    }

                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("open_support_whatsapp_btn")
                    ) {
                        Icon(Icons.Outlined.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("فتح محادثة واتساب الدعم ($waDisplay)")
                    }

                    if (qrBitmap != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                                Text("امسح رمز QR للتواصل من جهاز آخر", style = MaterialTheme.typography.labelLarge, color = ShamSilverBright)
                            }
                            Box(
                                modifier = Modifier
                                    .size(170.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .padding(8.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "رمز QR لدعم Sham AI",
                                    modifier = Modifier.fillMaxSize().testTag("support_qr_image")
                                )
                            }
                        }
                    }
                }
            }

            // Support Ticket Form & History
            if (uid == null) {
                AccountStatusCard(
                    userEmail = null,
                    displayName = null,
                    isSignedIn = false,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {},
                    onOpenAuthPortal = onOpenAuthPortal
                )
            } else {
                var subject by remember { mutableStateOf("") }
                var category by remember { mutableStateOf("technical") }
                var description by remember { mutableStateOf("") }
                var screenshotUri by remember { mutableStateOf<Uri?>(null) }

                val picPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    screenshotUri = uri
                }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("فتح تذكرة دعم تقنية", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(
                                listOf(
                                    "technical" to "مشكلة تقنية",
                                    "account" to "الحساب والمزامنة",
                                    "maps" to "الخرائط",
                                    "chat" to "Sham Chat",
                                    "social" to "Social Manager"
                                )
                            ) { (key, label) ->
                                FilterChip(selected = category == key, onClick = { category = key }, label = { Text(label) })
                            }
                        }
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text("عنوان المشكلة") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("support_subject_input")
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("وصف المشكلة والخطوات التي قمت بها") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("support_desc_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { picPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (screenshotUri != null) "تم إرفاق لقطة شاشة" else "إرفاق لقطة شاشة")
                            }
                            Button(
                                onClick = {
                                    viewModel.createSupportTicket(category, subject, description, screenshotUri) {
                                        subject = ""
                                        description = ""
                                        screenshotUri = null
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                modifier = Modifier.weight(1f).testTag("submit_support_ticket_btn")
                            ) {
                                Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إرسال التذكرة")
                            }
                        }
                    }
                }

                Text("سجل تذاكري (${tickets.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                tickets.forEach { ticket ->
                    ShamGlassCard(
                        onClick = {
                            selectedTicket = ticket
                            viewModel.openTicketReplies(ticket.id)
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ticket.subject, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
                                Text(ticket.trackingCode, style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                            }
                            Text("الحالة: ${ticketStatusArabic(ticket.status)}", style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                            ticket.lastReplyPreview?.let {
                                Text("آخر رد: $it", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // FAQ section
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.HelpOutline, contentDescription = null, tint = ShamEmerald)
                        Text("الأسئلة الشائعة", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    }
                    Text("• هل تطبيق Sham AI مجاني بالكامل؟ نعم، جميع نماذج الذكاء الاصطناعي ومزايا التطبيق مجانية دون اشتراكات.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    Text("• كيف تضمن الخصوصية في Sham Chat؟ الحظر صامت تماماً ولا يتم إشعار الطرف المحظور، مع تحكم كامل بظهور آخر ظهور والحالات.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    Text("• هل يطلب Sham Social Manager كلمة مرور حساباتي؟ لا أبداً، يستخدم فقط OAuth الرسمي أو Bot Token مشفر.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
            }
        } else {
            // Reports Center Tab
            if (uid == null) {
                AccountStatusCard(
                    userEmail = null,
                    displayName = null,
                    isSignedIn = false,
                    onSyncNow = {},
                    onSignOut = {},
                    onAuthSuccess = {},
                    onOpenAuthPortal = onOpenAuthPortal
                )
            } else {
                var targetType by remember(prefillReportTarget) { mutableStateOf(prefillReportTarget?.first ?: "app_bug") }
                var targetId by remember(prefillReportTarget) { mutableStateOf(prefillReportTarget?.second ?: "general") }
                var category by remember { mutableStateOf("abuse") }
                var description by remember { mutableStateOf("") }
                var screenshotUri by remember { mutableStateOf<Uri?>(null) }

                val picPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    screenshotUri = uri
                }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShamGlowIconBox(icon = Icons.Outlined.Flag, contentDescription = "إرسال بلاغ", boxSize = 38.dp)
                            Text("تقديم بلاغ جديد", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(
                                listOf(
                                    "abuse" to "محتوى مسيء",
                                    "impersonation" to "انتحال شخصية",
                                    "fraud" to "احتيال",
                                    "inappropriate" to "غير لائق",
                                    "spam" to "إزعاج",
                                    "technical" to "خلل تقني",
                                    "privacy" to "انتهاك خصوصية",
                                    "other" to "أخرى"
                                )
                            ) { (key, label) ->
                                FilterChip(selected = category == key, onClick = { category = key }, label = { Text(label) })
                            }
                        }
                        OutlinedTextField(
                            value = targetId,
                            onValueChange = { targetId = it },
                            label = { Text("معرّف المحتوى أو الحساب المبلغ عنه ($targetType)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("تفاصيل البلاغ") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("report_description_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { picPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (screenshotUri != null) "تم إرفاق صورة" else "إرفاق لقطة شاشة")
                            }
                            Button(
                                onClick = {
                                    viewModel.submitReport(targetType, targetId, category, description, screenshotUri) {
                                        description = ""
                                        screenshotUri = null
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ShamWarning, contentColor = ShamObsidian),
                                modifier = Modifier.weight(1f).testTag("submit_report_btn")
                            ) {
                                Icon(Icons.Outlined.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إرسال البلاغ")
                            }
                        }
                    }
                }

                Text("متابعة بلاغاتي (${reports.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                reports.forEach { rep ->
                    ShamGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(rep.trackingCode, style = MaterialTheme.typography.titleSmall, color = ShamBlue, modifier = Modifier.weight(1f))
                                Text(reportStatusArabic(rep.status), style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                            }
                            Text("الفئة: ${rep.category} | النوع: ${rep.targetType}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                            Text(rep.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            rep.adminNote?.takeIf { it.isNotBlank() }?.let { note ->
                                Text("ملاحظة الإدارة: $note", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedTicket?.let { tk ->
        var replyDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selectedTicket = null },
            title = { Text("${tk.subject} (${tk.trackingCode})") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(tk.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                    HorizontalDivider()
                    activeReplies.forEach { rp ->
                        ShamGlassCard {
                            Column {
                                Text(rp.senderName, style = MaterialTheme.typography.labelSmall, color = if (rp.fromAdmin) ShamEmerald else ShamBlue)
                                Text(rp.body, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        label = { Text("أضف رداً على التذكرة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.sendTicketReply(tk.id, replyDraft, asAdmin = false)
                        replyDraft = ""
                    },
                    enabled = replyDraft.isNotBlank()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إرسال")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedTicket = null }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
fun ShamReportDialog(
    targetType: String,
    targetId: String,
    onSubmit: (category: String, description: String, screenshotUri: Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    var category by remember { mutableStateOf("abuse") }
    var description by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<Uri?>(null) }
    val picPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        screenshotUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إبلاغ عن محتوى ($targetType)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            "abuse" to "إساءة",
                            "impersonation" to "انتحال",
                            "fraud" to "احتيال",
                            "spam" to "إزعاج",
                            "privacy" to "خصوصية"
                        )
                    ) { (key, label) ->
                        FilterChip(selected = category == key, onClick = { category = key }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("سبب البلاغ") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { picPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (screenshotUri != null) "تم إرفاق لقطة شاشة" else "إرفاق لقطة شاشة (اختياري)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(category, description, screenshotUri) },
                enabled = description.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = ShamWarning, contentColor = ShamObsidian)
            ) { Text("إرسال البلاغ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

private fun ticketStatusArabic(status: String): String = when (status) {
    "answered" -> "تم الرد من الدعم"
    "closed" -> "مغلقة"
    else -> "مفتوحة قيد المراجعة"
}

private fun reportStatusArabic(status: String): String = when (status) {
    "in_review" -> "قيد المراجعة"
    "resolved" -> "تمت المعالجة"
    "dismissed" -> "مرفوض"
    else -> "معلّق"
}
