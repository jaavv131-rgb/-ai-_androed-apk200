package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.viewmodel.ShamCommunityViewModel

@Composable
fun AdminPanelScreen(
    viewModel: ShamCommunityViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val users by viewModel.adminUsers.collectAsStateWithLifecycle()
    val bannedUsers by viewModel.adminBannedUsers.collectAsStateWithLifecycle()
    val reports by viewModel.adminReports.collectAsStateWithLifecycle()
    val tickets by viewModel.adminTickets.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(isAdmin) {
        if (isAdmin) viewModel.refreshAdminDashboard()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Column(Modifier.weight(1f)) {
                Text("لوحة إدارة Sham AI", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                Text("صلاحيات الإدارة الحصرية: المستخدمون، البلاغات، الدعم، والتحديثات", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }
            if (isAdmin) {
                IconButton(onClick = viewModel::refreshAdminDashboard) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "تحديث", tint = ShamEmerald)
                }
            }
        }

        if (!isAdmin) {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShamGlowIconBox(icon = Icons.Outlined.Security, contentDescription = "وصول مقيد", boxSize = 46.dp, iconTint = ShamWarning)
                    Text("صلاحية غير متوفرة", style = MaterialTheme.typography.titleMedium, color = ShamWarning)
                    Text(
                        "لوحة إدارة Sham AI مخصصة لحساب الإدارة المعتمد والموثق فقط. لا يمكن لأي مستخدم عادي الوصول إليها.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                }
            }
            return
        }

        banner?.let { msg ->
            ShamGlassCard { Text(msg, style = MaterialTheme.typography.bodySmall, color = ShamEmerald) }
        }

        var selectedTab by remember { mutableIntStateOf(0) }
        ScrollableTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الإحصاءات") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("المستخدمون (${users.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("البلاغات (${reports.size})") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("تذاكر الدعم (${tickets.size})") })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("الإعلانات والتحديثات") })
        }

        when (selectedTab) {
            0 -> {
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShamGlowIconBox(icon = Icons.Outlined.AdminPanelSettings, contentDescription = "إحصاءات", boxSize = 40.dp)
                            Text("ملخص الحالة التشغيلية", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        Text("إجمالي المستخدمين المسجلين: ${users.size}", color = ShamSilverBright)
                        Text("الحسابات المحظورة إدارياً: ${bannedUsers.size}", color = ShamWarning)
                        Text("البلاغات المعلقة: ${reports.count { it.status == "pending" || it.status == "in_review" }}", color = ShamBlue)
                        Text("تذاكر الدعم المفتوحة: ${tickets.count { it.status == "open" }}", color = ShamEmerald)
                        Text("الإعلانات والتحديثات المنشورة: ${announcements.size}", color = ShamSilverMuted)
                    }
                }
            }

            1 -> {
                var userQuery by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = userQuery,
                    onValueChange = { userQuery = it },
                    label = { Text("بحث بالاسم أو البريد أو UID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val bannedIds = bannedUsers.map { it.targetUid }.toSet()
                users.filter { u ->
                    userQuery.isBlank() ||
                        u.displayName.contains(userQuery, true) ||
                        (u.email?.contains(userQuery, true) == true) ||
                        u.userId.contains(userQuery, true)
                }.forEach { user ->
                    val isBanned = user.userId in bannedIds
                    ShamGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleSmall, color = ShamSilverBright)
                                Text(user.email ?: user.userId, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                                Text("النموذج: ${user.preferredModel}", style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                            }
                            if (isBanned) {
                                OutlinedButton(onClick = { viewModel.adminUnbanUser(user.userId) }) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("فك الحظر")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.adminBanUser(user.userId, "مخالفة سياسة التطبيق من قبل الإدارة") },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamWarning, contentColor = ShamObsidian)
                                ) {
                                    Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("حظر")
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                reports.forEach { rep ->
                    var note by remember(rep.id, rep.adminNote) { mutableStateOf(rep.adminNote.orEmpty()) }
                    ShamGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${rep.trackingCode} • ${rep.category}", style = MaterialTheme.typography.titleSmall, color = ShamBlue, modifier = Modifier.weight(1f))
                                Text(rep.status, style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                            }
                            Text("المُبلغ: ${rep.reporterName} | الهدف: ${rep.targetType} (${rep.targetId})", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                            Text(rep.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("ملاحظة الإدارة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { viewModel.adminUpdateReport(rep.id, "in_review", note) }) { Text("مراجعة") }
                                Button(
                                    onClick = { viewModel.adminUpdateReport(rep.id, "resolved", note) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                                ) { Text("تم الحل") }
                                if (rep.targetType in listOf("status", "chat", "message")) {
                                    OutlinedButton(onClick = { viewModel.adminDeleteReportedContent(rep.targetType, rep.targetId) }) {
                                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("حذف المحتوى", color = ShamWarning)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                tickets.forEach { tk ->
                    var reply by remember(tk.id) { mutableStateOf("") }
                    ShamGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${tk.subject} (${tk.trackingCode})", style = MaterialTheme.typography.titleSmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
                                Text(tk.status, style = MaterialTheme.typography.labelSmall, color = ShamEmerald)
                            }
                            Text("من: ${tk.userName} (${tk.userEmail ?: tk.userId})", style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                            Text(tk.description, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            OutlinedTextField(
                                value = reply,
                                onValueChange = { reply = it },
                                label = { Text("رد الدعم الفني") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.sendTicketReply(tk.id, reply, asAdmin = true)
                                        reply = ""
                                    },
                                    enabled = reply.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian)
                                ) { Text("إرسال رد") }
                                OutlinedButton(onClick = { viewModel.adminUpdateTicketStatus(tk.id, "closed") }) { Text("إغلاق التذكرة") }
                            }
                        }
                    }
                }
            }

            4 -> {
                var title by remember { mutableStateOf("") }
                var body by remember { mutableStateOf("") }
                var kind by remember { mutableStateOf("announcement") }
                var versionName by remember { mutableStateOf("") }
                var downloadUrl by remember { mutableStateOf("") }
                var sha256 by remember { mutableStateOf("") }

                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShamGlowIconBox(icon = Icons.Outlined.Campaign, contentDescription = "نشر إعلان", boxSize = 40.dp)
                            Text("نشر إعلان أو تحديث رسمي", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = kind == "announcement", onClick = { kind = "announcement" }, label = { Text("إعلان عام") })
                            FilterChip(selected = kind == "update", onClick = { kind = "update" }, label = { Text("تحديث تطبيق") })
                        }
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("المحتوى والتغييرات") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        if (kind == "update") {
                            OutlinedTextField(value = versionName, onValueChange = { versionName = it }, label = { Text("رقم الإصدار (مثل 2.0.0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = downloadUrl, onValueChange = { downloadUrl = it }, label = { Text("رابط APK الرسمي (HTTPS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sha256, onValueChange = { sha256 = it }, label = { Text("بصمة SHA-256") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        Button(
                            onClick = {
                                viewModel.adminPublishAnnouncement(title, body, kind, versionName, downloadUrl, sha256)
                                title = ""
                                body = ""
                            },
                            enabled = title.isNotBlank() && body.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("نشر لجميع المستخدمين") }
                    }
                }
            }
        }
    }
}
