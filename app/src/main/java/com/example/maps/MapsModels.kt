package com.example.maps

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamRouteOption
import com.example.data.remote.ShamRouteStep
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamBlueSoft
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamError
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamSurfaceElevated
import com.example.ui.theme.ShamWarning
import java.util.UUID

enum class MapThemeMode(val isDark: Boolean, val arabicLabel: String) {
    DARK(true, "ليلي"),
    LIGHT(false, "نهاري")
}

enum class MapStyleOption(
    val key: String,
    val arabicLabel: String,
    val descriptionAr: String,
    val attribution: String,
    val maxZoom: Int,
    val usesNativeDarkTiles: Boolean = false
) {
    STANDARD(
        key = "standard",
        arabicLabel = "افتراضي",
        descriptionAr = "شوارع ومعالم بأسماء عربية محلية (OSM)",
        attribution = "© OpenStreetMap contributors",
        maxZoom = 19
    ),
    VOYAGER(
        key = "voyager",
        arabicLabel = "واضح",
        descriptionAr = "تصميم نظيف للقراءة السريعة",
        attribution = "© OpenStreetMap • © CARTO",
        maxZoom = 19,
        usesNativeDarkTiles = true
    ),
    TERRAIN(
        key = "terrain",
        arabicLabel = "تضاريس",
        descriptionAr = "الارتفاعات والجبال والطرق الجبلية",
        attribution = "© OpenStreetMap • © OpenTopoMap",
        maxZoom = 17
    ),
    CYCLING(
        key = "cycling",
        arabicLabel = "دراجات",
        descriptionAr = "مسارات الدراجات والمشاة (CyclOSM)",
        attribution = "© OpenStreetMap • © CyclOSM",
        maxZoom = 19
    );

    fun cacheFolder(isDark: Boolean): String =
        if (usesNativeDarkTiles && isDark) "${key}_dark" else key

    fun tileUrl(z: Int, x: Int, y: Int, isDark: Boolean): String = when (this) {
        STANDARD -> "https://tile.openstreetmap.org/$z/$x/$y.png"
        VOYAGER -> {
            val sub = SUBDOMAINS[(x + y) and 3]
            if (isDark) "https://$sub.basemaps.cartocdn.com/dark_all/$z/$x/$y.png"
            else "https://$sub.basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png"
        }
        TERRAIN -> {
            val sub = TOPO_SUBDOMAINS[(x + y) % TOPO_SUBDOMAINS.size]
            "https://$sub.tile.opentopomap.org/$z/$x/$y.png"
        }
        CYCLING -> {
            val sub = TOPO_SUBDOMAINS[(x + y) % TOPO_SUBDOMAINS.size]
            "https://$sub.tile-cyclosm.openstreetmap.fr/cyclosm/$z/$x/$y.png"
        }
    }

    companion object {
        private val SUBDOMAINS = arrayOf("a", "b", "c", "d")
        private val TOPO_SUBDOMAINS = arrayOf("a", "b", "c")
        fun fromKey(key: String?): MapStyleOption = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

enum class PoiCategory(
    val key: String,
    val arabicLabel: String,
    val searchKeyword: String,
    val overpassSelector: String,
    val icon: ImageVector,
    val accentColor: Color
) {
    RESTAURANT(
        key = "restaurant",
        arabicLabel = "مطاعم",
        searchKeyword = "مطعم restaurant",
        overpassSelector = """["amenity"~"^(restaurant|fast_food|food_court)$"]""",
        icon = Icons.Outlined.Restaurant,
        accentColor = Color(0xFFF97316)
    ),
    CAFE(
        key = "cafe",
        arabicLabel = "مقاهي",
        searchKeyword = "مقهى cafe",
        overpassSelector = """["amenity"="cafe"]""",
        icon = Icons.Outlined.LocalCafe,
        accentColor = Color(0xFFD97706)
    ),
    HOSPITAL(
        key = "hospital",
        arabicLabel = "مستشفيات",
        searchKeyword = "مستشفى مشفى hospital",
        overpassSelector = """["amenity"~"^(hospital|clinic|doctors)$"]""",
        icon = Icons.Outlined.LocalHospital,
        accentColor = Color(0xFFEF4444)
    ),
    PHARMACY(
        key = "pharmacy",
        arabicLabel = "صيدليات",
        searchKeyword = "صيدلية pharmacy",
        overpassSelector = """["amenity"="pharmacy"]""",
        icon = Icons.Outlined.LocalPharmacy,
        accentColor = Color(0xFF10B981)
    ),
    FUEL(
        key = "fuel",
        arabicLabel = "محطات وقود",
        searchKeyword = "محطة وقود كازية fuel",
        overpassSelector = """["amenity"~"^(fuel|charging_station)$"]""",
        icon = Icons.Outlined.LocalGasStation,
        accentColor = Color(0xFF3B82F6)
    ),
    SHOP(
        key = "shop",
        arabicLabel = "متاجر",
        searchKeyword = "متجر سوبرماركت supermarket",
        overpassSelector = """["shop"~"^(supermarket|convenience|mall|department_store|greengrocer)$"]""",
        icon = Icons.Outlined.ShoppingCart,
        accentColor = Color(0xFF8B5CF6)
    ),
    BAKERY(
        key = "bakery",
        arabicLabel = "مخابز",
        searchKeyword = "مخبز فرن bakery",
        overpassSelector = """["shop"="bakery"]""",
        icon = Icons.Outlined.BakeryDining,
        accentColor = Color(0xFFEAB308)
    ),
    MOSQUE(
        key = "mosque",
        arabicLabel = "مساجد",
        searchKeyword = "مسجد جامع mosque",
        overpassSelector = """["amenity"="place_of_worship"]""",
        icon = Icons.Outlined.Mosque,
        accentColor = Color(0xFF14B8A6)
    ),
    HOTEL(
        key = "hotel",
        arabicLabel = "فنادق",
        searchKeyword = "فندق hotel",
        overpassSelector = """["tourism"~"^(hotel|motel|guest_house|hostel)$"]""",
        icon = Icons.Outlined.Hotel,
        accentColor = Color(0xFFEC4899)
    ),
    BANK(
        key = "bank",
        arabicLabel = "بنوك وصراف",
        searchKeyword = "بنك مصرف صراف atm",
        overpassSelector = """["amenity"~"^(bank|atm)$"]""",
        icon = Icons.Outlined.AccountBalance,
        accentColor = Color(0xFF0EA5E9)
    ),
    PARK(
        key = "park",
        arabicLabel = "حدائق",
        searchKeyword = "حديقة park",
        overpassSelector = """["leisure"~"^(park|garden|playground)$"]""",
        icon = Icons.Outlined.Park,
        accentColor = Color(0xFF22C55E)
    ),
    PARKING(
        key = "parking",
        arabicLabel = "مواقف",
        searchKeyword = "موقف سيارات parking",
        overpassSelector = """["amenity"="parking"]""",
        icon = Icons.Outlined.LocalParking,
        accentColor = Color(0xFF64748B)
    );

    companion object {
        fun fromKey(key: String?): PoiCategory? = entries.firstOrNull { it.key == key }
        fun fromOsmTags(amenity: String?, shop: String?, tourism: String?, leisure: String?): String {
            return when {
                amenity in setOf("restaurant", "fast_food", "food_court") -> RESTAURANT.key
                amenity == "cafe" -> CAFE.key
                amenity in setOf("hospital", "clinic", "doctors") -> HOSPITAL.key
                amenity == "pharmacy" -> PHARMACY.key
                amenity in setOf("fuel", "charging_station") -> FUEL.key
                shop == "bakery" -> BAKERY.key
                !shop.isNullOrBlank() -> SHOP.key
                amenity == "place_of_worship" -> MOSQUE.key
                tourism in setOf("hotel", "motel", "guest_house", "hostel") -> HOTEL.key
                amenity in setOf("bank", "atm") -> BANK.key
                leisure in setOf("park", "garden", "playground") -> PARK.key
                amenity == "parking" -> PARKING.key
                else -> ""
            }
        }
    }
}

enum class ManeuverType {
    DEPART,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    UTURN,
    ROUNDABOUT,
    MERGE,
    ARRIVE;

    companion object {
        fun fromKey(key: String?): ManeuverType = entries.firstOrNull { it.name == key } ?: STRAIGHT
    }
}

enum class MapsUiMode {
    EXPLORE,
    SEARCH,
    ROUTE_PLANNER,
    NAVIGATING
}

enum class MapsBottomSheet {
    NONE,
    LAYERS,
    SAVED,
    OFFLINE,
    STEPS
}

enum class SavedSheetTab(val arabicLabel: String) {
    FAVORITES("المفضلة"),
    PINS("الدبابيس"),
    SEARCH_HISTORY("البحث"),
    NAV_HISTORY("التنقل")
}

data class GeoPoint(val latitude: Double, val longitude: Double)

data class BoundingBox(
    val minLat: Double,
    val minLng: Double,
    val maxLat: Double,
    val maxLng: Double
) {
    val centerLat: Double get() = (minLat + maxLat) * 0.5
    val centerLng: Double get() = (minLng + maxLng) * 0.5

    fun contains(lat: Double, lng: Double, padDeg: Double = 0.0): Boolean =
        lat >= minLat - padDeg && lat <= maxLat + padDeg &&
            lng >= minLng - padDeg && lng <= maxLng + padDeg
}

data class MapCameraState(
    val centerLat: Double = 33.5138,
    val centerLng: Double = 36.2765,
    val zoom: Float = 13f,
    val bearingDeg: Float = 0f
)

sealed interface MapCameraCommand {
    data class MoveTo(val lat: Double, val lng: Double, val zoom: Float? = null, val bearingDeg: Float? = null) : MapCameraCommand
    data class FitBounds(val bounds: BoundingBox, val paddingFraction: Float = 0.18f) : MapCameraCommand
    data object ZoomIn : MapCameraCommand
    data object ZoomOut : MapCameraCommand
    data object ResetNorth : MapCameraCommand
}

data class RouteWaypoint(
    val id: String = UUID.randomUUID().toString(),
    val isCurrentLocation: Boolean = false,
    val point: ShamMapPoint? = null
) {
    fun displayTitle(): String = when {
        isCurrentLocation -> "موقعي الحالي"
        point != null -> point.label.ifBlank { point.address.ifBlank { MapsGeoMath.formatCoords(point.latitude, point.longitude) } }
        else -> ""
    }
}

data class ActiveNavigationState(
    val route: ShamRouteOption,
    val waypoints: List<ShamMapPoint>,
    val currentStepIndex: Int = 0,
    val distanceToNextStepMeters: Double = 0.0,
    val remainingDistanceMeters: Double = route.distanceMeters.toDouble(),
    val remainingDurationSeconds: Long = route.durationSeconds,
    val currentSpeedKmh: Float = 0f,
    val isOffRoute: Boolean = false,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false,
    val isFollowingUser: Boolean = true,
    val isHeadingUp: Boolean = true,
    val isVoiceMuted: Boolean = false,
    val startedAtMillis: Long = System.currentTimeMillis()
) {
    val currentStep: ShamRouteStep? get() = route.steps.getOrNull(currentStepIndex)
    val nextStep: ShamRouteStep? get() = route.steps.getOrNull(currentStepIndex + 1)
}

data class OfflineRegionPreset(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val bounds: BoundingBox,
    val defaultMaxZoom: Int = 14
)

data class OfflineDownloadEstimate(
    val tileCount: Int,
    val estimatedBytes: Long,
    val exceedsLimit: Boolean,
    val maxAllowedTiles: Int
)

data class OfflineDownloadProgress(
    val regionId: String,
    val regionName: String,
    val phaseLabelAr: String,
    val downloadedTiles: Int,
    val totalTiles: Int,
    val fraction: Float
)

data class OfflineCacheStats(
    val totalBytes: Long = 0L,
    val temporaryBytes: Long = 0L,
    val regionCount: Int = 0
)

data class OfflineRoadSegmentPreview(
    val points: List<Pair<Double, Double>>,
    val isMajor: Boolean
)

data class MapsPalette(
    val isDark: Boolean,
    val canvasBg: Color,
    val gridLine: Color,
    val cardBg: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val chipBg: Color,
    val chipSelectedBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentBright: Color,
    val onAccent: Color,
    val routePrimary: Color,
    val routePrimaryOutline: Color,
    val routeAlt: Color,
    val navBannerBg: Color,
    val navBannerSubBg: Color,
    val danger: Color,
    val warning: Color
) {
    companion object {
        fun forMode(mode: MapThemeMode): MapsPalette = if (mode.isDark) {
            MapsPalette(
                isDark = true,
                canvasBg = Color(0xFF0C1320),
                gridLine = Color(0x2660A5FA),
                cardBg = ShamSurfaceDark.copy(alpha = 0.95f),
                cardElevated = ShamSurfaceElevated.copy(alpha = 0.96f),
                cardBorder = ShamEmerald.copy(alpha = 0.24f),
                chipBg = Color(0xEE111A29),
                chipSelectedBg = Color(0xFF065F46),
                textPrimary = ShamSilverBright,
                textSecondary = ShamSilverMuted,
                accent = ShamEmerald,
                accentBright = ShamEmeraldBright,
                onAccent = ShamObsidian,
                routePrimary = Color(0xFF38BDF8),
                routePrimaryOutline = Color(0xFF0369A1),
                routeAlt = Color(0x8864748B),
                navBannerBg = Color(0xFF065F46),
                navBannerSubBg = Color(0xFF064E3B),
                danger = ShamError,
                warning = ShamWarning
            )
        } else {
            MapsPalette(
                isDark = false,
                canvasBg = Color(0xFFE8ECEF),
                gridLine = Color(0x3364748B),
                cardBg = Color(0xFAFFFFFF),
                cardElevated = Color(0xFFF1F5F9),
                cardBorder = Color(0x220F172A),
                chipBg = Color(0xFAFFFFFF),
                chipSelectedBg = Color(0xFFDCFCE7),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF475569),
                accent = Color(0xFF008F4C),
                accentBright = ShamEmerald,
                onAccent = Color.White,
                routePrimary = ShamBlue,
                routePrimaryOutline = Color(0xFF1E3A8A),
                routeAlt = Color(0xAA94A3B8),
                navBannerBg = Color(0xFF006E3A),
                navBannerSubBg = Color(0xFF00552C),
                danger = Color(0xFFDC2626),
                warning = Color(0xFFD97706)
            )
        }
    }
}

val DefaultOfflineRegionPresets: List<OfflineRegionPreset> = listOf(
    OfflineRegionPreset("preset_damascus", "دمشق", "مركز المدينة والأحياء المحيطة", BoundingBox(33.465, 36.215, 33.555, 36.345), 14),
    OfflineRegionPreset("preset_aleppo", "حلب", "مركز حلب والأحياء الرئيسية", BoundingBox(36.155, 37.085, 36.250, 37.205), 14),
    OfflineRegionPreset("preset_homs", "حمص", "مدينة حمص", BoundingBox(34.685, 36.665, 34.770, 36.770), 14),
    OfflineRegionPreset("preset_latakia", "اللاذقية", "اللاذقية والساحل", BoundingBox(35.490, 35.745, 35.565, 35.835), 14),
    OfflineRegionPreset("preset_hama", "حماة", "مدينة حماة", BoundingBox(35.100, 36.710, 35.165, 36.795), 14),
    OfflineRegionPreset("preset_tartus", "طرطوس", "مدينة طرطوس", BoundingBox(34.855, 35.855, 34.925, 35.935), 14),
    OfflineRegionPreset("preset_daraa", "درعا", "مدينة درعا", BoundingBox(32.590, 36.070, 32.655, 36.145), 14),
    OfflineRegionPreset("preset_sweida", "السويداء", "مدينة السويداء", BoundingBox(32.680, 36.535, 32.740, 36.605), 14),
    OfflineRegionPreset("preset_amman", "عمّان", "وسط عمّان", BoundingBox(31.905, 35.855, 32.005, 35.975), 14),
    OfflineRegionPreset("preset_beirut", "بيروت", "مدينة بيروت", BoundingBox(33.855, 35.465, 33.915, 35.545), 14)
)
