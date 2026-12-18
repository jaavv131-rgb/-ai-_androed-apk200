package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.studio.StudioFontsPickerSheet
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.CustomFontStore
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.viewmodel.MainAppViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FontsAppearanceScreen(
    viewModel: MainAppViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val typo = settings.typography
    var importedFonts by remember { mutableStateOf(CustomFontStore.listFonts(context)) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var showStudioFontsSheet by remember { mutableStateOf(false) }

    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            CustomFontStore.importFontUri(context, uri)
                .onSuccess { added ->
                    importedFonts = CustomFontStore.listFonts(context)
                    importStatus = "تم استيراد «${added.displayName}» — متاح الآن في نصوص استوديو الفيديو."
                }
                .onFailure { err ->
                    importStatus = err.localizedMessage ?: "تعذر استيراد ملف الخط."
                }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("fonts_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = ShamSilverBright)
            }
            Text("الخطوط والمظهر", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
        }

        ShamGlassCard(modifier = Modifier.testTag("active_font_banner")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "الخط النشط حالياً: ${typo.selectedFont.arabicName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ShamEmerald
                )
                Text(
                    text = if (typo.applyToAllText) "مفعّل على كامل التطبيق والمحادثات والقوائم" else "الوضع الافتراضي (عناوين بالثلث ونصوص بالقاهرة)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamBlue
                )
                Text(
                    text = "معاينة مباشرة للنصوص: مرحباً بك في شام AI — تجربة قراءة عربية مريحة وفورية.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = ShamSilverBright,
                    modifier = Modifier.testTag("live_theme_body_sample")
                )
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.FontDownload, contentDescription = null, tint = ShamEmerald)
                    Text("تخصيص الخطوط العربية فوراً (بدون إنترنت)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("تطبيق خط الثلث على المحادثات", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                    Switch(
                        checked = typo.applyThuluthToChats,
                        onCheckedChange = { viewModel.setApplyThuluthToChats(it) },
                        modifier = Modifier.testTag("toggle_thuluth_chats")
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("تطبيق الخط المختار على كامل التطبيق", style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright, modifier = Modifier.weight(1f))
                    Switch(
                        checked = typo.applyToAllText,
                        onCheckedChange = { viewModel.setApplyFontToAll(it) },
                        modifier = Modifier.testTag("toggle_apply_font_all")
                    )
                }

                Text("حجم الخط: ${(typo.fontScale * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                Slider(
                    value = typo.fontScale,
                    onValueChange = { viewModel.setFontScale(it) },
                    valueRange = 0.85f..1.35f,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("سُمك الخط:", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(300 to "خفيف", 400 to "عادي", 500 to "متوسط", 700 to "عريض").forEach { (w, label) ->
                        FilterChip(
                            selected = typo.fontWeightLevel == w,
                            onClick = { viewModel.setFontWeightLevel(w) },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.restoreDefaultFont() },
                    modifier = Modifier.fillMaxWidth().testTag("restore_default_font_button")
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("استعادة الخط الافتراضي")
                }
            }
        }

        ShamGlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = ShamEmerald)
                    Text("استيراد خطوط مخصّصة (TTF / OTF)", style = MaterialTheme.typography.titleMedium, color = ShamEmerald)
                }
                Text(
                    "استورد ملفات خطوط عربية أو أجنبية من جهازك لتتوفر فوراً داخل محرر نصوص وعناوين استوديو الفيديو بدون إنترنت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ShamSilverMuted
                )
                OutlinedButton(
                    onClick = {
                        fontPicker.launch(
                            arrayOf(
                                "font/*",
                                "application/x-font-ttf",
                                "application/vnd.ms-opentype",
                                "application/octet-stream",
                                "*/*"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("import_custom_font_btn")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار ملف خط (.ttf / .otf)")
                }
                Button(
                    onClick = { showStudioFontsSheet = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                    modifier = Modifier.fillMaxWidth().testTag("open_studio_fonts_catalog_btn")
                ) {
                    Icon(Icons.Outlined.FontDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("مكتبة خطوط الاستوديو (+28 خطاً واستيراد ZIP)")
                }
                importStatus?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                }
                if (importedFonts.isEmpty()) {
                    Text("لا توجد خطوط مستوردة بعد.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                } else {
                    importedFonts.forEach { customFont ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(customFont.displayName, style = MaterialTheme.typography.bodyMedium, color = ShamSilverBright)
                                Text("متاح في نصوص استوديو الفيديو", style = MaterialTheme.typography.labelSmall, color = ShamBlue)
                            }
                            IconButton(
                                onClick = {
                                    CustomFontStore.deleteFont(context, customFont.id)
                                    importedFonts = CustomFontStore.listFonts(context)
                                    importStatus = "تم حذف «${customFont.displayName}»."
                                }
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الخط", tint = ShamError)
                            }
                        }
                    }
                }
            }
        }

        ArabicFontOption.entries.forEach { font ->
            val selected = typo.selectedFont == font && typo.applyToAllText
            val cardMod = (if (selected) {
                Modifier.border(1.5.dp, ShamEmerald, RoundedCornerShape(20.dp))
            } else Modifier).testTag("font_card_${font.key.lowercase()}")

            ShamGlassCard(
                modifier = cardMod,
                onClick = { viewModel.setFontOption(font) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = font.arabicName,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = font.toFontFamily()),
                                color = ShamEmerald
                            )
                            Text(font.styleSubtitle, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                        if (selected) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = "مُفعّل", tint = ShamEmerald)
                        } else {
                            Button(
                                onClick = { viewModel.setFontOption(font) },
                                colors = ButtonDefaults.buttonColors(containerColor = ShamBlue),
                                modifier = Modifier.testTag("font_apply_${font.key.lowercase()}")
                            ) { Text("تطبيق") }
                        }
                    }

                    Text(
                        text = font.samplePreview,
                        fontFamily = font.toFontFamily(),
                        fontWeight = when (typo.fontWeightLevel) {
                            300 -> FontWeight.Light
                            500 -> FontWeight.Medium
                            700 -> FontWeight.Bold
                            else -> FontWeight.Normal
                        },
                        fontSize = (18f * typo.fontScale).sp,
                        lineHeight = (18f * typo.fontScale * font.recommendedLineMultiplier).sp,
                        color = ShamSilverBright
                    )
                }
            }
        }
    }

    if (showStudioFontsSheet) {
        StudioFontsPickerSheet(
            selectedFontKey = typo.selectedFont.key,
            isEnglish = false,
            onSelectFont = { key ->
                ArabicFontOption.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let {
                    viewModel.setFontOption(it)
                }
                importedFonts = CustomFontStore.listFonts(context)
                importStatus = "الخط «$key» جاهز للاستخدام داخل نصوص استوديو المونتاج."
                showStudioFontsSheet = false
            },
            onDismiss = {
                importedFonts = CustomFontStore.listFonts(context)
                showStudioFontsSheet = false
            }
        )
    }
}
