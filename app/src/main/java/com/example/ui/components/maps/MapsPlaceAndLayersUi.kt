package com.example.ui.components.maps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamRouteOption
import com.example.maps.MapStyleOption
import com.example.maps.MapThemeMode
import com.example.maps.MapsGeoMath
import com.example.maps.MapsPalette
import com.example.maps.PoiCategory

@Composable
fun MapsPlaceDetailCard(
    palette: MapsPalette,
    point: ShamMapPoint,
    myLocation: ShamMapPoint?,
    isFavorite: Boolean,
    canShareToShamChat: Boolean,
    onClose: () -> Unit,
    onDirections: () -> Unit,
    onQuickStart: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddStop: () -> Unit,
    onSavePin: (label: String, note: String) -> Unit,
    onDeletePin: (() -> Unit)?,
    onCallPhone: (String) -> Unit,
    onShareExternal: () -> Unit,
    onShareToChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPinDialog by remember(point.savedId, point.latitude, point.longitude) { mutableStateOf(false) }

    if (showPinDialog) {
        var labelText by remember(point) { mutableStateOf(point.label) }
        var noteText by remember(point) { mutableStateOf(point.note) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = palette.cardBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text(if (point.savedId != null) "تعديل الدبوس" else "حفظ دبوس محلياً") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = labelText,
                        onValueChange = { labelText = it },
                        label = { Text("الاسم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("maps_pin_label_input")
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("ملاحظة (اختياري)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePin(labelText, noteText)
                        showPinDialog = false
                    },
                    modifier = Modifier.testTag("maps_pin_save_confirm_btn")
                ) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("إلغاء") }
            }
        )
    }

    val category = PoiCategory.fromKey(point.categoryKey)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("maps_selected_place_card"),
        shape = RoundedCornerShape(24.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = point.label.ifBlank { "موقع محدد" },
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (category != null) {
                            Text(
                                text = category.arabicLabel,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .background(category.accentColor, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        } else if (point.isPin) {
                            Icon(Icons.Filled.PushPin, contentDescription = "دبوس", tint = palette.accent, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (point.address.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(point.address, color = palette.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (point.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("ملاحظة: ${point.note}", color = palette.accent, fontSize = 12.sp, maxLines = 2)
                    }
                    Spacer(Modifier.height(4.dp))
                    val metaParts = buildList {
                        if (myLocation != null) {
                            val d = MapsGeoMath.haversineMeters(myLocation.latitude, myLocation.longitude, point.latitude, point.longitude)
                            val b = MapsGeoMath.initialBearingDeg(myLocation.latitude, myLocation.longitude, point.latitude, point.longitude)
                            add("${MapsGeoMath.formatDistanceAr(d)} ${MapsGeoMath.formatBearingAr(b)}")
                        }
                        add(MapsGeoMath.formatCoords(point.latitude, point.longitude))
                    }
                    Text(metaParts.joinToString(" • "), color = palette.textSecondary, fontSize = 11.sp)
                    if (point.openingHours.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(point.openingHours, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("maps_place_close_btn")) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = palette.textSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Button(
                        onClick = onDirections,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                        modifier = Modifier.testTag("maps_directions_btn")
                    ) {
                        Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("الاتجاهات", fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    PlaceActionPill(palette, "maps_quick_start_btn", Icons.Filled.Navigation, "ابدأ") { onQuickStart() }
                }
                item {
                    PlaceActionPill(
                        palette = palette,
                        tag = "maps_toggle_favorite_btn",
                        icon = if (isFavorite) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        label = if (isFavorite) "محفوظ" else "حفظ",
                        highlighted = isFavorite,
                        onClick = onToggleFavorite
                    )
                }
                if (point.isPin) {
                    item {
                        PlaceActionPill(palette, "maps_edit_pin_btn", Icons.Filled.Edit, if (point.savedId != null) "تعديل الدبوس" else "حفظ الدبوس") {
                            showPinDialog = true
                        }
                    }
                    if (onDeletePin != null && point.savedId != null) {
                        item {
                            PlaceActionPill(palette, "maps_delete_pin_btn", Icons.Filled.Delete, "حذف") { onDeletePin() }
                        }
                    }
                }
                item {
                    PlaceActionPill(palette, "maps_add_stop_place_btn", Icons.Filled.AddLocationAlt, "إضافة محطة") { onAddStop() }
                }
                val phone = point.phone?.takeIf { it.isNotBlank() }
                if (phone != null) {
                    item {
                        PlaceActionPill(palette, "maps_call_btn", Icons.Filled.Call, "اتصال") { onCallPhone(phone) }
                    }
                }
                item {
                    PlaceActionPill(palette, "maps_share_external_btn", Icons.Filled.Share, "مشاركة") { onShareExternal() }
                }
                if (canShareToShamChat) {
                    item {
                        PlaceActionPill(palette, "maps_send_to_chat_btn", Icons.AutoMirrored.Filled.Chat, "Sham Chat") { onShareToChat() }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceActionPill(
    palette: MapsPalette,
    tag: String,
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) palette.chipSelectedBg else palette.cardElevated,
        border = BorderStroke(1.dp, if (highlighted) palette.accent else palette.cardBorder),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = if (highlighted) palette.accent else palette.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsLayersSheet(
    palette: MapsPalette,
    themeMode: MapThemeMode,
    mapStyle: MapStyleOption,
    offlineOnly: Boolean,
    onSelectTheme: (MapThemeMode) -> Unit,
    onSelectStyle: (MapStyleOption) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onOpenOfflineManager: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        modifier = Modifier.testTag("maps_layers_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("نوع الخريطة والمظهر", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ThemeChoiceCard(palette, "maps_theme_dark", "الوضع الليلي", Icons.Filled.DarkMode, themeMode == MapThemeMode.DARK, Modifier.weight(1f)) {
                    onSelectTheme(MapThemeMode.DARK)
                }
                ThemeChoiceCard(palette, "maps_theme_light", "الوضع النهاري", Icons.Filled.LightMode, themeMode == MapThemeMode.LIGHT, Modifier.weight(1f)) {
                    onSelectTheme(MapThemeMode.LIGHT)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("طبقات OpenStreetMap", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textSecondary)
            Spacer(Modifier.height(8.dp))
            val styles = MapStyleOption.entries
            styles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    row.forEach { opt ->
                        val sel = opt == mapStyle
                        Surface(
                            onClick = { onSelectStyle(opt) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (sel) palette.chipSelectedBg else palette.cardElevated,
                            border = BorderStroke(1.5.dp, if (sel) palette.accent else palette.cardBorder),
                            modifier = Modifier.weight(1f).testTag("maps_style_${opt.key}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(opt.arabicLabel, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(opt.descriptionAr, color = palette.textSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = palette.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.CloudOff, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("وضع عدم الاتصال فقط", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("استخدام الخرائط والطرق المنزّلة محلياً فقط", color = palette.textSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = offlineOnly,
                    onCheckedChange = onToggleOfflineOnly,
                    modifier = Modifier.testTag("maps_offline_only_switch")
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenOfflineManager,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.accent)
            ) {
                Icon(Icons.Filled.DownloadForOffline, contentDescription = null, tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("إدارة خرائط دون إنترنت", color = palette.textPrimary)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ThemeChoiceCard(
    palette: MapsPalette,
    tag: String,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.chipSelectedBg else palette.cardElevated,
        border = BorderStroke(1.5.dp, if (selected) palette.accent else palette.cardBorder),
        modifier = modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsRouteStepsSheet(
    palette: MapsPalette,
    route: ShamRouteOption,
    currentStepIndex: Int?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        contentColor = palette.textPrimary,
        modifier = Modifier.testTag("maps_steps_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Text("خطوات المسار (${route.durationText} • ${route.distanceText})", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Text(route.summary, fontSize = 12.sp, color = palette.textSecondary)
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(route.steps) { idx, st ->
                    val active = currentStepIndex == idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) palette.chipSelectedBg else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(maneuverIcon(st.maneuverType), contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(st.instruction, color = palette.textPrimary, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            val sub = listOf(st.distanceText, st.durationText).filter { it.isNotBlank() }.joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(sub, color = palette.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
