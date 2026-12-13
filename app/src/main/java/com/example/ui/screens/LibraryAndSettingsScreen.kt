package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.ai.ShamModelTier
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.utils.PhoneControlHelper
import com.example.utils.QrCodeHelper
import com.example.utils.UpdateManager
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun LibraryScreen(
    viewModel: MainAppViewModel,
    onOpenConversation: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("library_back_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
                }
                Text("مكتبة المحادثات المحفوظة", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
            }
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                label = { Text("بحث في المحادثات") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("library_search_input")
            )
        }
        if (conversations.isEmpty()) {
            item {
                ShamGlassCard {
                    Text("لا توجد محادثات محفوظة مطابقة حالياً.", color = ShamSilverMuted)
                }
            }
        }
        items(conversations, key = { it.id }) { conv ->
            ShamGlassCard(onClick = { onOpenConversation(conv.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, tint = ShamEmerald)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(conv.title, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(conv.lastPreview, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2)
                        Text("الرسائل: ${conv.messageCount} • ${conv.modelTier}", style = MaterialTheme.typography.labelMedium, color = ShamBlue)
                    }
                    IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "حذف المحادثة", tint = ShamSilverMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndSupportScreen(
    mainViewModel: MainAppViewModel,
    toolsViewModel: ToolsWorkspaceViewModel,
    isAdmin: Boolean = false,
    onOpenFontsScreen: () -> Unit,
    onOpenMerchantScreen: () -> Unit,
    onOpenSupportCenter: () -> Unit = {},
    onOpenReportsCenter: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenSignInMethods: () -> Unit = {},
    onOpenAuthPortal: () -> Unit = {},
    onOpenVerificationAgent: () -> Unit = {},
    onAuthChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val syncMessage by mainViewModel.syncMessage.collectAsStateWithLifecycle()
    val auditLogs by mainViewModel.auditLogs.collectAsStateWithLifecycle()
    val releases by toolsViewModel.releases.collectAsStateWithLifecycle()
    val updateStatus by toolsViewModel.updateStatus.collectAsStateWithLifecycle()
    val currentUser = Firebase.auth.currentUser

    var showWipeConfirm by remember { mutableStateOf(false) }
    var manifestUrlInput by remember(settings.updateManifestUrl) { mutableStateOf(settings.updateManifestUrl) }
    var devVersionName by remember { mutableStateOf("1.1.0") }
    var devChangelog by remember { mutableStateOf("تحسينات سرعة وأدوات جديدة") }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toolsViewModel.inspectLocalApkUpdate(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("الإعدادات والدعم والخصوصية", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        AccountStatusCard(
            userEmail = currentUser?.email,
            displayName = currentUser?.displayName,
            photoUrl = currentUser?.photoUrl?.toString(),
            userPhone = currentUser?.phoneNumber,
            isSignedIn = currentUser != null,
            onSyncNow = { mainViewModel.syncNow() },
            onSignOut = onAuthChanged,
            onAuthSuccess = onAuthChanged,
            onOpenAuthPortal = onOpenAuthPortal
        )

        syncMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
        }

        ShamGlassCard(
            onClick = onOpenAccountInfo,
            modifier = Modifier.testTag("settings_open_account_info")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.ManageAccounts, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("معلومات الحساب والأمان", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text("تعديل الاسم، اسم المستخدم، البريد، الهاتف، كلمة المرور والأجهزة", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                Text("فتح", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        ShamGlassCard(
            onClick = onOpenSignInMethods,
            modifier = Modifier.testTag("settings_open_sign_in_methods")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.Link, contentDescription = null, boxSize = 34.dp, tint = ShamBlue)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("وسائل تسجيل الدخول", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text("إضافة أو ربط أو فصل Google ورقم الهاتف والبريد الإلكتروني", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                Text("فتح", color = ShamBlue, style = MaterialTheme.typography.labelLarge)
            }
        }

        ShamGlassCard(
            onClick = onOpenVerificationAgent,
            modifier = Modifier.testTag("settings_open_verification_agent")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.VerifiedUser, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("وكيل التحقق (Sham Verification Agent)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text("الاتصال بـ Sham OTP Agent وخادم التحقق، آخر الطلبات، واختبار الاتصال", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                Text("إدارة", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        if (isAdmin) {
            ShamGlassCard(onClick = onOpenAdminPanel) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    ShamUnifiedIcon(icon = Icons.Outlined.AdminPanelSettings, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("لوحة إدارة Sham AI", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        Text("إدارة المستخدمين، البلاغات، الدعم الفني، والتحديثات", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    Text("فتح", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Font & Appearance Entry
        ShamGlassCard(onClick = onOpenFontsScreen) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.FontDownload, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("الخطوط والمظهر", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text("الخط الحالي: ${settings.typography.selectedFont.arabicName}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                }
                Text("تغيير", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        // Model Selection
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("نموذج الذكاء الاصطناعي (مجاني للجميع)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                ShamModelTier.entries.forEach { tier ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = settings.selectedModelKey == tier.key,
                            onClick = { mainViewModel.setModelTier(tier) }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(tier.displayName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text(tier.arabicDescription, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                    }
                }
            }
        }

        // Merchant Mode & Offline Device Info
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        ShamUnifiedIcon(icon = Icons.Outlined.Storefront, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("وضع التجار (Sham للتجار)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text("المبيعات، الفواتير، المخزون، الديون", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                    }
                    Switch(
                        checked = settings.merchantModeEnabled,
                        onCheckedChange = { mainViewModel.setMerchantMode(it) },
                        modifier = Modifier.testTag("toggle_merchant_mode")
                    )
                }
                if (settings.merchantModeEnabled) {
                    Button(
                        onClick = onOpenMerchantScreen,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("فتح لوحة Sham للتجار") }
                }
                val cap = mainViewModel.deviceOfflineCapability
                Text(
                    "الوضع المحلي دون إنترنت: ${cap.localProfileName} (${cap.cpuCores} أنوية)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamBlue
                )
            }
        }

        // Updates & Developer APK Management
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = ShamEmerald)
                    Text("التحديثات وإدارة حزم APK (${UpdateManager.currentVersionSummary()})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                OutlinedTextField(
                    value = manifestUrlInput,
                    onValueChange = { manifestUrlInput = it },
                    label = { Text("رابط بيان التحديثات (HTTPS JSON)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { toolsViewModel.checkManifestUpdate(manifestUrlInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                        modifier = Modifier.weight(1f)
                    ) { Text("فحص التحديثات") }
                    OutlinedButton(
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("فحص وتثبيت APK") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = devVersionName, onValueChange = { devVersionName = it }, label = { Text("إصدار المطور") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = devChangelog, onValueChange = { devChangelog = it }, label = { Text("سجل التغييرات") }, modifier = Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = { toolsViewModel.addDeveloperRelease(devVersionName, 2, devChangelog, "", "") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("تسجيل إصدار في سجل المطور") }

                updateStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald) }
                releases.take(3).forEach { rel ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("v${rel.versionName} — ${if (rel.signatureVerified) "توقيع موثّق" else "بانتظار التحقق"}", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            Text(rel.changelog, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        if (rel.localApkPath.isNotBlank() || rel.downloadUrl.startsWith("https://")) {
                            TextButton(onClick = { toolsViewModel.installRelease(rel) }) { Text("تثبيت") }
                        }
                    }
                }
            }
        }

        // Privacy Audit Log & Wipe Data
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Security, contentDescription = null, tint = ShamEmerald)
                    Text("الخصوصية وسجل الشفافية (${auditLogs.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                auditLogs.take(5).forEach { log ->
                    Text("• ${log.actionTitle}: ${log.details}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                OutlinedButton(
                    onClick = { showWipeConfirm = true },
                    modifier = Modifier.fillMaxWidth().testTag("wipe_all_data_button")
                ) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = ShamError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف جميع البيانات المحلية", color = ShamError)
                }
            }
        }

        // Support Center, Reports & Real Scannable QR Code
        val waUrl = stringResource(R.string.support_whatsapp_url)
        val waNum = stringResource(R.string.support_whatsapp_number)
        val supportQrBitmap = remember(waUrl) { QrCodeHelper.generateQrBitmap(waUrl, 480) }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = ShamEmerald)
                    Text("الدعم الفني والتواصل والبلاغات", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Button(
                    onClick = { PhoneControlHelper.openWhatsAppChat(context, waUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("whatsapp_support_button")
                ) {
                    Text("تواصل مباشر عبر واتساب ($waNum)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenSupportCenter,
                        modifier = Modifier.weight(1f).testTag("settings_open_support_center")
                    ) {
                        Icon(Icons.Outlined.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تذاكر الدعم")
                    }
                    OutlinedButton(
                        onClick = onOpenReportsCenter,
                        modifier = Modifier.weight(1f).testTag("settings_open_reports_center")
                    ) {
                        Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("البلاغات")
                    }
                }
                supportQrBitmap?.let { qr ->
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = "رمز QR للتواصل المباشر مع دعم Sham AI عبر واتساب",
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(8.dp)
                    )
                }
                Text("امسح رمز QR بكاميرا أي هاتف لفتح محادثة دعم Sham AI على واتساب فوراً.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("تأكيد مسح البيانات المحلية") },
            text = { Text("سيتم حذف المحادثات والملاحظات والتذكيرات وكلمات المرور وسجل المتصفح من هذا الجهاز. هل أنت متأكد؟") },
            confirmButton = {
                TextButton(onClick = {
                    showWipeConfirm = false
                    mainViewModel.wipeAllLocalData()
                }) { Text("نعم، احذف الكل", color = ShamError) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}
