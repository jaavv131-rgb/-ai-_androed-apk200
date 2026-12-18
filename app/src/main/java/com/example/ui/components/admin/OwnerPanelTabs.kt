package com.example.ui.components.admin

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.AdminAuditLogDto
import com.example.data.remote.AdminRoleRecordDto
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.RegularFeatureKey
import com.example.data.remote.SocialFeatureKey
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialReelDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.SyncedProjectIndexDto
import com.example.data.remote.UserProfileDto
import com.example.data.remote.VerificationRequestDto
import com.example.data.remote.VerificationStatus
import com.example.data.remote.VerifiedPerkGroup
import com.example.data.remote.VerifiedPerkKey
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.social.VerifiedBlueBadgeIcon
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.AdminPanelViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.ownerUsersItems(
    users: List<UserProfileDto>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    inspectedProjects: List<SyncedProjectIndexDto>,
    viewModel: AdminPanelViewModel,
    onRequestAction: (title: String, confirmLabel: String, onConfirm: (String) -> Unit) -> Unit
) {
    item(key = "owner_users_search") {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("ابحث بالاسم أو البريد أو @username أو UID…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_users_search_input")
        )
    }
    val q = searchQuery.trim().lowercase()
    val filtered = if (q.isBlank()) users else users.filter { u ->
        u.displayName.lowercase().contains(q) ||
            u.email.orEmpty().lowercase().contains(q) ||
            u.username.orEmpty().lowercase().contains(q) ||
            u.id.lowercase().contains(q)
    }
    items(filtered, key = { "ou_${it.id}" }) { u ->
        val uid = u.userId.ifBlank { u.id }
        val name = u.displayName.ifBlank { u.email ?: uid }
        ShamGlassCard(modifier = Modifier.testTag("owner_user_card_$uid")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright, fontWeight = FontWeight.Bold)
                    if (u.verified) VerifiedBlueBadgeIcon(sizeDp = 16)
                    if (u.platformOwner) {
                        Text("مالك المنصة", style = MaterialTheme.typography.labelSmall, color = ShamEmerald, fontWeight = FontWeight.Bold)
                    }
                    if (u.accountDisabled) {
                        Text("معطّل", style = MaterialTheme.typography.labelSmall, color = ShamError)
                    }
                }
                Text(
                    buildString {
                        if (!u.username.isNullOrBlank()) append("@${u.username} • ")
                        if (!u.email.isNullOrBlank()) append("${u.email} • ")
                        append("UID: ${uid.take(12)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ShamSilverMuted
                )
                if (!u.platformOwner) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!u.verified) {
                            OutlinedButton(
                                onClick = {
                                    onRequestAction("منح الشارة الزرقاء مباشرة لـ $name", "منح التوثيق") { reason ->
                                        viewModel.grantDirectBlueBadge(uid, name, reason)
                                    }
                                },
                                modifier = Modifier.testTag("owner_grant_badge_$uid")
                            ) {
                                Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("توثيق مباشر")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onRequestAction("إزالة الشارة الزرقاء عن $name", "إزالة التوثيق") { reason ->
                                        viewModel.revokeBlueBadge(uid, name, reason)
                                    }
                                },
                                modifier = Modifier.testTag("owner_revoke_badge_$uid")
                            ) {
                                Text("إزالة التوثيق", color = ShamWarning)
                            }
                        }
                        OutlinedButton(onClick = {
                            val nextDisabled = !u.accountDisabled
                            onRequestAction(
                                if (nextDisabled) "تعطيل حساب $name" else "إعادة تفعيل حساب $name",
                                if (nextDisabled) "تعطيل" else "تفعيل"
                            ) { reason -> viewModel.setAccountDisabled(uid, nextDisabled, reason) }
                        }) {
                            Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (u.accountDisabled) "تفعيل" else "تعطيل")
                        }
                        OutlinedButton(onClick = {
                            onRequestAction("إنهاء جميع جلسات $name", "إنهاء الجلسات") { reason ->
                                viewModel.terminateUserSessions(uid, reason)
                            }
                        }) {
                            Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إنهاء الجلسات")
                        }
                        OutlinedButton(onClick = {
                            onRequestAction("استعراض مشاريع $name (يُسجَّل في سجل التدقيق)", "عرض") { reason ->
                                viewModel.inspectUserProjects(uid, reason)
                            }
                        }) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("المشاريع")
                        }
                        OutlinedButton(onClick = {
                            onRequestAction("تعيين $name كمشرف", "ترقية لمشرف") { reason ->
                                viewModel.grantModerator(uid, name, u.email.orEmpty(), reason)
                            }
                        }) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("جعله مشرفاً")
                        }
                    }
                }
            }
        }
    }
    if (inspectedProjects.isNotEmpty()) {
        item(key = "inspected_projects_hdr") {
            Spacer(Modifier.height(6.dp))
            Text("المشاريع المتزامنة المستعرضة (${inspectedProjects.size})", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
        }
        items(inspectedProjects, key = { "ip_${it.id}" }) { p ->
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${p.title} (${p.projectType} • ${p.visibility})", fontWeight = FontWeight.Bold, color = ShamSilverBright)
                    Text("المالك: ${p.ownerName.ifBlank { p.ownerUid }}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    if (p.summary.isNotBlank()) Text(p.summary, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                }
            }
        }
    }
}

