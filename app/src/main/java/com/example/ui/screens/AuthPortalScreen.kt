package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AuthEntryMode
import com.example.data.remote.OtpDeliveryChannel
import com.example.data.remote.VerificationRequestStatus
import com.example.ui.components.CollisionSwitchAccountDialog
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.acquireGoogleIdToken
import com.example.ui.components.findActivity
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.utils.DeviceContactsHelper
import com.example.viewmodel.ActiveAgentOtpSession
import com.example.viewmodel.AuthMethodTab
import com.example.viewmodel.PhoneOtpFlowState
import com.example.viewmodel.ShamAuthViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthPortalScreen(
    viewModel: ShamAuthViewModel,
    onAuthenticated: () -> Unit,
    onOpenVerificationAgentSettings: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val entryMode by viewModel.entryMode.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val phoneOtpState by viewModel.phoneOtpState.collectAsStateWithLifecycle()
    val existingPrompt by viewModel.existingAccountPrompt.collectAsStateWithLifecycle()
    val agentChannel by viewModel.agentChannel.collectAsStateWithLifecycle()
    val activeAgentSession by viewModel.activeAgentSession.collectAsStateWithLifecycle()
    val verificationConfig by viewModel.verificationConfig.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("auth_portal_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("auth_portal_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            ShamGlowIconBox(
                icon = Icons.Outlined.VerifiedUser,
                contentDescription = "الحساب والدخول",
                boxSize = 40.dp,
                iconTint = ShamEmerald
            )
            Column(Modifier.weight(1f)) {
                Text("حسابك في Sham AI", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("اختر الطريقة التي تناسبك بحرية كاملة", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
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
            AuthPortalBanner(message = msg, isError = false, onDismiss = viewModel::clearMessages)
        }
        errorMessage?.let { msg ->
            AuthPortalBanner(message = msg, isError = true, onDismiss = viewModel::clearMessages)
        }

        // Mode Switch: Sign In vs Sign Up
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = entryMode == AuthEntryMode.SIGN_IN,
                onClick = { viewModel.selectMode(AuthEntryMode.SIGN_IN) },
                label = { Text("تسجيل الدخول") },
                modifier = Modifier.weight(1f).testTag("auth_mode_sign_in")
            )
            FilterChip(
                selected = entryMode == AuthEntryMode.SIGN_UP,
                onClick = { viewModel.selectMode(AuthEntryMode.SIGN_UP) },
                label = { Text("إنشاء حساب جديد") },
                modifier = Modifier.weight(1f).testTag("auth_mode_sign_up")
            )
        }

        // 4 Method Tabs cleanly laid out with FlowRow
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AuthMethodTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    label = { Text(tab.labelAr) },
                    modifier = Modifier.testTag("auth_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (selectedTab) {
            AuthMethodTab.GOOGLE -> {
                GoogleAuthMethodCard(
                    mode = entryMode,
                    isBusy = isBusy,
                    onContinueWithGoogle = {
                        acquireGoogleIdToken(
                            context = context,
                            credentialManager = credentialManager,
                            onTokenReceived = { token ->
                                viewModel.handleGoogleIdToken(token, onAuthenticated)
                            },
                            onError = viewModel::setError,
                            scope = scope
                        )
                    }
                )
            }

            AuthMethodTab.PHONE -> {
                PhoneAuthMethodCard(
                    mode = entryMode,
                    otpState = phoneOtpState,
                    isBusy = isBusy,
                    onSendOtp = { country, rawPhone, displayName ->
                        val activity = context.findActivity()
                        if (activity != null) {
                            viewModel.sendPhoneOtp(activity, country, rawPhone, displayName, onAuthenticated)
                        } else {
                            viewModel.setError("تعذر بدء التحقق عبر SMS من السياق الحالي.")
                        }
                    },
                    onVerifyOtp = { code -> viewModel.verifyPhoneOtp(code, onAuthenticated) },
                    onResetOtp = viewModel::resetPhoneOtpFlow
                )
            }

            AuthMethodTab.EMAIL -> {
                EmailAuthMethodCard(
                    mode = entryMode,
                    isBusy = isBusy,
                    onSubmit = { email, pass, confirm, name ->
                        viewModel.submitEmailAuth(email, pass, confirm, name) {
                            onAuthenticated()
                        }
                    },
                    onSendPasswordReset = viewModel::sendPasswordReset
                )
            }

            AuthMethodTab.VERIFICATION_AGENT -> {
                VerificationAgentOtpCard(
                    mode = entryMode,
                    selectedChannel = agentChannel,
                    activeSession = activeAgentSession,
                    endpointsConfigured = verificationConfig.hasValidUrls,
                    isBusy = isBusy,
                    onSelectChannel = viewModel::selectAgentChannel,
                    onSendOtp = { countryCode, destination, displayName ->
                        viewModel.requestAgentOtp(agentChannel, countryCode, destination, displayName)
                    },
                    onVerifyOtp = { otpCode ->
                        viewModel.verifyAgentOtp(otpCode, onAuthenticated)
                    },
                    onResendOtp = viewModel::resendAgentOtp,
                    onRefreshStatus = viewModel::refreshAgentDeliveryStatus,
                    onCancelOtp = viewModel::cancelAgentOtp,
                    onOpenAgentSettings = onOpenVerificationAgentSettings
                )
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("حرية الاختيار وحساب واحد موحّد", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                Text(
                    "يمكنك البدء بطريقة واحدة فقط (الهاتف أو البريد أو Google أو وكيل التحقق متعدد القنوات)، كما يمكنك لاحقاً ربط أي وسيلة إضافية أو الوسائل الثلاث معاً من صفحة «وسائل تسجيل الدخول» دون فقدان محادثاتك أو بياناتك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
            }
        }
    }

    existingPrompt?.let { prompt ->
        CollisionSwitchAccountDialog(
            title = "الحساب مسجّل مسبقاً",
            message = prompt.message,
            confirmSwitchLabel = "تسجيل الدخول إلى الحساب الموجود",
            onConfirmSwitch = { viewModel.acceptExistingAccountSignIn(onAuthenticated) },
            onDismiss = viewModel::declineExistingAccountPrompt
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerificationAgentOtpCard(
    mode: AuthEntryMode,
    selectedChannel: OtpDeliveryChannel,
    activeSession: ActiveAgentOtpSession?,
    endpointsConfigured: Boolean,
    isBusy: Boolean,
    onSelectChannel: (OtpDeliveryChannel) -> Unit,
    onSendOtp: (countryCode: String, destination: String, displayName: String) -> Unit,
    onVerifyOtp: (otpCode: String) -> Unit,
    onResendOtp: () -> Unit,
    onRefreshStatus: () -> Unit,
    onCancelOtp: () -> Unit,
    onOpenAgentSettings: () -> Unit
) {
    var countryCode by remember { mutableStateOf("+963") }
    var destination by remember(selectedChannel) { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var otpCodeInput by remember { mutableStateOf("") }
    var countryExpanded by remember { mutableStateOf(false) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeSession?.request?.requestId) {
        otpCodeInput = ""
        while (activeSession != null) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    ShamGlassCard(modifier = Modifier.testTag("auth_verification_agent_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = ShamEmerald)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (mode == AuthEntryMode.SIGN_UP) "التسجيل عبر Sham Verification Agent" else "الدخول عبر Sham Verification Agent",
                        style = MaterialTheme.typography.titleMedium,
                        color = ShamSilverBright
                    )
                    Text(
                        "يرسل الطلب لـ Sham OTP Agent ويتحقق من الرمز حصراً عبر خادم التحقق المركزي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
                IconButton(onClick = onOpenAgentSettings, modifier = Modifier.testTag("va_open_settings_btn")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "إعدادات وكيل التحقق", tint = ShamBlue)
                }
            }

            if (!endpointsConfigured) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ShamWarning.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(1.dp, ShamWarning.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ShamWarning)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "لم تُضبط روابط Sham OTP Agent وخادم التحقق المركزي بعد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverBright
                        )
                        TextButton(onClick = onOpenAgentSettings) {
                            Text("فتح إعدادات وكيل التحقق", color = ShamEmerald)
                        }
                    }
                }
            }

            if (activeSession == null) {
                Text("اختر قناة استلام الرمز:", style = MaterialTheme.typography.labelLarge, color = ShamSilverBright)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OtpDeliveryChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = selectedChannel == ch,
                            onClick = { onSelectChannel(ch) },
                            label = { Text(ch.labelAr) },
                            modifier = Modifier.testTag("va_channel_${ch.wireKey}")
                        )
                    }
                }

                if (mode == AuthEntryMode.SIGN_UP) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("الاسم الشخصي (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("va_name_input")
                    )
                }

                if (selectedChannel == OtpDeliveryChannel.EMAIL) {
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        label = { Text("البريد الإلكتروني لاستلام الرمز") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("va_destination_input")
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            OutlinedButton(onClick = { countryExpanded = true }) { Text(countryCode) }
                            DropdownMenu(expanded = countryExpanded, onDismissRequest = { countryExpanded = false }) {
                                DeviceContactsHelper.COUNTRY_CODES.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.labelAr) },
                                        onClick = {
                                            countryCode = item.code
                                            countryExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = destination,
                            onValueChange = { destination = it },
                            label = { Text("رقم الهاتف لـ ${selectedChannel.labelAr}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f).testTag("va_destination_input")
                        )
                    }
                }

                Button(
                    onClick = { onSendOtp(countryCode, destination, displayName) },
                    enabled = !isBusy && destination.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("va_send_otp_btn")
                ) {
                    Text("إرسال الرمز عبر Sham OTP Agent")
                }
            } else {
                val req = activeSession.request
                val reqStatus = VerificationRequestStatus.fromKey(req.status)
                val remainingSeconds = ((req.expiresAtMillis - nowMillis) / 1000L).coerceAtLeast(0L)
                val cooldownElapsed = ((nowMillis - req.createdAtMillis) / 1000L).coerceAtLeast(0L)
                val resendWaitSeconds = (req.resendCooldownSeconds - cooldownElapsed).coerceAtLeast(0L)
                val remainingAttempts = (req.maxAttempts - req.attemptsUsed).coerceAtLeast(0)

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ShamSurfaceElevated.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                        .testTag("va_delivery_status_box")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "${activeSession.channel.labelAr}: ${req.destinationMasked}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ShamSilverBright
                        )
                        Text(reqStatus.labelAr, style = MaterialTheme.typography.labelMedium, color = ShamEmerald)
                    }
                    Text(
                        "رقم الطلب: #${req.requestId.take(8)} • الصلاحية: ${remainingSeconds / 60}:${(remainingSeconds % 60).toString().padStart(2, '0')} • المتبقي: $remainingAttempts/${req.maxAttempts}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    if (req.deliveryMessage.isNotBlank()) {
                        Text(req.deliveryMessage, style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                    }
                    TextButton(onClick = onRefreshStatus, enabled = !isBusy) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تحديث حالة الإرسال من Sham OTP Agent")
                    }
                }

                OutlinedTextField(
                    value = otpCodeInput,
                    onValueChange = { otpCodeInput = it.take(12) },
                    label = { Text("أدخل رمز التحقق OTP") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("va_otp_code_input")
                )

                Button(
                    onClick = { onVerifyOtp(otpCodeInput) },
                    enabled = !isBusy && otpCodeInput.trim().length >= 4 && remainingSeconds > 0 && remainingAttempts > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("va_verify_otp_btn")
                ) {
                    Text("التحقق من الرمز وإكمال العملية")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onResendOtp,
                        enabled = !isBusy && (resendWaitSeconds == 0L || remainingSeconds == 0L),
                        modifier = Modifier.weight(1f).testTag("va_resend_otp_btn")
                    ) {
                        Text(if (resendWaitSeconds > 0 && remainingSeconds > 0) "إعادة (${resendWaitSeconds}ث)" else "إعادة إرسال الرمز")
                    }
                    OutlinedButton(
                        onClick = onCancelOtp,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("va_cancel_otp_btn")
                    ) {
                        Text("إلغاء", color = ShamError)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleAuthMethodCard(
    mode: AuthEntryMode,
    isBusy: Boolean,
    onContinueWithGoogle: () -> Unit
) {
    ShamGlassCard(modifier = Modifier.testTag("auth_google_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AccountCircle, contentDescription = null, tint = ShamEmerald)
                Text(
                    if (mode == AuthEntryMode.SIGN_UP) "إنشاء حساب عبر Google" else "المتابعة باستخدام Google",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamSilverBright
                )
            }
            Text(
                "مصادقة سريعة وآمنة عبر Google OAuth الرسمي دون الحاجة لإضافة رقم هاتف أو كلمة مرور.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
            Button(
                onClick = onContinueWithGoogle,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_portal_google_btn")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ShamObsidian, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.AccountCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("المتابعة باستخدام Google")
                }
            }
        }
    }
}

@Composable
private fun PhoneAuthMethodCard(
    mode: AuthEntryMode,
    otpState: PhoneOtpFlowState,
    isBusy: Boolean,
    onSendOtp: (countryCode: String, rawPhone: String, displayName: String) -> Unit,
    onVerifyOtp: (smsCode: String) -> Unit,
    onResetOtp: () -> Unit
) {
    var countryCode by remember { mutableStateOf("+963") }
    var rawPhone by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var countryExpanded by remember { mutableStateOf(false) }

    ShamGlassCard(modifier = Modifier.testTag("auth_phone_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Phone, contentDescription = null, tint = ShamEmerald)
                Text(
                    if (mode == AuthEntryMode.SIGN_UP) "إنشاء حساب برقم الهاتف فقط" else "تسجيل الدخول برقم الهاتف",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamSilverBright
                )
            }

            when (otpState) {
                is PhoneOtpFlowState.CodeSent -> {
                    Text(
                        "أدخل رمز التحقق SMS المرسل إلى ${otpState.e164Phone}:",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamEmerald
                    )
                    OutlinedTextField(
                        value = smsCode,
                        onValueChange = { smsCode = it.filter(Char::isDigit).take(8) },
                        label = { Text("رمز التحقق (6 أرقام)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("auth_phone_otp_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onResetOtp, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                            Text("تغيير الرقم")
                        }
                        Button(
                            onClick = { onVerifyOtp(smsCode) },
                            enabled = !isBusy && smsCode.length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("auth_phone_verify_btn")
                        ) { Text("تأكيد والدخول") }
                    }
                    TextButton(
                        onClick = { onSendOtp(otpState.countryCode, otpState.e164Phone, displayName) },
                        enabled = !isBusy
                    ) { Text("إعادة إرسال الرمز") }
                }

                is PhoneOtpFlowState.Sending, PhoneOtpFlowState.Verifying -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = ShamEmerald, strokeWidth = 2.dp)
                        Text("جارٍ التحقق عبر رمز SMS...", color = ShamSilverBright)
                    }
                }

                PhoneOtpFlowState.Idle -> {
                    Text(
                        "سيتم إرسال رمز تحقق لمرة واحدة (OTP) إلى رقمك عبر SMS دون اشتراط بريد إلكتروني أو حساب Google.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    if (mode == AuthEntryMode.SIGN_UP) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("الاسم الشخصي (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_phone_name_input")
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            OutlinedButton(onClick = { countryExpanded = true }) { Text(countryCode) }
                            DropdownMenu(expanded = countryExpanded, onDismissRequest = { countryExpanded = false }) {
                                DeviceContactsHelper.COUNTRY_CODES.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.labelAr) },
                                        onClick = {
                                            countryCode = item.code
                                            countryExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = rawPhone,
                            onValueChange = { rawPhone = it },
                            label = { Text("رقم الهاتف") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f).testTag("auth_phone_number_input")
                        )
                    }
                    Button(
                        onClick = { onSendOtp(countryCode, rawPhone, displayName) },
                        enabled = !isBusy && rawPhone.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_phone_send_otp_btn")
                    ) { Text("إرسال رمز التحقق SMS") }
                }
            }
        }
    }
}

