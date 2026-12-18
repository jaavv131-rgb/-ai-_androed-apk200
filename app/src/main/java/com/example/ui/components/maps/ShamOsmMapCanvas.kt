package com.example.ui.components.maps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamRouteOption
import com.example.maps.BoundingBox
import com.example.maps.GeoPoint
import com.example.maps.MapCameraCommand
import com.example.maps.MapCameraState
import com.example.maps.MapStyleOption
import com.example.maps.MapsGeoMath
import com.example.maps.MapsPalette
import com.example.maps.MapsUiMode
import com.example.maps.OfflineRoadSegmentPreview
import com.example.maps.PoiCategory
import com.example.maps.RouteWaypoint
import com.example.maps.TileCacheManager
import com.example.maps.TileKey
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hue-preserving dark inversion filter for raster OpenStreetMap tiles (maps white land to deep
 * navy #0E141E and black Arabic labels to crisp #EEF4FE while keeping greens/blues recognizable).
 */
private val NightOsmColorMatrix = ColorMatrix(
    floatArrayOf(
        0.574f * 0.88f, -1.430f * 0.88f, -0.144f * 0.88f, 0f, 255f * 0.88f + 14f,
        -0.426f * 0.88f, -0.430f * 0.88f, -0.144f * 0.88f, 0f, 255f * 0.88f + 20f,
        -0.426f * 0.88f, -1.430f * 0.88f, 0.856f * 0.88f, 0f, 255f * 0.88f + 30f,
        0f, 0f, 0f, 1f, 0f
    )
)

@Composable
fun ShamOsmMapCanvas(
    tileCache: TileCacheManager,
    palette: MapsPalette,
    style: MapStyleOption,
    initialCamera: MapCameraState,
    cameraCommands: SharedFlow<MapCameraCommand>,
    allowNetworkTiles: Boolean,
    uiMode: MapsUiMode,
    nearbyPois: List<ShamMapPoint>,
    favorites: List<ShamMapPoint>,
    pins: List<ShamMapPoint>,
    selectedPlace: ShamMapPoint?,
    droppedPin: ShamMapPoint?,
    waypoints: List<RouteWaypoint>,
    routes: List<ShamRouteOption>,
    selectedRouteIndex: Int,
    myLocation: ShamMapPoint?,
    myLocationAccuracyM: Float,
    myLocationBearingDeg: Float?,
    offlineRoadPreviews: List<OfflineRoadSegmentPreview>,
    bottomOverlayPadding: Dp,
    onCameraChanged: (MapCameraState, BoundingBox) -> Unit,
    onUserPan: () -> Unit,
    onMapTap: (Double, Double) -> Unit,
    onMapLongPress: (Double, Double) -> Unit,
    onSelectPoint: (ShamMapPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cameraStateHolder = remember { mutableStateOf(initialCamera) }
    var tileVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(tileCache) {
        tileCache.tileUpdates.collect {
            tileVersion = (tileVersion + 1) and 0x7FFFFFFF
        }
    }

    LaunchedEffect(allowNetworkTiles) {
        if (allowNetworkTiles) {
            tileVersion = (tileVersion + 1) and 0x7FFFFFFF
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBg)
            .testTag("sham_osm_map_canvas")
    ) {
        val viewportW = with(density) { maxWidth.toPx().coerceAtLeast(64f) }
        val viewportH = with(density) { maxHeight.toPx().coerceAtLeast(64f) }
        val latestW by rememberUpdatedState(viewportW)
        val latestH by rememberUpdatedState(viewportH)
        val latestStyle by rememberUpdatedState(style)
        val latestOnCameraChanged by rememberUpdatedState(onCameraChanged)
        val latestOnUserPan by rememberUpdatedState(onUserPan)
        val latestOnMapTap by rememberUpdatedState(onMapTap)
        val latestOnMapLongPress by rememberUpdatedState(onMapLongPress)
        val latestOnSelectPoint by rememberUpdatedState(onSelectPoint)
        val latestNearby by rememberUpdatedState(nearbyPois)
        val latestFavorites by rememberUpdatedState(favorites)
        val latestPins by rememberUpdatedState(pins)
        val latestDropped by rememberUpdatedState(droppedPin)
        val hitRadiusPx = with(density) { 28.dp.toPx() }

        fun notifyCamera(cam: MapCameraState) {
            val bounds = MapsGeoMath.visibleBounds(cam.centerLat, cam.centerLng, cam.zoom, latestW, latestH)
            latestOnCameraChanged(cam, bounds)
        }

        LaunchedEffect(viewportW, viewportH) {
            notifyCamera(cameraStateHolder.value)
        }

        LaunchedEffect(cameraCommands) {
            cameraCommands.collect { cmd ->
                val cur = cameraStateHolder.value
                val maxZ = latestStyle.maxZoom.toFloat()
                val next = when (cmd) {
                    is MapCameraCommand.MoveTo -> cur.copy(
                        centerLat = MapsGeoMath.clampLat(cmd.lat),
                        centerLng = MapsGeoMath.wrapLng(cmd.lng),
                        zoom = (cmd.zoom ?: cur.zoom).coerceIn(MapsGeoMath.MIN_ZOOM, maxZ),
                        bearingDeg = cmd.bearingDeg ?: cur.bearingDeg
                    )
                    is MapCameraCommand.FitBounds -> {
                        val z = MapsGeoMath.zoomToFitBounds(cmd.bounds, latestW, latestH, cmd.paddingFraction)
                            .coerceIn(MapsGeoMath.MIN_ZOOM, maxZ)
                        cur.copy(
                            centerLat = MapsGeoMath.clampLat(cmd.bounds.centerLat),
                            centerLng = MapsGeoMath.wrapLng(cmd.bounds.centerLng),
                            zoom = z,
                            bearingDeg = 0f
                        )
                    }
                    MapCameraCommand.ZoomIn -> cur.copy(zoom = (cur.zoom + 1f).coerceAtMost(maxZ))
                    MapCameraCommand.ZoomOut -> cur.copy(zoom = (cur.zoom - 1f).coerceAtLeast(MapsGeoMath.MIN_ZOOM))
                    MapCameraCommand.ResetNorth -> cur.copy(bearingDeg = 0f)
                }
                cameraStateHolder.value = next
                notifyCamera(next)
            }
        }

        val camera = cameraStateHolder.value
        val darkFilter = remember { ColorFilter.colorMatrix(NightOsmColorMatrix) }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoomChange, rotationChange ->
                        val cur = cameraStateHolder.value
                        val halfW = latestW * 0.5f
                        val halfH = latestH * 0.5f
                        val maxZ = latestStyle.maxZoom.toFloat()
                        val anchor = screenToLatLng(centroid.x, centroid.y, cur, halfW, halfH)
                        val deltaZoom = if (zoomChange > 0f && zoomChange != 1f) {
                            (ln(zoomChange.toDouble()) / ln(2.0)).toFloat()
                        } else 0f
                        val newZoom = (cur.zoom + deltaZoom).coerceIn(MapsGeoMath.MIN_ZOOM, maxZ)
                        val newBearing = if (abs(rotationChange) > 0.35f) {
                            ((cur.bearingDeg - rotationChange) % 360f + 360f) % 360f
                        } else cur.bearingDeg

                        val (ax, ay) = MapsGeoMath.latLngToWorldPx(anchor.latitude, anchor.longitude, newZoom)
                        val targetSx = centroid.x + pan.x - halfW
                        val targetSy = centroid.y + pan.y - halfH
                        val rad = Math.toRadians(newBearing.toDouble())
                        val cosR = cos(rad)
                        val sinR = sin(rad)
                        val worldDx = targetSx * cosR - targetSy * sinR
                        val worldDy = targetSx * sinR + targetSy * cosR
                        val newCenter = MapsGeoMath.worldPxToLatLng(ax - worldDx, ay - worldDy, newZoom)
                        val updated = MapCameraState(
                            centerLat = newCenter.latitude,
                            centerLng = newCenter.longitude,
                            zoom = newZoom,
                            bearingDeg = newBearing
                        )
                        cameraStateHolder.value = updated
                        notifyCamera(updated)
                        if (pan != Offset.Zero || abs(deltaZoom) > 0.005f || abs(rotationChange) > 0.35f) {
                            latestOnUserPan()
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { pos ->
                            val cur = cameraStateHolder.value
                            val halfW = latestW * 0.5f
                            val halfH = latestH * 0.5f
                            val target = screenToLatLng(pos.x, pos.y, cur, halfW, halfH)
                            val nextZ = (cur.zoom + 1f).coerceAtMost(latestStyle.maxZoom.toFloat())
                            val updated = cur.copy(
                                centerLat = (cur.centerLat + target.latitude) * 0.5,
                                centerLng = MapsGeoMath.wrapLng((cur.centerLng + target.longitude) * 0.5),
                                zoom = nextZ
                            )
                            cameraStateHolder.value = updated
                            notifyCamera(updated)
                        },
                        onTap = { pos ->
                            val cur = cameraStateHolder.value
                            val halfW = latestW * 0.5f
                            val halfH = latestH * 0.5f
                            val candidates = buildList {
                                latestDropped?.let { add(it) }
                                addAll(latestPins)
                                addAll(latestFavorites)
                                addAll(latestNearby)
                            }
                            val hit = candidates.minByOrNull { pt ->
                                val screen = latLngToScreen(pt.latitude, pt.longitude, cur, halfW, halfH)
                                hypot((screen.x - pos.x).toDouble(), (screen.y - pos.y).toDouble())
                            }?.takeIf { pt ->
                                val screen = latLngToScreen(pt.latitude, pt.longitude, cur, halfW, halfH)
                                hypot((screen.x - pos.x).toDouble(), (screen.y - pos.y).toDouble()) <= hitRadiusPx
                            }
                            if (hit != null) {
                                latestOnSelectPoint(hit)
                            } else {
                                val geo = screenToLatLng(pos.x, pos.y, cur, halfW, halfH)
                                latestOnMapTap(geo.latitude, geo.longitude)
                            }
                        },
                        onLongPress = { pos ->
                            val cur = cameraStateHolder.value
                            val geo = screenToLatLng(pos.x, pos.y, cur, latestW * 0.5f, latestH * 0.5f)
                            latestOnMapLongPress(geo.latitude, geo.longitude)
                        }
                    )
                }
        ) {
            // Read tileVersion so newly decoded/downloaded tiles trigger a fresh draw pass
            val unusedTick = tileVersion
            if (unusedTick < 0) return@Canvas

            val halfW = size.width * 0.5f
            val halfH = size.height * 0.5f
            val (centerWx, centerWy) = MapsGeoMath.latLngToWorldPx(camera.centerLat, camera.centerLng, camera.zoom)
            val tileZoom = floor(camera.zoom).toInt().coerceIn(2, style.maxZoom)
            val numTiles = 1 shl tileZoom
            val scaleFactor = 2.0.pow((camera.zoom - tileZoom).toDouble())
            val tileDrawPx = (MapsGeoMath.TILE_SIZE_PX * scaleFactor).toFloat()
            val primaryFolder = style.cacheFolder(palette.isDark)
            val coverRadius = hypot(halfW.toDouble(), halfH.toDouble()) + tileDrawPx

            val minTx = floor((centerWx - coverRadius) / tileDrawPx).toInt()
            val maxTx = floor((centerWx + coverRadius) / tileDrawPx).toInt()
            val minTy = floor((centerWy - coverRadius) / tileDrawPx).toInt().coerceIn(0, numTiles - 1)
            val maxTy = floor((centerWy + coverRadius) / tileDrawPx).toInt().coerceIn(0, numTiles - 1)

            // 1. Subtle background grid so offline gaps look crisp and map-like
            drawOfflineGrid(palette.gridLine)

            // 2. Rotated map plane: raster tiles + offline road previews + route polylines
            rotate(degrees = -camera.bearingDeg, pivot = Offset(halfW, halfH)) {
                for (tx in minTx..maxTx) {
                    val wrappedX = ((tx % numTiles) + numTiles) % numTiles
                    for (ty in minTy..maxTy) {
                        val dstX = (halfW + (tx * tileDrawPx - centerWx)).roundToInt()
                        val dstY = (halfH + (ty * tileDrawPx - centerWy)).roundToInt()
                        val dstSpan = ceil(tileDrawPx).toInt() + 1
                        val key = TileKey(primaryFolder, tileZoom, wrappedX, ty)
                        val primaryBmp = tileCache.getMemoryCached(key)
                        val stdKey = if (primaryFolder != MapStyleOption.STANDARD.key) {
                            TileKey(MapStyleOption.STANDARD.key, tileZoom, wrappedX, ty)
                        } else null
                        val stdBmp = if (primaryBmp == null && stdKey != null) tileCache.getMemoryCached(stdKey) else null

                        when {
                            primaryBmp != null -> {
                                val filter = if (palette.isDark && !style.usesNativeDarkTiles) darkFilter else null
                                drawImage(
                                    image = primaryBmp.asImageBitmap(),
                                    dstOffset = IntOffset(dstX, dstY),
                                    dstSize = IntSize(dstSpan, dstSpan),
                                    colorFilter = filter
                                )
                            }
                            stdBmp != null -> {
                                val filter = if (palette.isDark) darkFilter else null
                                drawImage(
                                    image = stdBmp.asImageBitmap(),
                                    dstOffset = IntOffset(dstX, dstY),
                                    dstSize = IntSize(dstSpan, dstSpan),
                                    colorFilter = filter
                                )
                                if (allowNetworkTiles) {
                                    tileCache.requestTile(style, palette.isDark, tileZoom, wrappedX, ty, true)
                                }
                            }
                            else -> {
                                val parent = tileCache.findBestCachedParent(key)
                                    ?: stdKey?.let { tileCache.findBestCachedParent(it) }
                                if (parent != null) {
                                    val div = 1 shl parent.zDiff
                                    val srcW = (parent.bitmap.width / div).coerceAtLeast(1)
                                    val srcH = (parent.bitmap.height / div).coerceAtLeast(1)
                                    val filter = if (palette.isDark && !style.usesNativeDarkTiles) darkFilter else null
                                    drawImage(
                                        image = parent.bitmap.asImageBitmap(),
                                        srcOffset = IntOffset(parent.subX * srcW, parent.subY * srcH),
                                        srcSize = IntSize(srcW, srcH),
                                        dstOffset = IntOffset(dstX, dstY),
                                        dstSize = IntSize(dstSpan, dstSpan),
                                        colorFilter = filter
                                    )
                                }
                                tileCache.requestTile(style, palette.isDark, tileZoom, wrappedX, ty, allowNetworkTiles)
                            }
                        }
                    }
                }

                // 3. Faint offline road graph preview lines (when offline and zoomed in)
                if (offlineRoadPreviews.isNotEmpty() && !allowNetworkTiles) {
                    val minorColor = palette.textSecondary.copy(alpha = 0.28f)
                    val majorColor = palette.accent.copy(alpha = 0.35f)
                    for (seg in offlineRoadPreviews) {
                        if (seg.points.size < 2) continue
                        val p0 = MapsGeoMath.latLngToWorldPx(seg.points[0].first, seg.points[0].second, camera.zoom)
                        val p1 = MapsGeoMath.latLngToWorldPx(seg.points[1].first, seg.points[1].second, camera.zoom)
                        drawLine(
                            color = if (seg.isMajor) majorColor else minorColor,
                            start = Offset((halfW + p0.first - centerWx).toFloat(), (halfH + p0.second - centerWy).toFloat()),
                            end = Offset((halfW + p1.first - centerWx).toFloat(), (halfH + p1.second - centerWy).toFloat()),
                            strokeWidth = if (seg.isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 4. Alternative routes first, then active route with casing
                routes.forEachIndexed { idx, route ->
                    if (idx == selectedRouteIndex) return@forEachIndexed
                    drawRoutePolyline(route.polylinePoints, camera.zoom, centerWx, centerWy, halfW, halfH, palette.routeAlt, 6.dp.toPx())
                }
                routes.getOrNull(selectedRouteIndex)?.let { active ->
                    drawRoutePolyline(active.polylinePoints, camera.zoom, centerWx, centerWy, halfW, halfH, palette.routePrimaryOutline, 10.dp.toPx())
                    drawRoutePolyline(active.polylinePoints, camera.zoom, centerWx, centerWy, halfW, halfH, palette.routePrimary, 6.dp.toPx())
                }
            }

            // 5. Upright markers
            for (poi in nearbyPois) {
                val pos = latLngToScreen(poi.latitude, poi.longitude, camera, halfW, halfH)
                if (!isInViewport(pos, size)) continue
                val color = PoiCategory.fromKey(poi.categoryKey)?.accentColor ?: palette.accent
                drawCircle(Color.White, radius = 9.dp.toPx(), center = pos)
                drawCircle(color, radius = 7.dp.toPx(), center = pos)
            }

            for (fav in favorites) {
                val pos = latLngToScreen(fav.latitude, fav.longitude, camera, halfW, halfH)
                if (!isInViewport(pos, size)) continue
                drawCircle(Color.White, radius = 10.dp.toPx(), center = pos)
                drawCircle(Color(0xFFF59E0B), radius = 8.dp.toPx(), center = pos)
                drawCircle(Color.White, radius = 2.8.dp.toPx(), center = pos)
            }

            for (pin in pins) {
                val pos = latLngToScreen(pin.latitude, pin.longitude, camera, halfW, halfH)
                if (!isInViewport(pos, size)) continue
                drawTeardropPin(pos, Color(0xFF00C853), scale = 0.92f)
            }

            if (uiMode == MapsUiMode.ROUTE_PLANNER || uiMode == MapsUiMode.NAVIGATING) {
                waypoints.forEachIndexed { idx, wp ->
                    val pt = wp.point ?: if (wp.isCurrentLocation) myLocation else null
                    if (pt != null) {
                        val pos = latLngToScreen(pt.latitude, pt.longitude, camera, halfW, halfH)
                        val color = when (idx) {
                            0 -> Color(0xFF00C853)
                            waypoints.lastIndex -> Color(0xFFEF4444)
                            else -> Color(0xFFF59E0B)
                        }
                        drawCircle(Color.White, radius = 10.dp.toPx(), center = pos)
                        drawCircle(color, radius = 7.dp.toPx(), center = pos)
                    }
                }
            }

            val focusPin = droppedPin ?: selectedPlace
            if (focusPin != null) {
                val pos = latLngToScreen(focusPin.latitude, focusPin.longitude, camera, halfW, halfH)
                if (isInViewport(pos, size, pad = 64f)) {
                    val pinColor = if (focusPin.isPin) Color(0xFFEF4444) else Color(0xFFEA4335)
                    drawCircle(pinColor.copy(alpha = 0.22f), radius = 18.dp.toPx(), center = pos)
                    drawTeardropPin(pos, pinColor, scale = 1.18f)
                }
            }

            // 6. User GPS puck with accuracy ring and heading cone
            if (myLocation != null) {
                val pos = latLngToScreen(myLocation.latitude, myLocation.longitude, camera, halfW, halfH)
                val mpp = MapsGeoMath.metersPerPixel(myLocation.latitude, camera.zoom).coerceAtLeast(0.05)
                val accPx = (myLocationAccuracyM / mpp).toFloat().coerceIn(14.dp.toPx(), 120.dp.toPx())
                drawCircle(Color(0x282563EB), radius = accPx, center = pos)
                drawCircle(Color(0x662563EB), radius = accPx, center = pos, style = Stroke(width = 1.dp.toPx()))
                if (myLocationBearingDeg != null) {
                    val relativeHeading = myLocationBearingDeg - camera.bearingDeg - 90f
                    val coneR = 30.dp.toPx()
                    drawArc(
                        color = Color(0x552563EB),
                        startAngle = relativeHeading - 28f,
                        sweepAngle = 56f,
                        useCenter = true,
                        topLeft = Offset(pos.x - coneR, pos.y - coneR),
                        size = Size(coneR * 2f, coneR * 2f)
                    )
                }
                drawCircle(Color.White, radius = 10.dp.toPx(), center = pos)
                drawCircle(Color(0xFF2563EB), radius = 7.5.dp.toPx(), center = pos)
            }
        }

        // 7. Dynamic metric scale bar + OSM attribution pill
        val mpp = MapsGeoMath.metersPerPixel(camera.centerLat, camera.zoom).coerceAtLeast(0.05)
        val targetPx = with(density) { 88.dp.toPx() }
        val niceMeters = MapsGeoMath.niceScaleBarMeters(mpp * targetPx)
        val barWidthDp = with(density) { ((niceMeters / mpp).toFloat().coerceIn(36f, targetPx * 1.4f)).toDp() }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = bottomOverlayPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .background(palette.cardBg.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = MapsGeoMath.formatDistanceAr(niceMeters),
                    color = palette.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .width(barWidthDp)
                        .height(4.dp)
                        .border(1.dp, palette.textPrimary.copy(alpha = 0.8f))
                        .background(palette.accent.copy(alpha = 0.75f))
                )
            }
            Text(
                text = style.attribution,
                color = palette.textSecondary,
                fontSize = 9.sp,
                modifier = Modifier
                    .background(palette.cardBg.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private fun latLngToScreen(lat: Double, lng: Double, cam: MapCameraState, halfW: Float, halfH: Float): Offset {
    val (cx, cy) = MapsGeoMath.latLngToWorldPx(cam.centerLat, cam.centerLng, cam.zoom)
    val (wx, wy) = MapsGeoMath.latLngToWorldPx(lat, lng, cam.zoom)
    val dx = wx - cx
    val dy = wy - cy
    val rad = -cam.bearingDeg * PI / 180.0
    val rx = dx * cos(rad) - dy * sin(rad)
    val ry = dx * sin(rad) + dy * cos(rad)
    return Offset((halfW + rx).toFloat(), (halfH + ry).toFloat())
}

private fun screenToLatLng(sx: Float, sy: Float, cam: MapCameraState, halfW: Float, halfH: Float): GeoPoint {
    val (cx, cy) = MapsGeoMath.latLngToWorldPx(cam.centerLat, cam.centerLng, cam.zoom)
    val rx = (sx - halfW).toDouble()
    val ry = (sy - halfH).toDouble()
    val rad = cam.bearingDeg * PI / 180.0
    val dx = rx * cos(rad) - ry * sin(rad)
    val dy = rx * sin(rad) + ry * cos(rad)
    return MapsGeoMath.worldPxToLatLng(cx + dx, cy + dy, cam.zoom)
}

private fun isInViewport(pos: Offset, size: Size, pad: Float = 36f): Boolean =
    pos.x >= -pad && pos.x <= size.width + pad && pos.y >= -pad && pos.y <= size.height + pad

private fun DrawScope.drawOfflineGrid(color: Color) {
    val step = 64.dp.toPx()
    var x = 0f
    while (x <= size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawRoutePolyline(
    points: List<Pair<Double, Double>>,
    zoom: Float,
    centerWx: Double,
    centerWy: Double,
    halfW: Float,
    halfH: Float,
    color: Color,
    strokeWidth: Float
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { idx, (lat, lng) ->
        val (wx, wy) = MapsGeoMath.latLngToWorldPx(lat, lng, zoom)
        val x = (halfW + wx - centerWx).toFloat()
        val y = (halfH + wy - centerWy).toFloat()
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawTeardropPin(tip: Offset, color: Color, scale: Float = 1f) {
    val r = 11.dp.toPx() * scale
    val h = 28.dp.toPx() * scale
    val cy = tip.y - h + r
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        cubicTo(tip.x - r * 1.15f, tip.y - h * 0.45f, tip.x - r, cy - r * 0.1f, tip.x, cy - r)
        cubicTo(tip.x + r, cy - r * 0.1f, tip.x + r * 1.15f, tip.y - h * 0.45f, tip.x, tip.y)
        close()
    }
    drawCircle(Color.Black.copy(alpha = 0.28f), radius = 5.dp.toPx() * scale, center = Offset(tip.x, tip.y + 1.dp.toPx()))
    drawPath(path, color = color)
    drawPath(path, color = Color.White, style = Stroke(width = 1.8.dp.toPx()))
    drawCircle(Color.White, radius = 4.dp.toPx() * scale, center = Offset(tip.x, cy))
}