fun LazyListScope.ownerVerificationQueueItems(
    requests: List<VerificationRequestDto>,
    viewModel: AdminPanelViewModel
) {
    if (requests.isEmpty()) {
        item(key = "ver_empty") {
            ShamGlassCard {
                Text("لا توجد طلبات توثيق حالياً.", style = MaterialTheme.typography.bodyMedium, color = ShamSilverMuted)
            }
        }
        return
    }
    items(requests, key = { "vr_${it.id}" }) { req ->
        VerificationReviewCard(req = req, viewModel = viewModel)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerificationReviewCard(
    req: VerificationRequestDto,
    viewModel: AdminPanelViewModel
) {
    var note by remember(req.id) { mutableStateOf(req.ownerNote) }
    var deletePhotoAfter by remember(req.id) { mutableStateOf(true) }
    val status = VerificationStatus.fromKey(req.status)
    val bmp = remember(req.selfieBase64) {
        if (req.selfieBase64.isBlank()) null
        else runCatching {
            val bytes = Base64.decode(req.selfieBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
    ShamGlassCard(modifier = Modifier.testTag("owner_ver_req_${req.id}")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(req.displayName.ifBlank { req.userId }, fontWeight = FontWeight.Bold, color = ShamSilverBright)
                    Text(
                        "${if (req.username.isNotBlank()) "@${req.username} • " else ""}${req.userEmail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ShamSilverMuted
                    )
                    Text(
                        "UID: ${req.userId} • الحالة: ${req.accountStatus} • المصدر: ${req.captureSource}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ShamSilverMuted
                    )
                    if (req.accountCreatedAtMs > 0L) {
                        val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
                        Text("إنشاء الحساب: ${fmt.format(Date(req.accountCreatedAtMs))}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    }
                    if (req.activitySummary.isNotBlank()) {
                        Text(req.activitySummary, style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                    }
                }
                Text(status.labelAr, style = MaterialTheme.typography.labelMedium, color = ShamEmerald, fontWeight = FontWeight.Bold)
            }
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "صورة التحقق المباشرة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text("تم حذف صورة السيلفي.", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
            }
            Text(
                "الفحص الاستشاري بالذكاء الاصطناعي: ${req.aiScore}/100 (${if (req.aiPassed) "اجتاز الجودة الأولية" else "يحتاج مراجعة دقيقة"})",
                style = MaterialTheme.typography.labelMedium,
                color = if (req.aiPassed) ShamEmerald else ShamWarning
            )
            if (req.aiSummary.isNotBlank()) {
                Text(req.aiSummary, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
            }
            Text(
                "تنبيه: فحص الذكاء الاصطناعي لا يُثبت الهوية القانونية ولا يمنح التوثيق تلقائياً.",
                style = MaterialTheme.typography.labelSmall,
                color = ShamSilverMuted
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("ملاحظة للمستخدم (اختياري)") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = deletePhotoAfter, onCheckedChange = { deletePhotoAfter = it })
                Text("حذف الصورة من السجل بعد حفظ القرار", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { viewModel.reviewVerification(req, VerificationStatus.APPROVED, note, deletePhotoAfter) },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                ) { Text("موافقة وتوثيق") }
                OutlinedButton(
                    onClick = { viewModel.reviewVerification(req, VerificationStatus.RESUBMIT_REQUESTED, note, deletePhotoAfter) }
                ) { Text("طلب صورة جديدة") }
                OutlinedButton(
                    onClick = { viewModel.reviewVerification(req, VerificationStatus.REJECTED, note, deletePhotoAfter) }
                ) { Text("رفض", color = ShamWarning) }
                TextButton(
                    onClick = { viewModel.deleteVerificationRequest(req.id, req.userId, note.ifBlank { "حذف يدوي" }) }
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = ShamError)
                    Spacer(Modifier.width(4.dp))
                    Text("حذف الصورة والطلب", color = ShamError)
                }
            }
        }
    }
}

fun LazyListScope.ownerModeratorsItems(
    moderators: List<AdminRoleRecordDto>,
    viewModel: AdminPanelViewModel,
    onRequestAction: (title: String, confirmLabel: String, onConfirm: (String) -> Unit) -> Unit
) {
    if (moderators.isEmpty()) {
        item(key = "mod_empty") {
            ShamGlassCard {
                Text("لا يوجد مشرفون معيّنون حالياً. يمكنك تعيين مشرف من تبويب «المستخدمون».", color = ShamSilverMuted)
            }
        }
        return
    }
    items(moderators, key = { "mod_${it.uid}" }) { m ->
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.displayName.ifBlank { m.uid }, fontWeight = FontWeight.Bold, color = ShamSilverBright)
                    Text("${m.email} • الدور: ${m.role}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                TextButton(onClick = {
                    onRequestAction("سحب صلاحية الإشراف من ${m.displayName.ifBlank { m.uid }}", "سحب الإشراف") { reason ->
                        viewModel.revokeModerator(m.uid, reason)
                    }
                }) { Text("سحب الإشراف", color = ShamError) }
            }
        }
    }
}

