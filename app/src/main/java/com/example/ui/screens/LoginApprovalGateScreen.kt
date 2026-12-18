package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.remote.LOGIN_PENDING_MESSAGE_AR
import com.example.data.remote.LoginApprovalRequestDto
import com.example.data.remote.LoginApprovalUiState
import com.example.ui.components.ShamBackgroundScaffoldSurface
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LoginApprovalGateScreen(
    state: LoginApprovalUiState,
    userDisplayName: String? = null,
    userEmail: String? = null,
    userPhotoUrl: String? = null,
    isSigningIn: Boolean = false,
    authError: String? = null,
    onGoogleSignInClick: () -> Unit,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    ShamBackgroundScaffoldSurface {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag("login_gate_screen")
        ) {
            ShamGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    when (state) {
                        LoginApprovalUiState.SignedOut -> {
                            SignedOutContent(
                                isSigningIn = isSigningIn,
                                authError = authError,
                                onGoogleSignInClick = onGoogleSignInClick
                            )
                        }

                        LoginApprovalUiState.Loading -> {
                            LoadingContent()
                        }

                        is LoginApprovalUiState.Pending -> {
                            PendingContent(
                                request = state.request,
                                fallbackName = userDisplayName,
                                fallbackEmail = userEmail,
                                fallbackPhoto = userPhotoUrl,
                                onRetry = onRetry,
                                onSignOut = onSignOut
                            )
                        }

                        is LoginApprovalUiState.Rejected -> {
                            BlockedDecisionContent(
                                isRevoked = false,
                                request = state.request,
                                fallbackName = userDisplayName,
                                fallbackEmail = userEmail,
                                fallbackPhoto = userPhotoUrl,
                                onSignOut = onSignOut
                            )
                        }

                        is LoginApprovalUiState.Revoked -> {
                            BlockedDecisionContent(
                                isRevoked = true,
                                request = state.request,
                                fallbackName = userDisplayName,
                                fallbackEmail = userEmail,
                                fallbackPhoto = userPhotoUrl,
                                onSignOut = onSignOut
                            )
                        }

                        is LoginApprovalUiState.Error -> {
                            ErrorContent(
                                message = state.message,
                                onRetry = onRetry,
                                onSignOut = onSignOut
                            )
                        }

                        is LoginApprovalUiState.Approved -> {
                            LoadingContent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignedOutContent(
    isSigningIn: Boolean,
    authError: String?,
    onGoogleSignInClick: () -> Unit
) {
    ShamGlowIconBox(
        icon = Icons.Outlined.Shield,
        contentDescription = stringResource(R.string.app_name),
        boxSize = 68.dp,
        iconTint = ShamEmerald
    )
    Text(
        text = stringResource(R.string.login_gate_welcome_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = ShamSilverBright,
        textAlign = TextAlign.Center
    )
    Text(
        text = stringResource(R.string.login_gate_welcome_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = ShamSilverMuted,
        textAlign = TextAlign.Center
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShamEmerald.copy(alpha = 0.08f))
            .border(1.dp, ShamEmerald.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.login_gate_approval_notice),
            style = MaterialTheme.typography.bodySmall,
            color = ShamSilverBright,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
    Button(
        onClick = onGoogleSignInClick,
        enabled = !isSigningIn,
        colors = ButtonDefaults.buttonColors(
            containerColor = ShamEmerald,
            contentColor = ShamObsidian
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("login_gate_google_btn")
    ) {
        if (isSigningIn) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = ShamObsidian,
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(10.dp))
            Text("جارٍ تسجيل الدخول…", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.login_gate_google_cta),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    if (!authError.isNullOrBlank()) {
        Text(
            text = authError,
            style = MaterialTheme.typography.bodySmall,
            color = ShamError,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LoadingContent() {
    CircularProgressIndicator(
        color = ShamEmerald,
        strokeWidth = 3.dp,
        modifier = Modifier.size(44.dp)
    )
    Text(
        text = stringResource(R.string.login_gate_checking),
        style = MaterialTheme.typography.titleMedium,
        color = ShamSilverBright,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun PendingContent(
    request: LoginApprovalRequestDto?,
    fallbackName: String?,
    fallbackEmail: String?,
    fallbackPhoto: String?,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("login_gate_pending_card")
    ) {
        ShamGlowIconBox(
            icon = Icons.Outlined.HourglassTop,
            contentDescription = LOGIN_PENDING_MESSAGE_AR,
            boxSize = 68.dp,
            iconTint = ShamWarning
        )
        Text(
            text = LOGIN_PENDING_MESSAGE_AR,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = ShamSilverBright,
            textAlign = TextAlign.Center
        )
        Text(
            text = "تم إرسال طلبك تلقائياً إلى المطوّر الأساسي للمراجعة. سيُفتح التطبيق تلقائياً فور الموافقة على حسابك دون الحاجة لإعادة المحاولة.",
            style = MaterialTheme.typography.bodyMedium,
            color = ShamSilverMuted,
            textAlign = TextAlign.Center
        )
        RequesterSummaryBox(
            request = request,
            fallbackName = fallbackName,
            fallbackEmail = fallbackEmail,
            fallbackPhoto = fallbackPhoto,
            statusLabel = "بانتظار الموافقة",
            statusColor = ShamWarning
        )
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = ShamEmerald,
                contentColor = ShamObsidian
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("login_gate_retry_btn")
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("تحديث حالة الطلب")
        }
        SignOutGateButton(onSignOut = onSignOut)
    }
}

@Composable
private fun BlockedDecisionContent(
    isRevoked: Boolean,
    request: LoginApprovalRequestDto?,
    fallbackName: String?,
    fallbackEmail: String?,
    fallbackPhoto: String?,
    onSignOut: () -> Unit
) {
    val cardTag = if (isRevoked) "login_gate_revoked_card" else "login_gate_rejected_card"
    val title = if (isRevoked) {
        "تم إلغاء موافقة الدخول إلى حسابك"
    } else {
        "تم رفض طلب تسجيل الدخول"
    }
    val subtitle = if (isRevoked) {
        "أوقف المطوّر الأساسي صلاحية الوصول لهذا الحساب مؤقتاً. لا يمكن استخدام التطبيق أو تجاوز المنع بإعادة تسجيل الدخول، وبياناتك المحفوظة لم تُحذف."
    } else {
        "نأسف، لم يوافق المطوّر الأساسي على طلب دخول هذا الحساب إلى Sham AI. لا يمكن تجاوز هذا القرار بإعادة تسجيل الدخول."
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTag)
    ) {
        ShamGlowIconBox(
            icon = if (isRevoked) Icons.Outlined.GppBad else Icons.Outlined.Block,
            contentDescription = title,
            boxSize = 68.dp,
            iconTint = ShamError
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = ShamError,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = ShamSilverMuted,
            textAlign = TextAlign.Center
        )
        RequesterSummaryBox(
            request = request,
            fallbackName = fallbackName,
            fallbackEmail = fallbackEmail,
            fallbackPhoto = fallbackPhoto,
            statusLabel = if (isRevoked) "ملغاة الموافقة" else "مرفوض",
            statusColor = ShamError
        )
        val note = request?.decisionNote?.takeIf { it.isNotBlank() }
        if (note != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ShamError.copy(alpha = 0.08f))
                    .border(1.dp, ShamError.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ملاحظة المطوّر:", style = MaterialTheme.typography.labelMedium, color = ShamError)
                    Text(note, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                }
            }
        }
        SignOutGateButton(onSignOut = onSignOut)
    }
}

@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("login_gate_error_card")
    ) {
        ShamGlowIconBox(
            icon = Icons.Outlined.ErrorOutline,
            contentDescription = "خطأ في التحقق",
            boxSize = 64.dp,
            iconTint = ShamWarning
        )
        Text(
            text = "تعذر التحقق من حالة الموافقة",
            style = MaterialTheme.typography.titleMedium,
            color = ShamSilverBright,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = ShamSilverMuted,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("login_gate_retry_btn")
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("إعادة المحاولة")
        }
        SignOutGateButton(onSignOut = onSignOut)
    }
}

@Composable
private fun RequesterSummaryBox(
    request: LoginApprovalRequestDto?,
    fallbackName: String?,
    fallbackEmail: String?,
    fallbackPhoto: String?,
    statusLabel: String,
    statusColor: Color
) {
    val name = request?.displayName?.takeIf { it.isNotBlank() }
        ?: fallbackName?.takeIf { it.isNotBlank() }
        ?: "مستخدم Sham AI"
    val email = request?.email?.takeIf { it.isNotBlank() }
        ?: fallbackEmail?.takeIf { it.isNotBlank() }
        ?: ""
    val photo = request?.photoUrl?.takeIf { it.startsWith("https://") }
        ?: fallbackPhoto?.takeIf { it.startsWith("https://") }
    val requestedDate = formatApprovalDateTime(request?.requestedAt?.toDate())
    var imageFailed by remember(photo) { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShamSurfaceDark.copy(alpha = 0.85f))
            .border(1.dp, ShamSilverMuted.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (photo != null && !imageFailed) {
                AsyncImage(
                    model = photo,
                    contentDescription = "الصورة الشخصية",
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(1.dp, statusColor.copy(alpha = 0.5f), CircleShape)
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.16f))
                        .border(1.dp, statusColor.copy(alpha = 0.45f), CircleShape)
                ) {
                    Text(
                        text = name.firstOrNull()?.uppercase() ?: "؟",
                        style = MaterialTheme.typography.titleMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = ShamSilverBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (email.isNotEmpty()) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = ShamSilverMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = ShamSilverMuted.copy(alpha = 0.15f))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "الحالة: $statusLabel",
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
                fontWeight = FontWeight.SemiBold
            )
            if (requestedDate.isNotEmpty()) {
                Text(
                    text = requestedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = ShamSilverMuted
                )
            }
        }
    }
}

@Composable
private fun SignOutGateButton(onSignOut: () -> Unit) {
    OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("login_gate_sign_out_btn")
    ) {
        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("تسجيل الخروج وتبديل الحساب")
    }
}

internal fun formatApprovalDateTime(date: Date?): String {
    if (date == null) return ""
    return runCatching {
        SimpleDateFormat("yyyy/MM/dd • hh:mm a", Locale("ar")).format(date)
    }.getOrDefault("")
}
