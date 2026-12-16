package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamMapsRepository
import com.example.data.remote.ShamRouteOption
import com.example.data.remote.ShamTravelMode
import com.example.di.ShamContainer
import com.example.maps.ActiveNavigationState
import com.example.maps.BoundingBox
import com.example.maps.GpsFix
import com.example.maps.MapCameraCommand
import com.example.maps.MapCameraState
import com.example.maps.MapStyleOption
import com.example.maps.MapThemeMode
import com.example.maps.MapsBottomSheet
import com.example.maps.MapsGeoMath
import com.example.maps.MapsLocationTracker
import com.example.maps.MapsUiMode
import com.example.maps.MapsVoiceAnnouncer
import com.example.maps.NavigationProgressTracker
import com.example.maps.OfflineCacheStats
import com.example.maps.OfflineDownloadProgress
import com.example.maps.OfflineRoadSegmentPreview
import com.example.maps.PoiCategory
import com.example.maps.RouteWaypoint
import com.example.maps.SavedSheetTab
import com.example.maps.TileCacheManager
import com.example.maps.data.MapNavHistoryEntity
import com.example.maps.data.MapSearchHistoryEntity
import com.example.maps.data.OfflineMapRegionEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.abs

class ShamMapsViewModel(
    private val container: ShamContainer
) : ViewModel() {

    private val repo: ShamMapsRepository = container.shamMapsRepository
    private val settingsStore = container.settingsStore
    private val locationTracker = MapsLocationTracker(container.appContext)
    private val voiceAnnouncer = MapsVoiceAnnouncer(container.appContext)
    private val navTracker = NavigationProgressTracker()

    val tileCache: TileCacheManager = repo.tileCache

    val favorites: StateFlow<List<ShamMapPoint>> = repo.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pins: StateFlow<List<ShamMapPoint>> = repo.pinsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val searchHistory: StateFlow<List<MapSearchHistoryEntity>> = repo.searchHistoryFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val navHistory: StateFlow<List<MapNavHistoryEntity>> = repo.navHistoryFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val offlineRegions: StateFlow<List<OfflineMapRegionEntity>> = repo.offlineRegionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _uiMode = MutableStateFlow(MapsUiMode.EXPLORE)
    val uiMode: StateFlow<MapsUiMode> = _uiMode.asStateFlow()

    private val _activeSheet = MutableStateFlow(MapsBottomSheet.NONE)
    val activeSheet: StateFlow<MapsBottomSheet> = _activeSheet.asStateFlow()

    private val _savedTab = MutableStateFlow(SavedSheetTab.FAVORITES)
    val savedTab: StateFlow<SavedSheetTab> = _savedTab.asStateFlow()

    private val _themeMode = MutableStateFlow(MapThemeMode.DARK)
    val themeMode: StateFlow<MapThemeMode> = _themeMode.asStateFlow()

    private val _mapStyle = MutableStateFlow(MapStyleOption.STANDARD)
    val mapStyle: StateFlow<MapStyleOption> = _mapStyle.asStateFlow()

    private val _offlineOnlyMode = MutableStateFlow(false)
    val offlineOnlyMode: StateFlow<Boolean> = _offlineOnlyMode.asStateFlow()

    private val _isNetworkConnected = MutableStateFlow(repo.isNetworkConnected())
    val isNetworkConnected: StateFlow<Boolean> = _isNetworkConnected.asStateFlow()

    private val _isLocationPermissionGranted = MutableStateFlow(locationTracker.hasLocationPermission())
    val isLocationPermissionGranted: StateFlow<Boolean> = _isLocationPermissionGranted.asStateFlow()

    private val _cameraState = MutableStateFlow(MapCameraState())
    val cameraState: StateFlow<MapCameraState> = _cameraState.asStateFlow()

    private val _cameraCommands = MutableSharedFlow<MapCameraCommand>(extraBufferCapacity = 16)
    val cameraCommands: SharedFlow<MapCameraCommand> = _cameraCommands.asSharedFlow()

    private val _visibleBounds = MutableStateFlow(BoundingBox(33.47, 36.22, 33.56, 36.34))
    val visibleBounds: StateFlow<BoundingBox> = _visibleBounds.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ShamMapPoint>>(emptyList())
    val searchResults: StateFlow<List<ShamMapPoint>> = _searchResults.asStateFlow()

    private val _localSuggestions = MutableStateFlow<List<ShamMapPoint>>(emptyList())
    val localSuggestions: StateFlow<List<ShamMapPoint>> = _localSuggestions.asStateFlow()

    private val _activeCategory = MutableStateFlow<PoiCategory?>(null)
    val activeCategory: StateFlow<PoiCategory?> = _activeCategory.asStateFlow()

    private val _nearbyPois = MutableStateFlow<List<ShamMapPoint>>(emptyList())
    val nearbyPois: StateFlow<List<ShamMapPoint>> = _nearbyPois.asStateFlow()

    private val _selectedPlace = MutableStateFlow<ShamMapPoint?>(null)
    val selectedPlace: StateFlow<ShamMapPoint?> = _selectedPlace.asStateFlow()

    private val _droppedPin = MutableStateFlow<ShamMapPoint?>(null)
    val droppedPin: StateFlow<ShamMapPoint?> = _droppedPin.asStateFlow()

    private val _myLocation = MutableStateFlow<ShamMapPoint?>(null)
    val myLocation: StateFlow<ShamMapPoint?> = _myLocation.asStateFlow()

    private val _myLocationAccuracyM = MutableStateFlow(25f)
    val myLocationAccuracyM: StateFlow<Float> = _myLocationAccuracyM.asStateFlow()

    private val _myLocationBearingDeg = MutableStateFlow<Float?>(null)
    val myLocationBearingDeg: StateFlow<Float?> = _myLocationBearingDeg.asStateFlow()

    private val _isFollowingUser = MutableStateFlow(false)
    val isFollowingUser: StateFlow<Boolean> = _isFollowingUser.asStateFlow()

    private val _waypoints = MutableStateFlow(defaultWaypoints())
    val waypoints: StateFlow<List<RouteWaypoint>> = _waypoints.asStateFlow()

    private val _editingWaypointIndex = MutableStateFlow<Int?>(null)
    val editingWaypointIndex: StateFlow<Int?> = _editingWaypointIndex.asStateFlow()

    private val _isPickingWaypointOnMap = MutableStateFlow(false)
    val isPickingWaypointOnMap: StateFlow<Boolean> = _isPickingWaypointOnMap.asStateFlow()

    private val _travelMode = MutableStateFlow(ShamTravelMode.DRIVING)
    val travelMode: StateFlow<ShamTravelMode> = _travelMode.asStateFlow()

    private val _routes = MutableStateFlow<List<ShamRouteOption>>(emptyList())
    val routes: StateFlow<List<ShamRouteOption>> = _routes.asStateFlow()

    private val _selectedRouteIndex = MutableStateFlow(0)
    val selectedRouteIndex: StateFlow<Int> = _selectedRouteIndex.asStateFlow()

    private val _navigation = MutableStateFlow<ActiveNavigationState?>(null)
    val navigation: StateFlow<ActiveNavigationState?> = _navigation.asStateFlow()

    private val _downloadProgress = MutableStateFlow<OfflineDownloadProgress?>(null)
    val downloadProgress: StateFlow<OfflineDownloadProgress?> = _downloadProgress.asStateFlow()

    private val _cacheStats = MutableStateFlow(OfflineCacheStats())
    val cacheStats: StateFlow<OfflineCacheStats> = _cacheStats.asStateFlow()

    private val _offlineRoadPreviews = MutableStateFlow<List<OfflineRoadSegmentPreview>>(emptyList())
    val offlineRoadPreviews: StateFlow<List<OfflineRoadSegmentPreview>> = _offlineRoadPreviews.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var suggestionJob: Job? = null
    private var previewJob: Job? = null
    private var downloadJob: Job? = null
    private var lastPreviewCenter: Pair<Double, Double>? = null

    init {
        viewModelScope.launch { repo.migrateLegacyFavoritesIfNeeded() }
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { s ->
                _themeMode.value = if (s.mapDarkMode) MapThemeMode.DARK else MapThemeMode.LIGHT
                _mapStyle.value = MapStyleOption.fromKey(s.mapStyleKey)
                _offlineOnlyMode.value = s.mapOfflineOnly
            }
        }
        refreshCacheStats()
    }

    private fun defaultWaypoints(): List<RouteWaypoint> = listOf(
        RouteWaypoint(isCurrentLocation = true, point = _myLocation.value),
        RouteWaypoint(isCurrentLocation = false, point = null)
    )

    fun refreshNetworkState() {
        _isNetworkConnected.value = repo.isNetworkConnected()
    }

    fun onPermissionStatusChanged(granted: Boolean) {
        _isLocationPermissionGranted.value = granted
        if (granted) {
            startLocationUpdates(_navigation.value != null)
            refreshCurrentLocation()
        } else {
            stopLocationUpdates()
        }
    }

    fun setUiMode(mode: MapsUiMode) {
        _uiMode.value = mode
        if (mode != MapsUiMode.SEARCH) {
            _editingWaypointIndex.value = if (mode == MapsUiMode.EXPLORE && _isPickingWaypointOnMap.value) {
                _editingWaypointIndex.value
            } else null
        }
    }

    fun openSearch() {
        _editingWaypointIndex.value = null
        _isPickingWaypointOnMap.value = false
        _uiMode.value = MapsUiMode.SEARCH
    }

    fun openSheet(sheet: MapsBottomSheet) {
        _activeSheet.value = sheet
        if (sheet == MapsBottomSheet.OFFLINE) refreshCacheStats()
    }

    fun closeSheet() {
        _activeSheet.value = MapsBottomSheet.NONE
    }

    fun setSavedTab(tab: SavedSheetTab) {
        _savedTab.value = tab
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setThemeMode(mode: MapThemeMode) {
        _themeMode.value = mode
        viewModelScope.launch { settingsStore.setMapDarkMode(mode.isDark) }
    }

    fun toggleThemeMode() {
        setThemeMode(if (_themeMode.value.isDark) MapThemeMode.LIGHT else MapThemeMode.DARK)
    }

    fun setMapStyle(style: MapStyleOption) {
        _mapStyle.value = style
        viewModelScope.launch { settingsStore.setMapStyleKey(style.key) }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        _offlineOnlyMode.value = enabled
        viewModelScope.launch { settingsStore.setMapOfflineOnly(enabled) }
        if (enabled) maybeRefreshOfflineRoadPreviews(_cameraState.value, _visibleBounds.value)
    }

    fun focusExternalLocation(lat: Double, lng: Double, label: String) {
        val pt = ShamMapPoint(
            latitude = lat,
            longitude = lng,
            label = label.ifBlank { "موقع مشارك" },
            address = MapsGeoMath.formatCoords(lat, lng)
        )
        _selectedPlace.value = pt
        _droppedPin.value = pt
        _uiMode.value = MapsUiMode.EXPLORE
        _activeSheet.value = MapsBottomSheet.NONE
        _isFollowingUser.value = false
        _cameraCommands.tryEmit(MapCameraCommand.MoveTo(lat, lng, 16f, 0f))
    }

    fun onCameraChanged(camera: MapCameraState, bounds: BoundingBox) {
        _cameraState.value = camera
        _visibleBounds.value = bounds
        maybeRefreshOfflineRoadPreviews(camera, bounds)
    }

    private fun maybeRefreshOfflineRoadPreviews(camera: MapCameraState, bounds: BoundingBox) {
        val isOffline = _offlineOnlyMode.value || !_isNetworkConnected.value
        if (!isOffline || camera.zoom < 12f || offlineRegions.value.none { it.status == "READY" && it.roadNodesCount > 1 }) {
            if (_offlineRoadPreviews.value.isNotEmpty()) _offlineRoadPreviews.value = emptyList()
            return
        }
        val prev = lastPreviewCenter
        if (prev != null && MapsGeoMath.haversineMeters(prev.first, prev.second, camera.centerLat, camera.centerLng) < 400.0) {
            return
        }
        lastPreviewCenter = camera.centerLat to camera.centerLng
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(250L)
            _offlineRoadPreviews.value = repo.loadRoadPreviewsForBounds(bounds)
        }
    }

    fun onUserPan() {
        _isFollowingUser.value = false
        _navigation.value?.let { nav ->
            if (nav.isFollowingUser) _navigation.value = nav.copy(isFollowingUser = false)
        }
    }

    fun zoomIn() { _cameraCommands.tryEmit(MapCameraCommand.ZoomIn) }
    fun zoomOut() { _cameraCommands.tryEmit(MapCameraCommand.ZoomOut) }
    fun resetNorth() { _cameraCommands.tryEmit(MapCameraCommand.ResetNorth) }

    fun recenterOnMyLocation() {
        val loc = _myLocation.value
        if (loc != null) {
            _isFollowingUser.value = true
            _cameraCommands.tryEmit(MapCameraCommand.MoveTo(loc.latitude, loc.longitude, 16f))
        }
        refreshCurrentLocation { resolved ->
            _isFollowingUser.value = true
            _cameraCommands.tryEmit(MapCameraCommand.MoveTo(resolved.latitude, resolved.longitude, 16f))
        }
    }

    // --- Search & Categories ---

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        suggestionJob?.cancel()
        if (query.trim().length < 2) {
            _localSuggestions.value = emptyList()
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(180L)
            _localSuggestions.value = repo.searchLocal(query)
        }
    }

    fun submitSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchQuery.value).trim()
        if (q.isBlank()) {
            _statusMessage.value = "اكتب اسم مدينة أو شارع أو مكان للبحث."
            return
        }
        _searchQuery.value = q
        refreshNetworkState()
        viewModelScope.launch {
            _isBusy.value = true
            val cam = _cameraState.value
            val result = repo.searchPlaces(
                query = q,
                biasBounds = _visibleBounds.value,
                biasLat = _myLocation.value?.latitude ?: cam.centerLat,
                biasLng = _myLocation.value?.longitude ?: cam.centerLng,
                offlineOnly = _offlineOnlyMode.value
            )
            _isBusy.value = false
            result.onSuccess { list ->
                _searchResults.value = list
                repo.recordSearch(q, list.firstOrNull())
                if (list.isEmpty()) {
                    _statusMessage.value = if (_offlineOnlyMode.value || !_isNetworkConnected.value) {
                        "لا توجد نتائج محلية مطابقة. نزّل خريطة المنطقة أو اتصل بالإنترنت."
                    } else {
                        "لم يتم العثور على نتائج مطابقة لـ «$q»."
                    }
                } else if (list.size == 1 && ShamMapsRepository.parseLocationCoordinates(q) != null) {
                    selectSearchResult(list.first())
                }
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "تعذر إتمام البحث حالياً."
            }
        }
    }

    fun selectSearchResult(point: ShamMapPoint) {
        val editIdx = _editingWaypointIndex.value
        viewModelScope.launch {
            if (_searchQuery.value.isNotBlank()) repo.recordSearch(_searchQuery.value, point)
        }
        if (editIdx != null) {
            setWaypointPoint(editIdx, point, isCurrent = false)
            _editingWaypointIndex.value = null
            _searchQuery.value = ""
            _searchResults.value = emptyList()
            _uiMode.value = MapsUiMode.ROUTE_PLANNER
            maybeAutoCalculateRoutes()
            return
        }
        _selectedPlace.value = point
        _droppedPin.value = if (point.isPin) point else null
        _uiMode.value = MapsUiMode.EXPLORE
        _activeSheet.value = MapsBottomSheet.NONE
        _isFollowingUser.value = false
        _cameraCommands.tryEmit(MapCameraCommand.MoveTo(point.latitude, point.longitude, 16f))
    }

    fun selectHistoryItem(item: MapSearchHistoryEntity) {
        if (item.latitude != null && item.longitude != null && item.resultLabel.isNotBlank()) {
            selectSearchResult(
                ShamMapPoint(
                    latitude = item.latitude,
                    longitude = item.longitude,
                    label = item.resultLabel,
                    address = MapsGeoMath.formatCoords(item.latitude, item.longitude)
                )
            )
        } else {
            submitSearch(item.query)
        }
    }

    fun deleteSearchHistory(id: String) { viewModelScope.launch { repo.deleteSearchHistory(id) } }
    fun clearSearchHistory() { viewModelScope.launch { repo.clearSearchHistory() } }

    fun selectCategory(category: PoiCategory) {
        if (_activeCategory.value == category) {
            clearCategory()
            return
        }
        _activeCategory.value = category
        refreshNetworkState()
        val cam = _cameraState.value
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.searchNearbyCategory(
                category = category,
                centerLat = cam.centerLat,
                centerLng = cam.centerLng,
                radiusMeters = if (cam.zoom >= 14f) 2500 else 5000,
                offlineOnly = _offlineOnlyMode.value
            )
            _isBusy.value = false
            res.onSuccess { list ->
                _nearbyPois.value = list
                if (list.isEmpty()) {
                    _statusMessage.value = "لا توجد «${category.arabicLabel}» مسجلة في هذه المنطقة حالياً."
                }
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "تعذر تحميل الأماكن القريبة."
            }
        }
    }

    fun clearCategory() {
        _activeCategory.value = null
        _nearbyPois.value = emptyList()
    }

    // --- Places & Pins ---

    fun selectPlace(point: ShamMapPoint) {
        _selectedPlace.value = point
        _isFollowingUser.value = false
        _cameraCommands.tryEmit(MapCameraCommand.MoveTo(point.latitude, point.longitude))
    }

    fun clearSelectedPlace() {
        _selectedPlace.value = null
        _droppedPin.value = null
    }

    fun onMapTap(lat: Double, lng: Double) {
        if (_isPickingWaypointOnMap.value) {
            assignPickedWaypoint(lat, lng)
            return
        }
        if (_selectedPlace.value != null && _uiMode.value == MapsUiMode.EXPLORE) {
            clearSelectedPlace()
        }
    }

    fun onMapLongPress(lat: Double, lng: Double) {
        if (_isPickingWaypointOnMap.value) {
            assignPickedWaypoint(lat, lng)
            return
        }
        if (_uiMode.value == MapsUiMode.NAVIGATING) return
        val temp = ShamMapPoint(
            latitude = lat,
            longitude = lng,
            label = "دبوس على الخريطة",
            address = MapsGeoMath.formatCoords(lat, lng),
            isPin = true
        )
        _droppedPin.value = temp
        _selectedPlace.value = temp
        _isFollowingUser.value = false
        _cameraCommands.tryEmit(MapCameraCommand.MoveTo(lat, lng))
        viewModelScope.launch {
            val resolved = repo.reverseGeocode(lat, lng, offlineOnly = _offlineOnlyMode.value)
            val enriched = resolved.copy(isPin = true)
            if (_droppedPin.value?.latitude == lat && _droppedPin.value?.longitude == lng) {
                _droppedPin.value = enriched
                _selectedPlace.value = enriched
            }
        }
    }

    fun dropPinAtCenter() {
        val cam = _cameraState.value
        closeSheet()
        onMapLongPress(cam.centerLat, cam.centerLng)
    }

    private fun assignPickedWaypoint(lat: Double, lng: Double) {
        val idx = _editingWaypointIndex.value ?: return
        val placeholder = ShamMapPoint(
            latitude = lat,
            longitude = lng,
            label = MapsGeoMath.formatCoords(lat, lng),
            address = MapsGeoMath.formatCoords(lat, lng)
        )
        setWaypointPoint(idx, placeholder, isCurrent = false)
        _isPickingWaypointOnMap.value = false
        _editingWaypointIndex.value = null
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
        maybeAutoCalculateRoutes()
        viewModelScope.launch {
            val resolved = repo.reverseGeocode(lat, lng, offlineOnly = _offlineOnlyMode.value)
            setWaypointPoint(idx, resolved, isCurrent = false)
        }
    }

    fun isFavorite(point: ShamMapPoint): Boolean = favorites.value.any {
        abs(it.latitude - point.latitude) < 0.00035 && abs(it.longitude - point.longitude) < 0.00035
    }

    fun toggleFavorite(point: ShamMapPoint) {
        viewModelScope.launch {
            val nowFav = repo.toggleFavorite(point)
            _statusMessage.value = if (nowFav) "تم الحفظ في المفضلة." else "تمت الإزالة من المفضلة."
        }
    }

    fun savePin(point: ShamMapPoint, label: String, note: String) {
        viewModelScope.launch {
            val saved = repo.saveOrUpdatePin(
                latitude = point.latitude,
                longitude = point.longitude,
                label = label,
                address = point.address,
                note = note,
                existingId = point.savedId
            )
            _selectedPlace.value = saved
            _droppedPin.value = null
            _statusMessage.value = "تم حفظ الدبوس محلياً."
        }
    }

    fun deleteSavedPlace(id: String) {
        viewModelScope.launch {
            repo.deleteSavedPlace(id)
            if (_selectedPlace.value?.savedId == id) _selectedPlace.value = null
            _statusMessage.value = "تم حذف الموقع."
        }
    }

    // --- Multi-Stop Route Planner ---

    fun openRoutePlanner(destination: ShamMapPoint? = null, autoStart: Boolean = false) {
        _activeSheet.value = MapsBottomSheet.NONE
        _isPickingWaypointOnMap.value = false
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
        val current = _waypoints.value.toMutableList()
        if (current.size < 2) {
            current.clear()
            current.addAll(defaultWaypoints())
        }
        if (destination != null) {
            current[0] = RouteWaypoint(isCurrentLocation = true, point = _myLocation.value)
            current[current.lastIndex] = RouteWaypoint(isCurrentLocation = false, point = destination)
            while (current.size > 2) current.removeAt(1)
            _waypoints.value = current
            calculateRoutes(autoStartNavigation = autoStart)
        } else {
            _waypoints.value = current
        }
    }

    fun addStopToRoute(point: ShamMapPoint) {
        val current = _waypoints.value.toMutableList()
        if (current.size >= MAX_WAYPOINTS) {
            _statusMessage.value = "الحد الأقصى هو $MAX_WAYPOINTS نقاط في المسار الواحد."
            return
        }
        if (current.last().point == null) {
            current[current.lastIndex] = RouteWaypoint(point = point)
        } else {
            current.add(current.lastIndex, RouteWaypoint(point = point))
        }
        _waypoints.value = current
        _selectedPlace.value = null
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
        maybeAutoCalculateRoutes()
    }

    fun addWaypoint() {
        val current = _waypoints.value.toMutableList()
        if (current.size >= MAX_WAYPOINTS) return
        current.add(current.lastIndex, RouteWaypoint())
        _waypoints.value = current
    }

    fun removeWaypoint(index: Int) {
        val current = _waypoints.value.toMutableList()
        if (current.size <= 2 || index !in current.indices) return
        current.removeAt(index)
        _waypoints.value = current
        maybeAutoCalculateRoutes()
    }

    fun swapOriginDestination() {
        val current = _waypoints.value.toMutableList()
        if (current.size < 2) return
        val first = current.first()
        current[0] = current.last()
        current[current.lastIndex] = first
        _waypoints.value = current
        maybeAutoCalculateRoutes()
    }

    fun beginEditWaypoint(index: Int) {
        _editingWaypointIndex.value = index
        _isPickingWaypointOnMap.value = false
        _searchQuery.value = _waypoints.value.getOrNull(index)?.displayTitle().orEmpty().takeIf { it != "موقعي الحالي" }.orEmpty()
        _searchResults.value = emptyList()
        _uiMode.value = MapsUiMode.SEARCH
    }

    fun beginPickWaypointOnMap() {
        _isPickingWaypointOnMap.value = true
        _uiMode.value = MapsUiMode.EXPLORE
        _statusMessage.value = "اضغط على أي موقع على الخريطة لتحديد المحطة."
    }

    fun cancelPickWaypointOnMap() {
        _isPickingWaypointOnMap.value = false
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
    }

    fun useCurrentLocationForEditingWaypoint() {
        val idx = _editingWaypointIndex.value ?: return
        val current = _waypoints.value.toMutableList()
        if (idx in current.indices) {
            current[idx] = RouteWaypoint(isCurrentLocation = true, point = _myLocation.value)
            _waypoints.value = current
        }
        _editingWaypointIndex.value = null
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
        maybeAutoCalculateRoutes()
    }

    fun setWaypointPoint(index: Int, point: ShamMapPoint?, isCurrent: Boolean = false) {
        val current = _waypoints.value.toMutableList()
        if (index !in current.indices) return
        current[index] = current[index].copy(isCurrentLocation = isCurrent, point = point)
        _waypoints.value = current
    }

    fun selectTravelMode(mode: ShamTravelMode) {
        if (_travelMode.value == mode) return
        _travelMode.value = mode
        if (_routes.value.isNotEmpty() || _uiMode.value == MapsUiMode.ROUTE_PLANNER) {
            maybeAutoCalculateRoutes()
        }
    }

    fun selectRouteOption(index: Int) {
        if (index !in _routes.value.indices) return
        _selectedRouteIndex.value = index
    }

    fun closeRoutePlanner() {
        _routes.value = emptyList()
        _selectedRouteIndex.value = 0
        _editingWaypointIndex.value = null
        _isPickingWaypointOnMap.value = false
        _uiMode.value = MapsUiMode.EXPLORE
    }

    private fun resolvedWaypoints(): List<ShamMapPoint>? {
        val resolved = _waypoints.value.map { wp ->
            if (wp.isCurrentLocation) {
                _myLocation.value ?: wp.point ?: return null
            } else {
                wp.point ?: return null
            }
        }
        return if (resolved.size >= 2) resolved else null
    }

    private fun maybeAutoCalculateRoutes() {
        if (resolvedWaypoints() != null) calculateRoutes(autoStartNavigation = false)
    }

    fun calculateRoutes(autoStartNavigation: Boolean = false) {
        val pts = resolvedWaypoints()
        if (pts == null) {
            if (_waypoints.value.any { it.isCurrentLocation } && _myLocation.value == null) {
                refreshCurrentLocation {
                    if (resolvedWaypoints() != null) calculateRoutes(autoStartNavigation)
                }
                _statusMessage.value = "حدّد نقطة البداية (أو فعّل GPS) والوجهة أولاً."
            } else {
                _statusMessage.value = "اختر جميع نقاط المسار أولاً."
            }
            return
        }
        refreshNetworkState()
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.fetchRoutes(pts, _travelMode.value, offlineOnly = _offlineOnlyMode.value)
            _isBusy.value = false
            res.onSuccess { options ->
                _routes.value = options
                _selectedRouteIndex.value = 0
                options.firstOrNull()?.let { first ->
                    MapsGeoMath.boundsFromPoints(first.polylinePoints)?.let { box ->
                        _cameraCommands.tryEmit(MapCameraCommand.FitBounds(box, 0.2f))
                    }
                }
                if (autoStartNavigation && options.isNotEmpty()) {
                    startNavigation(0)
                }
            }.onFailure { err ->
                _routes.value = emptyList()
                _statusMessage.value = err.message ?: "تعذر حساب المسار."
            }
        }
    }

    // --- GPS & Live Turn-by-Turn Navigation ---

    fun refreshCurrentLocation(onResolved: ((ShamMapPoint) -> Unit)? = null) {
        if (!locationTracker.hasLocationPermission()) return
        locationTracker.requestSingleFix(
            onFix = { fix ->
                onLocationReceived(fix.latitude, fix.longitude, fix.accuracyMeters, fix.speedMps, fix.bearingDeg)
                _myLocation.value?.let { onResolved?.invoke(it) }
            },
            onUnavailable = {
                _statusMessage.value = "تعذر الحصول على إشارة GPS حالياً. تأكد من تفعيل الموقع."
            }
        )
    }

    fun startLocationUpdates(highAccuracy: Boolean) {
        if (!locationTracker.hasLocationPermission()) return
        locationTracker.startUpdates(highAccuracy) { fix ->
            onLocationReceived(fix.latitude, fix.longitude, fix.accuracyMeters, fix.speedMps, fix.bearingDeg)
        }
    }

    fun stopLocationUpdates() {
        locationTracker.stopUpdates()
    }

    fun onLocationReceived(
        lat: Double,
        lng: Double,
        accuracyM: Float = 15f,
        speedMps: Float = 0f,
        bearingDeg: Float? = null
    ) {
        val prev = _myLocation.value
        val computedBearing = bearingDeg ?: if (prev != null && MapsGeoMath.haversineMeters(prev.latitude, prev.longitude, lat, lng) > 4.0) {
            MapsGeoMath.initialBearingDeg(prev.latitude, prev.longitude, lat, lng)
        } else _myLocationBearingDeg.value

        val fix = GpsFix(lat, lng, accuracyM, speedMps, computedBearing)
        _myLocation.value = ShamMapPoint(
            latitude = lat,
            longitude = lng,
            label = "موقعي الحالي",
            address = MapsGeoMath.formatCoords(lat, lng)
        )
        _myLocationAccuracyM.value = accuracyM
        _myLocationBearingDeg.value = computedBearing

        val activeNav = _navigation.value
        if (activeNav != null) {
            val update = navTracker.onLocation(activeNav, fix, isWalking = _travelMode.value == ShamTravelMode.WALKING)
            _navigation.value = update.nextState
            update.spokenPrompt?.let { voiceAnnouncer.speak(it) }
            if (update.nextState.isFollowingUser) {
                val targetBearing = if (update.nextState.isHeadingUp && computedBearing != null) computedBearing else 0f
                _cameraCommands.tryEmit(MapCameraCommand.MoveTo(lat, lng, 17.2f, targetBearing))
            }
            if (update.shouldReroute) {
                triggerReroute(fix, update.nextState)
            }
            if (update.justArrived) {
                _statusMessage.value = "وصلت إلى وجهتك بسلامة."
            }
        } else if (_isFollowingUser.value) {
            _cameraCommands.tryEmit(MapCameraCommand.MoveTo(lat, lng))
        }
    }

    private fun triggerReroute(fix: GpsFix, navState: ActiveNavigationState) {
        val currentPt = ShamMapPoint(fix.latitude, fix.longitude, "موقعي الحالي")
        val remainingWaypoints = listOf(currentPt) + navState.waypoints.drop(1).ifEmpty { listOf(navState.waypoints.last()) }
        viewModelScope.launch {
            val res = repo.fetchRoutes(remainingWaypoints, _travelMode.value, offlineOnly = _offlineOnlyMode.value)
            res.onSuccess { options ->
                val best = options.firstOrNull()
                if (best != null && _navigation.value != null) {
                    _routes.value = options
                    _selectedRouteIndex.value = 0
                    navTracker.reset(0)
                    _navigation.value = _navigation.value!!.copy(
                        route = best,
                        waypoints = remainingWaypoints,
                        currentStepIndex = 0,
                        distanceToNextStepMeters = best.steps.firstOrNull()?.distanceMeters ?: 0.0,
                        remainingDistanceMeters = best.distanceMeters.toDouble(),
                        remainingDurationSeconds = best.durationSeconds,
                        isOffRoute = false,
                        isRerouting = false
                    )
                    if (!_navigation.value!!.isVoiceMuted) {
                        voiceAnnouncer.speak("تم إعادة حساب المسار")
                    }
                } else {
                    _navigation.value = _navigation.value?.copy(isRerouting = false)
                }
            }.onFailure {
                _navigation.value = _navigation.value?.copy(isRerouting = false)
            }
        }
    }

    fun startNavigation(routeIndex: Int = _selectedRouteIndex.value) {
        val route = _routes.value.getOrNull(routeIndex) ?: return
        val pts = resolvedWaypoints() ?: listOfNotNull(
            route.polylinePoints.firstOrNull()?.let { ShamMapPoint(it.first, it.second, "البداية") },
            route.polylinePoints.lastOrNull()?.let { ShamMapPoint(it.first, it.second, "الوجهة") }
        )
        _selectedRouteIndex.value = routeIndex
        navTracker.reset(0)
        val firstDist = route.steps.firstOrNull()?.distanceMeters ?: route.distanceMeters.toDouble()
        _navigation.value = ActiveNavigationState(
            route = route,
            waypoints = pts,
            currentStepIndex = 0,
            distanceToNextStepMeters = firstDist,
            remainingDistanceMeters = route.distanceMeters.toDouble(),
            remainingDurationSeconds = route.durationSeconds,
            isFollowingUser = true,
            isHeadingUp = true
        )
        _uiMode.value = MapsUiMode.NAVIGATING
        _activeSheet.value = MapsBottomSheet.NONE
        _isFollowingUser.value = true
        startLocationUpdates(highAccuracy = true)

        val focus = _myLocation.value ?: pts.firstOrNull()
        if (focus != null) {
            val bearing = route.steps.firstOrNull()?.bearingAfterDeg ?: 0f
            _cameraCommands.tryEmit(MapCameraCommand.MoveTo(focus.latitude, focus.longitude, 17.2f, bearing))
        }
        route.steps.firstOrNull()?.instruction?.takeIf { it.isNotBlank() }?.let {
            voiceAnnouncer.speak("بدء الملاحة. $it")
        }
        viewModelScope.launch {
            repo.recordNavigation(pts, _travelMode.value, route)
        }
    }

    fun stopNavigation() {
        voiceAnnouncer.stop()
        _navigation.value = null
        _isFollowingUser.value = false
        _uiMode.value = MapsUiMode.EXPLORE
        _routes.value = emptyList()
        _cameraCommands.tryEmit(MapCameraCommand.ResetNorth)
        if (locationTracker.hasLocationPermission()) {
            startLocationUpdates(highAccuracy = false)
        }
    }

    fun toggleVoiceMute() {
        _navigation.value = _navigation.value?.let { nav ->
            val muted = !nav.isVoiceMuted
            if (muted) voiceAnnouncer.stop()
            nav.copy(isVoiceMuted = muted)
        }
    }

    fun toggleHeadingUp() {
        _navigation.value = _navigation.value?.let { nav ->
            val nextHeadingUp = !nav.isHeadingUp
            if (!nextHeadingUp) _cameraCommands.tryEmit(MapCameraCommand.ResetNorth)
            nav.copy(isHeadingUp = nextHeadingUp)
        }
    }

    fun recenterNavigation() {
        val nav = _navigation.value ?: return
        _navigation.value = nav.copy(isFollowingUser = true)
        _isFollowingUser.value = true
        val loc = _myLocation.value ?: nav.waypoints.firstOrNull() ?: return
        val bearing = if (nav.isHeadingUp) (_myLocationBearingDeg.value ?: nav.currentStep?.bearingAfterDeg ?: 0f) else 0f
        _cameraCommands.tryEmit(MapCameraCommand.MoveTo(loc.latitude, loc.longitude, 17.2f, bearing))
    }

    fun showRouteOverview() {
        val nav = _navigation.value ?: return
        _navigation.value = nav.copy(isFollowingUser = false)
        MapsGeoMath.boundsFromPoints(nav.route.polylinePoints)?.let {
            _cameraCommands.tryEmit(MapCameraCommand.FitBounds(it, 0.22f))
        }
    }

    // --- Navigation History ---

    fun replayNavHistory(item: MapNavHistoryEntity) {
        val parsedStops = runCatching {
            val arr = JSONArray(item.stopsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ShamMapPoint(
                            latitude = o.optDouble("lat"),
                            longitude = o.optDouble("lng"),
                            label = o.optString("label"),
                            address = o.optString("address")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        val stops = if (parsedStops.size >= 2) parsedStops else listOf(
            ShamMapPoint(item.originLat, item.originLng, item.originLabel),
            ShamMapPoint(item.destLat, item.destLng, item.destLabel)
        )
        _waypoints.value = stops.map { RouteWaypoint(point = it) }
        _travelMode.value = ShamTravelMode.fromKey(item.travelMode)
        closeSheet()
        _uiMode.value = MapsUiMode.ROUTE_PLANNER
        calculateRoutes(autoStartNavigation = false)
    }

    fun deleteNavHistory(id: String) { viewModelScope.launch { repo.deleteNavHistory(id) } }
    fun clearNavHistory() { viewModelScope.launch { repo.clearNavHistory() } }

    // --- Offline Map Packs ---

    fun downloadOfflineRegion(
        name: String,
        bounds: BoundingBox,
        minZoom: Int,
        maxZoom: Int,
        includeData: Boolean
    ) {
        if (downloadJob?.isActive == true) {
            _statusMessage.value = "يوجد تنزيل قيد التقدم حالياً."
            return
        }
        refreshNetworkState()
        if (!_isNetworkConnected.value) {
            _statusMessage.value = "الاتصال بالإنترنت مطلوب لتنزيل حزمة خريطة جديدة."
            return
        }
        downloadJob = viewModelScope.launch {
            try {
                _downloadProgress.value = OfflineDownloadProgress(
                    regionId = "pending",
                    regionName = name.ifBlank { "منطقة محلية" },
                    phaseLabelAr = "جاري تجهيز التنزيل…",
                    downloadedTiles = 0,
                    totalTiles = 0,
                    fraction = 0f
                )
                val res = repo.downloadOfflineRegion(
                    name = name,
                    bounds = bounds,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    style = MapStyleOption.STANDARD,
                    includeData = includeData,
                    onProgress = { p -> _downloadProgress.value = p }
                )
                res.onSuccess { reg ->
                    _statusMessage.value = "تم تنزيل «${reg.name}» بنجاح (${reg.downloadedTiles} بلاطة)."
                }.onFailure { err ->
                    _statusMessage.value = err.message ?: "فشل تنزيل المنطقة."
                }
            } catch (_: CancellationException) {
                _statusMessage.value = "تم إلغاء التنزيل."
            } finally {
                _downloadProgress.value = null
                refreshCacheStats()
            }
        }
    }

    fun cancelOfflineDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadProgress.value = null
    }

    fun deleteOfflineRegion(regionId: String) {
        viewModelScope.launch {
            repo.deleteOfflineRegion(regionId)
            lastPreviewCenter = null
            refreshCacheStats()
            _statusMessage.value = "تم حذف حزمة الخريطة المحلية."
        }
    }

    fun focusOfflineRegion(region: OfflineMapRegionEntity) {
        closeSheet()
        val box = BoundingBox(region.minLat, region.minLng, region.maxLat, region.maxLng)
        _cameraCommands.tryEmit(MapCameraCommand.FitBounds(box, 0.1f))
    }

    fun clearTemporaryCache() {
        viewModelScope.launch {
            val freed = repo.clearTemporaryCache()
            refreshCacheStats()
            _statusMessage.value = "تم تحرير ${MapsGeoMath.formatBytesAr(freed)} من الكاش المؤقت مع الإبقاء على الخرائط المنزّلة."
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            _cacheStats.value = repo.getCacheStats()
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stopUpdates()
        downloadJob?.cancel()
        suggestionJob?.cancel()
        previewJob?.cancel()
        voiceAnnouncer.shutdown()
    }

    companion object {
        const val MAX_WAYPOINTS = 6
    }
}
