package com.example.maps

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

object MapsGeoMath {
    const val TILE_SIZE_PX = 256.0
    const val MAX_LAT = 85.05112878
    const val MIN_ZOOM = 2f
    const val MAX_ZOOM = 19f
    const val MAX_OFFLINE_TILES_PER_REGION = 950
    private const val AVG_TILE_BYTES = 18_500L
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun clampLat(lat: Double): Double = lat.coerceIn(-MAX_LAT, MAX_LAT)

    fun wrapLng(lng: Double): Double {
        val m = ((lng + 180.0) % 360.0 + 360.0) % 360.0
        return m - 180.0
    }

    fun worldSizePx(zoom: Float): Double = TILE_SIZE_PX * 2.0.pow(zoom.toDouble())

    fun latLngToWorldPx(lat: Double, lng: Double, zoom: Float): Pair<Double, Double> {
        val clampedLat = clampLat(lat)
        val scale = worldSizePx(zoom)
        val x = (lng + 180.0) / 360.0 * scale
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - asinh(tan(latRad)) / PI) * 0.5 * scale
        return x to y
    }

    fun worldPxToLatLng(worldX: Double, worldY: Double, zoom: Float): GeoPoint {
        val scale = worldSizePx(zoom)
        val lng = wrapLng(worldX / scale * 360.0 - 180.0)
        val n = PI - 2.0 * PI * (worldY / scale)
        val lat = Math.toDegrees(atan(sinh(n)))
        return GeoPoint(clampLat(lat), lng)
    }

    fun latLngToTile(lat: Double, lng: Double, zoom: Int): Pair<Int, Int> {
        val n = 1 shl zoom.coerceIn(0, 20)
        val clampedLat = clampLat(lat)
        val x = floor((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
        val latRad = Math.toRadians(clampedLat)
        val y = floor((1.0 - asinh(tan(latRad)) / PI) * 0.5 * n).toInt().coerceIn(0, n - 1)
        return x to y
    }

    fun tileToLatLng(x: Int, y: Int, zoom: Int): GeoPoint {
        val n = 1 shl zoom.coerceIn(0, 20)
        val lng = x.toDouble() / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * y.toDouble() / n)))
        return GeoPoint(Math.toDegrees(latRad), lng)
    }

    fun metersPerPixel(lat: Double, zoom: Float): Double {
        return cos(Math.toRadians(clampLat(lat))) * 2.0 * PI * EARTH_RADIUS_M / worldSizePx(zoom)
    }

    fun visibleBounds(
        centerLat: Double,
        centerLng: Double,
        zoom: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): BoundingBox {
        val (cx, cy) = latLngToWorldPx(centerLat, centerLng, zoom)
        val halfW = (viewportWidthPx.coerceAtLeast(64f) * 0.5).toDouble()
        val halfH = (viewportHeightPx.coerceAtLeast(64f) * 0.5).toDouble()
        val nw = worldPxToLatLng(cx - halfW, cy - halfH, zoom)
        val se = worldPxToLatLng(cx + halfW, cy + halfH, zoom)
        return BoundingBox(
            minLat = min(nw.latitude, se.latitude),
            minLng = min(nw.longitude, se.longitude),
            maxLat = max(nw.latitude, se.latitude),
            maxLng = max(nw.longitude, se.longitude)
        )
    }

    fun zoomToFitBounds(
        bounds: BoundingBox,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        paddingFraction: Float = 0.18f
    ): Float {
        val usableW = (viewportWidthPx * (1f - paddingFraction * 2f)).coerceAtLeast(64f)
        val usableH = (viewportHeightPx * (1f - paddingFraction * 2f)).coerceAtLeast(64f)
        val (x1, y1) = latLngToWorldPx(bounds.maxLat, bounds.minLng, 0f)
        val (x2, y2) = latLngToWorldPx(bounds.minLat, bounds.maxLng, 0f)
        val dx = abs(x2 - x1).coerceAtLeast(1e-7)
        val dy = abs(y2 - y1).coerceAtLeast(1e-7)
        val zoomX = ln(usableW / dx) / ln(2.0)
        val zoomY = ln(usableH / dy) / ln(2.0)
        return min(zoomX, zoomY).toFloat().coerceIn(MIN_ZOOM, 17f)
    }

    fun boundsFromPoints(points: List<Pair<Double, Double>>): BoundingBox? {
        if (points.isEmpty()) return null
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLng = Double.POSITIVE_INFINITY
        var maxLng = Double.NEGATIVE_INFINITY
        for ((lat, lng) in points) {
            if (lat < minLat) minLat = lat
            if (lat > maxLat) maxLat = lat
            if (lng < minLng) minLng = lng
            if (lng > maxLng) maxLng = lng
        }
        return BoundingBox(minLat, minLng, maxLat, maxLng)
    }

    fun bboxToTileRanges(bounds: BoundingBox, zoom: Int): Pair<IntRange, IntRange> {
        val (x1, y1) = latLngToTile(bounds.maxLat, bounds.minLng, zoom)
        val (x2, y2) = latLngToTile(bounds.minLat, bounds.maxLng, zoom)
        return (min(x1, x2)..max(x1, x2)) to (min(y1, y2)..max(y1, y2))
    }

    fun estimateDownload(bounds: BoundingBox, minZoom: Int, maxZoom: Int, includeData: Boolean): OfflineDownloadEstimate {
        val lo = minZoom.coerceIn(8, 17)
        val hi = maxZoom.coerceIn(lo, 16)
        var total = 0L
        for (z in lo..hi) {
            val (xr, yr) = bboxToTileRanges(bounds, z)
            total += xr.count().toLong() * yr.count().toLong()
        }
        val extraBytes = if (includeData) 2_200_000L else 0L
        val countInt = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return OfflineDownloadEstimate(
            tileCount = countInt,
            estimatedBytes = countInt * AVG_TILE_BYTES + extraBytes,
            exceedsLimit = total > MAX_OFFLINE_TILES_PER_REGION,
            maxAllowedTiles = MAX_OFFLINE_TILES_PER_REGION
        )
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat * 0.5).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng * 0.5).pow(2)
        return 2.0 * EARTH_RADIUS_M * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    }

    fun initialBearingDeg(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    /** Signed shortest turn delta in (-180, 180]: positive = right, negative = left. */
    fun normalizeAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff <= -180f) diff += 360f
        return diff
    }

    fun distancePointToSegmentMeters(
        pLat: Double, pLng: Double,
        aLat: Double, aLng: Double,
        bLat: Double, bLng: Double
    ): Double {
        val cosLat = cos(Math.toRadians((aLat + bLat) * 0.5))
        val mPerDegLat = 111_132.0
        val mPerDegLng = 111_320.0 * cosLat.coerceAtLeast(0.1)
        val px = (pLng - aLng) * mPerDegLng
        val py = (pLat - aLat) * mPerDegLat
        val bx = (bLng - aLng) * mPerDegLng
        val by = (bLat - aLat) * mPerDegLat
        val lenSq = bx * bx + by * by
        val t = if (lenSq < 1e-6) 0.0 else ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val dx = px - t * bx
        val dy = py - t * by
        return sqrt(dx * dx + dy * dy)
    }

    data class PolylineSnapResult(
        val segmentIndex: Int,
        val distanceMeters: Double,
        val remainingMeters: Double
    )

    fun snapPointToPolyline(lat: Double, lng: Double, polyline: List<Pair<Double, Double>>): PolylineSnapResult {
        if (polyline.isEmpty()) return PolylineSnapResult(0, Double.POSITIVE_INFINITY, 0.0)
        if (polyline.size == 1) {
            val d = haversineMeters(lat, lng, polyline[0].first, polyline[0].second)
            return PolylineSnapResult(0, d, d)
        }
        var bestIdx = 0
        var bestDist = Double.POSITIVE_INFINITY
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val d = distancePointToSegmentMeters(lat, lng, a.first, a.second, b.first, b.second)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        var remaining = haversineMeters(lat, lng, polyline[bestIdx + 1].first, polyline[bestIdx + 1].second)
        for (i in (bestIdx + 1) until polyline.lastIndex) {
            remaining += haversineMeters(polyline[i].first, polyline[i].second, polyline[i + 1].first, polyline[i + 1].second)
        }
        return PolylineSnapResult(bestIdx, bestDist, remaining)
    }

    fun formatCoords(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.5f, %.5f", lat, lng)

    fun formatDistanceAr(meters: Double): String {
        val m = meters.coerceAtLeast(0.0)
        return when {
            m < 10.0 -> "${m.roundToInt()} م"
            m < 1000.0 -> "${((m / 10.0).roundToInt() * 10)} م"
            m < 10_000.0 -> String.format(Locale.US, "%.1f كم", m / 1000.0)
            else -> "${(m / 1000.0).roundToInt()} كم"
        }
    }

    fun formatDurationAr(seconds: Long): String {
        val totalMin = ((seconds.coerceAtLeast(0L) + 30L) / 60L).coerceAtLeast(1L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        return when {
            hours == 0L -> if (mins == 1L) "دقيقة واحدة" else "$mins د"
            mins == 0L -> if (hours == 1L) "ساعة واحدة" else "$hours س"
            else -> "$hours س $mins د"
        }
    }

    fun formatEtaAr(remainingSeconds: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val arrival = Date(nowMillis + remainingSeconds.coerceAtLeast(0L) * 1000L)
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return fmt.format(arrival)
    }

    fun formatBytesAr(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b < 1024 -> "${b.roundToLong()} بايت"
            b < 1024 * 1024 -> String.format(Locale.US, "%.0f ك.ب", b / 1024.0)
            b < 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f م.ب", b / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f غ.ب", b / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatBearingAr(bearingDeg: Float): String {
        val b = ((bearingDeg % 360f) + 360f) % 360f
        return when {
            b < 22.5f || b >= 337.5f -> "شمالاً"
            b < 67.5f -> "شمال شرق"
            b < 112.5f -> "شرقاً"
            b < 157.5f -> "جنوب شرق"
            b < 202.5f -> "جنوباً"
            b < 247.5f -> "جنوب غرب"
            b < 292.5f -> "غرباً"
            else -> "شمال غرب"
        }
    }

    fun classifyTurnManeuver(turnDeltaDeg: Float): ManeuverType {
        val a = abs(turnDeltaDeg)
        return when {
            a < 22f -> ManeuverType.STRAIGHT
            a >= 150f -> ManeuverType.UTURN
            turnDeltaDeg > 0f -> when {
                a < 55f -> ManeuverType.SLIGHT_RIGHT
                a < 125f -> ManeuverType.RIGHT
                else -> ManeuverType.SHARP_RIGHT
            }
            else -> when {
                a < 55f -> ManeuverType.SLIGHT_LEFT
                a < 125f -> ManeuverType.LEFT
                else -> ManeuverType.SHARP_LEFT
            }
        }
    }

    fun maneuverToArabic(
        type: ManeuverType,
        streetName: String = "",
        bearingAfterDeg: Float = 0f,
        roundaboutExit: Int? = null
    ): String {
        val onto = streetName.trim().takeIf { it.isNotBlank() }?.let { " نحو $it" } ?: ""
        return when (type) {
            ManeuverType.DEPART -> "اتجه ${formatBearingAr(bearingAfterDeg)}$onto"
            ManeuverType.STRAIGHT -> if (onto.isNotEmpty()) "تابع السير$onto" else "تابع السير للأمام"
            ManeuverType.SLIGHT_RIGHT -> "انحرف قليلاً إلى اليمين$onto"
            ManeuverType.RIGHT -> "انعطف يميناً$onto"
            ManeuverType.SHARP_RIGHT -> "انعطف يميناً بشكل حاد$onto"
            ManeuverType.SLIGHT_LEFT -> "انحرف قليلاً إلى اليسار$onto"
            ManeuverType.LEFT -> "انعطف يساراً$onto"
            ManeuverType.SHARP_LEFT -> "انعطف يساراً بشكل حاد$onto"
            ManeuverType.UTURN -> "استدر للخلف (U-turn)$onto"
            ManeuverType.ROUNDABOUT -> {
                val exitTxt = roundaboutExit?.let { "اسلك المخرج رقم $it من الدوار" } ?: "ادخل الدوار"
                "$exitTxt$onto"
            }
            ManeuverType.MERGE -> "اندمج في الطريق$onto"
            ManeuverType.ARRIVE -> if (streetName.isNotBlank()) "وصلت إلى $streetName" else "وصلت إلى وجهتك"
        }
    }

    fun osrmManeuverToArabic(
        osrmType: String,
        modifier: String,
        streetName: String,
        bearingAfterDeg: Float,
        exit: Int?
    ): Pair<ManeuverType, String> {
        val mType = when (osrmType.lowercase(Locale.US)) {
            "depart" -> ManeuverType.DEPART
            "arrive" -> ManeuverType.ARRIVE
            "roundabout", "rotary", "roundabout turn", "exit roundabout", "exit rotary" -> ManeuverType.ROUNDABOUT
            "merge" -> ManeuverType.MERGE
            else -> when (modifier.lowercase(Locale.US)) {
                "right" -> ManeuverType.RIGHT
                "slight right" -> ManeuverType.SLIGHT_RIGHT
                "sharp right" -> ManeuverType.SHARP_RIGHT
                "left" -> ManeuverType.LEFT
                "slight left" -> ManeuverType.SLIGHT_LEFT
                "sharp left" -> ManeuverType.SHARP_LEFT
                "uturn" -> ManeuverType.UTURN
                else -> ManeuverType.STRAIGHT
            }
        }
        return mType to maneuverToArabic(mType, streetName, bearingAfterDeg, exit)
    }

    fun niceScaleBarMeters(rawMeters: Double): Double {
        val steps = doubleArrayOf(
            5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
            1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0, 50_000.0,
            100_000.0, 200_000.0, 500_000.0, 1_000_000.0, 2_000_000.0
        )
        return steps.lastOrNull { it <= rawMeters } ?: steps.first()
    }
}
