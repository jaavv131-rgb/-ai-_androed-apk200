package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.ui.components.ChangePasswordDialog
import com.example.ui.components.CollisionSwitchAccountDialog
import com.example.ui.components.LinkEmailPasswordWizardDialog
import com.example.ui.components.ReauthRequiredDialog
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.SignOutAllDevicesConfirmDialog
import com.example.ui.components.SignOutOtherDevicesConfirmDialog
import com.example.ui.components.VerifiedEmailChangeDialog
import com.example.ui.components.VerifiedPhoneOtpDialog
import com.example.ui.components.acquireGoogleIdToken
import com.example.ui.components.findActivity
import com.example.ui.components.signOutGoogle
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.AccountManagementViewModel

@Composable
fun SignInMethodsScreen(
    viewModel: AccountManagementViewModel,
    onOpenAuthPortal: () -> Unit,
    onAuthChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val pendingNewEmail by viewModel.pendingNewEmail.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val phoneOtpState by viewModel.phoneOtpState.collectAsStateWithLifecycle()
    val pendingReauth by viewModel.pendingReauthAction.collectAsStateWithLifecycle()
    val collisionPrompt by viewModel.collisionPrompt.collectAsStateWithLifecycle()

    var showEmailDialog by remember { mutableStateOf(false) }
    var showPhoneDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showLinkEmailPasswordWizard by remember { mutableStateOf(false) }
    var showSignOutOthersDialog by remember { mutableStateOf(false) }
    var showSignOutAllDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("sign_in_methods_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("sign_in_methods_back_btn")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            ShamGlowIconBox(
                icon = Icons.Outlined.Link,
                contentDescription = "وسائل تسجيل الدخول",
                boxSize = 40.dp,
                iconTint = ShamEmerald
            )
            Column(Modifier.weight(1f)) {
                Text("وسائل تسجيل الدخول", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("إضافة وربط وفصل وسائل الدخول لحسابك الموحّد", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
            if (snapshot != null) {
                IconButton(onClick = { viewModel.refreshAccount() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "تحديث", tint = ShamEmerald)
                }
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
            MethodsNoticeBanner(message = msg, isError = false, onDismiss = viewModel::clearNotices)
        }
        errorMessage?.let { msg ->
            MethodsNoticeBanner(message = msg, isError = true, onDismiss = viewModel::clearNotices)
        }

        val acc = snapshot
        if (acc == null) {
            ShamGlassCard(modifier = Modifier.testTag("sign_in_methods_guest_card")) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("تسجيل الدخول مطلوب", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        "سجّل الدخول باستخدام Google أو رقم الهاتف أو البريد الإلكتروني لإدارة وسائل تسجيل الدخول المرتبطة بحسابك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                    Button(
                        onClick = onOpenAuthPortal,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("sign_in_methods_open_auth_btn")
                    ) { Text("فتح صفحة تسجيل الدخول وإنشاء الحساب") }
                }
            }
            return@Column
        }

        MethodsSummaryCard(snapshot = acc)

        // 1. Google Provider Card
        val googleInfo = acc.linkedProviders.firstOrNull { it.type == AccountProviderType.GOOGLE }
        val canUnlinkGoogle = googleInfo != null && AccountValidation.canUnlinkProvider(acc.linkedProviders, googleInfo.providerId).isSuccess
        ShamGlassCard(modifier = Modifier.testTag("method_card_google")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AccountCircle, contentDescription = null, tint = ShamEmerald)
                    Column(Modifier.weight(1f)) {
                        Text("حساب Google", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(
                            if (googleInfo?.isLinked == true) "مرتبط (${googleInfo.identifier ?: "مفعّل"})" else "غير مرتبط بالحساب",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (googleInfo?.isLinked == true) ShamEmerald else ShamSilverMuted
                        )
                    }
                    if (googleInfo?.isLinked == true) {
                        OutlinedButton(
                            onClick = { viewModel.unlinkProvider(AccountProviderType.GOOGLE.providerId) },
                            enabled = !isBusy && canUnlinkGoogle,
                            modifier = Modifier.testTag("methods_unlink_google_btn")
                        ) {
                            Text(if (canUnlinkGoogle) "فصل" else "الوحيدة", color = if (canUnlinkGoogle) ShamError else ShamSilverMuted)
                        }
                    } else {
                        Button(
                            onClick = {
                                acquireGoogleIdToken(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onTokenReceived = viewModel::linkGoogleProvider,
                                    onError = viewModel::setError,
                                    scope = scope
                                )
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                            modifier = Modifier.testTag("methods_link_google_btn")
                        ) { Text("ربط Google") }
                    }
                }
            }
        }

        // 2. Email & Password Provider Card
        val emailInfo = acc.linkedProviders.firstOrNull { it.type == AccountProviderType.EMAIL_PASSWORD }
        val canUnlinkEmail = emailInfo != null && AccountValidation.canUnlinkProvider(acc.linkedProviders, emailInfo.providerId).isSuccess
        ShamGlassCard(modifier = Modifier.testTag("method_card_email")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Email, contentDescription = null, tint = ShamBlue)
                    Column(Modifier.weight(1f)) {
                        Text("البريد الإلكتروني وكلمة المرور", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        val desc = when {
                            emailInfo?.isLinked == true && acc.emailVerified -> "مرتبط ومؤكّد (${acc.email ?: emailInfo.identifier.orEmpty()})"
                            emailInfo?.isLinked == true -> "مرتبط بانتظار تأكيد البريد (${acc.email ?: emailInfo.identifier.orEmpty()})"
                            !acc.email.isNullOrBlank() && acc.emailVerified -> "البريد مؤكّد (${acc.email}) — يمكنك تعيين كلمة مرور"
                            else -> "غير مرتبط بعد"
                        }
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (emailInfo?.isLinked == true && acc.emailVerified) ShamEmerald else ShamSilverMuted
                        )
                    }
                }

                if (!acc.email.isNullOrBlank() && !acc.emailVerified) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = viewModel::resendCurrentEmailVerification,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("methods_resend_email_verify_btn")
                        ) { Text("إرسال رابط التأكيد") }
                        Button(
                            onClick = viewModel::syncCurrentEmailVerification,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f).testTag("methods_confirm_email_verify_btn")
                        ) { Text("تأكيد التفعيل") }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (emailInfo?.isLinked == true) {
                        OutlinedButton(
                            onClick = { showEmailDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("methods_change_email_btn")
                        ) { Text("تغيير البريد") }
                        OutlinedButton(
                            onClick = { showChangePasswordDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("methods_change_password_btn")
                        ) { Text("كلمة المرور") }
                        OutlinedButton(
                            onClick = { viewModel.unlinkProvider(AccountProviderType.EMAIL_PASSWORD.providerId) },
                            enabled = !isBusy && canUnlinkEmail,
                            modifier = Modifier.testTag("methods_unlink_email_btn")
                        ) { Text(if (canUnlinkEmail) "فصل" else "الوحيدة", color = if (canUnlinkEmail) ShamError else ShamSilverMuted) }
                    } else {
                        Button(
                            onClick = { showLinkEmailPasswordWizard = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                            modifier = Modifier.fillMaxWidth().testTag("methods_link_email_btn")
                        ) { Text("إضافة وربط البريد وكلمة المرور") }
                    }
                }

                if (emailInfo?.isLinked == true && !acc.email.isNullOrBlank()) {
                    TextButton(
                        onClick = viewModel::sendPasswordResetForCurrentEmail,
                        enabled = !isBusy,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Outlined.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إرسال رابط استعادة كلمة المرور")
                    }
                }
            }
        }

        // 3. Phone OTP Provider Card
        val phoneInfo = acc.linkedProviders.firstOrNull { it.type == AccountProviderType.PHONE }
        val canUnlinkPhone = phoneInfo != null && AccountValidation.canUnlinkProvider(acc.linkedProviders, phoneInfo.providerId).isSuccess
        ShamGlassCard(modifier = Modifier.testTag("method_card_phone")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, tint = ShamEmerald)
                    Column(Modifier.weight(1f)) {
                        Text("رقم الهاتف (SMS OTP)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(
                            if (phoneInfo?.isLinked == true) {
                                "مرتبط وموثّق (${acc.phoneNumber ?: phoneInfo.identifier.orEmpty()})"
                            } else {
                                "غير مرتبط بالحساب"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (phoneInfo?.isLinked == true) ShamEmerald else ShamSilverMuted
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showPhoneDialog = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (phoneInfo?.isLinked == true) ShamSurfaceElevated else ShamBlue,
                            contentColor = ShamSilverBright
                        ),
                        modifier = Modifier.weight(1f).testTag("methods_link_phone_btn")
                    ) { Text(if (phoneInfo?.isLinked == true) "تغيير الرقم (OTP)" else "ربط رقم هاتف (OTP)") }

                    if (phoneInfo?.isLinked == true) {
                        OutlinedButton(
                            onClick = { viewModel.unlinkProvider(AccountProviderType.PHONE.providerId) },
                            enabled = !isBusy && canUnlinkPhone,
                            modifier = Modifier.testTag("methods_unlink_phone_btn")
                        ) { Text(if (canUnlinkPhone) "فصل" else "الوحيدة", color = if (canUnlinkPhone) ShamError else ShamSilverMuted) }
                    }
                }
            }
        }

        // Session Security Card
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Security, contentDescription = null, tint = ShamEmerald)
                    Text("حماية الجلسات والأجهزة", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Text(
                    "بصمة الجلسة النشطة: #${acc.minSessionEpoch} — يمنع النظام فصل آخر وسيلة دخول متبقية لحماية حسابك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showSignOutOthersDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("methods_signout_others_btn")
                    ) { Text("الأجهزة الأخرى") }
                    Button(
                        onClick = { showSignOutAllDialog = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamError.copy(alpha = 0.22f), contentColor = ShamError),
                        modifier = Modifier.weight(1f).testTag("methods_signout_all_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("كل الأجهزة")
                    }
                }
            }
        }
    }

    if (showEmailDialog) {
        VerifiedEmailChangeDialog(
            currentEmail = snapshot?.email,
            isBusy = isBusy,
            onSubmitNewEmail = { newEmail -> viewModel.requestEmailChange(newEmail) },
            onDismiss = { showEmailDialog = false }
        )
    }

    if (showPhoneDialog) {
        val act = remember(context) { context.findActivity() }
        VerifiedPhoneOtpDialog(
            currentCountryCode = "+963",
            currentPhone = snapshot?.phoneNumber,
            otpState = phoneOtpState,
            isBusy = isBusy,
            onSendOtp = { cc, raw, searchable ->
                if (act != null) viewModel.sendPhoneOtp(act, cc, raw, searchable)
                else viewModel.setError("تعذر بدء التحقق عبر SMS من السياق الحالي.")
            },
            onVerifyOtp = viewModel::verifyPhoneOtp,
            onResetOtp = viewModel::resetPhoneOtpFlow,
            onDismiss = {
                viewModel.resetPhoneOtpFlow()
                showPhoneDialog = false
            }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isBusy = isBusy,
            onSubmit = viewModel::changePassword,
            onDismiss = { showChangePasswordDialog = false }
        )
    }

    if (showLinkEmailPasswordWizard) {
        LinkEmailPasswordWizardDialog(
            currentEmail = snapshot?.email,
            emailVerified = snapshot?.emailVerified == true,
            pendingNewEmail = pendingNewEmail,
            isBusy = isBusy,
            onRequestVerifyEmail = { email -> viewModel.requestEmailChange(email) },
            onConfirmNewEmailVerified = viewModel::confirmEmailChangeCompleted,
            onResendExistingEmailVerification = viewModel::resendCurrentEmailVerification,
            onConfirmExistingEmailVerified = viewModel::syncCurrentEmailVerification,
            onLinkPassword = { p1, p2 -> viewModel.linkPasswordProvider(p1, p2) },
            onDismiss = { showLinkEmailPasswordWizard = false }
        )
    }

    if (pendingReauth != null && snapshot != null) {
        ReauthRequiredDialog(
            linkedProviders = snapshot!!.linkedProviders,
            onConfirmPassword = viewModel::executePendingReauthWithPassword,
            onConfirmGoogleToken = viewModel::executePendingReauthWithGoogle,
            onError = viewModel::setError,
            onDismiss = viewModel::dismissReauthDialog
        )
    }

    if (showSignOutOthersDialog) {
        SignOutOtherDevicesConfirmDialog(
            onConfirm = viewModel::signOutOtherDevices,
            onDismiss = { showSignOutOthersDialog = false }
        )
    }

    if (showSignOutAllDialog) {
        SignOutAllDevicesConfirmDialog(
            onConfirm = {
                viewModel.signOutAllDevices {
                    signOutGoogle(credentialManager, scope, onAuthChanged)
                }
            },
            onDismiss = { showSignOutAllDialog = false }
        )
    }

    collisionPrompt?.let { collision ->
        CollisionSwitchAccountDialog(
            message = collision.message ?: "وسيلة الدخول هذه مرتبطة بحساب آخر.",
            confirmSwitchLabel = "تسجيل الخروج والدخول للحساب الآخر",
            onConfirmSwitch = {
                signOutGoogle(credentialManager, scope) {
                    onAuthChanged()
                    onOpenAuthPortal()
                }
            },
            onDismiss = viewModel::dismissCollisionPrompt
        )
    }
}

@Composable
private fun MethodsSummaryCard(snapshot: AccountSnapshot) {
    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamEmerald)
                Text(
                    "وسائل الدخول المرتبطة: ${snapshot.activeLinkedCount} من 3",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamEmerald,
                    modifier = Modifier.testTag("methods_active_count_text")
                )
            }
            Text(
                "كل الوسائل المرتبطة تدخلك إلى نفس الحساب الموحّد وتحتفظ بجميع محادثاتك وملفاتك وإعداداتك دون أي تجزئة أو فقدان.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        }
    }
}

@Composable
private fun MethodsNoticeBanner(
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
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(if (isError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle, contentDescription = null, tint = accent)
            Text(message, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = ShamSilverMuted)
            }
        }
    }
}
