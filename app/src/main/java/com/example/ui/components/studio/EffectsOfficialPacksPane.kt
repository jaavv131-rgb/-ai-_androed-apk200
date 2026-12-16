package com.example.ui.components.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.video.EffectCategory
import com.example.video.EffectPreset
import com.example.video.OfficialEffectPack
import kotlin.math.roundToInt

/**
 * CapCut-style inline tweak bar docked directly above the effects grid when tapping an active tile.
 */
@Composable
fun EffectsInlineAdjustBar(
    preset: EffectPreset,
    intensity: Float,
    speed: Float,
    durationMs: Long,
    tintHex: Long,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    canDeleteActiveLayer: Boolean,
    onIntensityChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDurationChange: (Long) -> Unit,
    onTintChange: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadOffline: () -> Unit,
    onDeleteActiveLayer: () -> Unit,
    onConfirm: () -> Unit,
    isEnglish: Boolean
) {
    Surface(
        color = StudioThemeTokens.CardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .border(1.dp, StudioThemeTokens.BrandGradient, RoundedCornerShape(14.dp))
            .testTag("effects_inline_adjust_bar")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isEnglish) "Adjust: ${preset.titleAr}" else "ضبط: ${preset.titleAr}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioThemeTokens.AccentPrimaryBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isEnglish) "Favorite" else "مفضلة",
                        tint = if (isFavorite) Color(0xFFEC4899) else ShamSilverMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onDownloadOffline) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Outlined.CheckCircle else Icons.Outlined.Download,
                        contentDescription = if (isEnglish) "Save offline" else "حفظ أوفلاين",
                        tint = if (isDownloaded) StudioThemeTokens.AccentPrimary else ShamSilverMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (canDeleteActiveLayer) {
                    IconButton(onClick = onDeleteActiveLayer, modifier = Modifier.testTag("effects_inline_delete_btn")) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = if (isEnglish) "Remove effect" else "حذف التأثير",
                            tint = StudioThemeTokens.Danger,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(onClick = onConfirm, modifier = Modifier.testTag("effects_inline_apply_btn")) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = if (isEnglish) "Done" else "تأكيد",
                        tint = StudioThemeTokens.AccentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StudioLabeledSlider(
                    label = if (isEnglish) "Intensity" else "الشدة",
                    valueText = "${(intensity * 100).roundToInt()}%",
                    value = intensity,
                    valueRange = 0.05f..1f,
                    onValueChange = onIntensityChange,
                    modifier = Modifier.weight(1f)
                )
                StudioLabeledSlider(
                    label = if (isEnglish) "Speed" else "السرعة",
                    valueText = "${String.format("%.1f", speed)}x",
                    value = speed,
                    valueRange = 0.25f..2.5f,
                    onValueChange = onSpeedChange,
                    modifier = Modifier.weight(1f)
                )
            }
            StudioLabeledSlider(
                label = if (isEnglish) "Duration" else "المدة",
                valueText = "${String.format("%.1f", durationMs / 1000f)}s",
                value = (durationMs / 1000f).coerceIn(0.5f, 15f),
                valueRange = 0.5f..15f,
                onValueChange = { onDurationChange((it * 1000L).toLong()) }
            )
            StudioColorSwatchRow(
                selectedHex = tintHex,
                onSelect = onTintChange
            )
        }
    }
}

/**
 * Official Licensed Pack Importer & transparent disclosure + Sham AI offline category cache packs.
 */
