package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ShamCommandStep
import com.example.ui.components.ShamGlassCard
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamWarning
import com.example.utils.PhoneControlHelper
import com.example.viewmodel.MainAppViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneControlScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hwInfo = remember { PhoneControlHelper.getDeviceHardwareInfo(context) }
    val allApps = remember { PhoneControlHelper.getLaunchableApps(context) }
    var appFilter by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    val filteredApps = remember(allApps, appFilter) {
        if (appFilter.isBlank()) allApps
        else allApps.filter {
            it.appName.contains(appFilter, ignoreCase = true) ||
                it.packageName.contains(appFilter, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("phone_back_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
                }
                Text("إدارة الهاتف والتطبيقات", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
            }
        }

        item {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("معلومات الجهاز الفعلية", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                    Text("${hwInfo.manufacturer} ${hwInfo.model} • Android ${hwInfo.androidVersion} (API ${hwInfo.apiLevel})", color = ShamSilverBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Memory, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("RAM: ${hwInfo.availableRamMb}/${hwInfo.totalRamMb} MB", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Storage, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                String.format(Locale.US, "%.1f/%.1f GB", hwInfo.freeStorageGb, hwInfo.totalStorageGb),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (hwInfo.batteryPercent >= 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.BatteryStd, contentDescription = null, tint = ShamEmerald, modifier = Modifier.size(16.dp))
                                Text("${hwInfo.batteryPercent}%", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        item {
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختصارات إعدادات النظام", style = MaterialTheme.typography.titleMedium, color = ShamBlue)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_WIFI_SETTINGS) },
                            label = { Text("Wi-Fi") },
                            leadingIcon = { Icon(Icons.Outlined.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) },
                            label = { Text("البلوتوث") },
                            leadingIcon = { Icon(Icons.Outlined.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_DISPLAY_SETTINGS) },
                            label = { Text("الشاشة") },
                            leadingIcon = { Icon(Icons.Outlined.Brightness6, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_SOUND_SETTINGS) },
                            label = { Text("الصوت") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = { PhoneControlHelper.openSystemSettings(context, Settings.ACTION_SETTINGS) },
                            label = { Text("كل الإعدادات") },
                            leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    feedback?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = appFilter,
                onValueChange = { appFilter = it },
                label = { Text("بحث في التطبيقات المثبتة (${allApps.size})") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("phone_apps_search")
            )
        }

        items(filteredApps, key = { it.packageName }) { app ->
            ShamGlassCard(
                onClick = {
                    val ok = PhoneControlHelper.launchApp(context, app.packageName)
                    feedback = if (ok) "تم فتح ${app.appName}" else "تعذر فتح ${app.appName}"
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = "فتح ${app.appName}", tint = ShamEmerald)
                }
            }
        }
    }
}

@Composable
fun ShamCommandScreen(
    viewModel: MainAppViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plan by viewModel.commandPlan.collectAsStateWithLifecycle()
    val isBusy by viewModel.isCommandBusy.collectAsStateWithLifecycle()
    val error by viewModel.commandError.collectAsStateWithLifecycle()

    var goalInput by remember { mutableStateOf("") }
    var pendingConfirmStep by remember { mutableStateOf<ShamCommandStep?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("command_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("Sham Command — منسّق الوكلاء", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "اكتب هدفاً مركباً وسيقوم Sham Command بإنشاء وكلاء متخصصين (بحث، برمجة، تحليل، كتابة، تخطيط) وتنفيذ كل خطوة أمامك بشفافية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    label = { Text("الهدف المطلوب تنفيذه") },
                    placeholder = { Text("مثال: خطط لمشروع متجر إلكتروني مع خطة تسويق وبنية تقنية") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("command_goal_input")
                )
                Button(
                    onClick = { viewModel.createCommandPlan(goalInput) },
                    enabled = !isBusy && goalInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("command_create_plan_button")
                ) {
                    Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تحليل الهدف وإنشاء الخطة")
                }
                if (isBusy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ShamEmerald, strokeWidth = 2.dp)
                        Text("الوكلاء يعملون على طلبك…", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                    }
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        plan?.let { activePlan ->
            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ملخص الهدف:", style = MaterialTheme.typography.labelLarge, color = ShamBlue)
                    Text(activePlan.goalSummary, style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                }
            }

            activePlan.steps.forEach { step ->
                ShamGlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${step.stepIndex}. ${step.agentArabicTitle}",
                                style = MaterialTheme.typography.titleMedium,
                                color = ShamEmerald
                            )
                            Text(
                                step.status,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (step.status == "مكتمل") ShamEmerald else ShamBlue
                            )
                        }
                        Text(step.taskDescription, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                        if (step.requiresExternalApproval) {
                            Text(
                                "ملاحظة أمان: تتطلب هذه الخطوة موافقتك الصريحة قبل الإجراء الخارجي.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ShamWarning
                            )
                        }
                        if (step.output.isNotBlank()) {
                            Text(step.output, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        OutlinedButton(
                            onClick = {
                                if (step.requiresExternalApproval) {
                                    pendingConfirmStep = step
                                } else {
                                    viewModel.executeCommandStep(step.stepIndex, userApprovedExternal = true)
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("command_exec_step_${step.stepIndex}")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (step.status == "مكتمل") "إعادة تنفيذ الخطوة" else "تنفيذ الخطوة")
                        }
                    }
                }
            }
        }
    }

    pendingConfirmStep?.let { step ->
        AlertDialog(
            onDismissRequest = { pendingConfirmStep = null },
            title = { Text("تأكيد تنفيذ خطوة حساسة") },
            text = {
                Text("سيقوم ${step.agentArabicTitle} بتنفيذ:\n${step.taskDescription}\nهل توافق على المتابعة؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    val idx = step.stepIndex
                    pendingConfirmStep = null
                    viewModel.executeCommandStep(idx, userApprovedExternal = true)
                }) { Text("موافق، نفّذ") }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmStep = null }) { Text("إلغاء") }
            }
        )
    }
}
