package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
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
import com.example.data.remote.AccountSnapshot
import com.example.data.remote.AccountValidation
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.SignOutAllDevicesConfirmDialog
import com.example.ui.components.SignOutOtherDevicesConfirmDialog
import com.example.ui.components.signOutGoogle
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceElevated
import com.example.viewmodel.AccountManagementViewModel

@Composable
fun AccountInfoScreen(
    viewModel: AccountManagementViewModel,
    onAuthChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val usernameAvailable by viewModel.usernameAvailable.collectAsStateWithLifecycle()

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
                Text("هوية حساب Google، اسم المستخدم، وأمان الأجهزة", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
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
                onAuthError = viewModel::setError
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

        GoogleConnectedAccountCard(snapshot = acc)

        AccountDevicesSecurityCard(
            minSessionEpoch = acc.minSessionEpoch,
            isBusy = isBusy,
            onOpenSignOutOtherDevices = { showSignOutDevicesDialog = true },
            onOpenSignOutAllDevices = { showSignOutAllDevicesDialog = true }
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
    onAuthError: (String) -> Unit
) {
    ShamGlassCard(modifier = Modifier.testTag("account_guest_gate_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "ربط حساب Google (اختياري للملف الشخصي السحابي)",
                style = MaterialTheme.typography.titleMedium,
                color = ShamSilverBright
            )
            Text(
                "جميع ميزات وأدوات Sham AI تعمل بالكامل دون تسجيل دخول. ربط حساب Google اختياري فقط لحفظ اسمك وصورتك وإدارة أمان الأجهزة والمزامنة السحابية.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
            GoogleSignInButton(
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                modifier = Modifier.fillMaxWidth()
            )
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
private fun GoogleConnectedAccountCard(snapshot: AccountSnapshot) {
    ShamGlassCard(modifier = Modifier.testTag("account_google_connected_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = ShamEmerald)
                Text("وسيلة تسجيل الدخول الوحيدة: Google", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
            }
            Text(
                snapshot.email ?: "حساب Google موثّق",
                style = MaterialTheme.typography.bodyMedium,
                color = ShamEmerald
            )
            Text(
                "يتم تأمين حسابك ومزامنة بياناتك حصراً عبر تسجيل الدخول الموثّق بحساب Google.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverMuted
            )
        }
    }
}

@Composable
private fun AccountDevicesSecurityCard(
    minSessionEpoch: Long,
    isBusy: Boolean,
    onOpenSignOutOtherDevices: () -> Unit,
    onOpenSignOutAllDevices: () -> Unit
) {
    ShamGlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Security, contentDescription = null, tint = ShamEmerald)
                Text("أمان الجلسات والأجهزة", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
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
