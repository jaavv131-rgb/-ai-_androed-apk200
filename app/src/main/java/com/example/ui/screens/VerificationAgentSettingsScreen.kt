package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Http
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.VerificationRequestEntity
import com.example.data.remote.AccountValidation
import com.example.data.remote.EndpointConnectionState
import com.example.data.remote.OtpDeliveryChannel
import com.example.data.remote.VerificationPurpose
import com.example.data.remote.VerificationRequestStatus
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.VerificationAgentViewModel

@Composable
fun VerificationAgentSettingsScreen(
    viewModel: VerificationAgentViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val health by viewModel.healthSnapshot.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val recentRequests by viewModel.recentRequests.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    var otpAgentUrl by remember(config.otpAgentBaseUrl) { mutableStateOf(config.otpAgentBaseUrl) }
    var verifyServerUrl by remember(config.verifyServerBaseUrl) { mutableStateOf(config.verifyServerBaseUrl) }
    var clientId by remember(config.agentClientId) { mutableStateOf(config.agentClientId) }
    var fcmSyncEnabled by remember(config.fcmStatusSyncEnabled) { mutableStateOf(config.fcmStatusSyncEnabled) }
    var otpAgentTokenInput by remember { mutableStateOf("") }
    var verifyServerTokenInput by remember { mutableStateOf("") }
    var showTokens by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("verification_agent_settings_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("verification_agent_back_btn")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            ShamGlowIconBox(
                icon = Icons.Outlined.VerifiedUser,
                contentDescription = "Sham Verification Agent",
                boxSize = 40.dp,
                iconTint = ShamEmerald
            )
            Column(Modifier.weight(1f)) {
                Text("Sham Verification Agent", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("إدارة التحقق من رموز OTP والربط الآمن مع Sham OTP Agent", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
        }

        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = ShamEmerald,
                trackColor = ShamSurfaceElevated
            )
        }

        statusMessage?.let { msg ->
            AgentStatusBanner(msg, isError = false, onDismiss = viewModel::clearNotices)
        }
        errorMessage?.let { msg ->
            AgentStatusBanner(msg, isError = true, onDismiss = viewModel::clearNotices)
        }

        // 1. Live Connection Health Panel (3 components)
        ShamGlassCard(modifier = Modifier.testTag("verification_health_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, tint = ShamEmerald)
                    Text("حالة الاتصالات والمكونات", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }

                AgentHealthRow(
                    title = "Sham Verification Agent (المنسّق الداخلي)",
                    state = if (health.verificationAgentReady) EndpointConnectionState.CONNECTED else EndpointConnectionState.UNCONFIGURED,
                    detail = health.verificationAgentNote,
                    testTag = "status_verification_agent"
                )
                AgentHealthRow(
                    title = "Sham OTP Agent (وكيل الإرسال: SMS / WhatsApp / البريد)",
                    state = health.otpAgentProbe.state,
                    detail = health.otpAgentProbe.message,
                    testTag = "status_otp_agent"
                )
                AgentHealthRow(
                    title = "خادم التحقق المركزي (التحقق الموثوق من الرموز)",
                    state = health.verifyServerProbe.state,
                    detail = health.verifyServerProbe.message,
                    testTag = "status_central_verify_server"
                )

                Button(
                    onClick = viewModel::testConnections,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("verification_test_connection_btn")
                ) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اختبار الاتصال الآن")
                }
            }
        }

        // 2. Success / Failure Metrics Card
        ShamGlassCard(modifier = Modifier.testTag("verification_metrics_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Analytics, contentDescription = null, tint = ShamBlue)
                    Text("ملخص نجاح وفشل عمليات التحقق", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricChip("الناجحة", metrics.succeededCount.toString(), ShamEmerald, Modifier.weight(1f))
                    MetricChip("الفاشلة", metrics.failedCount.toString(), ShamError, Modifier.weight(1f))
                    MetricChip("المنتهية/الملغاة", metrics.expiredOrCancelledCount.toString(), ShamWarning, Modifier.weight(1f))
                    MetricChip("النشطة", metrics.activeCount.toString(), ShamBlue, Modifier.weight(1f))
                }
                Text(
                    "إجمالي الطلبات المسجّلة: ${metrics.totalRequests} • نسبة النجاح: ${metrics.successRatePercent}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
            }
        }

        // 3. Connection & Encrypted Authentication Settings
        ShamGlassCard(modifier = Modifier.testTag("verification_config_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = ShamEmerald)
                    Text("إعدادات الربط والمصادقة الآمنة", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Text(
                    "يتم تشفير رموز المصادقة محلياً عبر Android Keystore ولا يتم تخزين رموز OTP المكشوفة مطلقاً. يُسمح باتصالات HTTPS فقط.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )

                OutlinedTextField(
                    value = otpAgentUrl,
                    onValueChange = { otpAgentUrl = it },
                    label = { Text("رابط Sham OTP Agent (HTTPS)") },
                    placeholder = { Text("https://otp-agent.example.com") },
                    leadingIcon = { Icon(Icons.Outlined.Http, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag("verification_otp_agent_url_input")
                )

                OutlinedTextField(
                    value = otpAgentTokenInput,
                    onValueChange = { otpAgentTokenInput = it },
                    label = {
                        Text(
                            if (config.otpAgentHasStoredToken) "توكن Sham OTP Agent (محفوظ مشفّراً — أدخل لاستبداله)"
                            else "توكن مصادقة Sham OTP Agent (اختياري)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showTokens) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showTokens = !showTokens }) {
                            Icon(
                                if (showTokens) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "إظهار أو إخفاء التوكن"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("verification_otp_agent_token_input")
                )

                OutlinedTextField(
                    value = verifyServerUrl,
                    onValueChange = { verifyServerUrl = it },
                    label = { Text("رابط خادم التحقق المركزي (HTTPS)") },
                    placeholder = { Text("https://verify.example.com") },
                    leadingIcon = { Icon(Icons.Outlined.Http, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().testTag("verification_server_url_input")
                )

                OutlinedTextField(
                    value = verifyServerTokenInput,
                    onValueChange = { verifyServerTokenInput = it },
                    label = {
                        Text(
                            if (config.verifyServerHasStoredToken) "توكن خادم التحقق المركزي (محفوظ مشفّراً — أدخل لاستبداله)"
                            else "توكن مصادقة خادم التحقق المركزي (اختياري)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showTokens) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("verification_server_token_input")
                )

                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("معرّف عميل الوكيل (Client ID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("verification_client_id_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("استقبال إشعارات التسليم الفورية (FCM)", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                        Text("تحديث حالة تسليم SMS وWhatsApp والبريد تلقائياً في الخلفية", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    Switch(
                        checked = fcmSyncEnabled,
                        onCheckedChange = { fcmSyncEnabled = it },
                        modifier = Modifier.testTag("verification_fcm_switch")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            viewModel.saveConfig(
                                otpAgentBaseUrl = otpAgentUrl,
                                verifyServerBaseUrl = verifyServerUrl,
                                otpAgentTokenInput = otpAgentTokenInput,
                                verifyServerTokenInput = verifyServerTokenInput,
                                agentClientId = clientId,
                                fcmStatusSyncEnabled = fcmSyncEnabled
                            )
                            otpAgentTokenInput = ""
                            verifyServerTokenInput = ""
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                        modifier = Modifier.weight(1f).testTag("verification_save_config_btn")
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("حفظ الإعدادات")
                    }

                    if (config.otpAgentHasStoredToken || config.verifyServerHasStoredToken) {
                        OutlinedButton(
                            onClick = viewModel::clearStoredTokens,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("verification_clear_tokens_btn")
                        ) {
                            Text("مسح التوكنات", color = ShamError)
                        }
                    }
                }
            }
        }

        // 4. Recent Verification Requests History (zero plaintext OTPs)
        ShamGlassCard(modifier = Modifier.testTag("verification_history_card")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = ShamEmerald)
                        Text("آخر طلبات التحقق (${recentRequests.size})", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    }
                    if (recentRequests.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearHistory) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = ShamError)
                            Spacer(Modifier.width(4.dp))
                            Text("مسح السجل", color = ShamError)
                        }
                    }
                }

                if (recentRequests.isEmpty()) {
                    Text(
                        "لا توجد طلبات تحقق مسجّلة حتى الآن. ستظهر هنا تفاصيل طلبات SMS وWhatsApp والبريد دون تخزين أي رمز تحقق.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                } else {
                    recentRequests.take(20).forEach { req ->
                        VerificationRequestLogItem(
                            req = req,
                            isBusy = isBusy,
                            onRefreshStatus = { viewModel.refreshRequestStatus(req.requestId) },
                            onCancel = { viewModel.cancelRequest(req.requestId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentHealthRow(
    title: String,
    state: EndpointConnectionState,
    detail: String,
    testTag: String
) {
    val dotColor = when (state) {
        EndpointConnectionState.CONNECTED -> ShamEmerald
        EndpointConnectionState.UNCONFIGURED -> ShamWarning
        EndpointConnectionState.AUTH_ERROR, EndpointConnectionState.UNREACHABLE -> ShamError
    }
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(ShamSurfaceElevated.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(10.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Column(Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Text(state.labelAr, style = MaterialTheme.typography.labelMedium, color = dotColor)
            }
            if (detail.isNotBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
        }
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
    }
}

@Composable
private fun VerificationRequestLogItem(
    req: VerificationRequestEntity,
    isBusy: Boolean,
    onRefreshStatus: () -> Unit,
    onCancel: () -> Unit
) {
    val channel = OtpDeliveryChannel.fromKey(req.channel)
    val purpose = VerificationPurpose.fromKey(req.purpose)
    val status = VerificationRequestStatus.fromKey(req.status)
    val accent = when (status) {
        VerificationRequestStatus.VERIFIED -> ShamEmerald
        VerificationRequestStatus.DISPATCHED,
        VerificationRequestStatus.DELIVERED,
        VerificationRequestStatus.PENDING_DISPATCH,
        VerificationRequestStatus.VERIFYING -> ShamBlue
        VerificationRequestStatus.EXPIRED,
        VerificationRequestStatus.CANCELLED,
        VerificationRequestStatus.SUPERSEDED -> ShamWarning
        VerificationRequestStatus.FAILED,
        VerificationRequestStatus.LOCKED_OUT -> ShamError
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(ShamSurfaceElevated.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "${channel.labelAr} • ${req.destinationMasked}",
                style = MaterialTheme.typography.bodyMedium,
                color = ShamSilverBright
            )
            Text(status.labelAr, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Text(
            "العملية: ${purpose.labelAr} • المحاولات: ${req.attemptsUsed}/${req.maxAttempts} • #${req.requestId.take(8)}",
            style = MaterialTheme.typography.bodySmall,
            color = ShamSilverMuted
        )
        Text(
            "التوقيت: ${AccountValidation.formatAccountDate(req.createdAtMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = ShamSilverMuted
        )
        if (req.deliveryMessage.isNotBlank()) {
            Text(req.deliveryMessage, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
        }
        if (!status.isTerminal) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRefreshStatus, enabled = !isBusy) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تحديث الحالة")
                }
                TextButton(onClick = onCancel, enabled = !isBusy) {
                    Text("إلغاء الطلب", color = ShamError)
                }
            }
        }
    }
}

@Composable
private fun AgentStatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val accent = if (isError) ShamError else ShamEmerald
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .testTag(if (isError) "verification_agent_error_banner" else "verification_agent_status_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                if (isError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = accent
            )
            Text(message, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = ShamSilverMuted)
            }
        }
    }
}
