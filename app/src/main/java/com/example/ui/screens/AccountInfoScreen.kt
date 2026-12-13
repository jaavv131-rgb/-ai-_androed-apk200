package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.remote.AccountProviderType
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.data.remote.LinkedProviderInfo
import com.example.ui.components.ChangePasswordDialog
import com.example.ui.components.CollisionSwitchAccountDialog
import com.example.ui.components.GoogleSignInButton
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
import com.example.viewmodel.PhoneOtpFlowState

@Composable
fun AccountInfoScreen(
    viewModel: AccountManagementViewModel,
    onOpenAuthPortal: () -> Unit = {},
    onOpenSignInMethods: () -> Unit = {},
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
    val usernameAvailable by viewModel.usernameAvailable.collectAsStateWithLifecycle()
    val phoneOtpState by viewModel.phoneOtpState.collectAsStateWithLifecycle()
    val pendingReauth by viewModel.pendingReauthAction.collectAsStateWithLifecycle()
    val collisionPrompt by viewModel.collisionPrompt.collectAsStateWithLifecycle()

    var showEmailDialog by remember { mutableStateOf(false) }
    var showPhoneDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showLinkPasswordDialog by remember { mutableStateOf(false) }
    var showSignOutDevicesDialog by remember { mutableStateOf(false) }
    var showSignOutAllDevicesDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateAvatarFromUri(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("account_info_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("account_info_back_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            ShamGlowIconBox(
                icon = Icons.Outlined.ManageAccounts,
                contentDescription = "معلومات الحساب",
                boxSize = 40.dp,
                iconTint = ShamEmerald
            )
            Column(Modifier.weight(1f)) {
                Text("معلومات الحساب", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("الهوية، التحقق، وسائل الدخول والأمان", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
            if (snapshot != null) {
                IconButton(
                    onClick = { viewModel.refreshAccount() },
                    modifier = Modifier.testTag("account_info_refresh_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "تحديث حالة الحساب", tint = ShamEmerald)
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
            AccountNoticeCard(
                message = msg,
                isError = false,
                onDismiss = viewModel::clearNotices
            )
        }

        errorMessage?.let { msg ->
            AccountNoticeCard(
                message = msg,
                isError = true,
                onDismiss = viewModel::clearNotices
            )
        }

        val acc = snapshot
        if (acc == null) {
            GuestAccountInfoCard(
                onAuthSuccess = onAuthChanged,
                onAuthError = viewModel::setError,
                onOpenAuthPortal = onOpenAuthPortal
            )
            return@Column
        }

        AccountAvatarAndDatesCard(
            snapshot = acc,
            isBusy = isBusy,
            onPickAvatar = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemoveAvatar = viewModel::removeCustomAvatar
        )

        AccountIdentityEditorCard(
            snapshot = acc,
            isBusy = isBusy,
            usernameAvailable = usernameAvailable,
            onSaveDisplayName = viewModel::updateDisplayName,
            onUsernameInputChanged = viewModel::clearUsernameAvailability,
            onCheckUsername = viewModel::checkUsernameAvailability,
            onSaveUsername = viewModel::updateUsername
        )

        AccountContactSecurityCard(
            snapshot = acc,
            isBusy = isBusy,
            onOpenEmailDialog = { showEmailDialog = true },
            onResendEmailVerify = viewModel::resendCurrentEmailVerification,
            onConfirmEmailVerify = viewModel::syncCurrentEmailVerification,
            onConfirmPendingEmail = viewModel::confirmEmailChangeCompleted,
            onCancelPendingEmail = viewModel::cancelPendingEmailChange,
            onOpenPhoneDialog = { showPhoneDialog = true }
        )

        val hasPasswordProvider = acc.linkedProviders.any {
            it.type == AccountProviderType.EMAIL_PASSWORD && it.isLinked
        }
        AccountPasswordAndDevicesCard(
            hasPasswordProvider = hasPasswordProvider,
            minSessionEpoch = acc.minSessionEpoch,
            isBusy = isBusy,
            onOpenChangePassword = { showChangePasswordDialog = true },
            onOpenLinkPassword = { showLinkPasswordDialog = true },
            onOpenSignOutOtherDevices = { showSignOutDevicesDialog = true },
            onOpenSignOutAllDevices = { showSignOutAllDevicesDialog = true }
        )

        AccountLinkedProvidersCard(
            snapshot = acc,
            isBusy = isBusy,
            onOpenSignInMethods = onOpenSignInMethods,
            onLinkGoogle = {
                acquireGoogleIdToken(
                    context = context,
                    credentialManager = credentialManager,
                    onTokenReceived = viewModel::linkGoogleProvider,
                    onError = viewModel::setError,
                    scope = scope
                )
            },
            onLinkPassword = { showLinkPasswordDialog = true },
            onLinkPhone = { showPhoneDialog = true },
            onUnlinkProvider = { providerId -> viewModel.unlinkProvider(providerId) }
        )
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
                if (act != null) {
                    viewModel.sendPhoneOtp(act, cc, raw, searchable)
                } else {
                    viewModel.setError("تعذر بدء التحقق عبر SMS من السياق الحالي.")
                }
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

    if (showLinkPasswordDialog) {
        LinkEmailPasswordWizardDialog(
            currentEmail = snapshot?.email,
            emailVerified = snapshot?.emailVerified == true,
            pendingNewEmail = pendingNewEmail,
            isBusy = isBusy,
            onRequestVerifyEmail = { email -> viewModel.requestEmailChange(email) },
            onConfirmNewEmailVerified = viewModel::confirmEmailChangeCompleted,
            onResendExistingEmailVerification = viewModel::resendCurrentEmailVerification,
            onConfirmExistingEmailVerified = viewModel::syncCurrentEmailVerification,
            onLinkPassword = { newP, confP -> viewModel.linkPasswordProvider(newP, confP) },
            onDismiss = { showLinkPasswordDialog = false }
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

    if (showSignOutDevicesDialog) {
        SignOutOtherDevicesConfirmDialog(
            onConfirm = viewModel::signOutOtherDevices,
            onDismiss = { showSignOutDevicesDialog = false }
        )
    }

    if (showSignOutAllDevicesDialog) {
        SignOutAllDevicesConfirmDialog(
            onConfirm = {
                viewModel.signOutAllDevices {
                    signOutGoogle(credentialManager, scope, onAuthChanged)
                }
            },
            onDismiss = { showSignOutAllDevicesDialog = false }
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
private fun AccountNoticeCard(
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
            .testTag(if (isError) "account_error_banner" else "account_status_banner")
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
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverBright,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "إغلاق الإشعار", tint = ShamSilverMuted)
            }
        }
    }
}

@Composable
private fun GuestAccountInfoCard(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onOpenAuthPortal: () -> Unit
) {
    ShamGlassCard(modifier = Modifier.testTag("account_guest_gate_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "تسجيل الدخول مطلوب لإدارة معلومات الحساب",
                style = MaterialTheme.typography.titleMedium,
                color = ShamSilverBright
            )
            Text(
                "أنت تستخدم التطبيق حالياً بوضع الضيف المحلي. سجّل الدخول باستخدام Google أو رقم الهاتف أو البريد الإلكتروني لإدارة حسابك ووسائل الدخول والأجهزة.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
            GoogleSignInButton(
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = onOpenAuthPortal,
                modifier = Modifier.fillMaxWidth().testTag("account_info_open_auth_portal")
            ) {
                Text("الدخول برقم الهاتف أو البريد / إنشاء حساب")
            }
        }
    }
}

@Composable
private fun AccountAvatarAndDatesCard(
    snapshot: AccountSnapshot,
    isBusy: Boolean,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit
) {
    val customBitmap = remember(snapshot.avatarBase64) {
        snapshot.avatarBase64?.let { raw ->
            runCatching {
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (customBitmap != null) {
                    Image(
                        bitmap = customBitmap,
                        contentDescription = "الصورة الشخصية المخصصة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, ShamEmerald, CircleShape)
                    )
                } else if (!snapshot.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = snapshot.photoUrl,
                        contentDescription = "الصورة الشخصية للحساب",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, ShamEmerald, CircleShape)
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(ShamEmerald.copy(alpha = 0.16f))
                            .border(1.5.dp, ShamEmerald, CircleShape)
                    ) {
                        Text(
                            snapshot.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "ش",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ShamEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(snapshot.displayName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    snapshot.username?.let { u ->
                        Text("@$u", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(16.dp))
                        Text(
                            "تاريخ إنشاء الحساب: ${AccountValidation.formatAccountDate(snapshot.createdAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted,
                            modifier = Modifier.testTag("account_creation_date_text")
                        )
                    }
                    snapshot.lastSignInMillis?.let { lastTs ->
                        Text(
                            "آخر تسجيل دخول: ${AccountValidation.formatAccountDate(lastTs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ShamSilverMuted
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPickAvatar,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.weight(1f).testTag("account_pick_avatar_button")
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تغيير الصورة الشخصية")
                }
                if (!snapshot.avatarBase64.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onRemoveAvatar,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("account_remove_avatar_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = ShamError, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إزالة", color = ShamError)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountIdentityEditorCard(
    snapshot: AccountSnapshot,
    isBusy: Boolean,
    usernameAvailable: Boolean?,
    onSaveDisplayName: (String) -> Unit,
    onUsernameInputChanged: () -> Unit,
    onCheckUsername: (String) -> Unit,
    onSaveUsername: (String) -> Unit
) {
    var displayNameInput by remember(snapshot.displayName) { mutableStateOf(snapshot.displayName) }
    var usernameInput by remember(snapshot.username) { mutableStateOf(snapshot.username.orEmpty()) }

    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Badge, contentDescription = null, tint = ShamEmerald)
                Text("الهوية واسم المستخدم الفريد", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
            }

            OutlinedTextField(
                value = displayNameInput,
                onValueChange = { displayNameInput = it },
                label = { Text("الاسم الشخصي") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("account_display_name_input")
            )
            Button(
                onClick = { onSaveDisplayName(displayNameInput) },
                enabled = !isBusy && displayNameInput.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                modifier = Modifier.fillMaxWidth().testTag("account_save_name_button")
            ) {
                Text("حفظ الاسم الشخصي")
            }

            Spacer(Modifier.height(2.dp))

            OutlinedTextField(
                value = usernameInput,
                onValueChange = {
                    usernameInput = it
                    onUsernameInputChanged()
                },
                label = { Text("اسم المستخدم الفريد (3-30 حرفاً)") },
                leadingIcon = { Icon(Icons.Outlined.AlternateEmail, contentDescription = null, tint = ShamEmerald) },
                supportingText = {
                    val hint = when (usernameAvailable) {
                        true -> "متاح للحجز"
                        false -> "محجوز لحساب آخر"
                        null -> "يسمح بالأحرف الإنجليزية والأرقام و(.) و(_) دون تكرار."
                    }
                    Text(
                        hint,
                        color = when (usernameAvailable) {
                            true -> ShamEmerald
                            false -> ShamError
                            null -> ShamSilverMuted
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("account_username_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onCheckUsername(usernameInput) },
                    enabled = !isBusy && usernameInput.trim().length >= 3,
                    modifier = Modifier.weight(1f).testTag("account_check_username_button")
                ) {
                    Text("فحص التوفر")
                }
                Button(
                    onClick = { onSaveUsername(usernameInput) },
                    enabled = !isBusy && usernameInput.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.weight(1f).testTag("account_save_username_button")
                ) {
                    Text("حفظ اسم المستخدم")
                }
            }
        }
    }
}

@Composable
private fun AccountContactSecurityCard(
    snapshot: AccountSnapshot,
    isBusy: Boolean,
    onOpenEmailDialog: () -> Unit,
    onResendEmailVerify: () -> Unit,
    onConfirmEmailVerify: () -> Unit,
    onConfirmPendingEmail: () -> Unit,
    onCancelPendingEmail: () -> Unit,
    onOpenPhoneDialog: () -> Unit
) {
    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = ShamEmerald)
                Text("البريد الإلكتروني ورقم الهاتف الموثّق", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
            }

            // Email section
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(snapshot.email ?: "لا يوجد بريد إلكتروني", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                    Text(
                        if (snapshot.emailVerified) "موثّق" else if (!snapshot.email.isNullOrBlank()) "غير موثّق بعد" else "اختياري — يمكن ربطه لاحقاً",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.emailVerified) ShamEmerald else ShamWarning
                    )
                }
                OutlinedButton(
                    onClick = onOpenEmailDialog,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("account_open_email_dialog_button")
                ) { Text(if (snapshot.email.isNullOrBlank()) "إضافة" else "تغيير") }
            }

            if (!snapshot.email.isNullOrBlank() && !snapshot.emailVerified && snapshot.pendingNewEmail == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onResendEmailVerify, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                        Text("إرسال رابط التفعيل")
                    }
                    Button(
                        onClick = onConfirmEmailVerify,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.weight(1f)
                    ) { Text("تأكيد التفعيل") }
                }
            }

            snapshot.pendingNewEmail?.let { pending ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ShamBlue.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().border(1.dp, ShamBlue.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("بانتظار التحقق من ملكية: $pending", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onConfirmPendingEmail,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                modifier = Modifier.testTag("account_confirm_email_button")
                            ) { Text("تأكيد إتمام التغيير") }
                            TextButton(onClick = onCancelPendingEmail, enabled = !isBusy) { Text("إلغاء") }
                        }
                    }
                }
            }

            // Phone section
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Phone, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(snapshot.phoneNumber ?: "لم يتم ربط رقم هاتف", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                    Text(
                        when {
                            snapshot.phoneNumber.isNullOrBlank() -> "غير مرتبط"
                            snapshot.phoneVerified -> "موثّق عبر SMS"
                            else -> "غير موثّق — يرجى التحقق بالرمز"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.phoneVerified) ShamEmerald else ShamWarning
                    )
                }
                OutlinedButton(
                    onClick = onOpenPhoneDialog,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("account_open_phone_dialog_button")
                ) { Text(if (snapshot.phoneVerified) "تغيير" else "توثيق") }
            }
        }
    }
}

@Composable
private fun AccountPasswordAndDevicesCard(
    hasPasswordProvider: Boolean,
    minSessionEpoch: Long,
    isBusy: Boolean,
    onOpenChangePassword: () -> Unit,
    onOpenLinkPassword: () -> Unit,
    onOpenSignOutOtherDevices: () -> Unit,
    onOpenSignOutAllDevices: () -> Unit
) {
    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamEmerald)
                Text("كلمة المرور وأمان الجلسات", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
            }

            if (hasPasswordProvider) {
                OutlinedButton(
                    onClick = onOpenChangePassword,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("account_change_password_button")
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تغيير كلمة المرور (بعد تأكيد الحالية)")
                }
            } else {
                OutlinedButton(
                    onClick = onOpenLinkPassword,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("account_link_password_button")
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة بريد وكلمة مرور للحساب")
                }
            }

            Text(
                "بصمة أمان الجلسة النشطة: #$minSessionEpoch",
                style = MaterialTheme.typography.labelSmall,
                color = ShamSilverMuted
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onOpenSignOutOtherDevices,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).testTag("account_signout_other_devices_button")
                ) {
                    Text("الأجهزة الأخرى")
                }
                Button(
                    onClick = onOpenSignOutAllDevices,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = ShamError.copy(alpha = 0.2f), contentColor = ShamError),
                    modifier = Modifier.weight(1f).testTag("account_signout_all_devices_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("كل الأجهزة")
                }
            }
        }
    }
}

@Composable
private fun AccountLinkedProvidersCard(
    snapshot: AccountSnapshot,
    isBusy: Boolean,
    onOpenSignInMethods: () -> Unit,
    onLinkGoogle: () -> Unit,
    onLinkPassword: () -> Unit,
    onLinkPhone: () -> Unit,
    onUnlinkProvider: (String) -> Unit
) {
    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("وسائل تسجيل الدخول المرتبطة بالحساب", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenSignInMethods, modifier = Modifier.testTag("account_open_sign_in_methods_button")) {
                    Text("عرض الصفحة", color = ShamEmerald)
                }
            }
            Text(
                "يمكنك ربط أو فصل Google أو البريد وكلمة المرور أو رقم الهاتف، مع إلزامية بقاء وسيلة واحدة نشطة على الأقل لحماية الحساب.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )

            snapshot.linkedProviders.forEach { info: LinkedProviderInfo ->
                val canUnlink = AccountValidation.canUnlinkProvider(snapshot.linkedProviders, info.providerId).isSuccess
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ShamSurfaceElevated.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Icon(
                        if (info.isLinked) Icons.Outlined.Link else Icons.Outlined.LinkOff,
                        contentDescription = null,
                        tint = if (info.isLinked) ShamEmerald else ShamSilverMuted
                    )
                    Column(Modifier.weight(1f)) {
                        Text(info.type.labelAr, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                        Text(
                            when {
                                info.isLinked && !info.identifier.isNullOrBlank() -> "مرتبط (${info.identifier})"
                                info.isLinked -> "مرتبط"
                                else -> "غير مرتبط"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (info.isLinked) ShamEmerald else ShamSilverMuted
                        )
                    }
                    if (info.isLinked) {
                        OutlinedButton(
                            onClick = { onUnlinkProvider(info.providerId) },
                            enabled = !isBusy && canUnlink,
                            modifier = Modifier.testTag("unlink_provider_${info.providerId}")
                        ) {
                            Text(if (canUnlink) "فصل" else "الوحيدة", color = if (canUnlink) ShamError else ShamSilverMuted)
                        }
                    } else {
                        Button(
                            onClick = {
                                when (info.type) {
                                    AccountProviderType.GOOGLE -> onLinkGoogle()
                                    AccountProviderType.EMAIL_PASSWORD -> onLinkPassword()
                                    AccountProviderType.PHONE -> onLinkPhone()
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                            modifier = Modifier.testTag("link_provider_${info.providerId}")
                        ) {
                            Text("ربط")
                        }
                    }
                }
            }
        }
    }
}
