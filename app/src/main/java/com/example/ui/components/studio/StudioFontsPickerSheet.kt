package com.example.ui.components.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CustomFontStore
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.StudioFontCatalog
import com.example.ui.theme.StudioFontCategory
import java.io.File

/**
 * CapCut-style Font Picker Sheet spanning 11 font categories, 28 bundled offline Google Fonts,
 * live Arabic (with tashkeel) + English preview, search, favorites, and .ttf/.otf/.zip import.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioFontsPickerSheet(
    selectedFontKey: String,
    isEnglish: Boolean = false,
    onSelectFont: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var refreshTick by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<StudioFontCategory?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var customOnly by remember { mutableStateOf(false) }
    var favKeys by remember { mutableStateOf(StudioFontCatalog.getFavoriteKeys(context)) }
    var importNote by remember { mutableStateOf<String?>(null) }

    val allFonts = remember(refreshTick) { StudioFontCatalog.allFonts(context) }
    val filtered = remember(allFonts, query, selectedCategory, favoritesOnly, customOnly, favKeys) {
        StudioFontCatalog.filterFonts(allFonts, query, selectedCategory, favoritesOnly, customOnly, favKeys)
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            CustomFontStore.importFontUri(context, uri)
                .onSuccess { imported ->
                    refreshTick++
                    importNote = if (isEnglish) "Imported ${imported.displayName}" else "تم استيراد الخط: ${imported.displayName}"
                    onSelectFont(imported.fontKey)
                }
                .onFailure { err ->
                    importNote = err.localizedMessage ?: "تعذّر استيراد الخط."
                }
        }
    }
    val zipPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            CustomFontStore.importFontPackZip(context, uri)
                .onSuccess { list ->
                    refreshTick++
                    importNote = if (isEnglish) "Imported ${list.size} fonts from pack" else "تم استيراد ${list.size} خطوط من الحزمة (تعمل أوفلاين)"
                }
                .onFailure { err ->
                    importNote = err.localizedMessage ?: "تعذّر استيراد الحزمة."
                }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ShamSurfaceDark,
        contentColor = ShamSilverBright,
        modifier = Modifier.testTag("studio_fonts_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = if (isEnglish) "Fonts Library (${allFonts.size})" else "مكتبة الخطوط (${allFonts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ShamEmerald
                    )
                    Text(
                        text = if (isEnglish) "11 categories • All offline & RTL-ready" else "11 تصنيفاً • تعمل أوفلاين وتدعم التشكيل وRTL",
                        fontSize = 11.sp,
                        color = ShamSilverMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = ShamSilverBright)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { fontPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).testTag("fonts_import_ttf_btn")
                ) {
                    Icon(Icons.Outlined.UploadFile, null, Modifier.size(16.dp), tint = ShamEmerald)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isEnglish) "Import .ttf/.otf" else "استيراد خط", maxLines = 1, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { zipPackPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                    modifier = Modifier.weight(1f).testTag("fonts_import_zip_btn")
                ) {
                    Icon(Icons.Outlined.FolderZip, null, Modifier.size(16.dp), tint = ShamEmerald)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isEnglish) "Import ZIP Pack" else "حزمة ZIP", maxLines = 1, fontSize = 12.sp)
                }
            }
            importNote?.let { note ->
                Spacer(Modifier.height(4.dp))
                Text(note, fontSize = 11.sp, color = ShamEmerald)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (isEnglish) "Search Arabic or English fonts…" else "ابحث عن خط عربي أو إنجليزي…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ShamSilverMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("fonts_search_input")
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = !favoritesOnly && !customOnly && selectedCategory == null,
                        onClick = { favoritesOnly = false; customOnly = false; selectedCategory = null },
                        label = { Text(if (isEnglish) "All" else "الكل") }
                    )
                }
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly; customOnly = false },
                        label = { Text(if (isEnglish) "★ Fav (${favKeys.size})" else "★ المفضلة (${favKeys.size})") }
                    )
                }
                item {
                    val customCount = allFonts.count { it.isCustom }
                    FilterChip(
                        selected = customOnly,
                        onClick = { customOnly = !customOnly; favoritesOnly = false },
                        label = { Text(if (isEnglish) "Imported ($customCount)" else "المستوردة ($customCount)") }
                    )
                }
                items(StudioFontCategory.entries, key = { it.key }) { cat ->
                    FilterChip(
                        selected = !favoritesOnly && !customOnly && selectedCategory == cat,
                        onClick = { favoritesOnly = false; customOnly = false; selectedCategory = cat },
                        label = { Text(cat.label(isEnglish)) },
                        modifier = Modifier.testTag("font_cat_${cat.key}")
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        if (isEnglish) "No matching fonts found." else "لا توجد خطوط مطابقة.",
                        color = ShamSilverMuted
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(filtered, key = { it.key }) { entry ->
                        val isSelected = selectedFontKey.equals(entry.key, ignoreCase = true)
                        val isFav = entry.key in favKeys
                        val family = remember(entry.key) { StudioFontCatalog.resolveComposeFontFamily(entry.key) }
                        Surface(
                            color = if (isSelected) ShamEmerald.copy(alpha = 0.14f) else ShamObsidian,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) ShamEmerald else ShamEmerald.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectFont(entry.key); onDismiss() }
                                .testTag("font_item_${entry.key}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = entry.label(isEnglish),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) ShamEmerald else ShamSilverBright
                                        )
                                        Text(
                                            text = if (entry.isCustom) (if (isEnglish) "Custom" else "مستورد") else entry.category.label(isEnglish),
                                            fontSize = 10.sp,
                                            color = ShamSilverMuted
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = entry.defaultSample,
                                        fontFamily = family,
                                        fontSize = 17.sp,
                                        color = ShamSilverBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { favKeys = StudioFontCatalog.toggleFavorite(context, entry.key) }) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = if (isEnglish) "Favorite" else "مفضلة",
                                        tint = if (isFav) ShamEmerald else ShamSilverMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (entry.isCustom && entry.customFilePath != null) {
                                    IconButton(onClick = {
                                        CustomFontStore.deleteFont(context, File(entry.customFilePath).name)
                                        refreshTick++
                                    }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = if (isEnglish) "Delete font" else "حذف الخط",
                                            tint = StudioThemeTokens.Danger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
