package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.remote.AccountProviderType
import com.example.data.remote.LinkedProviderInfo
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.utils.DeviceContactsHelper
import com.example.viewmodel.PhoneOtpFlowState

@Composable
fun VerifiedEmailChangeDialog(
    currentEmail: String?,
    isBusy: Boolean,
    onSubmitNewEmail: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newEmailInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Email, contentDescription = null, tint = ShamEmerald) },
        title = { Text("تغيير البريد الإلكتروني", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "سيتم إرسال رابط تحقق إلى البريد الجديد أولاً، ولن يتغير بريد الحساب إلا بعد فتح الرابط وتأكيد الملكية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                if (!currentEmail.isNullOrBlank()) {
                    Text(
                        "البريد الحالي: $currentEmail",
                        style = MaterialTheme.typography.labelMedium,
                        color = ShamBlue
                    )
                }
                OutlinedTextField(
                    value = newEmailInput,
                    onValueChange = { newEmailInput = it },
                    label = { Text("البريد الإلكتروني الجديد") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("dialog_new_email_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmitNewEmail(newEmailInput)
                    onDismiss()
                },
                enabled = !isBusy && newEmailInput.contains("@"),
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("dialog_submit_email_button")
            ) {
                Text("إرسال رابط التحقق")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("إلغاء") }
        }
    )
}

