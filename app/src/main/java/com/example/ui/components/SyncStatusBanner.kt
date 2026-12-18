package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sync.OfflineSyncManager
import com.example.sync.SyncUiStatus
import kotlinx.coroutines.launch

@Composable
fun SyncStatusBanner(
    syncManager: OfflineSyncManager?,
    modifier: Modifier = Modifier,
    showWhenSynced: Boolean = false
) {
    if (syncManager == null) return
    val status by syncManager.syncStatus.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    if (!showWhenSynced && status is SyncUiStatus.Synced) return

    val cs = MaterialTheme.colorScheme
    val (bg, border, fg, label, actionLabel) = when (val s = status) {
        is SyncUiStatus.Synced -> BannerStyle(
            bg = cs.primaryContainer.copy(alpha = 0.45f),
            border = cs.primary.copy(alpha = 0.4f),
            fg = cs.primary,
            label = "متصل — جميع العناصر متزامنة",
            actionLabel = null
        )
        is SyncUiStatus.Offline -> BannerStyle(
            bg = cs.surfaceVariant.copy(alpha = 0.9f),
            border = cs.outline.copy(alpha = 0.5f),
            fg = cs.onSurfaceVariant,
            label = if (s.pendingCount > 0) {
                "وضع أوفلاين — ${s.pendingCount} بانتظار المزامنة عند عودة الإنترنت"
            } else {
                "وضع أوفلاين — الأدوات المحلية تعمل بالكامل"
            },
            actionLabel = null
        )
        is SyncUiStatus.Pending -> BannerStyle(
            bg = cs.secondaryContainer.copy(alpha = 0.65f),
            border = cs.secondary.copy(alpha = 0.5f),
            fg = cs.onSecondaryContainer,
            label = "بانتظار مزامنة ${s.count} عناصر محفوظة محلياً",
            actionLabel = "مزامنة الآن"
        )
        is SyncUiStatus.Syncing -> BannerStyle(
            bg = cs.primaryContainer.copy(alpha = 0.6f),
            border = cs.primary.copy(alpha = 0.5f),
            fg = cs.onPrimaryContainer,
            label = "جارٍ مزامنة ${s.count} عناصر…",
            actionLabel = null
        )
        is SyncUiStatus.Error -> BannerStyle(
            bg = cs.errorContainer.copy(alpha = 0.75f),
            border = cs.error.copy(alpha = 0.55f),
            fg = cs.onErrorContainer,
            label = "تعذّرت مزامنة ${s.failedCount} عناصر (محفوظة بأمان): ${s.message}",
            actionLabel = "إعادة المحاولة"
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("sync_status_banner")
    ) {
        when (status) {
            is SyncUiStatus.Syncing -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = fg
            )
            is SyncUiStatus.Offline -> Icon(
                Icons.Outlined.CloudOff,
                contentDescription = "غير متصل",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            is SyncUiStatus.Error -> Icon(
                Icons.Outlined.ErrorOutline,
                contentDescription = "خطأ في المزامنة",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            is SyncUiStatus.Pending -> Icon(
                Icons.Outlined.CloudSync,
                contentDescription = "بانتظار المزامنة",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            is SyncUiStatus.Synced -> Icon(
                Icons.Outlined.CloudDone,
                contentDescription = "متزامن",
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp)
        )
        if (actionLabel != null) {
            TextButton(
                onClick = {
                    scope.launch {
                        if (status is SyncUiStatus.Error) {
                            syncManager.retryFailed()
                        } else {
                            syncManager.drainQueue()
                        }
                    }
                },
                modifier = Modifier.testTag("sync_status_action_btn")
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class BannerStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val label: String,
    val actionLabel: String?
)