@Composable
fun EffectsOfficialPacksPane(
    officialPacks: List<OfficialEffectPack>,
    onlyOfficialMode: Boolean,
    downloadedPackKeys: Set<String>,
    downloadingPackKey: String?,
    onToggleOnlyOfficialMode: (Boolean) -> Unit,
    onPickOfficialZip: () -> Unit,
    onPickSingleAsset: () -> Unit,
    onDeleteOfficialPack: (String) -> Unit,
    onDownloadCategoryPack: (EffectCategory) -> Unit,
    isEnglish: Boolean
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // Honest licensing disclosure card
        item {
            Surface(
                color = StudioThemeTokens.CardBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioThemeTokens.CyanNeon.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .testTag("effects_official_disclosure_card")
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = StudioThemeTokens.CyanNeon,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isEnglish) "Licensing & Official Assets Notice" else "توضيح بشفافية حول الحزم الرسمية",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = StudioThemeTokens.CyanNeon
                        )
                        Text(
                            text = if (isEnglish) {
                                "Proprietary third-party editor assets are not pre-bundled due to copyright and licensing. You can import your own officially licensed .zip packs or single assets (.cube LUT, .png/.webp, .wav/.mp3, .json) locally for offline editing."
                            } else {
                                "الملفات والتأثيرات الحصرية التابعة لبرامج خارجية غير مضمّنة مسبقاً احتراماً لحقوق الملكية والترخيص. يمكنك استيراد حزمك الرسمية المرخّصة (.zip) أو أصولك المفردة (.cube و.png و.wav و.json) هنا وحفظها محلياً للعمل أوفلاين بالكامل."
                            },
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = ShamSilverBright
                        )
                    }
                }
            }
        }

        // Only official imported mode toggle
        item {
            Surface(
                color = StudioThemeTokens.TileBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEnglish) "Official Imported Packs Only" else "عرض الحزم الرسمية المستوردة فقط",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = if (isEnglish) "Hide Sham AI built-in procedural effects" else "إخفاء تأثيرات محرك Sham AI المدمج",
                            fontSize = 10.sp,
                            color = ShamSilverMuted
                        )
                    }
                    Switch(
                        checked = onlyOfficialMode,
                        onCheckedChange = onToggleOnlyOfficialMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ShamObsidian,
                            checkedTrackColor = StudioThemeTokens.AccentPrimary
                        ),
                        modifier = Modifier.testTag("effects_only_official_switch")
                    )
                }
            }
        }

        // Import buttons
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPickOfficialZip,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioThemeTokens.AccentPrimary,
                        contentColor = ShamObsidian
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("effects_import_official_zip_btn")
                ) {
                    Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isEnglish) "Import Pack (.zip)" else "استيراد حزمة رسمية (.zip)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onPickSingleAsset,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("effects_import_asset_btn")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = StudioThemeTokens.AccentSecondarySoft)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isEnglish) "Single Asset" else "استيراد أصل مفرد",
                        fontSize = 11.sp,
                        color = ShamSilverBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Imported Official Packs list
        if (officialPacks.isEmpty()) {
            item {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioThemeTokens.TileBg.copy(alpha = 0.6f))
                        .padding(14.dp)
                ) {
                    Text(
                        text = if (isEnglish) "No official packs imported yet." else "لم يتم استيراد أي حزمة رسمية بعد.",
                        fontSize = 11.sp,
                        color = ShamSilverMuted
                    )
                }
            }
        } else {
            items(officialPacks, key = { it.id }) { pack ->
                Surface(
                    color = StudioThemeTokens.TileBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioThemeTokens.CyanNeon.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .testTag("official_pack_card_${pack.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.Verified, contentDescription = null, tint = StudioThemeTokens.CyanNeon, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pack.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${pack.licenseNote} • ${pack.itemCount} ${if (isEnglish) "items" else "عنصر"} • SHA:${pack.sha256Short}",
                                fontSize = 10.sp,
                                color = ShamSilverMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onDeleteOfficialPack(pack.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = if (isEnglish) "Delete pack" else "حذف الحزمة", tint = StudioThemeTokens.Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Built-in Sham AI offline cache packs
        item {
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = StudioThemeTokens.DividerSubtle)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isEnglish) "Sham AI Built-in Engine (Offline Cache)" else "مكتبة Sham AI المدمجة (حفظ أوفلاين)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = StudioThemeTokens.AccentPrimaryBright
            )
        }

        items(EffectCategory.entries, key = { "pack_${it.key}" }) { cat ->
            val downloaded = cat.key in downloadedPackKeys
            val busy = downloadingPackKey == cat.key
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioThemeTokens.TileBg.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isEnglish) cat.englishTitle else cat.arabicTitle,
                    fontSize = 12.sp,
                    color = ShamSilverBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { if (!busy) onDownloadCategoryPack(cat) },
                    modifier = Modifier.testTag("effect_pack_download_${cat.key}")
                ) {
                    when {
                        busy -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioThemeTokens.AccentPrimary)
                        downloaded -> Icon(Icons.Outlined.CheckCircle, contentDescription = if (isEnglish) "Saved" else "محفوظ", tint = StudioThemeTokens.AccentPrimary, modifier = Modifier.size(19.dp))
                        else -> Icon(Icons.Outlined.Download, contentDescription = if (isEnglish) "Download pack" else "تحميل الحزمة", tint = ShamSilverMuted, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}