fun LazyListScope.ownerPerksSettingsItems(
    settings: PlatformSettingsDto,
    viewModel: AdminPanelViewModel
) {
    item(key = "perks_intro") {
        ShamGlassCard {
            Text(
                "تحكّم مالك المنصة الكامل في ميزات المنصة (${SocialFeatureKey.entries.size} اجتماعية • ${RegularFeatureKey.entries.size} للحسابات العادية • ${VerifiedPerkKey.entries.size} ميزة توثيق). مزايا التوثيق مجانية بالكامل ولا تُباع؛ تعطيل أي خيار يوقفه فوراً.",
                style = MaterialTheme.typography.bodySmall,
                color = ShamSilverBright
            )
        }
    }
    item(key = "global_controls_hdr") {
        Text("إعدادات المنصة العامة", style = MaterialTheme.typography.titleSmall, color = ShamBlue, fontWeight = FontWeight.Bold)
    }
    item(key = "global_maintenance") {
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("وضع الصيانة", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                    Text("إشعار المستخدمين بوجود صيانة مؤقتة للميزات السحابية.", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                Switch(
                    checked = settings.maintenanceMode,
                    onCheckedChange = { viewModel.toggleMaintenanceMode(it) },
                    modifier = Modifier.testTag("owner_maintenance_switch")
                )
            }
        }
    }
    item(key = "global_ver_requests") {
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("استقبال طلبات التوثيق بالكاميرا", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                    Text("السماح للمستخدمين بإرسال طلبات توثيق جديدة.", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                Switch(
                    checked = settings.verificationRequestsEnabled,
                    onCheckedChange = { viewModel.toggleVerificationRequests(it) },
                    modifier = Modifier.testTag("owner_ver_requests_switch")
                )
            }
        }
    }
    item(key = "social_flags_hdr") {
        Spacer(Modifier.height(4.dp))
        Text("ميزات الشبكة الاجتماعية (${SocialFeatureKey.entries.size})", style = MaterialTheme.typography.titleSmall, color = ShamEmerald, fontWeight = FontWeight.Bold)
    }
    items(SocialFeatureKey.entries, key = { "sf_${it.key}" }) { feat ->
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(feat.titleAr, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                    Text(feat.descriptionAr, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                Switch(
                    checked = settings.isSocialEnabled(feat),
                    onCheckedChange = { viewModel.toggleSocialFeature(feat.key, it) },
                    modifier = Modifier.testTag("owner_social_switch_${feat.key}")
                )
            }
        }
    }
    item(key = "regular_flags_hdr") {
        Spacer(Modifier.height(4.dp))
        Text("ميزات الحسابات العادية (${RegularFeatureKey.entries.size})", style = MaterialTheme.typography.titleSmall, color = ShamEmerald, fontWeight = FontWeight.Bold)
    }
    items(RegularFeatureKey.entries, key = { "rf_${it.key}" }) { feat ->
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(feat.titleAr, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                    Text(feat.descriptionAr, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                Switch(
                    checked = settings.isRegularEnabled(feat),
                    onCheckedChange = { viewModel.toggleRegularFeature(feat.key, it) },
                    modifier = Modifier.testTag("owner_regular_switch_${feat.key}")
                )
            }
        }
    }
    VerifiedPerkGroup.entries.forEach { group ->
        item(key = "pg_${group.name}") {
            Text(group.labelAr, style = MaterialTheme.typography.titleSmall, color = ShamEmerald, fontWeight = FontWeight.Bold)
        }
        val groupPerks = VerifiedPerkKey.entries.filter { it.group == group }
        items(groupPerks, key = { "pk_${it.key}" }) { perk ->
            ShamGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(perk.titleAr, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                        Text(perk.descriptionAr, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                    }
                    Switch(
                        checked = settings.isPerkEnabled(perk),
                        onCheckedChange = { viewModel.toggleVerifiedPerk(perk.key, it) },
                        modifier = Modifier.testTag("owner_perk_switch_${perk.key}")
                    )
                }
            }
        }
    }
}

