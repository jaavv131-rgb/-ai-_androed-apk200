package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.maps.MapsBottomSheet
import com.example.maps.MapsPalette
import com.example.maps.MapsUiMode
import com.example.maps.PoiCategory
import com.example.ui.components.maps.MapsLayersSheet
import com.example.ui.components.maps.MapsNavigationBottomBar
import com.example.ui.components.maps.MapsNavigationSideControls
import com.example.ui.components.maps.MapsNavigationTopBanner
import com.example.ui.components.maps.MapsOfflineManagerSheet
import com.example.ui.components.maps.MapsPlaceDetailCard
import com.example.ui.components.maps.MapsRoutePlannerTopCard
import com.example.ui.components.maps.MapsRouteStepsSheet
import com.example.ui.components.maps.MapsRouteSummaryBottomCard
import com.example.ui.components.maps.MapsSavedAndHistorySheet
import com.example.ui.components.maps.MapsSearchOverlay
import com.example.ui.components.maps.ShamOsmMapCanvas
import com.example.viewmodel.ShamMapsViewModel
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

@Composable
fun ShamMapsScreen(
    viewModel: ShamMapsViewModel,
    canShareToShamChat: Boolean,
    onShareLocationToShamChat: (lat: Double, lng: Double, label: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiMode by viewModel.uiMode.collectAsStateWithLifecycle()
    val activeSheet by viewModel.activeSheet.collectAsStateWithLifecycle()
    val savedTab by viewModel.savedTab.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val mapStyle by viewModel.mapStyle.collectAsStateWithLifecycle()
    val offlineOnly by viewModel.offlineOnlyMode.collectAsStateWithLifecycle()
    val isNetworkConnected by viewModel.isNetworkConnected.collectAsStateWithLifecycle()
    val hasLocationPermission by viewModel.isLocationPermissionGranted.collectAsStateWithLifecycle()
    val cameraState by viewModel.cameraState.collectAsStateWithLifecycle()
    val visibleBounds by viewModel.visibleBounds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val localSuggestions by viewModel.localSuggestions.collectAsStateWithLifecycle()
    val activeCategory by viewModel.activeCategory.collectAsStateWithLifecycle()
    val nearbyPois by viewModel.nearbyPois.collectAsStateWithLifecycle()
    val selectedPlace by viewModel.selectedPlace.collectAsStateWithLifecycle()
    val droppedPin by viewModel.droppedPin.collectAsStateWithLifecycle()
    val myLocation by viewModel.myLocation.collectAsStateWithLifecycle()
    val myLocationAccuracyM by viewModel.myLocationAccuracyM.collectAsStateWithLifecycle()
    val myLocationBearingDeg by viewModel.myLocationBearingDeg.collectAsStateWithLifecycle()
    val waypoints by viewModel.waypoints.collectAsStateWithLifecycle()
    val editingWaypointIndex by viewModel.editingWaypointIndex.collectAsStateWithLifecycle()
    val isPickingOnMap by viewModel.isPickingWaypointOnMap.collectAsStateWithLifecycle()
    val travelMode by viewModel.travelMode.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val selectedRouteIndex by viewModel.selectedRouteIndex.collectAsStateWithLifecycle()
    val navigation by viewModel.navigation.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val pins by viewModel.pins.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val navHistory by viewModel.navHistory.collectAsStateWithLifecycle()
    val offlineRegions by viewModel.offlineRegions.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val cacheStats by viewModel.cacheStats.collectAsStateWithLifecycle()
    val offlineRoadPreviews by viewModel.offlineRoadPreviews.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val palette = remember(themeMode) { MapsPalette.forMode(themeMode) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onPermissionStatusChanged(granted)
        if (granted) viewModel.recenterOnMyLocation()
    }

    DisposableEffect(lifecycleOwner, hasLocationPermission, uiMode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.refreshNetworkState()
                    if (hasLocationPermission) {
                        viewModel.startLocationUpdates(uiMode == MapsUiMode.NAVIGATING)
                    }
                }
                Lifecycle.Event.ON_STOP -> viewModel.stopLocationUpdates()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopLocationUpdates()
        }
    }

    DisposableEffect(view, uiMode) {
        view.keepScreenOn = uiMode == MapsUiMode.NAVIGATING
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(4_000L)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler {
        when {
            activeSheet != MapsBottomSheet.NONE -> viewModel.closeSheet()
            isPickingOnMap -> viewModel.cancelPickWaypointOnMap()
            uiMode == MapsUiMode.SEARCH -> {
                if (editingWaypointIndex != null) viewModel.setUiMode(MapsUiMode.ROUTE_PLANNER)
                else viewModel.setUiMode(MapsUiMode.EXPLORE)
            }
            uiMode == MapsUiMode.NAVIGATING -> viewModel.stopNavigation()
            uiMode == MapsUiMode.ROUTE_PLANNER -> viewModel.closeRoutePlanner()
            selectedPlace != null -> viewModel.clearSelectedPlace()
            else -> onBack()
        }
    }

    val bottomScaleOffset = when {
        uiMode == MapsUiMode.NAVIGATING -> 118.dp
        uiMode == MapsUiMode.ROUTE_PLANNER -> 182.dp
        selectedPlace != null -> 208.dp
        else -> 98.dp
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("sham_maps_screen")
        ) {
            ShamOsmMapCanvas(
                tileCache = viewModel.tileCache,
                palette = palette,
                style = mapStyle,
                initialCamera = cameraState,
                cameraCommands = viewModel.cameraCommands,
                allowNetworkTiles = !offlineOnly && isNetworkConnected,
                uiMode = uiMode,
                nearbyPois = nearbyPois,
                favorites = favorites,
                pins = pins,
                selectedPlace = selectedPlace,
                droppedPin = droppedPin,
                waypoints = waypoints,
                routes = routes,
                selectedRouteIndex = selectedRouteIndex,
                myLocation = myLocation,
                myLocationAccuracyM = myLocationAccuracyM,
                myLocationBearingDeg = myLocationBearingDeg,
                offlineRoadPreviews = offlineRoadPreviews,
                bottomOverlayPadding = bottomScaleOffset,
                onCameraChanged = viewModel::onCameraChanged,
                onUserPan = viewModel::onUserPan,
                onMapTap = viewModel::onMapTap,
                onMapLongPress = viewModel::onMapLongPress,
                onSelectPoint = viewModel::selectPlace
            )

            // --- EXPLORE MODE ---
            if (uiMode == MapsUiMode.EXPLORE) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 8.dp)
                ) {
                    if (isPickingOnMap) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = palette.accent,
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("اضغط على الخريطة لتحديد الموقع", color = palette.onAccent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = viewModel::cancelPickWaypointOnMap) {
                                    Text("إلغاء", color = palette.onAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .testTag("maps_search_input"),
                            shape = RoundedCornerShape(28.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openSearch() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("maps_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.textPrimary)
                                }
                                Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = searchQuery.ifBlank { "ابحث هنا في خرائط Sham AI…" },
                                    color = if (searchQuery.isBlank()) palette.textSecondary else palette.textPrimary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                                    Spacer(Modifier.width(6.dp))
                                }
                                if (offlineOnly || !isNetworkConnected) {
                                    Icon(Icons.Filled.CloudOff, contentDescription = "دون إنترنت", tint = palette.warning, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                IconButton(
                                    onClick = viewModel::toggleThemeMode,
                                    modifier = Modifier.testTag("maps_quick_theme_btn")
                                ) {
                                    Icon(
                                        imageVector = if (themeMode.isDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = "تبديل الوضع الليلي والنهاري",
                                        tint = palette.accent
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(PoiCategory.entries, key = { it.key }) { cat ->
                                val selected = cat == activeCategory
                                Surface(
                                    onClick = { viewModel.selectCategory(cat) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (selected) palette.chipSelectedBg else palette.chipBg,
                                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.cardBorder),
                                    shadowElevation = 3.dp,
                                    modifier = Modifier.testTag("maps_cat_${cat.key}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(cat.icon, contentDescription = null, tint = if (selected) palette.accent else cat.accentColor, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(cat.arabicLabel, color = palette.textPrimary, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                        if (selected) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Filled.Close, contentDescription = "إلغاء الفلتر", tint = palette.accent, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating map controls (Layers, Compass, Zoom +/-)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 128.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapCircleButton(palette, "maps_layers_btn", Icons.Filled.Layers, "طبقات الخريطة والمظهر") {
                        viewModel.openSheet(MapsBottomSheet.LAYERS)
                    }
                    if (abs(cameraState.bearingDeg) > 1.5f) {
                        Surface(
                            onClick = viewModel::resetNorth,
                            shape = CircleShape,
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(48.dp).testTag("maps_compass_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Navigation, contentDescription = "إعادة الشمال للأعلى", tint = palette.danger, modifier = Modifier.size(22.dp).rotate(-cameraState.bearingDeg))
                            }
                        }
                    }
                    MapCircleButton(palette, "maps_zoom_in_btn", Icons.Filled.Add, "تكبير", onClick = viewModel::zoomIn)
                    MapCircleButton(palette, "maps_zoom_out_btn", Icons.Filled.Remove, "تصغير", onClick = viewModel::zoomOut)
                }

                // Bottom area: FABs + Place Detail Card or Explore Bottom Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.End).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MapCircleButton(
                            palette = palette,
                            tag = "maps_my_location_btn",
                            icon = Icons.Filled.MyLocation,
                            contentDesc = "موقعي الحالي",
                            iconTint = if (myLocation != null) palette.accent else palette.textPrimary
                        ) {
                            if (hasLocationPermission) {
                                viewModel.recenterOnMyLocation()
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        }
                        if (selectedPlace == null) {
                            Surface(
                                onClick = { viewModel.openRoutePlanner() },
                                shape = RoundedCornerShape(16.dp),
                                color = palette.accent,
                                shadowElevation = 6.dp,
                                modifier = Modifier.size(54.dp).testTag("maps_directions_fab")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Directions, contentDescription = "إنشاء مسار", tint = palette.onAccent, modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }

                    val place = selectedPlace
                    if (place != null) {
                        MapsPlaceDetailCard(
                            palette = palette,
                            point = place,
                            myLocation = myLocation,
                            isFavorite = favorites.any { abs(it.latitude - place.latitude) < 0.00035 && abs(it.longitude - place.longitude) < 0.00035 },
                            canShareToShamChat = canShareToShamChat,
                            onClose = viewModel::clearSelectedPlace,
                            onDirections = { viewModel.openRoutePlanner(destination = place, autoStart = false) },
                            onQuickStart = { viewModel.openRoutePlanner(destination = place, autoStart = true) },
                            onToggleFavorite = { viewModel.toggleFavorite(place) },
                            onAddStop = { viewModel.addStopToRoute(place) },
                            onSavePin = { lbl, note -> viewModel.savePin(place, lbl, note) },
                            onDeletePin = place.savedId?.let { id -> { viewModel.deleteSavedPlace(id) } },
                            onCallPhone = { phone ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                                }
                            },
                            onShareExternal = {
                                val url = String.format(
                                    Locale.US,
                                    "https://www.openstreetmap.org/?mlat=%.6f&mlon=%.6f#map=16/%.6f/%.6f",
                                    place.latitude, place.longitude, place.latitude, place.longitude
                                )
                                val text = "${place.label.ifBlank { "موقع" }}\n$url"
                                runCatching {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "مشاركة الموقع"))
                                }
                            },
                            onShareToChat = {
                                onShareLocationToShamChat(place.latitude, place.longitude, place.label.ifBlank { "موقع" })
                            }
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ExploreNavItem(palette, "maps_explore_tab_btn", Icons.Filled.Explore, "استكشاف", active = activeSheet == MapsBottomSheet.NONE) {
                                    viewModel.closeSheet()
                                }
                                ExploreNavItem(palette, "maps_saved_tab_btn", Icons.Filled.Bookmark, "المحفوظات", active = activeSheet == MapsBottomSheet.SAVED) {
                                    viewModel.openSheet(MapsBottomSheet.SAVED)
                                }
                                ExploreNavItem(palette, "maps_offline_tab_btn", Icons.Filled.DownloadForOffline, "دون إنترنت", active = activeSheet == MapsBottomSheet.OFFLINE) {
                                    viewModel.openSheet(MapsBottomSheet.OFFLINE)
                                }
                            }
                        }
                    }
                }
            }

            // --- ROUTE PLANNER MODE ---
            if (uiMode == MapsUiMode.ROUTE_PLANNER) {
                MapsRoutePlannerTopCard(
                    palette = palette,
                    waypoints = waypoints,
                    travelMode = travelMode,
                    canAddMore = waypoints.size < ShamMapsViewModel.MAX_WAYPOINTS,
                    onClose = viewModel::closeRoutePlanner,
                    onEditWaypoint = viewModel::beginEditWaypoint,
                    onRemoveWaypoint = viewModel::removeWaypoint,
                    onAddWaypoint = viewModel::addWaypoint,
                    onSwap = viewModel::swapOriginDestination,
                    onSelectMode = viewModel::selectTravelMode,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)
                )
                MapsRouteSummaryBottomCard(
                    palette = palette,
                    routes = routes,
                    selectedIndex = selectedRouteIndex,
                    isBusy = isBusy,
                    onSelectRoute = viewModel::selectRouteOption,
                    onCalculate = { viewModel.calculateRoutes(autoStartNavigation = false) },
                    onShowSteps = { viewModel.openSheet(MapsBottomSheet.STEPS) },
                    onStartNav = { viewModel.startNavigation(selectedRouteIndex) },
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)
                )
            }

            // --- ACTIVE NAVIGATION MODE ---
            val activeNav = navigation
            if (uiMode == MapsUiMode.NAVIGATING && activeNav != null) {
                MapsNavigationTopBanner(
                    palette = palette,
                    nav = activeNav,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)
                )
                MapsNavigationSideControls(
                    palette = palette,
                    nav = activeNav,
                    onToggleMute = viewModel::toggleVoiceMute,
                    onToggleHeading = viewModel::toggleHeadingUp,
                    onOverview = viewModel::showRouteOverview,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                )
                MapsNavigationBottomBar(
                    palette = palette,
                    nav = activeNav,
                    onRecenter = viewModel::recenterNavigation,
                    onShowSteps = { viewModel.openSheet(MapsBottomSheet.STEPS) },
                    onStop = viewModel::stopNavigation,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp)
                )
            }

            // --- FULLSCREEN SEARCH OVERLAY ---
            if (uiMode == MapsUiMode.SEARCH) {
                MapsSearchOverlay(
                    palette = palette,
                    query = searchQuery,
                    editingWaypointIndex = editingWaypointIndex,
                    isBusy = isBusy,
                    localSuggestions = localSuggestions,
                    searchResults = searchResults,
                    searchHistory = searchHistory,
                    favorites = favorites,
                    onQueryChange = viewModel::onSearchQueryChanged,
                    onSubmit = { viewModel.submitSearch() },
                    onClose = {
                        if (editingWaypointIndex != null) viewModel.setUiMode(MapsUiMode.ROUTE_PLANNER)
                        else viewModel.setUiMode(MapsUiMode.EXPLORE)
                    },
                    onSelectPoint = viewModel::selectSearchResult,
                    onSelectHistory = viewModel::selectHistoryItem,
                    onDeleteHistory = viewModel::deleteSearchHistory,
                    onClearHistory = viewModel::clearSearchHistory,
                    onUseCurrentLocation = viewModel::useCurrentLocationForEditingWaypoint,
                    onPickOnMap = viewModel::beginPickWaypointOnMap
                )
            }

            // --- STATUS TOAST PILL ---
            if (statusMessage != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (uiMode == MapsUiMode.EXPLORE) 124.dp else 188.dp, start = 20.dp, end = 20.dp)
                        .testTag("maps_status_toast"),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardElevated,
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusMessage.orEmpty(), color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f, fill = false))
                        IconButton(onClick = viewModel::clearStatusMessage) {
                            Icon(Icons.Filled.Close, contentDescription = "إغلاق الرسالة", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // --- MODAL BOTTOM SHEETS ---
            when (activeSheet) {
                MapsBottomSheet.LAYERS -> MapsLayersSheet(
                    palette = palette,
                    themeMode = themeMode,
                    mapStyle = mapStyle,
                    offlineOnly = offlineOnly,
                    onSelectTheme = viewModel::setThemeMode,
                    onSelectStyle = viewModel::setMapStyle,
                    onToggleOfflineOnly = viewModel::setOfflineOnlyMode,
                    onOpenOfflineManager = { viewModel.openSheet(MapsBottomSheet.OFFLINE) },
                    onDismiss = viewModel::closeSheet
                )
                MapsBottomSheet.SAVED -> MapsSavedAndHistorySheet(
                    palette = palette,
                    activeTab = savedTab,
                    favorites = favorites,
                    pins = pins,
                    searchHistory = searchHistory,
                    navHistory = navHistory,
                    onSelectTab = viewModel::setSavedTab,
                    onSelectPlace = {
                        viewModel.closeSheet()
                        viewModel.selectPlace(it)
                    },
                    onDeleteSaved = viewModel::deleteSavedPlace,
                    onDropPinAtCenter = viewModel::dropPinAtCenter,
                    onSelectSearchHistory = {
                        viewModel.closeSheet()
                        viewModel.selectHistoryItem(it)
                    },
                    onDeleteSearchHistory = viewModel::deleteSearchHistory,
                    onClearSearchHistory = viewModel::clearSearchHistory,
                    onReplayNav = viewModel::replayNavHistory,
                    onDeleteNavHistory = viewModel::deleteNavHistory,
                    onClearNavHistory = viewModel::clearNavHistory,
                    onDismiss = viewModel::closeSheet
                )
                MapsBottomSheet.OFFLINE -> MapsOfflineManagerSheet(
                    palette = palette,
                    visibleBounds = visibleBounds,
                    cacheStats = cacheStats,
                    downloadProgress = downloadProgress,
                    regions = offlineRegions,
                    onStartDownload = viewModel::downloadOfflineRegion,
                    onCancelDownload = viewModel::cancelOfflineDownload,
                    onFocusRegion = viewModel::focusOfflineRegion,
                    onDeleteRegion = viewModel::deleteOfflineRegion,
                    onClearTempCache = viewModel::clearTemporaryCache,
                    onDismiss = viewModel::closeSheet
                )
                MapsBottomSheet.STEPS -> {
                    val activeRoute = activeNav?.route ?: routes.getOrNull(selectedRouteIndex)
                    if (activeRoute != null) {
                        MapsRouteStepsSheet(
                            palette = palette,
                            route = activeRoute,
                            currentStepIndex = activeNav?.currentStepIndex,
                            onDismiss = viewModel::closeSheet
                        )
                    } else {
                        viewModel.closeSheet()
                    }
                }
                MapsBottomSheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun MapCircleButton(
    palette: MapsPalette,
    tag: String,
    icon: ImageVector,
    contentDesc: String,
    iconTint: Color = palette.textPrimary,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = 4.dp,
        modifier = Modifier.size(48.dp).testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDesc, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ExploreNavItem(
    palette: MapsPalette,
    tag: String,
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) palette.accent else palette.textSecondary, modifier = Modifier.size(20.dp))
        Text(label, color = if (active) palette.accent else palette.textSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
    }
}