@Composable
fun VerifiedPhoneOtpDialog(
    currentCountryCode: String,
    currentPhone: String?,
    otpState: PhoneOtpFlowState,
    isBusy: Boolean,
    onSendOtp: (countryCode: String, rawPhone: String, searchableByPhone: Boolean) -> Unit,
    onVerifyOtp: (smsCode: String) -> Unit,
    onResetOtp: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var selectedCountry by remember { mutableStateOf(currentCountryCode.ifBlank { "+963" }) }
    var rawPhone by remember {
        mutableStateOf(
            currentPhone?.removePrefix(currentCountryCode).orEmpty()
        )
    }
    var searchableByPhone by remember { mutableStateOf(true) }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var smsCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy && otpState !is PhoneOtpFlowState.Verifying) onDismiss() },
        icon = { Icon(Icons.Outlined.Phone, contentDescription = null, tint = ShamEmerald) },
        title = { Text("تغيير / توثيق رقم الهاتف", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            modifier = Modifier.fillMaxWidth().testTag("dialog_phone_otp_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    if (activity != null) {
                                        onSendOtp(otpState.countryCode, otpState.e164Phone, otpState.searchableByPhone)
                                    }
                                },
                                enabled = activity != null && !isBusy
                            ) { Text("إعادة إرسال الرمز") }
                            TextButton(onClick = onResetOtp) { Text("تعديل الرقم") }
                        }
                    }

                    PhoneOtpFlowState.Verifying, is PhoneOtpFlowState.Sending -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = ShamEmerald, strokeWidth = 2.dp)
                            Text("جارٍ التحقق عبر Firebase Phone Auth...", color = ShamSilverBright)
                        }
                    }

                    PhoneOtpFlowState.Idle -> {
                        Text(
                            "سيتم إرسال رمز SMS للتأكد من ملكية الرقم ومنع تكراره عبر الحسابات قبل اعتماده.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box {
                                OutlinedButton(onClick = { countryMenuExpanded = true }) {
                                    Text(selectedCountry)
                                }
                                DropdownMenu(
                                    expanded = countryMenuExpanded,
                                    onDismissRequest = { countryMenuExpanded = false }
                                ) {
                                    DeviceContactsHelper.COUNTRY_CODES.forEach { item ->
                                        DropdownMenuItem(
                                            text = { Text(item.labelAr) },
                                            onClick = {
                                                selectedCountry = item.code
                                                countryMenuExpanded = false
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
                                modifier = Modifier.weight(1f).testTag("dialog_phone_number_input")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "إتاحة العثور عليّ عبر هذا الرقم",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamSilverBright,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = searchableByPhone,
                                onCheckedChange = { searchableByPhone = it }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (otpState) {
                is PhoneOtpFlowState.CodeSent -> {
                    Button(
                        onClick = { onVerifyOtp(smsCode) },
                        enabled = !isBusy && smsCode.length >= 4,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("dialog_verify_phone_otp_button")
                    ) { Text("تأكيد وتوثيق") }
                }

                PhoneOtpFlowState.Idle -> {
                    Button(
                        onClick = {
                            if (activity != null) {
                                onSendOtp(selectedCountry, rawPhone, searchableByPhone)
                            }
                        },
                        enabled = !isBusy && rawPhone.isNotBlank() && activity != null,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("dialog_send_phone_otp_button")
                    ) { Text("إرسال رمز SMS") }
                }

                else -> {}
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun ChangePasswordDialog(
    isBusy: Boolean,
    onSubmit: (current: String, newPass: String, confirmPass: String) -> Unit,
    onDismiss: () -> Unit
) {
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamEmerald) },
        title = { Text("تغيير كلمة المرور", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "يتطلب تأكيد كلمة المرور الحالية أولاً، ثم إدخال كلمة مرور جديدة من 8 أحرف على الأقل.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                OutlinedTextField(
                    value = currentPass,
                    onValueChange = { currentPass = it },
                    label = { Text("كلمة المرور الحالية") },
                    singleLine = true,
                    visualTransformation = visual,
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "إظهار أو إخفاء كلمة المرور"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_current_password_input")
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("كلمة المرور الجديدة (8+ أحرف)") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_new_password_input")
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("تأكيد كلمة المرور الجديدة") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(currentPass, newPass, confirmPass)
                    onDismiss()
                },
                enabled = !isBusy && currentPass.isNotBlank() && newPass.length >= 8 && confirmPass.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("dialog_submit_password_button")
            ) { Text("حفظ كلمة المرور") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("إلغاء") }
        }
    )
}

@Composable
fun LinkPasswordDialog(
    accountEmail: String?,
    emailVerified: Boolean,
    isBusy: Boolean,
    onSubmit: (newPass: String, confirmPass: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamBlue) },
        title = { Text("ربط كلمة مرور بالحساب", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (emailVerified && !accountEmail.isNullOrBlank()) {
                        "سيتم ربط كلمة مرور بالبريد الموثّق ($accountEmail)."
                    } else {
                        "يتطلب ربط كلمة المرور وجود بريد إلكتروني موثّق على الحساب أولاً."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (emailVerified) ShamEmerald else ShamWarning
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("كلمة المرور (8+ أحرف)") },
                    singleLine = true,
                    visualTransformation = visual,
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "إظهار أو إخفاء كلمة المرور"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_link_password_input")
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("تأكيد كلمة المرور") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_link_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(newPass, confirmPass)
                    onDismiss()
                },
                enabled = !isBusy && emailVerified && newPass.length >= 8 && newPass == confirmPass,
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("dialog_submit_link_password_button")
            ) { Text("ربط كلمة المرور") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ReauthRequiredDialog(
    linkedProviders: List<LinkedProviderInfo>,
    onConfirmPassword: (String) -> Unit,
    onConfirmGoogleToken: (String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val hasGoogle = linkedProviders.any { it.type == AccountProviderType.GOOGLE && it.isLinked }
    val hasPassword = linkedProviders.any { it.type == AccountProviderType.EMAIL_PASSWORD && it.isLinked }
    var password by remember { mutableStateOf("") }
    var loadingGoogle by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Security, contentDescription = null, tint = ShamWarning) },
        title = { Text("إعادة تأكيد الهوية", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "لأمان حسابك، يتطلب هذا التعديل الحساس تأكيد تسجيل الدخول حديثاً.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                if (hasGoogle) {
                    Button(
                        onClick = {
                            loadingGoogle = true
                            acquireGoogleIdToken(
                                context = context,
                                credentialManager = credentialManager,
                                onTokenReceived = { token ->
                                    loadingGoogle = false
                                    onConfirmGoogleToken(token)
                                },
                                onError = { msg ->
                                    loadingGoogle = false
                                    onError(msg)
                                },
                                scope = scope,
                                onCancelled = { loadingGoogle = false }
                            )
                        },
                        enabled = !loadingGoogle,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (loadingGoogle) "جارٍ التحقق..." else "التحقق عبر حساب Google")
                    }
                }
                if (hasPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("أو أدخل كلمة المرور الحالية") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (hasPassword) {
                Button(
                    onClick = { onConfirmPassword(password) },
                    enabled = password.isNotBlank()
                ) { Text("تأكيد") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun SignOutOtherDevicesConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Logout, contentDescription = null, tint = ShamError) },
        title = { Text("تسجيل الخروج من الأجهزة الأخرى", color = ShamSilverBright) },
        text = {
            Text(
                "سيتم إنهاء جلسات حسابك المفتوحة على جميع الأجهزة الأخرى فوراً عبر تحديث بصمة الجلسة السحابية، بينما يبقى هذا الجهاز مسجلاً للدخول.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = ShamSilverBright),
                modifier = Modifier.testTag("confirm_signout_other_devices_button")
            ) { Text("إنهاء الجلسات الأخرى") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun SignOutAllDevicesConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Logout, contentDescription = null, tint = ShamError) },
        title = { Text("تسجيل الخروج من جميع الأجهزة", color = ShamSilverBright) },
        text = {
            Text(
                "سيتم إنهاء جميع الجلسات المفتوحة على جميع الأجهزة بما فيها هذا الجهاز، وستحتاج لتسجيل الدخول مجدداً للمتابعة.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamError, contentColor = ShamSilverBright),
                modifier = Modifier.testTag("confirm_signout_all_devices_button")
            ) { Text("تسجيل الخروج من الكل") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun LinkEmailPasswordWizardDialog(
    currentEmail: String?,
    emailVerified: Boolean,
    pendingNewEmail: String?,
    isBusy: Boolean,
    onRequestVerifyEmail: (String) -> Unit,
    onConfirmNewEmailVerified: () -> Unit,
    onResendExistingEmailVerification: () -> Unit,
    onConfirmExistingEmailVerified: () -> Unit,
    onLinkPassword: (newPass: String, confirmPass: String) -> Unit,
    onDismiss: () -> Unit
) {
    var emailInput by remember(currentEmail) { mutableStateOf(currentEmail.orEmpty()) }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Outlined.Email, contentDescription = null, tint = ShamEmerald) },
        title = { Text("ربط البريد الإلكتروني وكلمة المرور", color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    emailVerified && !currentEmail.isNullOrBlank() -> {
                        Text(
                            "البريد الإلكتروني ($currentEmail) مؤكّد. عيّن كلمة مرور قوية لإتمام ربط البريد كوسيلة دخول مستقلة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamEmerald
                        )
                        OutlinedTextField(
                            value = newPass,
                            onValueChange = { newPass = it },
                            label = { Text("كلمة المرور (8+ أحرف)") },
                            singleLine = true,
                            visualTransformation = visual,
                            trailingIcon = {
                                IconButton(onClick = { showPasswords = !showPasswords }) {
                                    Icon(
                                        if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "إظهار أو إخفاء كلمة المرور"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("wizard_link_password_input")
                        )
                        OutlinedTextField(
                            value = confirmPass,
                            onValueChange = { confirmPass = it },
                            label = { Text("تأكيد كلمة المرور") },
                            singleLine = true,
                            visualTransformation = visual,
                            modifier = Modifier.fillMaxWidth().testTag("wizard_link_confirm_password_input")
                        )
                    }

                    !pendingNewEmail.isNullOrBlank() -> {
                        Text(
                            "تم إرسال رابط تأكيد الملكية إلى ($pendingNewEmail). افتح رسالة البريد واضغط الرابط، ثم اضغط الزر أدناه لمتابعة تعيين كلمة المرور.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamBlue
                        )
                    }

                    !currentEmail.isNullOrBlank() -> {
                        Text(
                            "البريد الحالي ($currentEmail) غير مؤكّد بعد. يجب تأكيد ملكيته قبل ربط كلمة المرور.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamWarning
                        )
                        TextButton(
                            onClick = onResendExistingEmailVerification,
                            enabled = !isBusy
                        ) { Text("إرسال رابط التأكيد إلى $currentEmail") }
                    }

                    else -> {
                        Text(
                            "أدخل البريد الإلكتروني الذي تريد ربطه بحسابك. سنرسل رابط تحقق أولاً لتأكيد الملكية قبل تعيين كلمة المرور.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("البريد الإلكتروني") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("wizard_email_input")
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                emailVerified && !currentEmail.isNullOrBlank() -> {
                    Button(
                        onClick = {
                            onLinkPassword(newPass, confirmPass)
                            onDismiss()
                        },
                        enabled = !isBusy && newPass.length >= 8 && newPass == confirmPass,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("wizard_submit_link_password_button")
                    ) { Text("ربط كلمة المرور") }
                }

                !pendingNewEmail.isNullOrBlank() -> {
                    Button(
                        onClick = onConfirmNewEmailVerified,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("wizard_confirm_pending_email_button")
                    ) { Text("تم فتح الرابط، متابعة") }
                }

                !currentEmail.isNullOrBlank() -> {
                    Button(
                        onClick = onConfirmExistingEmailVerified,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("wizard_confirm_existing_email_button")
                    ) { Text("تأكيد تفعيل البريد") }
                }

                else -> {
                    Button(
                        onClick = { onRequestVerifyEmail(emailInput) },
                        enabled = !isBusy && emailInput.contains("@"),
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.testTag("wizard_send_verify_email_button")
                    ) { Text("إرسال رابط التحقق") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("إغلاق") }
        }
    )
}

@Composable
fun CollisionSwitchAccountDialog(
    title: String = "هذه الوسيلة مرتبطة بحساب آخر",
    message: String,
    confirmSwitchLabel: String = "تسجيل الدخول إلى الحساب الآخر",
    onConfirmSwitch: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Security, contentDescription = null, tint = ShamWarning) },
        title = { Text(title, color = ShamSilverBright) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                Text(
                    "ملاحظة أمان: لن يتم دمج الحسابين أو نقل المحادثات والملفات تلقائياً. في حال اختيار التبديل، ستنتقل إلى الحساب المرتبط بتلك الوسيلة بشكل مستقل.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ShamSilverMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmSwitch()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                modifier = Modifier.testTag("confirm_switch_existing_account_button")
            ) { Text(confirmSwitchLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إبقاء الحساب الحالي") }
        }
    )
}
