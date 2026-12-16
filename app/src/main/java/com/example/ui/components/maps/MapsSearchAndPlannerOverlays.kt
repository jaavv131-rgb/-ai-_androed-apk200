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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamRouteOption
import com.example.data.remote.ShamTravelMode
import com.example.maps.ActiveNavigationState
import com.example.maps.ManeuverType
import com.example.maps.MapsGeoMath
import com.example.maps.MapsPalette
import com.example.maps.RouteWaypoint
import com.example.maps.data.MapSearchHistoryEntity
import kotlin.math.roundToInt

@Composable
fun MapsSearchOverlay(
    palette: MapsPalette,
    query: String,
    editingWaypointIndex: Int?,
    isBusy: Boolean,
    localSuggestions: List<ShamMapPoint>,
    searchResults: List<ShamMapPoint>,
    searchHistory: List<MapSearchHistoryEntity>,
    favorites: List<ShamMapPoint>,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    onSelectPoint: (ShamMapPoint) -> Unit,
    onSelectHistory: (MapSearchHistoryEntity) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onUseCurrentLocation: () -> Unit,
    onPickOnMap: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("maps_search_overlay"),
        color = palette.cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("maps_search_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.textPrimary)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = {
                        Text(
                            text = if (editingWaypointIndex != null) "ابحث عن نقطة أو عنوان للمسار…" else "ابحث عن مدينة أو شارع أو مكان…",
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.cardElevated,
                        unfocusedContainerColor = palette.cardElevated,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.cardBorder
                    ),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح", tint = palette.textSecondary)
                                }
                            }
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(end = 12.dp).size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.accent
                                )
                            } else {
                                IconButton(
                                    onClick = onSubmit,
                                    modifier = Modifier.testTag("maps_search_submit_btn")
                                ) {
                                    Icon(Icons.Filled.Search, contentDescription = "بحث", tint = palette.accent)
                                }
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("maps_search_input_overlay")
                )
            }

            if (editingWaypointIndex != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onUseCurrentLocation,
                        modifier = Modifier.weight(1f).testTag("maps_use_my_loc_btn"),
                        border = BorderStroke(1.dp, palette.cardBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("موقعي الحالي", color = palette.textPrimary, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickOnMap,
                        modifier = Modifier.weight(1f).testTag("maps_pick_on_map_btn"),
                        border = BorderStroke(1.dp, palette.cardBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اختر من الخريطة", color = palette.textPrimary, maxLines = 1)
                    }
                }
            }

            if (favorites.isNotEmpty() && searchResults.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favorites.take(8), key = { it.savedId ?: "${it.latitude}_${it.longitude}" }) { fav ->
                        Surface(
                            onClick = { onSelectPoint(fav) },
                            shape = RoundedCornerShape(20.dp),
                            color = palette.cardElevated,
                            border = BorderStroke(1.dp, palette.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(fav.label, color = palette.textPrimary, fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = palette.cardBorder)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (searchResults.isNotEmpty()) {
                    item {
                        Text(
                            "نتائج البحث",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    items(searchResults, key = { it.placeId ?: "${it.latitude}_${it.longitude}_${it.label}" }) { pt ->
                        SearchResultRow(palette, pt) { onSelectPoint(pt) }
                    }
                } else if (localSuggestions.isNotEmpty()) {
                    item {
                        Text(
                            "اقتراحات محلية محفوظة",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    items(localSuggestions, key = { it.placeId ?: it.savedId ?: "${it.latitude}_${it.longitude}" }) { pt ->
                        SearchResultRow(palette, pt) { onSelectPoint(pt) }
                    }
                } else if (searchHistory.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("عمليات البحث الأخيرة", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = onClearHistory) {
                                Text("مسح الكل", color = palette.danger, fontSize = 12.sp)
                            }
                        }
                    }
                    items(searchHistory, key = { it.id }) { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectHistory(h) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.query, color = palette.textPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (h.resultLabel.isNotBlank() && h.resultLabel != h.query) {
                                    Text(h.resultLabel, color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { onDeleteHistory(h.id) }) {
                                Icon(Icons.Filled.Close, contentDescription = "حذف", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            "أدخل اسم مدينة أو شارع أو مكان، أو إحداثيات مباشرة مثل: 33.5138, 36.2765",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(palette: MapsPalette, point: ShamMapPoint, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(point.label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (point.address.isNotBlank()) {
                Text(point.address, color = palette.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun MapsRoutePlannerTopCard(
    palette: MapsPalette,
    waypoints: List<RouteWaypoint>,
    travelMode: ShamTravelMode,
    canAddMore: Boolean,
    onClose: () -> Unit,
    onEditWaypoint: (Int) -> Unit,
    onRemoveWaypoint: (Int) -> Unit,
    onAddWaypoint: () -> Unit,
    onSwap: () -> Unit,
    onSelectMode: (ShamTravelMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("maps_route_planner_panel"),
        shape = RoundedCornerShape(22.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("maps_route_close_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "إغلاق المخطط", tint = palette.textPrimary)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    waypoints.forEachIndexed { idx, wp ->
                        val dotColor = when (idx) {
                            0 -> Color(0xFF00C853)
                            waypoints.lastIndex -> Color(0xFFEF4444)
                            else -> Color(0xFFF59E0B)
                        }
                        val placeholder = when (idx) {
                            0 -> "اختر نقطة الانطلاق"
                            waypoints.lastIndex -> "اختر الوجهة"
                            else -> "محطة توقف $idx"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                onClick = { onEditWaypoint(idx) },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.cardElevated,
                                border = BorderStroke(1.dp, palette.cardBorder),
                                modifier = Modifier.weight(1f).testTag("maps_waypoint_row_$idx")
                            ) {
                                val title = wp.displayTitle()
                                Text(
                                    text = title.ifBlank { placeholder },
                                    color = if (title.isBlank()) palette.textSecondary else palette.textPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                )
                            }
                            if (waypoints.size > 2 && idx != 0 && idx != waypoints.lastIndex) {
                                IconButton(
                                    onClick = { onRemoveWaypoint(idx) },
                                    modifier = Modifier.testTag("maps_remove_stop_$idx")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "حذف المحطة", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = onSwap, modifier = Modifier.testTag("maps_swap_waypoints_btn")) {
                    Icon(Icons.Filled.SwapVert, contentDescription = "تبديل البداية والوجهة", tint = palette.accent)
                }
            }

            if (canAddMore) {
                TextButton(
                    onClick = onAddWaypoint,
                    modifier = Modifier.padding(start = 42.dp).testTag("maps_add_stop_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة محطة توقف", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShamTravelMode.entries.forEach { mode ->
                    val selected = mode == travelMode
                    val icon = when (mode) {
                        ShamTravelMode.DRIVING -> Icons.Filled.DirectionsCar
                        ShamTravelMode.BICYCLING -> Icons.AutoMirrored.Rounded.DirectionsBike
                        ShamTravelMode.WALKING -> Icons.AutoMirrored.Rounded.DirectionsWalk
                    }
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) palette.chipSelectedBg else palette.cardElevated,
                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.cardBorder),
                        modifier = Modifier.weight(1f).testTag("maps_mode_${mode.apiValue}")
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = mode.arabicLabel, tint = if (selected) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(mode.arabicLabel, color = palette.textPrimary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MapsRouteSummaryBottomCard(
    palette: MapsPalette,
    routes: List<ShamRouteOption>,
    selectedIndex: Int,
    isBusy: Boolean,
    onSelectRoute: (Int) -> Unit,
    onCalculate: () -> Unit,
    onShowSteps: () -> Unit,
    onStartNav: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("maps_route_summary_card"),
        shape = RoundedCornerShape(22.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (isBusy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
                    Text("جاري حساب أفضل مسار…", color = palette.textPrimary, fontSize = 14.sp)
                }
                return@Column
            }

            val active = routes.getOrNull(selectedIndex)
            if (active == null) {
                Button(
                    onClick = onCalculate,
                    modifier = Modifier.fillMaxWidth().testTag("maps_calc_route_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Filled.Route, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("حساب المسار", fontWeight = FontWeight.Bold)
                }
                return@Column
            }

            if (routes.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    itemsIndexed(routes) { idx, opt ->
                        val sel = idx == selectedIndex
                        Surface(
                            onClick = { onSelectRoute(idx) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) palette.chipSelectedBg else palette.cardElevated,
                            border = BorderStroke(1.dp, if (sel) palette.accent else palette.cardBorder)
                        ) {
                            Text(
                                text = "${opt.labelAr} • ${opt.durationText}",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(active.durationText, color = palette.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("(${active.distanceText})", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        if (active.isOffline) {
                            Text(
                                "أوفلاين",
                                color = palette.onAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(palette.warning, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        "${active.summary} • الوصول ${MapsGeoMath.formatEtaAr(active.durationSeconds)}",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onStartNav,
                    modifier = Modifier.weight(1.3f).testTag("maps_start_nav_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ابدأ الملاحة", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShowSteps,
                    modifier = Modifier.weight(1f).testTag("maps_show_steps_btn"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("الخطوات", color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
fun MapsNavigationTopBanner(
    palette: MapsPalette,
    nav: ActiveNavigationState,
    modifier: Modifier = Modifier
) {
    val step = nav.currentStep
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .testTag("maps_nav_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (nav.hasArrived) Color(0xFF047857) else palette.navBannerBg)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = maneuverIcon(if (nav.hasArrived) ManeuverType.ARRIVE else step?.maneuverType ?: ManeuverType.STRAIGHT),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (!nav.hasArrived) {
                    Text(
                        text = MapsGeoMath.formatDistanceAr(nav.distanceToNextStepMeters),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = if (nav.hasArrived) "وصلت إلى وجهتك!" else step?.instruction.orEmpty().ifBlank { "تابع السير" },
                    color = Color.White.copy(alpha = 0.95f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (nav.isRerouting) {
            Text(
                "جاري إعادة حساب المسار…",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().background(Color(0xFFB45309)).padding(horizontal = 16.dp, vertical = 6.dp)
            )
        } else if (nav.nextStep != null && !nav.hasArrived) {
            Row(
                modifier = Modifier.fillMaxWidth().background(palette.navBannerSubBg).padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ثم", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(maneuverIcon(nav.nextStep!!.maneuverType), contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(nav.nextStep!!.instruction, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun MapsNavigationSideControls(
    palette: MapsPalette,
    nav: ActiveNavigationState,
    onToggleMute: () -> Unit,
    onToggleHeading: () -> Unit,
    onOverview: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NavMiniFab(palette, "maps_nav_mute_btn", if (nav.isVoiceMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "التوجيه الصوتي", onToggleMute)
        NavMiniFab(palette, "maps_nav_heading_btn", Icons.Filled.Explore, "اتجاه الخريطة", onToggleHeading, active = nav.isHeadingUp)
        NavMiniFab(palette, "maps_nav_overview_btn", Icons.Filled.Route, "نظرة عامة", onOverview)
    }
}

@Composable
private fun NavMiniFab(
    palette: MapsPalette,
    tag: String,
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    active: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) palette.chipSelectedBg else palette.cardBg,
        border = BorderStroke(1.dp, if (active) palette.accent else palette.cardBorder),
        shadowElevation = 4.dp,
        modifier = Modifier.size(48.dp).testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = if (active) palette.accent else palette.textPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun MapsNavigationBottomBar(
    palette: MapsPalette,
    nav: ActiveNavigationState,
    onRecenter: () -> Unit,
    onShowSteps: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!nav.isFollowingUser) {
            Surface(
                onClick = onRecenter,
                shape = RoundedCornerShape(24.dp),
                color = palette.cardBg,
                border = BorderStroke(1.dp, palette.accent),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("maps_nav_recenter_btn")
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة التوسيط", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("maps_nav_bottom_card"),
            shape = RoundedCornerShape(22.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (nav.hasArrived) "تم الوصول" else MapsGeoMath.formatDurationAr(nav.remainingDurationSeconds),
                        color = palette.accent,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${MapsGeoMath.formatDistanceAr(nav.remainingDistanceMeters)} • ${MapsGeoMath.formatEtaAr(nav.remainingDurationSeconds)}",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }
                if (nav.currentSpeedKmh >= 1f) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.cardElevated,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            "${nav.currentSpeedKmh.roundToInt()} كم/س",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                IconButton(onClick = onShowSteps) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "الخطوات", tint = palette.textPrimary)
                }
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("maps_end_nav_btn")
                ) {
                    Text("إنهاء", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

fun maneuverIcon(type: ManeuverType): ImageVector = when (type) {
    ManeuverType.DEPART -> Icons.Filled.Navigation
    ManeuverType.STRAIGHT -> Icons.Filled.Straight
    ManeuverType.SLIGHT_RIGHT -> Icons.Filled.TurnSlightRight
    ManeuverType.RIGHT -> Icons.Filled.TurnRight
    ManeuverType.SHARP_RIGHT -> Icons.Filled.TurnSharpRight
    ManeuverType.SLIGHT_LEFT -> Icons.Filled.TurnSlightLeft
    ManeuverType.LEFT -> Icons.Filled.TurnLeft
    ManeuverType.SHARP_LEFT -> Icons.Filled.TurnSharpLeft
    ManeuverType.UTURN -> Icons.Filled.UTurnLeft
    ManeuverType.ROUNDABOUT -> Icons.Filled.RoundaboutRight
    ManeuverType.MERGE -> Icons.Filled.MergeType
    ManeuverType.ARRIVE -> Icons.Filled.Flag
}
