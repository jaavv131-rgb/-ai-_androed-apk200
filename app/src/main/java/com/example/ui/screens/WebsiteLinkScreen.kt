package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AiMemoryItem
import com.example.data.remote.GeneratedLinkCode
import com.example.data.remote.LinkedWebSession
import com.example.data.remote.WebLinkCodeRecord
import com.example.data.remote.WebsiteLinkRepository
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamWarning
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WebsiteLinkUiState(
    val isSignedIn: Boolean = false,
    val isOnline: Boolean = true,
    val accountDisplayName: String = "",
    val accountEmail: String = "",
    val activeCode: GeneratedLinkCode? = null,
    val remainingSeconds: Long = 0L,
    val pendingCodes: List<WebLinkCodeRecord> = emptyList(),
    val linkedSessions: List<LinkedWebSession> = emptyList(),
    val memoryItems: List<AiMemoryItem> = emptyList(),
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val syncMessage: String? = null
)

@Composable
fun WebsiteLinkScreen(
    repository: WebsiteLinkRepository,
    syncMessageFlow: StateFlow<String?>,
    isOnline: () -> Boolean,
    onSyncNow: () -> Unit,
    onOpenAuthPortal: () -> Unit,
    onMemoryChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val uid = currentUser?.uid
    val syncMessage by syncMessageFlow.collectAsStateWithLifecycle()

    var activeCode by remember { mutableStateOf<GeneratedLinkCode?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingCodes by remember { mutableStateOf<List<WebLinkCodeRecord>>(emptyList()) }
    var linkedSessions by remember { mutableStateOf<List<LinkedWebSession>>(emptyList()) }
    var memoryItems by remember { mutableStateOf<List<AiMemoryItem>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeCode) {
        while (activeCode != null) {
            nowMs = System.currentTimeMillis()
            if (activeCode!!.expiresAtMs <= nowMs) break
            delay(1000L)
        }
    }

    LaunchedEffect(uid) {
        if (uid.isNullOrBlank()) {
            pendingCodes = emptyList()
            linkedSessions = emptyList()
            memoryItems = repository.listPendingMemory()
        } else {
            memoryItems = repository.listAiMemory(uid)
            launch {
                repository.observeMyCodes(uid).collect { list ->
                    pendingCodes = list
                    val currentHash = activeCode?.codeHash
                    if (currentHash != null) {
                        val match = list.firstOrNull { it.codeHash == currentHash }
                        if (match != null && (match.status == "consumed" || match.status == "revoked")) {
                            activeCode = null
                            if (match.status == "consumed") {
                                statusMessage = "تم استخدام الرمز وربط جلسة موقع Sham AI بنجاح."
                            }
                        }
                    }
                }
            }
            launch {
                repository.observeLinkedSessions(uid).collect { sessions ->
                    linkedSessions = sessions
                }
            }
        }
    }

    val remainingSeconds = activeCode?.let { ((it.expiresAtMs - nowMs).coerceAtLeast(0L)) / 1000L } ?: 0L

    WebsiteLinkScreenContent(
        state = WebsiteLinkUiState(
            isSignedIn = currentUser != null,
            isOnline = isOnline(),
            accountDisplayName = currentUser?.displayName?.ifBlank { "مستخدم شام" } ?: "مستخدم شام",
            accountEmail = currentUser?.email.orEmpty(),
            activeCode = activeCode,
            remainingSeconds = remainingSeconds,
            pendingCodes = pendingCodes,
            linkedSessions = linkedSessions,
            memoryItems = memoryItems,
            busy = busy,
            statusMessage = statusMessage,
            errorMessage = errorMessage,
            syncMessage = syncMessage
        ),
        onBack = onBack,
        onOpenAuthPortal = onOpenAuthPortal,
        onGenerateCode = {
            if (!isOnline()) {
                errorMessage = "إنشاء رمز الربط يتطلب اتصالاً نشطاً بالإنترنت."
                return@WebsiteLinkScreenContent
            }
            scope.launch {
                busy = true
                errorMessage = null
                statusMessage = null
                repository.generateLinkCode()
                    .onSuccess { generated ->
                        activeCode = generated
                        nowMs = System.currentTimeMillis()
                        statusMessage = "تم إنشاء رمز ربط مؤقت صالح لمدة 10 دقائق وللاستخدام مرة واحدة."
                    }
                    .onFailure { err ->
                        errorMessage = err.localizedMessage ?: "تعذر إنشاء رمز الربط."
                    }
                busy = false
            }
        },
        onCopyCode = { code ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Sham AI Link Code", code))
            Toast.makeText(context, "تم نسخ رمز الربط.", Toast.LENGTH_SHORT).show()
        },
        onRevokeCode = {
            val hash = activeCode?.codeHash ?: pendingCodes.firstOrNull { it.status == "pending" }?.codeHash
                ?: return@WebsiteLinkScreenContent
            scope.launch {
                busy = true
                errorMessage = null
                repository.revokeActiveCode(hash)
                    .onSuccess {
                        activeCode = null
                        statusMessage = "تم إلغاء الرمز السابق ولم يعد صالحاً للاستخدام."
                    }
                    .onFailure { err ->
                        errorMessage = err.localizedMessage ?: "تعذر إلغاء الرمز."
                    }
                busy = false
            }
        },
        onApproveConsent = { record ->
            val claimerUid = record.claimedByUid ?: return@WebsiteLinkScreenContent
            scope.launch {
                busy = true
                errorMessage = null
                repository.approveConsentRequest(
                    codeHash = record.codeHash,
                    claimedUid = claimerUid,
                    claimedDisplayName = record.claimedDisplayName,
                    deviceLabel = record.claimedDeviceLabel
                ).onSuccess {
                    statusMessage = "تمت الموافقة على ربط الجلسة."
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "تعذر تأكيد الموافقة."
                }
                busy = false
            }
        },
        onRejectConsent = { record ->
            scope.launch {
                busy = true
                errorMessage = null
                repository.rejectConsentRequest(record.codeHash)
                    .onSuccess { statusMessage = "تم رفض طلب الربط وإلغاء الرمز فوراً." }
                    .onFailure { err -> errorMessage = err.localizedMessage ?: "تعذر رفض الطلب." }
                busy = false
            }
        },
        onUnlinkSession = { sessionId ->
            scope.launch {
                busy = true
                errorMessage = null
                repository.unlinkSession(sessionId)
                    .onSuccess { statusMessage = "تم فصل جلسة الموقع عن حسابك." }
                    .onFailure { err -> errorMessage = err.localizedMessage ?: "تعذر فصل الجلسة." }
                busy = false
            }
        },
        onUnlinkAll = {
            scope.launch {
                busy = true
                errorMessage = null
                repository.unlinkAllSessions()
                    .onSuccess { statusMessage = "تم إلغاء ربط جميع جلسات موقع Sham AI." }
                    .onFailure { err -> errorMessage = err.localizedMessage ?: "تعذر إلغاء الربط." }
                busy = false
            }
        },
        onSyncNow = {
            onSyncNow()
            if (!uid.isNullOrBlank()) {
                scope.launch {
                    delay(800L)
                    memoryItems = repository.listAiMemory(uid)
                    onMemoryChanged()
                }
            }
        },
        onAddMemory = { key, summary ->
            scope.launch {
                repository.saveAiMemory(
                    memoryKey = key,
                    summary = summary,
                    category = "personal",
                    source = "app",
                    isOnline = isOnline()
                ).onSuccess { syncedImmediately ->
                    statusMessage = if (syncedImmediately) {
                        "تم حفظ المعلومة ومزامنتها مع ذاكرة Sham AI الموحدة."
                    } else {
                        "تم حفظ المعلومة محلياً وستُزامن تلقائياً عند توفر الاتصال وتسجيل الدخول."
                    }
                    memoryItems = if (uid != null) repository.listAiMemory(uid) else repository.listPendingMemory()
                    onMemoryChanged()
                }.onFailure { err ->
                    errorMessage = err.localizedMessage ?: "تعذر حفظ الذاكرة."
                }
            }
        },
        onDeleteMemory = { memoryId ->
            scope.launch {
                repository.deleteAiMemory(memoryId)
                memoryItems = if (uid != null) repository.listAiMemory(uid) else repository.listPendingMemory()
                onMemoryChanged()
            }
        },
        modifier = modifier
    )
}

@Composable
fun WebsiteLinkScreenContent(
    state: WebsiteLinkUiState,
    onBack: () -> Unit,
    onOpenAuthPortal: () -> Unit = {},
    onGenerateCode: () -> Unit = {},
    onCopyCode: (String) -> Unit = {},
    onRevokeCode: () -> Unit = {},
    onApproveConsent: (WebLinkCodeRecord) -> Unit = {},
    onRejectConsent: (WebLinkCodeRecord) -> Unit = {},
    onUnlinkSession: (String) -> Unit = {},
    onUnlinkAll: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onAddMemory: (String, String) -> Unit = { _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var memoryKeyInput by remember { mutableStateOf("") }
    var memorySummaryInput by remember { mutableStateOf("") }

    BackHandler(onBack = onBack)

    val activeSessions = state.linkedSessions.filter { it.status == "active" }
    val awaitingConsentRecords = state.pendingCodes.filter { it.status == "awaiting_consent" }
    val isLinked = activeSessions.isNotEmpty()
    val hasServerPending = state.pendingCodes.any { it.status == "pending" }
    val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ShamObsidian),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("web_link_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "رجوع",
                        tint = ShamSilverBright
                    )
                }
                Text(
                    text = "ربط موقع Sham AI",
                    style = MaterialTheme.typography.titleLarge,
                    color = ShamSilverBright,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!state.isOnline) {
                ShamGlassCard(
                    modifier = Modifier
                        .border(1.dp, ShamWarning.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .testTag("web_link_offline_banner")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = ShamWarning)
                        Text(
                            text = "أنت غير متصل بالإنترنت حالياً. إنشاء رمز الربط والمزامنة السحابية يتطلبان اتصالاً بالإنترنت؛ يمكنك إضافة ملاحظات للذاكرة وستُرفع تلقائياً عند عودة الاتصال.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamWarning
                        )
                    }
                }
            }

            if (!state.isSignedIn) {
                ShamGlassCard(modifier = Modifier.testTag("web_link_signin_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShamUnifiedIcon(icon = Icons.Outlined.Link, contentDescription = null, boxSize = 36.dp, tint = ShamEmerald)
                            Text("تسجيل الدخول مطلوب", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                        }
                        Text(
                            text = "لربط حسابك مع موقع Sham AI وتوحيد المحادثات والذاكرة والإعدادات، يرجى تسجيل الدخول بحساب Google أولاً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ShamSilverMuted
                        )
                        Button(
                            onClick = onOpenAuthPortal,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_link_open_auth_btn")
                        ) {
                            Text("تسجيل الدخول بحساب Google", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Status + Linked Account + Sync Card (elements 7, 8, 9)
                ShamGlassCard(modifier = Modifier.testTag("web_link_status_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (isLinked) ShamEmeraldBright else ShamWarning)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (isLinked) "مرتبط بموقع Sham AI (${activeSessions.size})" else "غير مرتبط بموقع Sham AI بعد",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isLinked) ShamEmeraldBright else ShamSilverBright,
                                    modifier = Modifier.testTag("web_link_status_label")
                                )
                                Text(
                                    text = "الحساب: ${state.accountDisplayName}" +
                                        if (state.accountEmail.isNotBlank()) " • ${state.accountEmail}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ShamSilverMuted
                                )
                            }
                            if (isLinked) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = "مرتبط", tint = ShamEmerald)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onSyncNow,
                                enabled = state.isOnline && !state.busy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("web_link_sync_now_btn")
                            ) {
                                Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مزامنة الآن")
                            }
                            if (isLinked) {
                                OutlinedButton(
                                    onClick = onUnlinkAll,
                                    enabled = state.isOnline && !state.busy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_link_unlink_all_btn")
                                ) {
                                    Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = ShamError, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("فصل الموقع", color = ShamError)
                                }
                            }
                        }

                        state.syncMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                        }
                    }
                }

                // Cross-account explicit consent approval cards
                awaitingConsentRecords.forEach { req ->
                    ShamGlassCard(
                        modifier = Modifier
                            .border(1.5.dp, ShamWarning, RoundedCornerShape(18.dp))
                            .testTag("web_link_consent_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ShamWarning)
                                Text(
                                    text = "طلب ربط من حساب مختلف",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ShamWarning,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "حاول «${req.claimedDisplayName ?: "مستخدم ويب"}» (${req.claimedDeviceLabel ?: "متصفح"}) ربط رمزه بحسابك. لن يتم الربط إلا بعد موافقتك الصريحة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverBright
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onApproveConsent(req) },
                                    enabled = !state.busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_link_approve_consent_btn")
                                ) {
                                    Text("موافقة وربط", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onRejectConsent(req) },
                                    enabled = !state.busy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_link_reject_consent_btn")
                                ) {
                                    Text("رفض وإلغاء", color = ShamError)
                                }
                            }
                        }
                    }
                }

                // Generate / Display / Copy / Countdown / Revoke Code Card (elements 1..6)
                ShamGlassCard(modifier = Modifier.testTag("web_link_generator_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShamUnifiedIcon(icon = Icons.Outlined.Security, contentDescription = null, boxSize = 34.dp, tint = ShamEmerald)
                            Column {
                                Text("رمز الربط المؤقت (مرة واحدة)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                                Text(
                                    "أدخل الرمز في صفحة «ربط تطبيق Sham AI» على الموقع خلال 10 دقائق.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ShamSilverMuted
                                )
                            }
                        }

                        val active = state.activeCode
                        if (active != null && state.remainingSeconds > 0L) {
                            val mins = state.remainingSeconds / 60L
                            val secs = state.remainingSeconds % 60L
                            val countdownText = String.format(Locale.US, "%02d:%02d", mins, secs)

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ShamSurfaceDark)
                                    .border(1.5.dp, ShamEmerald, RoundedCornerShape(14.dp))
                                    .padding(vertical = 18.dp, horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = active.plaintextCode,
                                    color = ShamEmeraldBright,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    letterSpacing = 1.2.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("web_link_code_text")
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Outlined.Timer, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "ينتهي خلال: $countdownText • صالح لاستخدام واحد فقط",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ShamSilverBright,
                                        modifier = Modifier.testTag("web_link_countdown_text")
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onCopyCode(active.plaintextCode) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_link_copy_btn")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("نسخ الرمز", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onRevokeCode,
                                    enabled = !state.busy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("web_link_revoke_btn")
                                ) {
                                    Text("إلغاء الرمز", color = ShamError)
                                }
                            }
                        } else if (active != null && state.remainingSeconds == 0L) {
                            Text(
                                text = "انتهت صلاحية الرمز السابق. أنشئ رمزاً جديداً للربط.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamWarning,
                                modifier = Modifier.testTag("web_link_expired_text")
                            )
                        } else if (hasServerPending) {
                            Text(
                                text = "يوجد رمز ربط معلّق سابق تم إنشاؤه من هذه الجلسة (لأمانك لا يُخزن النص الأصلي). يمكنك إلغاؤه أو إنشاء رمز جديد.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverMuted
                            )
                        }

                        Button(
                            onClick = onGenerateCode,
                            enabled = state.isOnline && !state.busy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShamEmerald,
                                contentColor = ShamObsidian
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_link_generate_btn")
                        ) {
                            if (state.busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ShamObsidian
                                )
                            } else {
                                Icon(
                                    if (active == null && !hasServerPending) Icons.Outlined.Link else Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (active == null && !hasServerPending) "إنشاء رمز ربط" else "إلغاء السابق وإنشاء رمز جديد",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = "الأمان: لا يُستخدم أي كلمة مرور أو مفتاح دائم. يُخزَّن في قاعدة البيانات التجزئة المشفّرة SHA-256 فقط، ويُمنع إعادة استخدام الرمز بعد الربط أو انتهاء المدة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ShamSilverMuted
                        )
                    }
                }

                // Active Linked Web Sessions List
                if (activeSessions.isNotEmpty()) {
                    ShamGlassCard(modifier = Modifier.testTag("web_link_sessions_card")) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Devices, contentDescription = null, tint = ShamEmerald)
                                Text("جلسات الموقع المرتبطة", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                            }
                            activeSessions.forEach { session ->
                                val syncLabel = session.lastSyncAt?.toDate()?.let { dateFmt.format(Date(it.time)) } ?: "الآن"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ShamSurfaceDark)
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = session.linkedDisplayName.ifBlank { "جلسة موقع Sham AI" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ShamSilverBright,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${session.deviceLabel.ifBlank { "متصفح ويب" }} • آخر مزامنة: $syncLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ShamSilverMuted
                                        )
                                    }
                                    TextButton(
                                        onClick = { onUnlinkSession(session.sessionId) },
                                        modifier = Modifier.testTag("web_link_unlink_${session.sessionId}")
                                    ) {
                                        Text("فصل", color = ShamError)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            state.statusMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.testTag("web_link_status_msg"))
            }
            state.errorMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ShamError, modifier = Modifier.testTag("web_link_error_msg"))
            }

            // Unified Sham AI Memory Section
            ShamGlassCard(modifier = Modifier.testTag("web_link_memory_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Psychology, contentDescription = null, tint = ShamEmerald)
                        Text("ذاكرة Sham AI الموحدة", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    }
                    Text(
                        text = "المعلومات المحفوظة هنا تُزامن بين التطبيق والموقع (عند تسجيل الدخول بنفس الحساب) وتساعد Sham AI على تذكر تفضيلاتك وسياق عملك. يمكنك أيضاً قول «تذكر أن…» داخل المحادثة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    OutlinedTextField(
                        value = memoryKeyInput,
                        onValueChange = { memoryKeyInput = it.take(80) },
                        label = { Text("عنوان مختصر (مثل: أسلوب التصميم)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_link_memory_key_input")
                    )
                    OutlinedTextField(
                        value = memorySummaryInput,
                        onValueChange = { memorySummaryInput = it.take(500) },
                        label = { Text("المعلومة التي يتذكرها Sham AI") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_link_memory_summary_input")
                    )
                    OutlinedButton(
                        onClick = {
                            if (memorySummaryInput.isNotBlank()) {
                                onAddMemory(memoryKeyInput.ifBlank { "تفضيل" }, memorySummaryInput)
                                memoryKeyInput = ""
                                memorySummaryInput = ""
                            }
                        },
                        enabled = memorySummaryInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_link_add_memory_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة إلى الذاكرة الموحدة")
                    }

                    if (state.memoryItems.isEmpty()) {
                        Text("لا توجد عناصر محفوظة في الذاكرة بعد.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    } else {
                        state.memoryItems.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ShamSurfaceDark)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.memoryKey + if (item.pendingUpload) " (بانتظار المزامنة)" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.pendingUpload) ShamWarning else ShamEmerald
                                    )
                                    Text(
                                        text = item.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ShamSilverBright
                                    )
                                }
                                IconButton(onClick = { onDeleteMemory(item.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف عنصر الذاكرة", tint = ShamError)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
