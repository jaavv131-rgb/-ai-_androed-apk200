package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ToolsWorkspaceViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SocialHubScreen(
    viewModel: ToolsWorkspaceViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val connections by viewModel.socialConnections.collectAsStateWithLifecycle()
    val socialPosts by viewModel.socialPosts.collectAsStateWithLifecycle()
    val pendingConfirm by viewModel.pendingSocialConfirmation.collectAsStateWithLifecycle()
    val socialBanner by viewModel.socialStatusBanner.collectAsStateWithLifecycle()
    val isSocialBusy by viewModel.isSocialBusy.collectAsStateWithLifecycle()
    val specs = remember { viewModel.getSocialPlatformSpecs() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Composer, 1 = Accounts, 2 = History/Schedule
    var composerPlatformId by remember { mutableStateOf("instagram") }
    var composerText by remember { mutableStateOf("") }
    var composerMediaUri by remember { mutableStateOf<Uri?>(null) }
    var scheduleMinutes by remember { mutableStateOf("60") }

    var telegramDialogOpen by remember { mutableStateOf(false) }
    var telegramToken by remember { mutableStateOf("") }
    var telegramChannel by remember { mutableStateOf("") }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        composerMediaUri = uri
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("social_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text("Sham Social Manager", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("إدارة موحدة لـ 9 منصات تواصل + البريد بموافقة صريحة", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
        }

        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShamGlowIconBox(
                    icon = Icons.Outlined.VerifiedUser,
                    contentDescription = "حماية الخصوصية",
                    boxSize = 40.dp
                )
                Text(
                    "لا يطلب التطبيق كلمات مرور حساباتك أبداً. الربط يتم عبر OAuth الرسمي أو Bot Token مشفر، ولا يُنشر أو يُحذف أي محتوى دون تأكيدك الصريح.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        socialBanner?.let { banner ->
            ShamGlassCard {
                Text(banner, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("إنشاء منشور") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الحسابات (${connections.count { it.connected }})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("السجل والجدولة (${socialPosts.size})") })
        }

        when (selectedTab) {
            0 -> {
                val activeSpec = specs.firstOrNull { it.id == composerPlatformId } ?: specs.first()
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("اختر المنصة المستهدفة:", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(specs, key = { it.id }) { spec ->
                                FilterChip(
                                    selected = composerPlatformId == spec.id,
                                    onClick = { composerPlatformId = spec.id },
                                    label = { Text(spec.displayName) }
                                )
                            }
                        }

                        Text(activeSpec.capabilitySummary, style = MaterialTheme.typography.bodySmall, color = ShamBlue)

                        OutlinedTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            label = { Text("محتوى المنشور أو الرسالة أو موضوع البحث بالذكاء الاصطناعي") },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth().testTag("social_composer_input")
                        )

                        composerMediaUri?.let { uri ->
                            AsyncImage(
                                model = uri,
                                contentDescription = "معاينة الوسائط",
                                modifier = Modifier.fillMaxWidth().height(160.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إرفاق صورة")
                            }
                            if (composerMediaUri != null) {
                                OutlinedButton(onClick = { composerMediaUri = null }) { Text("إزالة الصورة") }
                            }
                        }

                        Text("مساعد Sham AI للمحتوى:", style = MaterialTheme.typography.labelLarge, color = ShamEmerald)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                AssistChip(
                                    onClick = {
                                        viewModel.generateSocialAiText("draft", activeSpec.displayName, composerText.ifBlank { "منتج أو فكرة جديدة" }) {
                                            composerText = it
                                        }
                                    },
                                    enabled = !isSocialBusy,
                                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("توليد منشور") }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = {
                                        viewModel.generateSocialAiText("caption", activeSpec.displayName, composerText) { composerText = it }
                                    },
                                    enabled = !isSocialBusy && composerText.isNotBlank(),
                                    label = { Text("تحسين الصياغة") }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = {
                                        viewModel.generateSocialAiText("hashtags", activeSpec.displayName, composerText.ifBlank { "تسويق" }) { tags ->
                                            composerText = "$composerText\n\n$tags".trim()
                                        }
                                    },
                                    enabled = !isSocialBusy,
                                    label = { Text("اقتراح وسوم") }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = {
                                        viewModel.generateSocialAiText("summarize", activeSpec.displayName, composerText) { composerText = it }
                                    },
                                    enabled = !isSocialBusy && composerText.isNotBlank(),
                                    label = { Text("تلخيص واقتراح رد") }
                                )
                            }
                        }

                        if (isSocialBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = ShamEmerald)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = scheduleMinutes,
                                onValueChange = { scheduleMinutes = it.filter(Char::isDigit) },
                                label = { Text("جدولة بعد (دقيقة)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    val mins = scheduleMinutes.toLongOrNull() ?: 30L
                                    viewModel.requestSocialConfirmation(
                                        actionType = "schedule",
                                        platformId = activeSpec.id,
                                        platformName = activeSpec.displayName,
                                        caption = composerText,
                                        mediaUri = composerMediaUri?.toString().orEmpty(),
                                        scheduledAtMillis = System.currentTimeMillis() + mins * 60_000L
                                    )
                                },
                                enabled = composerText.isNotBlank()
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("جدولة")
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.requestSocialConfirmation(
                                    actionType = "publish",
                                    platformId = activeSpec.id,
                                    platformName = activeSpec.displayName,
                                    caption = composerText,
                                    mediaUri = composerMediaUri?.toString().orEmpty()
                                )
                            },
                            enabled = composerText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth().testTag("social_confirm_publish_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تأكيد ونشر / إرسال عبر ${activeSpec.displayName}")
                        }
                    }
                }
            }

            1 -> {
                connections.forEach { platform ->
                    val spec = specs.firstOrNull { it.id == platform.platformId }
                    var accountBuffer by remember(platform.platformId, platform.connectedAccount) {
                        mutableStateOf(platform.connectedAccount)
                    }
                    ShamGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                ShamUnifiedIcon(Icons.Outlined.Hub, platform.platformName, iconSize = 20.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(platform.platformName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                    Text(
                                        spec?.authMethodLabel ?: "OAuth / Share",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (platform.connected) ShamEmerald else ShamBlue
                                    )
                                }
                                Switch(
                                    checked = platform.connected,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            viewModel.updateSocialDraft(platform.platformId, accountBuffer, true, platform.draftText)
                                        } else {
                                            viewModel.disconnectSocialPlatform(platform.platformId)
                                        }
                                    }
                                )
                            }
                            if (spec != null) {
                                Text(spec.capabilitySummary, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                            }
                            OutlinedTextField(
                                value = accountBuffer,
                                onValueChange = { accountBuffer = it },
                                label = { Text("اسم الصفحة / القناة / البريد (بدون كلمة مرور)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.updateSocialDraft(platform.platformId, accountBuffer, platform.connected, platform.draftText)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("حفظ المعرّف") }

                                if (platform.platformId == "telegram") {
                                    Button(
                                        onClick = { telegramDialogOpen = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ربط Bot Token")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.launchOfficialSocialOAuth(context, platform.platformId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            if (platform.connected) Icons.Outlined.LinkOff else Icons.Outlined.Link,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("ربط OAuth")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (socialPosts.isEmpty()) {
                    ShamGlassCard {
                        Text("لا توجد منشورات أو مهام مجدولة حتى الآن.", style = MaterialTheme.typography.bodyMedium, color = ShamSilverMuted)
                    }
                } else {
                    socialPosts.forEach { post ->
                        ShamGlassCard {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(post.platformName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                                    Text(socialStatusArabic(post.status), style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                                    IconButton(onClick = {
                                        viewModel.requestSocialConfirmation(
                                            actionType = "delete",
                                            platformId = post.platformId,
                                            platformName = post.platformName,
                                            caption = post.caption,
                                            postIdToDelete = post.id
                                        )
                                    }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "حذف السجل", tint = ShamWarning)
                                    }
                                }
                                Text(post.caption, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                                val timeText = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(post.updatedAt))
                                Text(timeText, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (telegramDialogOpen) {
        AlertDialog(
            onDismissRequest = { telegramDialogOpen = false },
            title = { Text("ربط Telegram Bot الرسمي") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("أدخل رمز Bot Token من @BotFather ومعرف القناة أو المحادثة (يُحفظ مشفراً في Android Keystore).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = telegramToken,
                        onValueChange = { telegramToken = it },
                        label = { Text("Bot Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = telegramChannel,
                        onValueChange = { telegramChannel = it },
                        label = { Text("معرف القناة مثل @mychannel") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    telegramDialogOpen = false
                    viewModel.connectTelegramBot(telegramToken, telegramChannel)
                }) { Text("تحقق وربط") }
            },
            dismissButton = {
                TextButton(onClick = { telegramDialogOpen = false }) { Text("إلغاء") }
            }
        )
    }

    pendingConfirm?.let { pending ->
        val actionTitle = when (pending.actionType) {
            "delete" -> "تأكيد حذف السجل من ${pending.platformName}"
            "schedule" -> "تأكيد جدولة المنشور على ${pending.platformName}"
            else -> "تأكيد النشر / الإرسال على ${pending.platformName}"
        }
        AlertDialog(
            onDismissRequest = viewModel::cancelPendingSocialAction,
            title = { Text(actionTitle) },
            text = { Text(pending.caption) },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmPendingSocialAction(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.testTag("social_modal_confirm_btn")
                ) { Text("موافق وتنفيذ") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelPendingSocialAction) { Text("إلغاء") }
            }
        )
    }
}

private fun socialStatusArabic(status: String): String = when (status) {
    "published" -> "منشور بنجاح"
    "scheduled" -> "مجدول"
    "external_share" -> "تم الفتح عبر التطبيق الرسمي"
    "failed" -> "تعذر النشر"
    else -> "مسودة"
}
