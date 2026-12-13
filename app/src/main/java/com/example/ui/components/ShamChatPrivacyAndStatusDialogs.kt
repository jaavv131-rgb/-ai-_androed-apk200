package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamStatusDto
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamWarning

fun decodeBase64Bitmap(b64: String): android.graphics.Bitmap? = runCatching {
    val bytes = Base64.decode(b64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

@Composable
fun ShamStatusesSection(
    uid: String,
    myStatuses: List<ShamStatusDto>,
    sharedStatuses: List<ShamStatusDto>,
    isBusy: Boolean,
    onOpenTextStatusComposer: () -> Unit,
    onOpenMediaComposer: (Uri, Boolean) -> Unit,
    onViewStatus: (ShamStatusDto) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onReportStatus: (ShamStatusDto) -> Unit
) {
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onOpenMediaComposer(uri, false)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onOpenMediaComposer(uri, true)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("sham_statuses_section")
    ) {
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("حالتي (تختفي تلقائياً بعد 24 ساعة)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenTextStatusComposer,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("compose_text_status_btn")
                    ) { Text("حالة نصية") }
                    Button(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.weight(1f).testTag("compose_image_status_btn")
                    ) { Text("صورة") }
                    OutlinedButton(
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("compose_video_status_btn")
                    ) { Text("فيديو") }
                }

                myStatuses.forEach { st ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onViewStatus(st) }
                            .padding(vertical = 4.dp)
                    ) {
                        ShamUnifiedIcon(Icons.Outlined.Visibility, "مشاهدات", iconSize = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.caption.ifBlank { "حالة وسائط" }, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, maxLines = 1)
                            val viewerSummary = if (st.viewerNames.isNotEmpty()) {
                                "المشاهدون (${st.viewerIds.size}): ${st.viewerNames.values.take(3).joinToString("، ")}"
                            } else {
                                "المشاهدات: ${st.viewerIds.size}"
                            }
                            Text(viewerSummary, style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                        }
                        IconButton(onClick = { onDeleteStatus(st.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "حذف الحالة", tint = ShamWarning)
                        }
                    }
                }
            }
        }

        Text("حالات جهات الاتصال (خاصة دون تغذية عامة)", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
        if (sharedStatuses.isEmpty()) {
            ShamGlassCard {
                Text("لا توجد حالات نشطة خلال آخر 24 ساعة من جهات اتصالك.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
            }
        } else {
            sharedStatuses.forEach { st ->
                ShamGlassCard(onClick = { onViewStatus(st) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShamGlowIconBox(
                            icon = if (st.statusType == "text") Icons.Outlined.Edit else Icons.Outlined.Image,
                            contentDescription = st.ownerName,
                            boxSize = 40.dp
                        )
                        Column(Modifier.weight(1f)) {
                            Text(st.ownerName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text(st.caption.ifBlank { "حالة وسائط (اضغط للعرض)" }, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 1)
                        }
                        if (uid in st.viewerIds) {
                            Text("شوهدت", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                        } else {
                            Text("جديدة", style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                        }
                        IconButton(onClick = { onReportStatus(st) }) {
                            Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ", tint = ShamWarning, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShamStatusComposerDialog(
    initialIsMedia: Boolean,
    isVideo: Boolean,
    contactPairs: List<Pair<String, String>>,
    onPublish: (caption: String, audienceMode: String, customUids: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ShamSurfaceDark,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            ShamStatusComposerForm(
                initialIsMedia = initialIsMedia,
                isVideo = isVideo,
                contactPairs = contactPairs,
                onPublish = onPublish,
                onDismiss = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShamStatusComposerForm(
    initialIsMedia: Boolean,
    isVideo: Boolean,
    contactPairs: List<Pair<String, String>>,
    onPublish: (caption: String, audienceMode: String, customUids: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var caption by remember { mutableStateOf(if (initialIsMedia) if (isVideo) "مقطع فيديو 24 ساعة" else "صورة جديدة" else "") }
    var audienceMode by remember { mutableStateOf("contacts") }
    val selectedUids = remember { mutableStateListOf<String>() }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(20.dp)
    ) {
        Text(
            text = if (initialIsMedia) "نشر حالة وسائط (24 ساعة)" else "نشر حالة نصية (24 ساعة)",
            style = MaterialTheme.typography.titleLarge,
            color = ShamSilverBright
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())
        ) {
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text(if (initialIsMedia) "وصف الحالة (اختياري)" else "نص الحالة") },
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .testTag("status_caption_input")
            )
            Text("من يمكنه مشاهدة الحالة:", style = MaterialTheme.typography.labelLarge, color = ShamSilverBright)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "all" to "الجميع",
                    "contacts" to "جهات الاتصال",
                    "only_with" to "فقط مع...",
                    "except" to "إخفاء عن أشخاص محددين"
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = audienceMode == mode,
                        onClick = { audienceMode = mode },
                        label = { Text(label) },
                        modifier = Modifier.testTag("status_audience_$mode")
                    )
                }
            }

            if (audienceMode == "only_with" || audienceMode == "except") {
                Text(
                    if (audienceMode == "except") "اختر الأشخاص المستبعدين من مشاهدة هذه الحالة:" else "اختر الأشخاص المسموح لهم فقط:",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamEmerald
                )
                if (contactPairs.isEmpty()) {
                    Text("لا توجد جهات اتصال متاحة للاختيار بعد.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                } else {
                    contactPairs.forEach { (cUid, cName) ->
                        val checked = cUid in selectedUids
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedUids.remove(cUid) else selectedUids.add(cUid)
                                }
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) {
                                        if (cUid !in selectedUids) selectedUids.add(cUid)
                                    } else {
                                        selectedUids.remove(cUid)
                                    }
                                }
                            )
                            Text(cName, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                        }
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onPublish(caption, audienceMode, selectedUids.toList()) },
                enabled = initialIsMedia || caption.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("publish_status_confirm_btn")
            ) { Text("نشر") }
        }
    }
}

@Composable
fun ShamStatusViewerDialog(
    status: ShamStatusDto,
    isMine: Boolean,
    onSendPrivateReply: (String) -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit
) {
    var replyText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(status.ownerName, modifier = Modifier.weight(1f))
                if (!isMine) {
                    IconButton(onClick = onReport) {
                        Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ", tint = ShamWarning)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (!status.mediaData.isNullOrBlank()) {
                    val bmp = remember(status.mediaData) { decodeBase64Bitmap(status.mediaData) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = status.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
                if (status.caption.isNotBlank()) {
                    Text(status.caption, style = MaterialTheme.typography.bodyLarge, color = ShamSilverBright)
                }
                if (isMine) {
                    Text("المشاهدات: ${status.viewerIds.size}", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                    if (status.viewerNames.isNotEmpty()) {
                        status.viewerNames.values.forEach { vName ->
                            Text("• $vName", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                        }
                    } else if (status.viewerIds.isNotEmpty()) {
                        Text("${status.viewerIds.size} مشاهدون", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                } else {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("رد خاص على الحالة...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (isMine) {
                TextButton(onClick = onDelete) { Text("حذف الحالة", color = ShamWarning) }
            } else {
                Button(
                    onClick = { onSendPrivateReply(replyText) },
                    enabled = replyText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                ) { Text("إرسال رد خاص") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
fun ShamPrivacyAndBlocksDialog(
    profile: ChatDirectoryProfileDto?,
    hideNotificationPreview: Boolean,
    blocks: List<Pair<String, String>>,
    onSaveProfileInfo: (displayName: String, bio: String) -> Unit,
    onSavePrivacy: (
        lastSeen: String,
        photo: String,
        status: String,
        whoCanMessage: String,
        whoCanAddToGroups: String,
        whoCanFindMe: String,
        searchableByName: Boolean,
        searchableByPhone: Boolean,
        searchableByEmail: Boolean,
        hideNotificationPreview: Boolean
    ) -> Unit,
    onPickAvatar: (Uri) -> Unit,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember(profile) { mutableStateOf(profile?.displayName.orEmpty()) }
    var bio by remember(profile) { mutableStateOf(profile?.bio.orEmpty()) }
    var lastSeen by remember(profile) { mutableStateOf(profile?.lastSeenVisibility ?: "all") }
    var photo by remember(profile) { mutableStateOf(profile?.photoVisibility ?: "all") }
    var status by remember(profile) { mutableStateOf(profile?.statusVisibility ?: "all") }
    var whoMsg by remember(profile) { mutableStateOf(profile?.whoCanMessage ?: "all") }
    var whoGroup by remember(profile) { mutableStateOf(profile?.whoCanAddToGroups ?: "all") }
    var whoCanFindMe by remember(profile) { mutableStateOf(profile?.whoCanFindMe ?: "all") }
    var searchableByName by remember(profile) { mutableStateOf(profile?.searchableByName ?: true) }
    var searchableByPhone by remember(profile) { mutableStateOf(profile?.searchableByPhone ?: false) }
    var searchableByEmail by remember(profile) { mutableStateOf(profile?.searchableByEmail ?: true) }
    var hidePreview by remember(hideNotificationPreview) { mutableStateOf(hideNotificationPreview) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickAvatar(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الخصوصية والبحث والإشعارات") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("الاسم الكامل في Sham Chat") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("النبذة التعريفية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تغيير الصورة الشخصية")
                }

                HorizontalDivider()
                PrivacySelectorRow("من يجدني في البحث", whoCanFindMe) { whoCanFindMe = it }
                PrivacyToggleRow("إظهار اسمي في البحث", searchableByName) { searchableByName = it }
                PrivacyToggleRow("السماح بالعثور عليّ بالبريد", searchableByEmail) { searchableByEmail = it }
                PrivacyToggleRow("السماح بالعثور عليّ برقم الهاتف", searchableByPhone) { searchableByPhone = it }

                HorizontalDivider()
                PrivacySelectorRow("آخر ظهور", lastSeen) { lastSeen = it }
                PrivacySelectorRow("الصورة الشخصية", photo) { photo = it }
                PrivacySelectorRow("الحالات", status) { status = it }
                PrivacySelectorRow("من يراسلني", whoMsg) { whoMsg = it }
                PrivacySelectorRow("الإضافة للمجموعات", whoGroup) { whoGroup = it }
                PrivacyToggleRow("إخفاء نص المرسل والرسالة في الإشعارات", hidePreview) { hidePreview = it }

                HorizontalDivider()
                Text("الحسابات المحظورة (${blocks.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                if (blocks.isEmpty()) {
                    Text("لا توجد حسابات محظورة حالياً.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                } else {
                    blocks.forEach { (bUid, bName) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(bName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { onUnblock(bUid) }) { Text("إلغاء الحظر") }
                        }
                    }
                }

                HorizontalDivider()
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(16.dp))
                    Text(
                        "ملاحظة تقنية: الإشعارات الفورية تعتمد على اتصال الجهاز بالإنترنت وخدمة FCM؛ عند إيقاف الهاتف تُحفظ الرسائل في Firestore وتصل فور إعادة الاتصال. تشغيل إرسال إشعارات الدفع التلقائي من الخادم يتطلب خطة Firebase Blaze.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ShamSilverMuted
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (displayName.trim().length >= 2) {
                        onSaveProfileInfo(displayName, bio)
                    }
                    onSavePrivacy(
                        lastSeen,
                        photo,
                        status,
                        whoMsg,
                        whoGroup,
                        whoCanFindMe,
                        searchableByName,
                        searchableByPhone,
                        searchableByEmail,
                        hidePreview
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                modifier = Modifier.testTag("save_privacy_settings_btn")
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacySelectorRow(
    label: String,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = ShamSilverBright)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("all" to "الكل", "contacts" to "جهات الاتصال", "nobody" to "لا أحد").forEach { (key, title) ->
                FilterChip(selected = selected == key, onClick = { onSelect(key) }, label = { Text(title) })
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
