package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.storage.DeviceStorageSnapshot
import com.example.storage.ModuleProgressEvent
import com.example.storage.SmartStorageModuleEntity
import com.example.storage.StorageModuleStatus
import com.example.storage.formatStorageBytesAr
import com.example.viewmodel.SmartStorageFilter
import com.example.viewmodel.SmartStorageViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShamSmartStorageScreen(
    viewModel: SmartStorageViewModel,
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val modules by viewModel.modules.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<SmartStorageModuleEntity?>(null) }

    val filtered = remember(modules, selectedFilter) {
        when (selectedFilter) {
            SmartStorageFilter.ALL -> modules
            SmartStorageFilter.INSTALLED -> modules.filter {
                it.status == StorageModuleStatus.INSTALLED || it.status == StorageModuleStatus.UPDATE_AVAILABLE
            }
            SmartStorageFilter.COMPRESSED -> modules.filter { it.status == StorageModuleStatus.COMPRESSED }
            SmartStorageFilter.AVAILABLE -> modules.filter {
                it.status == StorageModuleStatus.NOT_DOWNLOADED ||
                    it.status == StorageModuleStatus.PAUSED ||
                    it.status == StorageModuleStatus.ERROR
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sham AI Smart Storage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "التخزين الذكي والضغط والتحميل عند الطلب",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("smart_storage_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }, modifier = Modifier.testTag("smart_storage_refresh_btn")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "تحديث القياسات")
                    }
                }
            )
        },
        modifier = modifier.testTag("smart_storage_screen")
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            if (!banner.isNullOrBlank()) {
                item(key = "banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .testTag("smart_storage_status_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = banner.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearBanner() }) {
                                Text("إغلاق")
                            }
                        }
                    }
                }
            }

            item(key = "budget_card") {
                StorageBudgetOverviewCard(
                    snapshot = snapshot,
                    onClearTemp = { viewModel.clearTempCache() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                )
            }

            item(key = "filters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    items(SmartStorageFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { viewModel.selectFilter(filter) },
                            label = { Text(filter.labelAr) },
                            modifier = Modifier.testTag("smart_storage_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    ) {
                        Text(
                            text = "لا توجد حزم ضمن هذا التصنيف حالياً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { mod ->
                    StorageModuleCard(
                        module = mod,
                        progress = progress[mod.id],
                        onInstall = { viewModel.downloadOrInstall(mod.id, unpackImmediately = true) },
                        onSaveCompressed = { viewModel.downloadOrInstall(mod.id, unpackImmediately = false) },
                        onPause = { viewModel.pauseDownload(mod.id) },
                        onUnpack = { viewModel.unpack(mod.id) },
                        onRecompress = { viewModel.recompress(mod.id) },
                        onOpen = { onOpenRoute(mod.linkedRoute) },
                        onRequestDelete = { pendingDelete = mod },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    )
                }
            }

            item(key = "transparency") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "يعتمد الضغط المدمج على ZIP (DEFLATE) وGZIP دون فقدان جودة مع إزالة التكرار ببصمة SHA-256 وحماية ضد مسارات فك الضغط غير الآمنة. لا تُحتسب الحزم غير المحمّلة ضمن مساحة جهازك، وحذف أي حزمة لا يمسّ مشاريعك أو محادثاتك أبداً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف الحزمة؟") },
            text = {
                Text("سيتم حذف ملفات «${toDelete.titleAr}» فقط لتحرير المساحة. لن يتم حذف أي مشروع أو فيديو أو كود أو محادثة أنشأتها، ويمكنك إعادة تحميلها في أي وقت.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteModule(toDelete.id)
                    },
                    modifier = Modifier.testTag("smart_storage_confirm_delete_btn")
                ) {
                    Text("حذف الحزمة", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun StorageBudgetOverviewCard(
    snapshot: DeviceStorageSnapshot,
    onClearTemp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val pct = (snapshot.budgetUsageFraction * 100f).roundToInt().coerceIn(0, 150)
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.testTag("smart_storage_budget_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Storage, contentDescription = null, tint = cs.primary)
                Text(
                    text = "سقف التخزين الأساسي (800 م.ب)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (snapshot.isWithinBudget) cs.primary else cs.error
                )
            }
            LinearProgressIndicator(
                progress = { snapshot.budgetUsageFraction.coerceIn(0f, 1f) },
                color = if (snapshot.isWithinBudget) cs.primary else cs.error,
                trackColor = cs.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Text(
                text = "المستخدم الفعلي: ${formatStorageBytesAr(snapshot.totalManagedAppBytes)} من ${formatStorageBytesAr(snapshot.budgetLimitBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            HorizontalDivider(color = cs.outlineVariant)
            MetricRow("التطبيق الأساسي (APK)", formatStorageBytesAr(snapshot.baseApkBytes))
            MetricRow("الحزم المضغوطة المحفوظة", formatStorageBytesAr(snapshot.compressedModulesBytes))
            MetricRow("الحزم المثبّتة المفكوكة", formatStorageBytesAr(snapshot.installedModulesBytes))
            MetricRow("التوفير عبر إزالة التكرار (SHA-256)", formatStorageBytesAr(snapshot.dedupSavedBytes))
            MetricRow("الملفات المؤقتة", formatStorageBytesAr(snapshot.tempCacheBytes))
            MetricRow("ذاكرة الخرائط المحلية", formatStorageBytesAr(snapshot.mapsCacheBytes))
            if (snapshot.totalDeviceBytes > 0L) {
                MetricRow(
                    "المساحة المتاحة في الجهاز",
                    "${formatStorageBytesAr(snapshot.freeDeviceBytes)} / ${formatStorageBytesAr(snapshot.totalDeviceBytes)}"
                )
            }
            OutlinedButton(
                onClick = onClearTemp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_storage_clear_temp_btn")
            ) {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("تنظيف الملفات المؤقتة بأمان")
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageModuleCard(
    module: SmartStorageModuleEntity,
    progress: ModuleProgressEvent?,
    onInstall: () -> Unit,
    onSaveCompressed: () -> Unit,
    onPause: () -> Unit,
    onUnpack: () -> Unit,
    onRecompress: () -> Unit,
    onOpen: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val status = module.status
    val badgeColor = when (status) {
        StorageModuleStatus.INSTALLED -> cs.primary
        StorageModuleStatus.COMPRESSED -> cs.secondary
        StorageModuleStatus.DOWNLOADING -> cs.tertiary
        StorageModuleStatus.ERROR -> cs.error
        else -> cs.onSurfaceVariant
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .testTag("smart_storage_module_${module.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(module.titleAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${module.category.labelAr} • v${module.version.coerceAtLeast(1)}/${module.latestVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Text(
                    text = status.labelAr,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Text(
                text = module.descriptionAr,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            val compDisplay = if (module.compressedBytes > 0L) module.compressedBytes else module.estimatedCompressedBytes
            val unpDisplay = if (module.unpackedBytes > 0L) module.unpackedBytes else module.estimatedUnpackedBytes
            val prefix = if (status == StorageModuleStatus.NOT_DOWNLOADED) "تقديري — " else ""
            Text(
                text = "${prefix}مضغوط: ${formatStorageBytesAr(compDisplay)} • بعد فك الضغط: ${formatStorageBytesAr(unpDisplay)}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            if (module.actualSha256.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
                    Text(
                        text = "SHA-256: ${module.actualSha256.take(16)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary
                    )
                }
            }
            if (module.lastError.isNotBlank() && status == StorageModuleStatus.ERROR) {
                Text(
                    text = module.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.error
                )
            }
            if (status == StorageModuleStatus.DOWNLOADING || progress != null) {
                val frac = progress?.fraction ?: 0f
                LinearProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (status) {
                    StorageModuleStatus.NOT_DOWNLOADED, StorageModuleStatus.ERROR -> {
                        Button(
                            onClick = onInstall,
                            modifier = Modifier.testTag("module_install_${module.id}")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تحميل وتثبيت")
                        }
                        OutlinedButton(onClick = onSaveCompressed) {
                            Text("حفظ مضغوط")
                        }
                    }
                    StorageModuleStatus.DOWNLOADING -> {
                        OutlinedButton(onClick = onPause) {
                            Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إيقاف مؤقت")
                        }
                    }
                    StorageModuleStatus.PAUSED -> {
                        Button(onClick = onInstall) {
                            Text("استئناف")
                        }
                        OutlinedButton(onClick = onRequestDelete) {
                            Text("حذف")
                        }
                    }
                    StorageModuleStatus.COMPRESSED -> {
                        Button(
                            onClick = onUnpack,
                            modifier = Modifier.testTag("module_unpack_${module.id}")
                        ) {
                            Text("فك الضغط وتفعيل")
                        }
                        OutlinedButton(onClick = onRequestDelete) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حذف")
                        }
                    }
                    StorageModuleStatus.INSTALLED, StorageModuleStatus.UPDATE_AVAILABLE -> {
                        Button(onClick = onOpen) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح القسم")
                        }
                        OutlinedButton(
                            onClick = onRecompress,
                            modifier = Modifier.testTag("module_recompress_${module.id}")
                        ) {
                            Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعادة ضغط")
                        }
                        if (status == StorageModuleStatus.UPDATE_AVAILABLE) {
                            OutlinedButton(onClick = onInstall) {
                                Text("تحديث")
                            }
                        }
                        TextButton(
                            onClick = onRequestDelete,
                            modifier = Modifier.testTag("module_delete_${module.id}")
                        ) {
                            Text("حذف", color = cs.error)
                        }
                    }
                }
            }
        }
    }
}
