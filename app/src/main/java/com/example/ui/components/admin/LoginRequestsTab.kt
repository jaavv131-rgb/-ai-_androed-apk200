package com.example.ui.components.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.LoginApprovalHistoryDto
import com.example.data.remote.LoginApprovalRequestDto
import com.example.data.remote.LoginApprovalStatus
import com.example.ui.components.ShamGlassCard
import com.example.ui.screens.formatApprovalDateTime
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamWarning

enum class LoginRequestFilter(val key: String, val labelAr: String) {
    PENDING("pending", "قيد الانتظار"),
    ALL("all", "السجل الكامل"),
    APPROVED("approved", "المقبولون"),
    REJECTED("rejected", "المرفوضون"),
    REVOKED("revoked", "الملغاة موافقتهم")
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.ownerLoginRequestsItems(
    requests: List<LoginApprovalRequestDto>,
    selectedFilter: LoginRequestFilter,
    onFilterChange: (LoginRequestFilter) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    isBusy: Boolean,
    onApprove: (LoginApprovalRequestDto) -> Unit,
    onReject: (LoginApprovalRequestDto) -> Unit,
    onRevoke: (LoginApprovalRequestDto) -> Unit,
    onInspectDetails: (LoginApprovalRequestDto) -> Unit
) {
    val pendingCount = requests.count { it.approvalStatus == LoginApprovalStatus.PENDING }
    val approvedCount = requests.count { it.approvalStatus == LoginApprovalStatus.APPROVED }
    val rejectedCount = requests.count { it.approvalStatus == LoginApprovalStatus.REJECTED }
    val revokedCount = requests.count { it.approvalStatus == LoginApprovalStatus.REVOKED }

    val query = searchQuery.trim().lowercase()
    val filtered = requests.filter { req ->
        val matchesFilter = when (selectedFilter) {
            LoginRequestFilter.ALL -> true
            LoginRequestFilter.PENDING -> req.approvalStatus == LoginApprovalStatus.PENDING
            LoginRequestFilter.APPROVED -> req.approvalStatus == LoginApprovalStatus.APPROVED
            LoginRequestFilter.REJECTED -> req.approvalStatus == LoginApprovalStatus.REJECTED
            LoginRequestFilter.REVOKED -> req.approvalStatus == LoginApprovalStatus.REVOKED
        }
        val matchesQuery = query.isEmpty() ||
            req.displayName.lowercase().contains(query) ||
            req.email.lowercase().contains(query) ||
            req.effectiveUid.lowercase().contains(query)
        matchesFilter && matchesQuery
    }

    item(key = "login_req_summary") {
        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "طلبات تسجيل الدخول (مقصورة على المطوّر الأساسي)",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamEmerald,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LoginMetricPill("معلق", pendingCount, ShamWarning, Modifier.weight(1f))
                    LoginMetricPill("مقبول", approvedCount, ShamEmerald, Modifier.weight(1f))
                    LoginMetricPill("مرفوض", rejectedCount, ShamError, Modifier.weight(1f))
                    LoginMetricPill("ملغى", revokedCount, ShamBlue, Modifier.weight(1f))
                }
            }
        }
    }

    item(key = "login_req_controls") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                label = { Text("ابحث بالاسم أو البريد أو المعرّف") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "مسح البحث")
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_login_requests_search")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LoginRequestFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        LoginRequestFilter.PENDING -> pendingCount
                        LoginRequestFilter.ALL -> requests.size
                        LoginRequestFilter.APPROVED -> approvedCount
                        LoginRequestFilter.REJECTED -> rejectedCount
                        LoginRequestFilter.REVOKED -> revokedCount
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text("${filter.labelAr} ($count)") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("login_req_filter_${filter.key}")
                    )
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item(key = "login_req_empty") {
            ShamGlassCard(modifier = Modifier.testTag("login_req_empty_card")) {
                Text(
                    text = when (selectedFilter) {
                        LoginRequestFilter.PENDING -> "لا توجد طلبات تسجيل دخول بانتظار الموافقة حالياً."
                        else -> "لا توجد طلبات مطابقة للتصفية أو البحث الحالي."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ShamSilverMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    } else {
        items(filtered, key = { "login_req_${it.effectiveUid}" }) { req ->
            LoginRequestCard(
                request = req,
                isBusy = isBusy,
                onApprove = { onApprove(req) },
                onReject = { onReject(req) },
                onRevoke = { onRevoke(req) },
                onInspectDetails = { onInspectDetails(req) }
            )
        }
    }
}

@Composable
private fun LoginMetricPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.1f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ShamSilverBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoginRequestCard(
    request: LoginApprovalRequestDto,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onRevoke: () -> Unit,
    onInspectDetails: () -> Unit
) {
    val uid = request.effectiveUid
    val statusColor = statusAccentColor(request.approvalStatus)
    val requestedDate = formatApprovalDateTime(request.requestedAt?.toDate())

    ShamGlassCard(modifier = Modifier.testTag("login_req_card_$uid")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LoginRequestAvatar(
                    name = request.displayName,
                    photoUrl = request.photoUrl,
                    accent = statusColor
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = request.displayName.ifBlank { "مستخدم بدون اسم" },
                            style = MaterialTheme.typography.titleSmall,
                            color = ShamSilverBright,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (request.emailVerified) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = "بريد إلكتروني موثّق",
                                tint = ShamEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = request.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (requestedDate.isNotEmpty()) {
                        Text(
                            text = "تاريخ الطلب: $requestedDate",
                            style = MaterialTheme.typography.labelSmall,
                            color = ShamSilverMuted
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = request.approvalStatus.labelAr,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            request.decisionNote?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = "ملاحظة: $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverBright,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                when (request.approvalStatus) {
                    LoginApprovalStatus.PENDING -> {
                        Button(
                            onClick = onApprove,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShamEmerald,
                                contentColor = ShamObsidian
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("login_req_approve_$uid")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("قبول")
                        }
                        OutlinedButton(
                            onClick = onReject,
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("login_req_reject_$uid")
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null, tint = ShamError, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("رفض", color = ShamError)
                        }
                    }

                    LoginApprovalStatus.APPROVED -> {
                        OutlinedButton(
                            onClick = onRevoke,
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("login_req_revoke_$uid")
                        ) {
                            Icon(Icons.Outlined.GppBad, contentDescription = null, tint = ShamWarning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إلغاء الموافقة", color = ShamWarning)
                        }
                    }

                    LoginApprovalStatus.REJECTED,
                    LoginApprovalStatus.REVOKED -> {
                        Button(
                            onClick = onApprove,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ShamEmerald,
                                contentColor = ShamObsidian
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("login_req_reapprove_$uid")
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إعادة القبول")
                        }
                    }
                }

                TextButton(
                    onClick = onInspectDetails,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("login_req_details_$uid")
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("التفاصيل")
                }
            }
        }
    }
}

@Composable
private fun LoginRequestAvatar(
    name: String,
    photoUrl: String?,
    accent: Color,
    sizeDp: Int = 46
) {
    val safePhoto = photoUrl?.takeIf { it.startsWith("https://") }
    var failed by remember(safePhoto) { mutableStateOf(false) }

    if (safePhoto != null && !failed) {
        AsyncImage(
            model = safePhoto,
            contentDescription = "صورة $name",
            contentScale = ContentScale.Crop,
            onError = { failed = true },
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
        ) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "؟",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun LoginRequestDetailsDialog(
    request: LoginApprovalRequestDto,
    history: List<LoginApprovalHistoryDto>,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onRevoke: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = statusAccentColor(request.approvalStatus)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LoginRequestAvatar(request.displayName, request.photoUrl, accent, sizeDp = 42)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = request.displayName.ifBlank { "مستخدم" },
                        style = MaterialTheme.typography.titleMedium,
                        color = ShamSilverBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = request.approvalStatus.labelAr,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                DetailRow("البريد الإلكتروني", request.email)
                DetailRow("توثيق البريد", if (request.emailVerified) "موثّق من Google" else "غير موثّق")
                DetailRow("معرّف المستخدم (UID)", request.effectiveUid)
                request.deviceInfo?.takeIf { it.isNotBlank() }?.let { DetailRow("الجهاز", it) }
                DetailRow("تاريخ الطلب", formatApprovalDateTime(request.requestedAt?.toDate()).ifBlank { "غير متوفر" })
                request.reviewedAt?.let {
                    DetailRow("آخر قرار", formatApprovalDateTime(it.toDate()))
                }
                request.reviewedByEmail?.takeIf { it.isNotBlank() }?.let {
                    DetailRow("تمت المراجعة بواسطة", it)
                }
                request.revokedAt?.let {
                    DetailRow("تاريخ إلغاء الموافقة", formatApprovalDateTime(it.toDate()))
                }
                request.decisionNote?.takeIf { it.isNotBlank() }?.let {
                    DetailRow("ملاحظة القرار", it)
                }

                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = ShamSilverMuted.copy(alpha = 0.2f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(18.dp))
                    Text("سجل القرارات (${history.size})", style = MaterialTheme.typography.titleSmall, color = ShamEmerald)
                }
                if (history.isEmpty()) {
                    Text(
                        text = "لم يُتخذ أي قرار سابق على هذا الطلب بعد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted
                    )
                } else {
                    history.forEach { evt ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ShamSurfaceDark.copy(alpha = 0.8f))
                                .padding(10.dp)
                        ) {
                            Text(evt.actionLabelAr, style = MaterialTheme.typography.labelMedium, color = ShamSilverBright, fontWeight = FontWeight.SemiBold)
                            val whenText = formatApprovalDateTime(evt.createdAt?.toDate())
                            if (whenText.isNotEmpty()) {
                                Text(whenText, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
                            }
                            evt.note?.takeIf { it.isNotBlank() }?.let {
                                Text("السبب: $it", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (request.approvalStatus) {
                LoginApprovalStatus.PENDING,
                LoginApprovalStatus.REJECTED,
                LoginApprovalStatus.REVOKED -> {
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (request.approvalStatus == LoginApprovalStatus.PENDING) "قبول" else "إعادة القبول")
                    }
                }

                LoginApprovalStatus.APPROVED -> {
                    OutlinedButton(
                        onClick = onRevoke,
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("إلغاء الموافقة", color = ShamWarning)
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (request.approvalStatus == LoginApprovalStatus.PENDING) {
                    TextButton(
                        onClick = onReject,
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("رفض", color = ShamError)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إغلاق")
                }
            }
        },
        modifier = Modifier.testTag("login_req_details_dialog")
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ShamSilverMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
    }
}

private fun statusAccentColor(status: LoginApprovalStatus): Color = when (status) {
    LoginApprovalStatus.PENDING -> ShamWarning
    LoginApprovalStatus.APPROVED -> ShamEmerald
    LoginApprovalStatus.REJECTED -> ShamError
    LoginApprovalStatus.REVOKED -> ShamBlue
}