@Composable
private fun EmailAuthMethodCard(
    mode: AuthEntryMode,
    isBusy: Boolean,
    onSubmit: (email: String, pass: String, confirmPass: String, displayName: String) -> Unit,
    onSendPasswordReset: (String) -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val visual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()

    ShamGlassCard(modifier = Modifier.testTag("auth_email_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = ShamBlue)
                Text(
                    if (mode == AuthEntryMode.SIGN_UP) "إنشاء حساب بالبريد الإلكتروني" else "تسجيل الدخول بالبريد وكلمة المرور",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamSilverBright
                )
            }
            Text(
                if (mode == AuthEntryMode.SIGN_UP) {
                    "سيتم إرسال رابط تأكيد البريد الإلكتروني لحماية حسابك دون إلزامك برقم هاتف أو حساب Google."
                } else {
                    "أدخل البريد الإلكتروني وكلمة المرور المرتبطين بحسابك."
                },
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )

            if (mode == AuthEntryMode.SIGN_UP) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("الاسم الشخصي (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("auth_email_name_input")
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("البريد الإلكتروني") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth().testTag("auth_email_input")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("كلمة المرور") },
                singleLine = true,
                visualTransformation = visual,
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "إظهار أو إخفاء كلمة المرور"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
            )

            if (mode == AuthEntryMode.SIGN_UP) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("تأكيد كلمة المرور") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input")
                )
            }

            Button(
                onClick = { onSubmit(email, password, confirmPassword, displayName) },
                enabled = !isBusy && email.contains("@") && password.isNotBlank() &&
                    (mode == AuthEntryMode.SIGN_IN || confirmPassword.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_email_submit_btn")
            ) {
                Text(if (mode == AuthEntryMode.SIGN_UP) "إنشاء الحساب وإرسال التأكيد" else "تسجيل الدخول")
            }

            if (mode == AuthEntryMode.SIGN_IN) {
                TextButton(
                    onClick = { onSendPasswordReset(email) },
                    enabled = !isBusy && email.contains("@"),
                    modifier = Modifier.align(Alignment.End).testTag("auth_forgot_password_btn")
                ) {
                    Icon(Icons.Outlined.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("نسيت كلمة المرور؟ استعادة")
                }
            }
        }
    }
}

@Composable
private fun AuthPortalBanner(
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
            .testTag(if (isError) "auth_portal_error_banner" else "auth_portal_status_banner")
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
