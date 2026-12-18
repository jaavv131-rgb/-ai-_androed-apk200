package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.SystemUpdate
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
import com.example.sync.OfflineSyncManager
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.components.SyncStatusBanner
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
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
    val isGuest = viewModel.isGuestMode

    BackHandler(onBack = onBack)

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
                Text(
                    text = "مكتبة المحادثات المحفوظة",
                    style = MaterialTheme.typography.titleLarge,
                    color = ShamSilverBright
                )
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
    onOpenFontsScreen: () -> Unit,
    onOpenMerchantScreen: () -> Unit,
    onOpenSupportCenter: () -> Unit = {},
    onOpenReportsCenter: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenAuthPortal: () -> Unit = {},
    onOpenSmartStorage: () -> Unit = {},
    onOpenWebsiteLink: () -> Unit = {},
    syncManager: OfflineSyncManager? = null,
    onAuthChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val syncMessage by mainViewModel.syncMessage.collectAsStateWithLifecycle()
    val guestLockPrompt by mainViewModel.guestLockPrompt.collectAsStateWithLifecycle()
    val auditLogs by mainViewModel.auditLogs.collectAsStateWithLifecycle()
    val localPacks by mainViewModel.localModelPacks.collectAsStateWithLifecycle()
    val activeLocalPackId by mainViewModel.activeLocalPackId.collectAsStateWithLifecycle()
    val localModelStatus by mainViewModel.localModelStatus.collectAsStateWithLifecycle()
    val hardwareStatus = remember { mainViewModel.inspectHardware() }
    val backupBusy by mainViewModel.backupBusy.collectAsStateWithLifecycle()
    val backupStatus by mainViewModel.backupStatus.collectAsStateWithLifecycle()
    val releases by toolsViewModel.releases.collectAsStateWithLifecycle()
    val updateStatus by toolsViewModel.updateStatus.collectAsStateWithLifecycle()
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val isOnlineNow = remember(syncMessage, backupStatus) { mainViewModel.isOnline() }

    var showWipeConfirm by remember { mutableStateOf(false) }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toolsViewModel.inspectLocalApkUpdate(uri)
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) mainViewModel.exportLocalBackup(uri)
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) mainViewModel.importLocalBackup(uri)
    }

    BackHandler(onBack = onBack)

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

        SyncStatusBanner(syncManager = syncManager, showWhenSynced = true)

        AccountStatusCard(
            userEmail = currentUser?.email,
            displayName = currentUser?.displayName,
            photoUrl = currentUser?.photoUrl?.toString(),
            isSignedIn = currentUser != null,
            onSyncNow = { mainViewModel.syncNow() },
            onSignOut = onAuthChanged,
            onAuthSuccess = onAuthChanged
        )

        syncMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
        }
        guestLockPrompt?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ShamWarning)
        }

        ShamGlassCard(
            onClick = onOpenWebsiteLink,
            modifier = Modifier.testTag("settings_open_website_link")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.Link, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("ربط موقع Sham AI", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        "إنشاء رمز ربط مؤقت، توحيد الحساب، ومزامنة المحادثات والذاكرة",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
                Text("ربط", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        ShamGlassCard(
            onClick = onOpenSmartStorage,
            modifier = Modifier.testTag("settings_open_smart_storage")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.Storage, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sham AI Smart Storage — التخزين الذكي", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        "إدارة الحزم، الضغط دون فقدان جودة، إزالة التكرار، وسقف 800 م.ب",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
                Text("إدارة", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        ShamGlassCard(
            onClick = { onOpenAccountInfo() },
            modifier = Modifier.testTag("settings_open_account_info")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ShamUnifiedIcon(icon = Icons.Outlined.ManageAccounts, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("معلومات الحساب والأمان", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        if (currentUser == null) "سجّل الدخول بحساب Google لإدارة حسابك"
                        else "تعديل الاسم، اسم المستخدم @، الصورة الشخصية والأجهزة",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
                Text(if (currentUser == null) "دخول" else "فتح", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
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

        // Model Selection + Local Offline Packs Manager
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("نماذج Sham AI والعمل المحلي", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                ShamModelTier.entries.forEach { tier ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = !settings.preferOfflineLocalMode && settings.selectedModelKey == tier.key,
                            onClick = { mainViewModel.setModelTier(tier) }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(tier.displayName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text(tier.arabicDescription, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("الوضع المحلي المستقل (بدون إنترنت)", style = MaterialTheme.typography.titleSmall, color = ShamBlue)
                        Text("تشغيل المحادثة عبر المحرك المحلي وتوفير الشبكة", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    Switch(
                        checked = settings.preferOfflineLocalMode,
                        onCheckedChange = { mainViewModel.setPreferOfflineLocalMode(it) },
                        modifier = Modifier.testTag("settings_offline_mode_switch")
                    )
                }
            }
        }

        ShamGlassCard(modifier = Modifier.testTag("settings_local_models_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Memory, contentDescription = null, tint = ShamEmerald)
                    Column(Modifier.weight(1f)) {
                        Text("النماذج والحزم المحلية على الهاتف", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(
                            "${hardwareStatus.recommendedProfileName} • مساحة متاحة ${hardwareStatus.freeStorageMb} MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamBlue
                        )
                    }
                }
                localModelStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                }
                localPacks.forEach { pack ->
                    val isActive = pack.id == activeLocalPackId
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ShamObsidian.copy(alpha = 0.5f))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "${pack.nameAr} (v${pack.version})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isActive) ShamEmerald else ShamSilverBright
                                )
                                Text(
                                    text = if (pack.isBuiltIn) "مدمج داخل التطبيق" else if (pack.isInstalled) "مثبّت محلياً (${pack.sizeBytes / 1024} KB)" else "قابل للتنزيل (${pack.sizeBytes / 1024} KB)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ShamBlue
                                )
                            }
                            if (!pack.isInstalled) {
                                Button(
                                    onClick = { mainViewModel.installOrUpdateLocalPack(pack.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier.testTag("local_pack_install_${pack.id}")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تنزيل")
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { mainViewModel.selectLocalPack(pack.id) },
                                        modifier = Modifier.testTag("local_pack_select_${pack.id}")
                                    ) {
                                        Text(if (isActive) "نشط" else "تفعيل")
                                    }
                                    if (!pack.isBuiltIn) {
                                        IconButton(
                                            onClick = { mainViewModel.deleteLocalPack(pack.id) },
                                            modifier = Modifier.testTag("local_pack_delete_${pack.id}")
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الحزمة", tint = ShamError)
                                        }
                                    }
                                }
                            }
                        }
                        Text("القدرات: ${pack.capabilitiesAr}", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                        Text("الحدود: ${pack.limitationsAr}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    }
                }
            }
        }

        // Local Backup & Restore Card
        ShamGlassCard(modifier = Modifier.testTag("settings_backup_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Backup, contentDescription = null, tint = ShamEmerald)
                    Text("النسخ الاحتياطي والاستعادة المحلية (ZIP)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Text(
                    "احفظ أو استعد محادثاتك، الملاحظات، التذكيرات، المصاريف، مشاريع البرمجة والفيديو والمؤثرات دون تضمين كلمات المرور أو المفاتيح السرية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { backupExportLauncher.launch("sham_ai_backup_${System.currentTimeMillis()}.zip") },
                        enabled = !backupBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.weight(1f).testTag("backup_export_btn")
                    ) {
                        Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تصدير نسخة")
                    }
                    OutlinedButton(
                        onClick = { backupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        enabled = !backupBusy,
                        modifier = Modifier.weight(1f).testTag("backup_import_btn")
                    ) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("استعادة نسخة")
                    }
                }
                backupStatus?.let { status ->
                    Text(status, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.testTag("backup_status_text"))
                }
            }
        }

        // Honest Offline Local vs Online Cloud Capabilities Registry
        ShamGlassCard(modifier = Modifier.testTag("settings_capabilities_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (isOnlineNow) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (isOnlineNow) ShamEmerald else ShamWarning
                    )
                    Text(
                        if (isOnlineNow) "الحالة الآن: متصل بالإنترنت (السحابي والمحلي متاحان)"
                        else "الحالة الآن: وضع محلي بدون إنترنت",
                        style = MaterialTheme.typography.titleMedium,
                        color = ShamSilverBright
                    )
                }
                Text(
                    "• يعمل بدون إنترنت: المحادثة بالمحرك المحلي، الملاحظات، التذكيرات، المصاريف، محرر البرمجة المحلي، محرر الفيديو متعدد المسارات، تصدير MP4، حزم المؤثرات المحفوظة، والنسخ الاحتياطي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamEmerald
                )
                Text(
                    "• يتطلب اتصالاً بالإنترنت: نماذج Gemini السحابية، البحث الحي، توليد الصور والمونتاج الذكي السحابي، وخرائط OpenStreetMap الحية (تعمل محلياً بعد تنزيل المنطقة) والمراسلة والشبكة الاجتماعية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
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
                            Text(
                                if (currentUser == null) "يتطلب تسجيل الدخول بحساب Google"
                                else "المبيعات، الفواتير، المخزون، الديون",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted
                            )
                        }
                    }
                    Switch(
                        checked = settings.merchantModeEnabled,
                        onCheckedChange = { mainViewModel.setMerchantMode(it) },
                        modifier = Modifier.testTag("toggle_merchant_mode")
                    )
                }
                if (settings.merchantModeEnabled && currentUser != null) {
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

        // Local Standalone App Version & APK Signature Check
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = ShamEmerald)
                    Text("إصدار التطبيق وفحص APK المحلي (${UpdateManager.currentVersionSummary()})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                OutlinedButton(
                    onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("فحص توقيع وبصمة ملف APK من الجهاز") }

                updateStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald) }
                releases.filter { it.localApkPath.isNotBlank() }.take(3).forEach { rel ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("v${rel.versionName} — ${if (rel.signatureVerified) "توقيع موثّق" else "بانتظار التحقق"}", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            Text(rel.changelog, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        TextButton(onClick = { toolsViewModel.installRelease(rel) }) { Text("تثبيت") }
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
            text = { Text("سيتم حذف المحادثات والملاحظات والتذكيرات وسجل المتصفح من هذا الجهاز. هل أنت متأكد؟") },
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
