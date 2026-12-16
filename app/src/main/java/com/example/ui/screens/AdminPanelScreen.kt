package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.SupportTicketDto
import com.example.data.remote.UserReportDto
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.AdminPanelViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPanelScreen(
    viewModel: AdminPanelViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val tickets by viewModel.tickets.collectAsStateWithLifecycle()
    val users by viewModel.directoryUsers.collectAsStateWithLifecycle()
    val bannedUsers by viewModel.bannedUsers.collectAsStateWithLifecycle()
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var moderatingReport by remember { mutableStateOf<UserReportDto?>(null) }
    var replyingTicket by remember { mutableStateOf<SupportTicketDto?>(null) }
    var banTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .padding(16.dp)
            .testTag("admin_panel_screen")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            ShamUnifiedIcon(
                icon = Icons.Outlined.AdminPanelSettings,
                contentDescription = "لوحة التحكم والإشراف",
                boxSize = 36.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("لوحة إدارة النظام", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("مراجعة البلاغات، تذاكر الدعم، الحظر، والإعلانات", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (!isAdmin) {
            ShamGlassCard(modifier = Modifier.testTag("admin_access_denied_card")) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(34.dp))
                    Text("صلاحية مقصورة على المشرفين", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Text(
                        "لا يملك هذا الحساب صلاحيات إدارة النظام في قاعدة البيانات (/admins/{uid}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
            }
            return
        }

        statusMessage?.let { msg ->
            ShamGlassCard(modifier = Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ShamEmerald, modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::clearMessage) {
                        Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = ShamSilverMuted)
                    }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الإحصائيات") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("البلاغات (${reports.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("التذاكر (${tickets.size})") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("المستخدمون (${users.size})") })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("الإعلانات والمحتوى") })
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        ShamGlassCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ملخص النظام الفوري", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                                Text("• المستخدمون المسجلون بالدليل: ${stats.totalDirectoryUsers}", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                                Text("• البلاغات قيد المعالجة: ${stats.pendingReports}", style = MaterialTheme.typography.bodyMedium, color = ShamWarning)
                                Text("• تذاكر الدعم المفتوحة: ${stats.openTickets}", style = MaterialTheme.typography.bodyMedium, color = ShamBlue)
                                Text("• الحسابات المحظورة: ${stats.bannedUsers}", style = MaterialTheme.typography.bodyMedium, color = ShamError)
                                Text("• الحالات النشطة حالياً: ${stats.activeStatuses}", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                                Text("• الإعلانات المفعّلة: ${stats.activeAnnouncements}", style = MaterialTheme.typography.bodyMedium, color = ShamEmerald)
                            }
                        }
                    }
                }

                1 -> {
                    if (reports.isEmpty()) {
                        item {
                            ShamGlassCard { Text("لا توجد بلاغات مسجلة.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted) }
                        }
                    } else {
                        items(reports, key = { it.id }) { rep ->
                            ShamGlassCard(onClick = { moderatingReport = rep }) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${rep.trackingCode} — ${rep.targetType}", style = MaterialTheme.typography.titleSmall, color = ShamBlue, modifier = Modifier.weight(1f))
                                        Text(rep.status, style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                                    }
                                    Text("المبلغ: ${rep.reporterName} | الفئة: ${rep.category}", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                                    Text(rep.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                                    rep.adminNote?.takeIf { it.isNotBlank() }?.let { note ->
                                        Text("ملاحظة المشرف: $note", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (tickets.isEmpty()) {
                        item {
                            ShamGlassCard { Text("لا توجد تذاكر دعم حالياً.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted) }
                        }
                    } else {
                        items(tickets, key = { it.id }) { tk ->
                            ShamGlassCard(onClick = { replyingTicket = tk }) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(tk.subject, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
                                        Text(tk.trackingCode, style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                                    }
                                    Text("${tk.userName} • الحالة: ${tk.status}", style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                                    Text(tk.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Text("المحظورون حالياً (${bannedUsers.size})", style = MaterialTheme.typography.titleSmall, color = ShamWarning)
                    }
                    items(bannedUsers, key = { "ban_${it.targetUid}" }) { ban ->
                        ShamGlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(ban.displayName.ifBlank { ban.targetUid }, style = MaterialTheme.typography.titleSmall, color = ShamError)
                                    Text("السبب: ${ban.reason}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.unbanUser(ban.targetUid) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("رفع الحظر")
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("مستخدمو دليل Sham AI (${users.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                    }
                    items(users, key = { "usr_${it.userId}" }) { usr ->
                        val isCurrentlyBanned = bannedUsers.any { it.targetUid == usr.userId }
                        ShamGlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(usr.displayName, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                    Text(
                                        buildString {
                                            if (!usr.username.isNullOrBlank()) append("@${usr.username} • ")
                                            append(usr.userId)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShamSilverMuted
                                    )
                                }
                                if (isCurrentlyBanned) {
                                    TextButton(onClick = { viewModel.unbanUser(usr.userId) }) {
                                        Text("محظور (رفع)", color = ShamWarning)
                                    }
                                } else {
                                    OutlinedButton(onClick = { banTarget = usr.userId to usr.displayName }) {
                                        Icon(Icons.Outlined.Block, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("حظر", color = ShamWarning)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item {
                        var annTitle by remember { mutableStateOf("") }
                        var annBody by remember { mutableStateOf("") }
                        var severity by remember { mutableStateOf("info") }
                        ShamGlassCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = ShamEmerald)
                                    Text("نشر إعلان عام داخل التطبيق", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                                }
                                OutlinedTextField(
                                    value = annTitle,
                                    onValueChange = { annTitle = it },
                                    label = { Text("عنوان الإعلان") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_ann_title_input")
                                )
                                OutlinedTextField(
                                    value = annBody,
                                    onValueChange = { annBody = it },
                                    label = { Text("نص الإعلان للمستخدمين") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth().testTag("admin_ann_body_input")
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("info" to "إعلامي", "warning" to "تنبيه", "urgent" to "عاجل").forEach { (key, label) ->
                                        FilterChip(selected = severity == key, onClick = { severity = key }, label = { Text(label) })
                                    }
                                }
                                Button(
                                    onClick = {
                                        viewModel.publishAnnouncement(annTitle, annBody, severity)
                                        annTitle = ""
                                        annBody = ""
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                                    modifier = Modifier.fillMaxWidth().testTag("admin_publish_ann_btn")
                                ) {
                                    Text("نشر الإعلان")
                                }
                            }
                        }
                    }

                    items(announcements, key = { "ann_${it.id}" }) { ann ->
                        ShamGlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(ann.title, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                    Text(ann.body, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                }
                                Switch(
                                    checked = ann.active,
                                    onCheckedChange = { viewModel.toggleAnnouncement(ann.id, it) }
                                )
                                IconButton(onClick = { viewModel.deleteAnnouncement(ann.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف الإعلان", tint = ShamWarning)
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("إشراف الحالات المنشورة (${statuses.size})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                    }
                    items(statuses.take(30), key = { "st_${it.id}" }) { st ->
                        ShamGlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${st.ownerName} (${st.statusType})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                    Text(st.caption.ifBlank { "بدون نص" }, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted, maxLines = 2)
                                }
                                IconButton(onClick = { viewModel.deleteStatus(st.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف الحالة", tint = ShamWarning)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    moderatingReport?.let { rep ->
        var newStatus by remember(rep.id) { mutableStateOf(rep.status) }
        var note by remember(rep.id) { mutableStateOf(rep.adminNote.orEmpty()) }
        AlertDialog(
            onDismissRequest = { moderatingReport = null },
            title = { Text("معالجة البلاغ (${rep.trackingCode})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rep.description, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("pending" to "معلق", "in_review" to "مراجعة", "resolved" to "محلول", "dismissed" to "مرفوض").forEach { (k, l) ->
                            FilterChip(selected = newStatus == k, onClick = { newStatus = k }, label = { Text(l) })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة للمستخدم") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateReportModeration(rep.id, newStatus, note)
                        moderatingReport = null
                    }
                ) { Text("حفظ القرار") }
            },
            dismissButton = {
                TextButton(onClick = { moderatingReport = null }) { Text("إلغاء") }
            }
        )
    }

    replyingTicket?.let { tk ->
        var replyText by remember(tk.id) { mutableStateOf("") }
        var newStatus by remember(tk.id) { mutableStateOf("answered") }
        AlertDialog(
            onDismissRequest = { replyingTicket = null },
            title = { Text("الرد على التذكرة (${tk.trackingCode})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${tk.userName}: ${tk.description}", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("answered" to "تم الرد", "closed" to "إغلاق").forEach { (k, l) ->
                            FilterChip(selected = newStatus == k, onClick = { newStatus = k }, label = { Text(l) })
                        }
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("نص رد الإدارة") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.replyToTicketAsAdmin(tk.id, replyText, newStatus)
                        replyingTicket = null
                    },
                    enabled = replyText.isNotBlank()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إرسال الرد")
                }
            },
            dismissButton = {
                TextButton(onClick = { replyingTicket = null }) { Text("إلغاء") }
            }
        )
    }

    banTarget?.let { (targetUid, targetName) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { banTarget = null },
            title = { Text("حظر $targetName") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("سبب الحظر") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.banUser(targetUid, targetName, reason)
                        banTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamWarning, contentColor = ShamObsidian)
                ) { Text("تأكيد الحظر") }
            },
            dismissButton = {
                TextButton(onClick = { banTarget = null }) { Text("إلغاء") }
            }
        )
    }
}
