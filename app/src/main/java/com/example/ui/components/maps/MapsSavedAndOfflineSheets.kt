package com.example.ui.components.maps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamTravelMode
import com.example.maps.BoundingBox
import com.example.maps.DefaultOfflineRegionPresets
import com.example.maps.MapsGeoMath
import com.example.maps.MapsPalette
import com.example.maps.OfflineCacheStats
import com.example.maps.OfflineDownloadProgress
import com.example.maps.SavedSheetTab
import com.example.maps.data.MapNavHistoryEntity
import com.example.maps.data.MapSearchHistoryEntity
import com.example.maps.data.OfflineMapRegionEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsSavedAndHistorySheet(
    palette: MapsPalette,
    activeTab: SavedSheetTab,
    favorites: List<ShamMapPoint>,
    pins: List<ShamMapPoint>,
    searchHistory: List<MapSearchHistoryEntity>,
    navHistory: List<MapNavHistoryEntity>,
    onSelectTab: (SavedSheetTab) -> Unit,
    onSelectPlace: (ShamMapPoint) -> Unit,
    onDeleteSaved: (String) -> Unit,
    onDropPinAtCenter: () -> Unit,
    onSelectSearchHistory: (MapSearchHistoryEntity) -> Unit,
    onDeleteSearchHistory: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onReplayNav: (MapNavHistoryEntity) -> Unit,
    onDeleteNavHistory: (String) -> Unit,
    onClearNavHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        modifier = Modifier.testTag("maps_saved_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Text("المحفوظات والسجل المحلي", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SavedSheetTab.entries) { tab ->
                    val sel = tab == activeTab
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (sel) palette.chipSelectedBg else palette.cardElevated,
                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.cardBorder),
                        modifier = Modifier.testTag("maps_saved_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.arabicLabel,
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = palette.cardBorder)

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 420.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                when (activeTab) {
                    SavedSheetTab.FAVORITES -> {
                        if (favorites.isEmpty()) {
                            item { EmptySheetHint(palette, "لا توجد أماكن مفضلة بعد. اضغط «حفظ» على أي موقع لإضافته هنا.") }
                        } else {
                            items(favorites, key = { it.savedId ?: "${it.latitude}_${it.longitude}" }) { pt ->
                                SavedPlaceRow(palette, pt, isPin = false, onClick = { onSelectPlace(pt) }, onDelete = { pt.savedId?.let(onDeleteSaved) })
                            }
                        }
                    }
                    SavedSheetTab.PINS -> {
                        item {
                            OutlinedButton(
                                onClick = onDropPinAtCenter,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("maps_drop_pin_center_btn"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, palette.accent)
                            ) {
                                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = palette.accent)
                                Spacer(Modifier.width(6.dp))
                                Text("إسقاط دبوس في مركز الخريطة", color = palette.textPrimary)
                            }
                        }
                        if (pins.isEmpty()) {
                            item { EmptySheetHint(palette, "اضغط مطولاً على أي نقطة في الخريطة لإضافة دبوس مخصص وحفظه.") }
                        } else {
                            items(pins, key = { it.savedId ?: "${it.latitude}_${it.longitude}" }) { pt ->
                                SavedPlaceRow(palette, pt, isPin = true, onClick = { onSelectPlace(pt) }, onDelete = { pt.savedId?.let(onDeleteSaved) })
                            }
                        }
                    }
                    SavedSheetTab.SEARCH_HISTORY -> {
                        if (searchHistory.isEmpty()) {
                            item { EmptySheetHint(palette, "سجل البحث المحلي فارغ.") }
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = onClearSearchHistory) { Text("مسح الكل", color = palette.danger) }
                                }
                            }
                            items(searchHistory, key = { it.id }) { h ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onSelectSearchHistory(h) }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.History, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(h.query, color = palette.textPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (h.resultLabel.isNotBlank()) {
                                            Text(h.resultLabel, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteSearchHistory(h.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = palette.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                    SavedSheetTab.NAV_HISTORY -> {
                        if (navHistory.isEmpty()) {
                            item { EmptySheetHint(palette, "لا توجد رحلات تنقل مسجلة محلياً بعد.") }
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = onClearNavHistory) { Text("مسح الكل", color = palette.danger) }
                                }
                            }
                            items(navHistory, key = { it.id }) { n ->
                                val modeLabel = ShamTravelMode.fromKey(n.travelMode).arabicLabel
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onReplayNav(n) }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Route, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("${n.originLabel} ← ${n.destLabel}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "$modeLabel • ${MapsGeoMath.formatDistanceAr(n.distanceMeters.toDouble())} • ${MapsGeoMath.formatDurationAr(n.durationSeconds)}",
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(onClick = { onDeleteNavHistory(n.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = palette.textSecondary)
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

@Composable
private fun SavedPlaceRow(
    palette: MapsPalette,
    point: ShamMapPoint,
    isPin: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isPin) Icons.Filled.PushPin else Icons.Filled.Star,
            contentDescription = null,
            tint = if (isPin) palette.accent else Color(0xFFF59E0B),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(point.label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(point.note.ifBlank { point.address }, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = palette.textSecondary)
        }
    }
}

@Composable
private fun EmptySheetHint(palette: MapsPalette, text: String) {
    Text(text, color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsOfflineManagerSheet(
    palette: MapsPalette,
    visibleBounds: BoundingBox,
    cacheStats: OfflineCacheStats,
    downloadProgress: OfflineDownloadProgress?,
    regions: List<OfflineMapRegionEntity>,
    onStartDownload: (name: String, bounds: BoundingBox, minZoom: Int, maxZoom: Int, includeData: Boolean) -> Unit,
    onCancelDownload: () -> Unit,
    onFocusRegion: (OfflineMapRegionEntity) -> Unit,
    onDeleteRegion: (String) -> Unit,
    onClearTempCache: () -> Unit,
    onDismiss: () -> Unit
) {
    var showConfigurator by remember { mutableStateOf(false) }
    var configName by remember { mutableStateOf("منطقتي") }
    var configBounds by remember { mutableStateOf(visibleBounds) }
    var configMaxZoom by remember { mutableIntStateOf(14) }
    var includeData by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        modifier = Modifier.testTag("maps_offline_sheet")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("خرائط دون إنترنت", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text("احفظ المناطق محلياً للتصفح والبحث والملاحة بدون اتصال بالإنترنت.", fontSize = 12.sp, color = palette.textSecondary)
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardElevated,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("المساحة المستخدمة: ${MapsGeoMath.formatBytesAr(cacheStats.totalBytes)}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("مناطق محفوظة: ${cacheStats.regionCount} • كاش مؤقت: ${MapsGeoMath.formatBytesAr(cacheStats.temporaryBytes)}", color = palette.textSecondary, fontSize = 11.sp)
                        }
                        IconButton(
                            onClick = onClearTempCache,
                            modifier = Modifier.testTag("maps_clear_temp_cache_btn")
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = "تنظيف الكاش المؤقت", tint = palette.accent)
                        }
                    }
                }
            }

            if (downloadProgress != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.chipSelectedBg,
                        border = BorderStroke(1.dp, palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("جاري تنزيل «${downloadProgress.regionName}»", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                TextButton(onClick = onCancelDownload) { Text("إلغاء", color = palette.danger) }
                            }
                            Text(downloadProgress.phaseLabelAr, color = palette.textSecondary, fontSize = 12.sp)
                            LinearProgressIndicator(
                                progress = { downloadProgress.fraction.coerceIn(0f, 1f) },
                                color = palette.accent,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        configName = "المنطقة الحالية"
                        configBounds = visibleBounds
                        configMaxZoom = 14
                        showConfigurator = !showConfigurator
                    },
                    modifier = Modifier.fillMaxWidth().testTag("maps_download_current_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("تنزيل المنطقة الظاهرة حالياً", fontWeight = FontWeight.Bold)
                }
            }

            if (showConfigurator) {
                item {
                    val est = MapsGeoMath.estimateDownload(configBounds, 10, configMaxZoom, includeData)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardElevated,
                        border = BorderStroke(1.dp, palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = configName,
                                onValueChange = { configName = it },
                                label = { Text("اسم المنطقة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("مستوى التفاصيل (التكبير)", color = palette.textSecondary, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(13 to "متوسط (10–13)", 14 to "عالٍ (10–14)", 15 to "دقيق (10–15)").forEach { (z, lbl) ->
                                    val sel = configMaxZoom == z
                                    Surface(
                                        onClick = { configMaxZoom = z },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (sel) palette.chipSelectedBg else palette.cardBg,
                                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.cardBorder),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(lbl, color = palette.textPrimary, fontSize = 11.sp, modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp), maxLines = 1)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("تضمين الأماكن وشبكة الطرق أوفلاين", color = palette.textPrimary, fontSize = 13.sp)
                                    Text("يمكّن البحث المحلي وحساب المسارات بدون إنترنت", color = palette.textSecondary, fontSize = 11.sp)
                                }
                                Switch(checked = includeData, onCheckedChange = { includeData = it })
                            }
                            Text(
                                text = "التقدير: ${est.tileCount} بلاطة • نحو ${MapsGeoMath.formatBytesAr(est.estimatedBytes)}",
                                color = if (est.exceedsLimit) palette.danger else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (est.exceedsLimit) {
                                Text(
                                    "تتجاوز المنطقة الحد الأقصى (${est.maxAllowedTiles} بلاطة). قرّب الخريطة أو اختر دقة أقل.",
                                    color = palette.danger,
                                    fontSize = 11.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { showConfigurator = false }, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                                Button(
                                    onClick = {
                                        onStartDownload(configName, configBounds, 10, configMaxZoom, includeData)
                                        showConfigurator = false
                                    },
                                    enabled = !est.exceedsLimit && downloadProgress == null,
                                    modifier = Modifier.weight(1f).testTag("maps_confirm_download_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                                ) { Text("بدء التنزيل") }
                            }
                        }
                    }
                }
            }

            item {
                Text("مدن جاهزة للتنزيل السريع", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DefaultOfflineRegionPresets, key = { it.id }) { preset ->
                        Surface(
                            onClick = {
                                configName = preset.nameAr
                                configBounds = preset.bounds
                                configMaxZoom = preset.defaultMaxZoom
                                showConfigurator = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.cardElevated,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            modifier = Modifier.testTag("maps_preset_${preset.id}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(preset.nameAr, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(preset.subtitleAr, color = palette.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = palette.cardBorder)
                Spacer(Modifier.height(4.dp))
                Text("المناطق المنزّلة (${regions.size})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            }

            if (regions.isEmpty()) {
                item { EmptySheetHint(palette, "لم تقم بتنزيل أي منطقة بعد. اختر مدينة من الأعلى أو نزّل المنطقة الظاهرة.") }
            } else {
                items(regions, key = { it.id }) { reg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardElevated,
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Map, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(reg.name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${reg.downloadedTiles} بلاطة • ${MapsGeoMath.formatBytesAr(reg.sizeBytes)} • ${reg.placesCount} مكان • ${reg.roadWaysCount} طريق",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2
                                )
                            }
                            IconButton(onClick = { onFocusRegion(reg) }) {
                                Icon(Icons.Filled.CenterFocusStrong, contentDescription = "عرض المنطقة", tint = palette.textPrimary)
                            }
                            IconButton(onClick = { onDeleteRegion(reg.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف المنطقة", tint = palette.danger)
                            }
                        }
                    }
                }
            }
        }
    }
}
