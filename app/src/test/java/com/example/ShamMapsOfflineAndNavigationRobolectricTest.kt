package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamMapsRepository
import com.example.data.remote.ShamTravelMode
import com.example.di.ShamContainer
import com.example.maps.BoundingBox
import com.example.maps.ManeuverType
import com.example.maps.MapStyleOption
import com.example.maps.MapThemeMode
import com.example.maps.MapsGeoMath
import com.example.maps.MapsUiMode
import com.example.maps.OfflineRegionDownloader
import com.example.maps.OfflineRoadRouter
import com.example.maps.PoiCategory
import com.example.maps.TileCacheManager
import com.example.maps.TileKey
import com.example.maps.data.CachedOsmPlaceEntity
import com.example.maps.data.OfflineMapRegionEntity
import com.example.maps.data.ShamMapsDatabase
import com.example.ui.screens.ShamMapsScreen
import com.example.ui.theme.ShamAITheme
import com.example.viewmodel.ShamMapsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ShamMapsOfflineAndNavigationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)
        cm.activeNetwork?.let { net ->
            shadowCm.setNetworkCapabilities(net, ShadowNetworkCapabilities.newInstance())
        }
        shadowCm.setDefaultNetworkActive(false)
    }

    @Test
    fun `MapsGeoMath handles Web Mercator projection bounds tiles and Arabic formatting`() {
        val lat = 33.5138
        val lng = 36.2765
        val zoom = 14f
        val (wx, wy) = MapsGeoMath.latLngToWorldPx(lat, lng, zoom)
        val back = MapsGeoMath.worldPxToLatLng(wx, wy, zoom)
        assertEquals(lat, back.latitude, 1e-5)
        assertEquals(lng, back.longitude, 1e-5)

        val (tx, ty) = MapsGeoMath.latLngToTile(lat, lng, 12)
        val tileOrigin = MapsGeoMath.tileToLatLng(tx, ty, 12)
        assertTrue(tileOrigin.latitude >= lat - 0.1 && tileOrigin.longitude <= lng + 0.1)

        val smallBox = BoundingBox(33.50, 36.26, 33.52, 36.29)
        val smallEst = MapsGeoMath.estimateDownload(smallBox, 10, 14, includeData = true)
        assertFalse(smallEst.exceedsLimit)
        assertTrue(smallEst.tileCount > 0)

        val hugeBox = BoundingBox(30.0, 34.0, 37.0, 42.0)
        val hugeEst = MapsGeoMath.estimateDownload(hugeBox, 10, 15, includeData = false)
        assertTrue(hugeEst.exceedsLimit)

        val bearingEast = MapsGeoMath.initialBearingDeg(33.51, 36.27, 33.51, 36.29)
        assertEquals(90f, bearingEast, 2f)

        val poly = listOf(33.5100 to 36.2700, 33.5100 to 36.2800)
        val snap = MapsGeoMath.snapPointToPolyline(33.5100, 36.2750, poly)
        assertTrue(snap.distanceMeters < 2.0)
        assertTrue(snap.remainingMeters > 400.0 && snap.remainingMeters < 520.0)

        assertEquals("33.51380, 36.27650", MapsGeoMath.formatCoords(lat, lng))
        assertEquals("500 م", MapsGeoMath.formatDistanceAr(500.0))
        assertEquals("2.5 كم", MapsGeoMath.formatDistanceAr(2500.0))
        assertEquals("دقيقة واحدة", MapsGeoMath.formatDurationAr(45))
        assertEquals("1 س 30 د", MapsGeoMath.formatDurationAr(5400))

        val (mType, txt) = MapsGeoMath.osrmManeuverToArabic("turn", "right", "شارع بغداد", 90f, null)
        assertEquals(ManeuverType.RIGHT, mType)
        assertTrue(txt.contains("يميناً") && txt.contains("شارع بغداد"))
    }

    @Test
    fun `OSM JSON parsers handle Nominatim Photon Overpass OSRM alternatives and route cache round-trip`() {
        val photonJson = """
            {
              "features": [
                {
                  "geometry": { "coordinates": [36.3065, 33.5119] },
                  "properties": { "osm_id": 55, "name": "الجامع الأموي", "city": "دمشق", "osm_key": "amenity", "osm_value": "place_of_worship" }
                }
              ]
            }
        """.trimIndent()
        val photon = ShamMapsRepository.parsePhotonSearchJson(photonJson)
        assertEquals(1, photon.size)
        assertEquals("الجامع الأموي", photon[0].label)
        assertEquals(PoiCategory.MOSQUE.key, photon[0].categoryKey)

        val reverseJson = """
            {
              "osm_id": 77,
              "display_name": "شارع الحمرا، دمشق، سوريا",
              "address": { "road": "شارع الحمرا", "city": "دمشق" }
            }
        """.trimIndent()
        val rev = ShamMapsRepository.parseNominatimReverseJson(reverseJson, 33.52, 36.29)
        assertNotNull(rev)
        assertEquals("شارع الحمرا", rev!!.label)

        val overpassJson = """
            {
              "elements": [
                { "type": "node", "id": 900, "lat": 33.515, "lon": 36.28, "tags": { "name:ar": "مشفى الشامي", "amenity": "hospital", "phone": "+96311331" } }
              ]
            }
        """.trimIndent()
        val pois = OfflineRegionDownloader.parseOverpassPlaces(overpassJson, "r1")
        assertEquals(1, pois.size)
        assertEquals(PoiCategory.HOSPITAL.key, pois[0].categoryKey)
        assertEquals("+96311331", pois[0].phone)

        val osrmJson = """
            {
              "code": "Ok",
              "routes": [
                { "distance": 1200.0, "duration": 180.0, "geometry": "_p~iF~ps|U_ulLnnqC", "legs": [{ "summary": "طريق A", "steps": [] }] },
                { "distance": 1500.0, "duration": 240.0, "geometry": "_p~iF~ps|U_ulLnnqC", "legs": [{ "summary": "طريق B", "steps": [] }] }
              ]
            }
        """.trimIndent()
        val parsedRoutes = ShamMapsRepository.parseOsrmRoutesJson(osrmJson, ShamTravelMode.DRIVING)
        assertEquals(2, parsedRoutes.size)
        assertEquals("الأسرع", parsedRoutes[0].labelAr)
        assertEquals("بديل 1", parsedRoutes[1].labelAr)

        val serialized = ShamMapsRepository.serializeRoutes(parsedRoutes)
        val restored = ShamMapsRepository.deserializeRoutes(serialized)
        assertEquals(2, restored.size)
        assertEquals(1200L, restored[0].distanceMeters)
        assertTrue(restored[0].isOffline)
    }

    @Test
    fun `OfflineRoadRouter builds graph round-trips gzip and routes with oneway and travel modes`() {
        val graph = OfflineRoadRouter.buildFromOverpassJson(SAMPLE_OVERPASS_ROADS_JSON)
        assertEquals(4, graph.nodeCount)
        assertTrue(graph.wayCount >= 2)

        val tmpFile = File(context.cacheDir, "test_graph.gz")
        OfflineRoadRouter.saveGraph(graph, tmpFile)
        val loaded = OfflineRoadRouter.loadGraph(tmpFile)
        assertNotNull(loaded)
        assertEquals(graph.nodeCount, loaded!!.nodeCount)

        val a = ShamMapPoint(33.5100, 36.2700, "أ")
        val b = ShamMapPoint(33.5100, 36.2750, "ب")
        val c = ShamMapPoint(33.5150, 36.2750, "ج")

        // Forward one-way A -> B -> C works by car
        val carFwd = OfflineRoadRouter.route(loaded, listOf(a, b, c), ShamTravelMode.DRIVING)
        assertNotNull(carFwd)
        assertTrue(carFwd!!.isOffline)
        assertTrue(carFwd.steps.any { it.instruction.contains("يساراً") })

        // Reverse B -> A is blocked for cars because A->B is oneway=yes
        val carRev = OfflineRoadRouter.route(loaded, listOf(b, a), ShamTravelMode.DRIVING)
        assertNull(carRev)

        // Pedestrians CAN walk B -> A on oneway=yes
        val walkRev = OfflineRoadRouter.route(loaded, listOf(b, a), ShamTravelMode.WALKING)
        assertNotNull(walkRev)
        assertTrue(walkRev!!.durationSeconds > (carFwd.durationSeconds / 2))

        // Far disconnected node returns null instead of faking a straight line
        val far = ShamMapPoint(36.20, 37.15, "بعيد")
        assertNull(OfflineRoadRouter.route(loaded, listOf(a, far), ShamTravelMode.DRIVING))
    }

    @Test
    fun `ShamMapsDatabase repository and TileCacheManager persist local data and protect shared tiles`(): Unit = runBlocking {
        val prefs = context.getSharedPreferences("sham_maps_favorites_v1", Context.MODE_PRIVATE)
        prefs.edit().clear().putString(
            "favorites_json",
            """[{"lat":33.5138,"lng":36.2765,"label":"مفضل قديم","address":"دمشق"}]"""
        ).commit()

        val container = ShamContainer(context)
        val repo = container.shamMapsRepository
        repo.migrateLegacyFavoritesIfNeeded()
        val favs = repo.favoritesFlow.first()
        assertTrue(favs.any { it.label == "مفضل قديم" })

        val pin = repo.saveOrUpdatePin(33.5200, 36.2800, "موقفي", "دمشق", "ملاحظة مهمة")
        assertTrue(pin.isPin && pin.savedId != null)
        assertTrue(repo.pinsFlow.first().any { it.label == "موقفي" && it.note == "ملاحظة مهمة" })

        repo.recordSearch("ساحة الأمويين", ShamMapPoint(33.5138, 36.2765, "ساحة الأمويين"))
        assertTrue(repo.searchHistoryFlow.first().isNotEmpty())
        repo.clearSearchHistory()
        assertTrue(repo.searchHistoryFlow.first().isEmpty())

        repo.dao.upsertCachedPlaces(
            listOf(
                CachedOsmPlaceEntity(
                    id = "n_1",
                    regionId = "reg_a",
                    name = "مطعم الشرق",
                    nameAr = "مطعم الشرق",
                    categoryKey = PoiCategory.RESTAURANT.key,
                    latitude = 33.514,
                    longitude = 36.277
                )
            )
        )
        val nearby = repo.searchNearbyCategory(PoiCategory.RESTAURANT, 33.514, 36.277, offlineOnly = true).getOrThrow()
        assertTrue(nearby.any { it.label == "مطعم الشرق" })

        val tc = TileCacheManager(context)
        val sharedKey = TileKey(MapStyleOption.STANDARD.key, 12, 2460, 1650)
        val uniqueKey = TileKey(MapStyleOption.STANDARD.key, 12, 2461, 1650)
        val tempKey = TileKey(MapStyleOption.STANDARD.key, 12, 2462, 1650)
        val payload = ByteArray(256) { 0x42 }
        tc.writeTileBytes(sharedKey, payload)
        tc.writeTileBytes(uniqueKey, payload)
        tc.writeTileBytes(tempKey, payload)
        tc.saveRegionManifest("reg_a", listOf(sharedKey.relPath(), uniqueKey.relPath()))
        tc.saveRegionManifest("reg_b", listOf(sharedKey.relPath()))

        tc.deleteRegionFiles("reg_a")
        assertTrue("Shared tile must survive deleting reg_a", tc.hasTileOnDisk(sharedKey))
        assertFalse("Unique tile should be removed", tc.hasTileOnDisk(uniqueKey))

        val freed = tc.clearTemporaryCache()
        assertTrue(freed > 0L)
        assertFalse("Temp tile must be cleared", tc.hasTileOnDisk(tempKey))
        assertTrue("Protected tile must survive temp cache clear", tc.hasTileOnDisk(sharedKey))
        tc.deleteRegionFiles("reg_b")
    }

    @Test
    fun `ShamMapsViewModel performs offline routing multi-stop editing and live GPS navigation progression`(): Unit = runBlocking {
        val container = ShamContainer(context)
        val repo = container.shamMapsRepository
        val graph = OfflineRoadRouter.buildFromOverpassJson(SAMPLE_OVERPASS_ROADS_JSON)
        val regId = "reg_offline_nav"
        OfflineRoadRouter.saveGraph(graph, repo.tileCache.graphFile(regId))
        repo.dao.upsertOfflineRegion(
            OfflineMapRegionEntity(
                id = regId,
                name = "دمشق التجريبية",
                minLat = 33.505,
                minLng = 36.265,
                maxLat = 33.520,
                maxLng = 36.285,
                minZoom = 12,
                maxZoom = 14,
                styleKey = "standard",
                tileCount = 4,
                downloadedTiles = 4,
                sizeBytes = 2048,
                roadNodesCount = graph.nodeCount,
                roadWaysCount = graph.wayCount,
                status = "READY"
            )
        )

        val vm = ShamMapsViewModel(container)
        vm.setOfflineOnlyMode(true)
        vm.openRoutePlanner()
        assertEquals(2, vm.waypoints.value.size)
        vm.addWaypoint()
        assertEquals(3, vm.waypoints.value.size)

        vm.setWaypointPoint(0, ShamMapPoint(33.5100, 36.2700, "البداية"), isCurrent = false)
        vm.setWaypointPoint(1, ShamMapPoint(33.5100, 36.2750, "محطة"), isCurrent = false)
        vm.setWaypointPoint(2, ShamMapPoint(33.5150, 36.2750, "الوجهة"), isCurrent = false)
        vm.calculateRoutes(autoStartNavigation = false)

        repeat(60) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.routes.value.isNotEmpty()) return@repeat
            delay(50L)
        }
        assertTrue("Expected offline A* route (status=${vm.statusMessage.value})", vm.routes.value.isNotEmpty())
        assertTrue(vm.routes.value.first().isOffline)

        vm.startNavigation(0)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(MapsUiMode.NAVIGATING, vm.uiMode.value)
        assertNotNull(vm.navigation.value)

        // Move close to corner B -> step advances
        vm.onLocationReceived(33.5100, 36.2749, accuracyM = 5f, speedMps = 10f, bearingDeg = 90f)
        assertTrue(vm.navigation.value!!.currentStepIndex >= 1)

        // Move off-route twice -> flags off-route & triggers reroute attempt
        vm.onLocationReceived(33.5080, 36.2749, accuracyM = 5f, speedMps = 8f, bearingDeg = 180f)
        assertTrue(vm.navigation.value!!.isOffRoute)
        vm.onLocationReceived(33.5078, 36.2749, accuracyM = 5f, speedMps = 8f, bearingDeg = 180f)
        shadowOf(Looper.getMainLooper()).idle()

        // Move to destination C -> arrival detected
        vm.onLocationReceived(33.5150, 36.2750, accuracyM = 5f, speedMps = 2f, bearingDeg = 0f)
        assertTrue(vm.navigation.value!!.hasArrived)

        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.navHistory.value.isNotEmpty()) return@repeat
            delay(50L)
        }
        assertTrue(vm.navHistory.value.isNotEmpty())

        vm.stopNavigation()
        assertEquals(MapsUiMode.EXPLORE, vm.uiMode.value)
        assertNull(vm.navigation.value)
        ShamMapsDatabase.getInstance(context).mapsDao().deleteOfflineRegion(regId)
    }

    @Test
    fun `ShamMapsScreen supports search coordinates favorite toggle route planner saved and offline sheets`() {
        val container = ShamContainer(context)
        val vm = ShamMapsViewModel(container)

        composeRule.setContent {
            ShamAITheme {
                ShamMapsScreen(
                    viewModel = vm,
                    canShareToShamChat = true,
                    onShareLocationToShamChat = { _, _, _ -> },
                    onBack = {}
                )
            }
        }

        // Open search overlay and enter coordinates directly (works 100% offline)
        composeRule.onNodeWithTag("maps_search_input").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_search_input_overlay").performTextInput("33.5138, 36.2765")
        composeRule.onNodeWithTag("maps_search_submit_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.selectedPlace.value != null
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_selected_place_card").assertIsDisplayed()

        // Toggle favorite
        composeRule.onNodeWithTag("maps_toggle_favorite_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.favorites.value.isNotEmpty()
        }

        // Open directions -> route planner & add stop
        composeRule.onNodeWithTag("maps_directions_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_route_planner_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("maps_add_stop_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(3, vm.waypoints.value.size)

        // Close route planner and verify layers / saved / offline sheets open cleanly
        composeRule.onNodeWithTag("maps_route_close_btn").performClick()
        composeRule.waitForIdle()
        vm.clearSelectedPlace()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("maps_layers_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_theme_light").performClick()
        composeRule.onNodeWithTag("maps_offline_only_switch").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()
        assertEquals(MapThemeMode.LIGHT, vm.themeMode.value)
        assertTrue(vm.offlineOnlyMode.value)
        vm.closeSheet()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("maps_saved_tab_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_saved_sheet").assertIsDisplayed()
        vm.closeSheet()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("maps_offline_tab_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maps_offline_sheet").assertIsDisplayed()
    }

    companion object {
        private val SAMPLE_OVERPASS_ROADS_JSON = """
            {
              "elements": [
                { "type": "node", "id": 1, "lat": 33.5100, "lon": 36.2700 },
                { "type": "node", "id": 2, "lat": 33.5100, "lon": 36.2750 },
                { "type": "node", "id": 3, "lat": 33.5150, "lon": 36.2750 },
                { "type": "node", "id": 4, "lat": 33.5150, "lon": 36.2800 },
                {
                  "type": "way",
                  "id": 10,
                  "nodes": [1, 2],
                  "tags": { "highway": "primary", "name:ar": "شارع الثورة", "oneway": "yes" }
                },
                {
                  "type": "way",
                  "id": 11,
                  "nodes": [2, 3, 4],
                  "tags": { "highway": "secondary", "name:ar": "شارع بغداد" }
                }
              ]
            }
        """.trimIndent()
    }
}
