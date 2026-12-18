package com.example.ui.components.social

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.VerificationStatus
import com.example.data.remote.VerifiedPerkGroup
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.VerifiedProfileConfigDto
import com.example.data.remote.canUseVerifiedPerk
import com.example.viewmodel.SocialFeedViewModel

/**
 * Blue badge icon rendered inline next to verified names.
 */
@Composable
fun VerifiedBlueBadgeIcon(
    modifier: Modifier = Modifier,
    sizeDp: Int = 16
) {
    Icon(
        imageVector = Icons.Outlined.Verified,
        contentDescription = "حساب موثّق",
        tint = Color(0xFF1D9BF0),
        modifier = modifier.size(sizeDp.dp)
    )
}

/**
 * Strictly LIVE-CAMERA-ONLY verification request dialog (NO gallery picker!).
 * The AI check is advisory only and never grants the badge or proves legal identity.
 */
@Composable
fun VerificationRequestDialog(
    viewModel: SocialFeedViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val requests by viewModel.myVerificationRequests.collectAsStateWithLifecycle()
    val aiBusy by viewModel.aiCheckBusy.collectAsStateWithLifecycle()
    val aiResult by viewModel.aiCheckResult.collectAsStateWithLifecycle()
    val settings by viewModel.platformSettings.collectAsStateWithLifecycle()

    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var permissionDeniedMsg by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            capturedBitmap = bmp
            viewModel.inspectSelfieWithAi(bmp)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            cameraLauncher.launch(null)
        } else {
            permissionDeniedMsg = "إذن الكاميرا مطلوب لالتقاط صورة سيلفي مباشرة. لا يُسمح برفع صور من المعرض."
        }
    }

    fun launchLiveCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            cameraLauncher.launch(null)
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val latest = requests.firstOrNull()
    val hasPending = latest?.status == VerificationStatus.PENDING.key

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerifiedBlueBadgeIcon(sizeDp = 22)
                Text("توثيق الحساب بالشارة الزرقاء")
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("verification_request_dialog")
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "التوثيق متاح بطريقتين فقط: (1) التقاط صورة سيلفي مباشرة من الكاميرا الآن لمراجعة مالك المنصة، أو (2) منح مباشر من مالك المنصة. التوثيق مجاني بالكامل ولا يُباع بالمال.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!settings.verificationRequestsEnabled) {
                    Text(
                        text = "استقبال طلبات التوثيق متوقف مؤقتاً من قِبل مالك المنصة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (latest != null) {
                    val st = VerificationStatus.fromKey(latest.status)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
                            Text("آخر طلب: ${st.labelAr}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            if (latest.ownerNote.isNotBlank()) {
                                Text("ملاحظة المالك: ${latest.ownerNote}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (latest.aiSummary.isNotBlank()) {
                                Text("الفحص الأولي: ${latest.aiSummary}", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = { viewModel.deleteMyVerificationRequest(latest.id) },
                                modifier = Modifier.testTag("verification_delete_own_btn")
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حذف الطلب وصورته")
                            }
                        }
                    }
                }

                if (!hasPending && settings.verificationRequestsEnabled) {
                    Text(
                        text = "ملاحظة: يجب التقاط الصورة بالكاميرا المباشرة فقط (رفع الصور من المعرض غير متاح). تبقى الصورة سرية تماماً ولا يراها إلا أنت ومالك المنصة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { launchLiveCamera() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verification_open_camera_btn")
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (capturedBitmap == null) "فتح الكاميرا المباشرة" else "إعادة الالتقاط بالكاميرا")
                    }
                    if (!permissionDeniedMsg.isNullOrBlank()) {
                        Text(permissionDeniedMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    capturedBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "صورة السيلفي الملتقطة للتحقق",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        )
                        if (aiBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("جارٍ الفحص الأولي لجودة الصورة…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        aiResult?.let { res ->
                            Surface(
                                color = if (res.passedPreliminaryCheck) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            if (res.passedPreliminaryCheck) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text("نتيجة الفحص الأولي: ${res.qualityScore}/100", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Text(res.summaryAr, style = MaterialTheme.typography.bodySmall)
                                    res.issuesAr.forEach { issue ->
                                        Text("• $issue", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        "تنبيه: هذا فحص جودة استشاري فقط؛ الذكاء الاصطناعي لا يمنح التوثيق تلقائياً ولا يُثبت الهوية القانونية.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val bmp = capturedBitmap
            if (!hasPending && bmp != null && !aiBusy && settings.verificationRequestsEnabled) {
                Button(
                    onClick = {
                        viewModel.submitLiveCameraVerification(bmp)
                        capturedBitmap = null
                        onDismiss()
                    },
                    modifier = Modifier.testTag("verification_submit_btn")
                ) {
                    Text("إرسال الطلب للمالك")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("إغلاق") }
            }
        },
        dismissButton = {
            if (capturedBitmap != null) {
                TextButton(onClick = {
                    capturedBitmap = null
                    viewModel.clearAiCheckResult()
                }) { Text("إلغاء الصورة") }
            }
        }
    )
}

/**
 * Exclusive verified-account perks customization dialog (ZERO payment/purchase UI).
 * Revoking verification locks access without deleting saved config or user content.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerifiedPerksDialog(
    viewModel: SocialFeedViewModel,
    onDismiss: () -> Unit
) {
    val profile by viewModel.myProfile.collectAsStateWithLifecycle()
    val settings by viewModel.platformSettings.collectAsStateWithLifecycle()
    val savedConfig by viewModel.verifiedConfig.collectAsStateWithLifecycle()
    val isVerified = profile?.verified == true

    var draft by remember(savedConfig) { mutableStateOf(savedConfig) }
    var linksText by remember(savedConfig) { mutableStateOf(savedConfig.links.joinToString("\n")) }

    val frames = listOf("none" to "بدون", "emerald" to "زمردي", "gold" to "ذهبي", "blue" to "أزرق ملكي", "aurora" to "شفق متحرك")
    val backgrounds = listOf(
        "emerald_night" to "ليل زمردي",
        "damascus_gold" to "ذهب دمشقي",
        "midnight_blue" to "أزرق ليلي",
        "obsidian" to "داكن كلاسيكي",
        "aurora_motion" to "شفق متحرك ✦",
        "neon_pulse_motion" to "نبض نيون متحرك ✦"
    )
    val covers = listOf(
        "damascus_sky" to "سماء دمشق",
        "emerald_wave" to "موجة زمردية متحركة",
        "gold_horizon" to "أفق ذهبي",
        "cyber_grid_motion" to "شبكة ضوئية متحركة"
    )
    val nameColors = listOf("default" to "افتراضي", "emerald" to "زمردي", "blue" to "أزرق", "gold" to "ذهبي", "rose" to "وردي")
    val nameEffects = listOf("none" to "عادي", "glow" to "توهج", "gradient" to "تدرج متألق")
    val layouts = listOf("grid" to "شبكة 3 أعمدة", "cards" to "بطاقات")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerifiedBlueBadgeIcon(sizeDp = 22)
                Text("مزايا الحساب الموثّق")
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("verified_perks_dialog")
            ) {
                if (!isVerified) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(10.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                "هذه المزايا حصرية للحسابات الموثّقة بالشارة الزرقاء (مجانية بالكامل ولا تُباع). عند إزالة التوثيق تُقفل المزايا فقط دون حذف أي من منشوراتك أو ملفاتك.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Editable customization controls (enabled only when verified and owner-enabled)
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_AVATAR_FRAME)) {
                    Text("إطار الصورة الشخصية", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        frames.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.avatarFrame == k,
                                onClick = { draft = draft.copy(avatarFrame = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_BACKGROUND)) {
                    Text("خلفية الملف الشخصي", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        backgrounds.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.backgroundPreset == k,
                                onClick = { draft = draft.copy(backgroundPreset = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_COVER)) {
                    Text("غلاف أعلى الملف", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        covers.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.coverPreset == k,
                                onClick = { draft = draft.copy(coverPreset = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_NAME_COLOR)) {
                    Text("لون الاسم", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nameColors.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.nameColorKey == k,
                                onClick = { draft = draft.copy(nameColorKey = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_NAME_EFFECT)) {
                    Text("تأثير الاسم", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nameEffects.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.nameEffectKey == k,
                                onClick = { draft = draft.copy(nameEffectKey = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_EXTENDED_BIO)) {
                    OutlinedTextField(
                        value = draft.extendedBio,
                        onValueChange = { draft = draft.copy(extendedBio = it) },
                        label = { Text("النبذة التعريفية الموسّعة") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_MULTI_LINKS)) {
                    OutlinedTextField(
                        value = linksText,
                        onValueChange = {
                            linksText = it
                            draft = draft.copy(links = it.lines().map(String::trim).filter(String::isNotBlank))
                        },
                        label = { Text("روابط رسمية (رابط في كل سطر)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_CONTACT_BUTTON)) {
                    OutlinedTextField(
                        value = draft.contactButtonLabel,
                        onValueChange = { draft = draft.copy(contactButtonLabel = it) },
                        label = { Text("نص زر التواصل (مثل: راسلني)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.WELCOME_MESSAGE)) {
                    OutlinedTextField(
                        value = draft.welcomeMessage,
                        onValueChange = { draft = draft.copy(welcomeMessage = it) },
                        label = { Text("رسالة الترحيب للمتابعين الجدد") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.EXTRA_CUSTOM_STATUS)) {
                    OutlinedTextField(
                        value = draft.customStatus,
                        onValueChange = { draft = draft.copy(customStatus = it) },
                        label = { Text("الحالة المخصصة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.EXTRA_POSTS_PAGE_LOOK)) {
                    Text("مظهر صفحة المنشورات", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        layouts.forEach { (k, label) ->
                            FilterChip(
                                selected = draft.postsPageLayout == k,
                                onClick = { draft = draft.copy(postsPageLayout = k) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PRIVATE_COMMUNITY)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("مجتمع المتابعين الخاص", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = draft.privateCommunityEnabled,
                            onCheckedChange = { draft = draft.copy(privateCommunityEnabled = it) }
                        )
                    }
                }

                HorizontalDivider()
                Text("قائمة جميع المزايا (34 ميزة يتحكم بها المالك)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                VerifiedPerkGroup.entries.forEach { group ->
                    Text(group.labelAr, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    VerifiedPerkKey.entries.filter { it.group == group }.forEach { perk ->
                        val ownerOn = settings.isPerkEnabled(perk)
                        val active = canUseVerifiedPerk(isVerified, settings, perk)
                        val statusText = when {
                            active -> "مفعّلة"
                            !ownerOn -> "معطّلة من المالك"
                            else -> "مقفلة"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(perk.titleAr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(perk.descriptionAr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isVerified) {
                Button(
                    onClick = {
                        viewModel.saveVerifiedProfileConfig(draft)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("verified_perks_save_btn")
                ) {
                    Text("حفظ التخصيص")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("إغلاق") }
            }
        },
        dismissButton = {
            if (isVerified) {
                TextButton(onClick = onDismiss) { Text("إلغاء") }
            }
        }
    )
}
