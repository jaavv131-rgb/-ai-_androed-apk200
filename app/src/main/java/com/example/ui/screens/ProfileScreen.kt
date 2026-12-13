package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.ShamModelTier
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.UnverifiedPhoneEditorCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.utils.PhoneControlHelper
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamCommunityViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun ProfileScreen(
    mainViewModel: MainAppViewModel,
    communityViewModel: ShamCommunityViewModel? = null,
    onOpenAgentsHub: () -> Unit,
    onOpenFonts: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenShamChat: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenSignInMethods: () -> Unit = {},
    onOpenAuthPortal: () -> Unit = {},
    onAuthChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val conversations by mainViewModel.conversations.collectAsStateWithLifecycle()
    val syncMessage by mainViewModel.syncMessage.collectAsStateWithLifecycle()
    val isAdmin = communityViewModel?.isAdmin?.collectAsStateWithLifecycle()?.value ?: false
    val announcements = communityViewModel?.announcements?.collectAsStateWithLifecycle()?.value ?: emptyList()
    val myUserProfile = communityViewModel?.myUserProfile?.collectAsStateWithLifecycle()?.value
    val myDirectoryProfile = communityViewModel?.myProfile?.collectAsStateWithLifecycle()?.value
    val communityBanner = communityViewModel?.statusBanner?.collectAsStateWithLifecycle()?.value
    val isBusy = communityViewModel?.isBusy?.collectAsStateWithLifecycle()?.value ?: false
    val selectedTier = ShamModelTier.fromKey(settings.selectedModelKey)
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val waUrl = stringResource(R.string.support_whatsapp_url)

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("profile_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ShamGlowIconBox(
                icon = Icons.Outlined.Person,
                contentDescription = null,
                boxSize = 40.dp,
                iconTint = ShamEmerald
            )
            Column {
                Text("الملف الشخصي", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("حسابك وتفضيلاتك في Sham AI", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
        }

        AccountStatusCard(
            userEmail = currentUser?.email ?: myUserProfile?.email,
            displayName = myUserProfile?.displayName?.takeIf { it.isNotBlank() } ?: currentUser?.displayName,
            photoUrl = currentUser?.photoUrl?.toString(),
            avatarBase64 = myDirectoryProfile?.avatarBase64,
            userPhone = currentUser?.phoneNumber ?: myUserProfile?.phoneNumber,
            isSignedIn = currentUser != null,
            onSyncNow = { mainViewModel.syncNow() },
            onSignOut = onAuthChanged,
            onAuthSuccess = onAuthChanged,
            onOpenAuthPortal = onOpenAuthPortal
        )

        ShamGlassCard(
            onClick = onOpenAccountInfo,
            modifier = Modifier.testTag("profile_open_account_info")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ShamGlowIconBox(
                    icon = Icons.Outlined.ManageAccounts,
                    contentDescription = "معلومات الحساب",
                    boxSize = 36.dp,
                    iconTint = ShamEmerald
                )
                Column(Modifier.weight(1f)) {
                    Text("معلومات الحساب والأمان", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    val subtitle = buildString {
                        val uname = myUserProfile?.username
                        if (!uname.isNullOrBlank()) append("@$uname • ")
                        append("الاسم، الصورة، اسم المستخدم، البريد، الهاتف والأجهزة")
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                Text("إدارة", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
            }
        }

        ShamGlassCard(
            onClick = onOpenSignInMethods,
            modifier = Modifier.testTag("profile_open_sign_in_methods")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ShamGlowIconBox(
                    icon = Icons.Outlined.Link,
                    contentDescription = "وسائل تسجيل الدخول",
                    boxSize = 36.dp,
                    iconTint = ShamBlue
                )
                Column(Modifier.weight(1f)) {
                    Text("وسائل تسجيل الدخول", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text("ربط أو فصل Google ورقم الهاتف والبريد وكلمة المرور", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
                Text("فتح", color = ShamBlue, style = MaterialTheme.typography.labelLarge)
            }
        }

        (communityBanner ?: syncMessage)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
        }

        if (currentUser != null && communityViewModel != null) {
            UnverifiedPhoneEditorCard(
                userProfile = myUserProfile,
                directoryProfile = myDirectoryProfile,
                isBusy = isBusy,
                onSavePhone = communityViewModel::saveMyPhone,
                onDeletePhone = communityViewModel::deleteMyPhone
            )
        }

        if (announcements.isNotEmpty()) {
            val latest = announcements.first()
            ShamGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShamGlowIconBox(icon = Icons.Outlined.Campaign, contentDescription = null, boxSize = 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(latest.title, style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                        Text(latest.body, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                    }
                }
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ShamEmerald)
                    Text("ملخص الاستخدام النشط", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
                Text("النموذج الحالي: ${selectedTier.displayName} — ${selectedTier.arabicDescription}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                Text("الخط العربي المفعّل: ${settings.typography.selectedFont.arabicName}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                Text("المحادثات المحفوظة على الجهاز: ${conversations.size}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Memory, contentDescription = null, tint = ShamBlue)
                    Text(
                        "المحرك المحلي: ${mainViewModel.deviceOfflineCapability.localProfileName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("وصول سريع", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenAgentsHub,
                        modifier = Modifier.weight(1f).testTag("profile_open_agents")
                    ) {
                        Icon(Icons.Outlined.Apps, contentDescription = null, tint = ShamEmerald)
                        Spacer(Modifier.width(6.dp))
                        Text("الوكلاء")
                    }
                    OutlinedButton(
                        onClick = onOpenFonts,
                        modifier = Modifier.weight(1f).testTag("profile_open_fonts")
                    ) {
                        Icon(Icons.Outlined.FontDownload, contentDescription = null, tint = ShamBlue)
                        Spacer(Modifier.width(6.dp))
                        Text("الخطوط")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenLibrary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = ShamEmerald)
                        Spacer(Modifier.width(6.dp))
                        Text("المكتبة")
                    }
                    OutlinedButton(
                        onClick = onOpenShamChat,
                        modifier = Modifier.weight(1f).testTag("profile_open_sham_chat")
                    ) {
                        Icon(Icons.Outlined.Forum, contentDescription = null, tint = ShamEmerald)
                        Spacer(Modifier.width(6.dp))
                        Text("Sham Chat")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenSupport,
                        modifier = Modifier.weight(1f).testTag("profile_open_support")
                    ) {
                        Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = ShamBlue)
                        Spacer(Modifier.width(6.dp))
                        Text("الدعم والبلاغات")
                    }
                    Button(
                        onClick = { PhoneControlHelper.openWhatsAppChat(context, waUrl) },
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("واتساب الدعم")
                    }
                }
                if (isAdmin) {
                    Button(
                        onClick = onOpenAdminPanel,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamSilverBright),
                        modifier = Modifier.fillMaxWidth().testTag("profile_open_admin_panel")
                    ) {
                        Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("فتح لوحة إدارة Sham AI")
                    }
                }
            }
        }
    }
}