fun LazyListScope.ownerAuditLogsItems(logs: List<AdminAuditLogDto>) {
    if (logs.isEmpty()) {
        item(key = "audit_empty") {
            ShamGlassCard {
                Text("لا توجد سجلات تدقيق بعد.", color = ShamSilverMuted)
            }
        }
        return
    }
    items(logs, key = { "al_${it.id}" }) { log ->
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${log.action} • ${log.result}", fontWeight = FontWeight.Bold, color = ShamEmerald)
                Text("المنفّذ: ${log.actorEmail.ifBlank { log.actorUid }} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = ShamSilverBright)
                if (log.targetId.isNotBlank()) {
                    Text("الهدف: ${log.targetType} / ${log.targetId}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                }
                if (log.reason.isNotBlank()) {
                    Text("السبب: ${log.reason}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                }
            }
        }
    }
}

fun LazyListScope.socialPostsModerationItems(
    posts: List<SocialPostDto>,
    onDelete: (SocialPostDto) -> Unit
) {
    if (posts.isEmpty()) return
    item(key = "mod_posts_hdr") {
        Spacer(Modifier.height(6.dp))
        HorizontalDivider()
        Spacer(Modifier.height(6.dp))
        Text("إشراف منشورات الشبكة الاجتماعية (${posts.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
    }
    items(posts.take(30), key = { "mp_${it.id}" }) { post ->
        ShamGlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(post.authorName.ifBlank { post.authorId }, fontWeight = FontWeight.Bold, color = ShamSilverBright)
                    Text(post.text.ifBlank { "(وسائط فقط)" }, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 3)
                }
                IconButton(onClick = { onDelete(post) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف المنشور", tint = ShamWarning)
                }
            }
        }
    }
}

fun LazyListScope.storiesAndReelsModerationItems(
    stories: List<SocialStoryDto>,
    reels: List<SocialReelDto>,
    onDeleteStory: (SocialStoryDto) -> Unit,
    onDeleteReel: (SocialReelDto) -> Unit
) {
    if (stories.isNotEmpty()) {
        item(key = "mod_stories_hdr") {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            Text("إشراف القصص (24 ساعة) (${stories.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
        }
        items(stories.take(30), key = { "mst_${it.id}" }) { story ->
            ShamGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(story.authorName.ifBlank { story.authorId }, fontWeight = FontWeight.Bold, color = ShamSilverBright)
                        Text(story.caption.ifBlank { "(قصة بصورة)" }, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2)
                    }
                    IconButton(onClick = { onDeleteStory(story) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف القصة", tint = ShamWarning)
                    }
                }
            }
        }
    }
    if (reels.isNotEmpty()) {
        item(key = "mod_reels_hdr") {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            Text("إشراف الريلز (${reels.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
        }
        items(reels.take(30), key = { "mrl_${it.id}" }) { reel ->
            ShamGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reel.authorName.ifBlank { reel.authorId }, fontWeight = FontWeight.Bold, color = ShamSilverBright)
                        Text(reel.caption.ifBlank { "(ريل بدون وصف)" }, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2)
                    }
                    IconButton(onClick = { onDeleteReel(reel) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الريل", tint = ShamWarning)
                    }
                }
            }
        }
    }
}
