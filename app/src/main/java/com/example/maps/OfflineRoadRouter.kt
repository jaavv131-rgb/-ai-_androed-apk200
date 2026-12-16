package com.example.maps

import com.example.data.remote.ShamMapPoint
import com.example.data.remote.ShamRouteOption
import com.example.data.remote.ShamRouteStep
import com.example.data.remote.ShamTravelMode
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.PriorityQueue
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Compact on-device road graph & A* router built from OpenStreetMap Overpass highway data.
 * Supports driving (respecting oneway), cycling, and walking with realistic speeds and
 * Arabic turn-by-turn instruction generation derived from real street names and bearing deltas.
 */
object OfflineRoadRouter {
    private const val MAGIC = 0x53484D47 // "SHMG"
    private const val FORMAT_VERSION = 1

    const val FLAG_CAR = 1
    const val FLAG_BIKE = 2
    const val FLAG_FOOT = 4
    const val FLAG_MAJOR = 8

    data class GraphEdge(
        val to: Int,
        val distanceM: Float,
        val speedKmhCar: Short,
        val flags: Byte,
        val nameIndex: Int
    )

    class OfflineRoadGraph(
        val nodeLats: DoubleArray,
        val nodeLngs: DoubleArray,
        val names: Array<String>,
        val adjacency: Array<List<GraphEdge>>,
        val bounds: BoundingBox,
        val wayCount: Int
    ) {
        val nodeCount: Int get() = nodeLats.size

        fun extractRoadPreviews(maxSegments: Int = 1800): List<OfflineRoadSegmentPreview> {
            val out = ArrayList<OfflineRoadSegmentPreview>()
            for (u in adjacency.indices) {
                for (e in adjacency[u]) {
                    if (e.to > u) {
                        val isMajor = (e.flags.toInt() and FLAG_MAJOR) != 0
                        if (isMajor || out.size < maxSegments / 2) {
                            out.add(
                                OfflineRoadSegmentPreview(
                                    points = listOf(
                                        nodeLats[u] to nodeLngs[u],
                                        nodeLats[e.to] to nodeLngs[e.to]
                                    ),
                                    isMajor = isMajor
                                )
                            )
                            if (out.size >= maxSegments) return out
                        }
                    }
                }
            }
            return out
        }
    }

    fun buildFromOverpassJson(rawJson: String): OfflineRoadGraph {
        val root = JSONObject(rawJson)
        val elements = root.optJSONArray("elements")
            ?: return emptyGraph()

        val rawNodeLat = HashMap<Long, Double>()
        val rawNodeLng = HashMap<Long, Double>()
        data class RawWay(
            val nodes: LongArray,
            val highway: String,
            val name: String,
            val oneway: String,
            val maxspeed: Int?,
            val foot: String,
            val bicycle: String,
            val access: String
        )
        val ways = ArrayList<RawWay>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            when (el.optString("type")) {
                "node" -> {
                    val id = el.optLong("id", -1L)
                    if (id >= 0L) {
                        rawNodeLat[id] = el.optDouble("lat", Double.NaN)
                        rawNodeLng[id] = el.optDouble("lon", Double.NaN)
                    }
                }
                "way" -> {
                    val tags = el.optJSONObject("tags") ?: continue
                    val highway = tags.optString("highway").lowercase()
                    if (highway.isBlank() || highway in EXCLUDED_HIGHWAYS) continue
                    val access = tags.optString("access").lowercase()
                    if (access in setOf("private", "no")) continue
                    val nds = el.optJSONArray("nodes") ?: continue
                    if (nds.length() < 2) continue
                    val arr = LongArray(nds.length())
                    for (k in 0 until nds.length()) arr[k] = nds.optLong(k, -1L)
                    val name = tags.optString("name:ar").ifBlank { tags.optString("name") }.trim()
                    val oneway = tags.optString("oneway").lowercase()
                    val maxSpeed = parseMaxSpeed(tags.optString("maxspeed"))
                    ways.add(
                        RawWay(
                            nodes = arr,
                            highway = highway,
                            name = name,
                            oneway = oneway,
                            maxspeed = maxSpeed,
                            foot = tags.optString("foot").lowercase(),
                            bicycle = tags.optString("bicycle").lowercase(),
                            access = access
                        )
                    )
                }
            }
        }

        if (ways.isEmpty()) return emptyGraph()

        val osmToIdx = HashMap<Long, Int>()
        val lats = ArrayList<Double>()
        val lngs = ArrayList<Double>()
        val nameToIdx = HashMap<String, Int>().apply { put("", 0) }
        val names = ArrayList<String>().apply { add("") }
        val adj = ArrayList<MutableList<GraphEdge>>()

        fun getOrCreateNode(osmId: Long): Int? {
            osmToIdx[osmId]?.let { return it }
            val lat = rawNodeLat[osmId] ?: return null
            val lng = rawNodeLng[osmId] ?: return null
            if (lat.isNaN() || lng.isNaN()) return null
            val idx = lats.size
            osmToIdx[osmId] = idx
            lats.add(lat)
            lngs.add(lng)
            adj.add(ArrayList(4))
            return idx
        }

        fun getNameIdx(name: String): Int = nameToIdx.getOrPut(name) {
            val idx = names.size
            names.add(name)
            idx
        }

        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLng = Double.POSITIVE_INFINITY
        var maxLng = Double.NEGATIVE_INFINITY

        for (way in ways) {
            val profile = highwayProfile(way.highway, way.maxspeed, way.foot, way.bicycle)
            if (profile.fwdFlags == 0) continue
            val isRoundabout = way.highway == "roundabout"
            val onewayForward = way.oneway in setOf("yes", "true", "1") || isRoundabout
            val onewayReverse = way.oneway == "-1"
            val nameIdx = getNameIdx(way.name)

            for (k in 0 until way.nodes.lastIndex) {
                val u = getOrCreateNode(way.nodes[k]) ?: continue
                val v = getOrCreateNode(way.nodes[k + 1]) ?: continue
                if (u == v) continue
                val dist = MapsGeoMath.haversineMeters(lats[u], lngs[u], lats[v], lngs[v]).toFloat()
                    .coerceAtLeast(1f)

                var fwd = profile.fwdFlags
                var rev = profile.fwdFlags
                // Oneway restricts motor vehicles (and cars on roundabouts), while pedestrians can walk both ways
                if (onewayForward) rev = rev and FLAG_CAR.inv()
                if (onewayReverse) fwd = fwd and FLAG_CAR.inv()

                if ((fwd and (FLAG_CAR or FLAG_BIKE or FLAG_FOOT)) != 0) {
                    adj[u].add(GraphEdge(v, dist, profile.carSpeed.toShort(), fwd.toByte(), nameIdx))
                }
                if ((rev and (FLAG_CAR or FLAG_BIKE or FLAG_FOOT)) != 0) {
                    adj[v].add(GraphEdge(u, dist, profile.carSpeed.toShort(), rev.toByte(), nameIdx))
                }
            }
        }

        for (i in lats.indices) {
            val la = lats[i]
            val ln = lngs[i]
            if (la < minLat) minLat = la
            if (la > maxLat) maxLat = la
            if (ln < minLng) minLng = ln
            if (ln > maxLng) maxLng = ln
        }

        if (lats.isEmpty()) return emptyGraph()
        return OfflineRoadGraph(
            nodeLats = lats.toDoubleArray(),
            nodeLngs = lngs.toDoubleArray(),
            names = names.toTypedArray(),
            adjacency = adj.toTypedArray(),
            bounds = BoundingBox(minLat, minLng, maxLat, maxLng),
            wayCount = ways.size
        )
    }

    fun saveGraph(graph: OfflineRoadGraph, file: File) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        DataOutputStream(BufferedOutputStream(GZIPOutputStream(FileOutputStream(tmp)))).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(FORMAT_VERSION)
            out.writeInt(graph.wayCount)
            out.writeDouble(graph.bounds.minLat)
            out.writeDouble(graph.bounds.minLng)
            out.writeDouble(graph.bounds.maxLat)
            out.writeDouble(graph.bounds.maxLng)
            out.writeInt(graph.names.size)
            for (name in graph.names) out.writeUTF(name)
            out.writeInt(graph.nodeCount)
            for (i in 0 until graph.nodeCount) {
                out.writeDouble(graph.nodeLats[i])
                out.writeDouble(graph.nodeLngs[i])
            }
            for (i in 0 until graph.nodeCount) {
                val edges = graph.adjacency[i]
                out.writeInt(edges.size)
                for (e in edges) {
                    out.writeInt(e.to)
                    out.writeFloat(e.distanceM)
                    out.writeShort(e.speedKmhCar.toInt())
                    out.writeByte(e.flags.toInt())
                    out.writeInt(e.nameIndex)
                }
            }
        }
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    fun loadGraph(file: File): OfflineRoadGraph? {
        if (!file.exists() || file.length() < 16L) return null
        return runCatching {
            DataInputStream(BufferedInputStream(GZIPInputStream(FileInputStream(file)))).use { inp ->
                val magic = inp.readInt()
                val version = inp.readInt()
                if (magic != MAGIC || version != FORMAT_VERSION) return null
                val wayCount = inp.readInt()
                val bounds = BoundingBox(inp.readDouble(), inp.readDouble(), inp.readDouble(), inp.readDouble())
                val nameCount = inp.readInt()
                val names = Array(nameCount) { inp.readUTF() }
                val nodeCount = inp.readInt()
                val lats = DoubleArray(nodeCount)
                val lngs = DoubleArray(nodeCount)
                for (i in 0 until nodeCount) {
                    lats[i] = inp.readDouble()
                    lngs[i] = inp.readDouble()
                }
                val adj = Array<List<GraphEdge>>(nodeCount) {
                    val edgeCount = inp.readInt()
                    List(edgeCount) {
                        GraphEdge(
                            to = inp.readInt(),
                            distanceM = inp.readFloat(),
                            speedKmhCar = inp.readShort(),
                            flags = inp.readByte(),
                            nameIndex = inp.readInt()
                        )
                    }
                }
                OfflineRoadGraph(lats, lngs, names, adj, bounds, wayCount)
            }
        }.getOrNull()
    }

    fun route(
        graph: OfflineRoadGraph,
        waypoints: List<ShamMapPoint>,
        mode: ShamTravelMode,
        maxSnapMeters: Double = 1500.0
    ): ShamRouteOption? {
        if (graph.nodeCount < 2 || waypoints.size < 2) return null
        val modeFlag = when (mode) {
            ShamTravelMode.DRIVING -> FLAG_CAR
            ShamTravelMode.BICYCLING -> FLAG_BIKE
            ShamTravelMode.WALKING -> FLAG_FOOT
        }

        val hasOutgoing = BooleanArray(graph.nodeCount)
        val hasIncoming = BooleanArray(graph.nodeCount)
        for (u in 0 until graph.nodeCount) {
            for (e in graph.adjacency[u]) {
                if ((e.flags.toInt() and modeFlag) != 0) {
                    hasOutgoing[u] = true
                    hasIncoming[e.to] = true
                }
            }
        }

        val snapped = waypoints.mapIndexed { idx, wp ->
            val allowed = when (idx) {
                0 -> hasOutgoing
                waypoints.lastIndex -> hasIncoming
                else -> BooleanArray(graph.nodeCount) { hasOutgoing[it] || hasIncoming[it] }
            }
            findNearestRoutableNode(graph, wp.latitude, wp.longitude, allowed, maxSnapMeters)
                ?: return null
        }

        data class RawSegment(
            val fromIdx: Int,
            val toIdx: Int,
            val distanceM: Double,
            val durationS: Double,
            val streetName: String
        )

        val allSegments = ArrayList<RawSegment>()
        val fullPolyline = ArrayList<Pair<Double, Double>>()
        var totalDistM = 0.0
        var totalDurS = 0.0

        for (leg in 0 until snapped.lastIndex) {
            val startNode = snapped[leg]
            val goalNode = snapped[leg + 1]
            val edgePath = aStar(graph, startNode, goalNode, mode, modeFlag) ?: return null
            if (fullPolyline.isEmpty()) {
                fullPolyline.add(graph.nodeLats[startNode] to graph.nodeLngs[startNode])
            }
            var cur = startNode
            for (edge in edgePath) {
                val speedMps = edgeSpeedMps(edge, mode)
                val dur = edge.distanceM / speedMps
                totalDistM += edge.distanceM
                totalDurS += dur
                allSegments.add(
                    RawSegment(
                        fromIdx = cur,
                        toIdx = edge.to,
                        distanceM = edge.distanceM.toDouble(),
                        durationS = dur,
                        streetName = graph.names.getOrElse(edge.nameIndex) { "" }
                    )
                )
                fullPolyline.add(graph.nodeLats[edge.to] to graph.nodeLngs[edge.to])
                cur = edge.to
            }
        }

        if (allSegments.isEmpty()) return null

        val steps = ArrayList<ShamRouteStep>()
        var accDist = allSegments[0].distanceM
        var accDur = allSegments[0].durationS
        var curStreet = allSegments[0].streetName
        var stepStartLat = graph.nodeLats[allSegments[0].fromIdx]
        var stepStartLng = graph.nodeLngs[allSegments[0].fromIdx]
        var curManeuver = ManeuverType.DEPART
        var prevBearing = MapsGeoMath.initialBearingDeg(
            graph.nodeLats[allSegments[0].fromIdx],
            graph.nodeLngs[allSegments[0].fromIdx],
            graph.nodeLats[allSegments[0].toIdx],
            graph.nodeLngs[allSegments[0].toIdx]
        )
        var stepBearing = prevBearing

        fun flushStep() {
            val roundedDist = accDist.roundToLong()
            val roundedDur = accDur.roundToLong().coerceAtLeast(1L)
            steps.add(
                ShamRouteStep(
                    instruction = MapsGeoMath.maneuverToArabic(curManeuver, curStreet, stepBearing),
                    distanceText = MapsGeoMath.formatDistanceAr(accDist),
                    durationText = MapsGeoMath.formatDurationAr(roundedDur),
                    startLat = stepStartLat,
                    startLng = stepStartLng,
                    distanceMeters = roundedDist.toDouble(),
                    durationSeconds = roundedDur,
                    streetName = curStreet,
                    maneuverType = curManeuver,
                    bearingAfterDeg = stepBearing
                )
            )
        }

        for (i in 1 until allSegments.size) {
            val seg = allSegments[i]
            val bearing = MapsGeoMath.initialBearingDeg(
                graph.nodeLats[seg.fromIdx],
                graph.nodeLngs[seg.fromIdx],
                graph.nodeLats[seg.toIdx],
                graph.nodeLngs[seg.toIdx]
            )
            val delta = MapsGeoMath.normalizeAngleDelta(prevBearing, bearing)
            val turn = MapsGeoMath.classifyTurnManeuver(delta)
            val nameChanged = seg.streetName.isNotBlank() && seg.streetName != curStreet
            if ((turn != ManeuverType.STRAIGHT && abs(delta) >= 32f) || nameChanged) {
                flushStep()
                curManeuver = if (turn == ManeuverType.STRAIGHT) ManeuverType.STRAIGHT else turn
                curStreet = seg.streetName.ifBlank { curStreet }
                stepStartLat = graph.nodeLats[seg.fromIdx]
                stepStartLng = graph.nodeLngs[seg.fromIdx]
                stepBearing = bearing
                accDist = seg.distanceM
                accDur = seg.durationS
            } else {
                accDist += seg.distanceM
                accDur += seg.durationS
            }
            prevBearing = bearing
        }
        flushStep()

        val lastPt = fullPolyline.last()
        val destLabel = waypoints.last().label
        steps.add(
            ShamRouteStep(
                instruction = MapsGeoMath.maneuverToArabic(ManeuverType.ARRIVE, destLabel),
                distanceText = "0 م",
                durationText = "",
                startLat = lastPt.first,
                startLng = lastPt.second,
                distanceMeters = 0.0,
                durationSeconds = 0L,
                streetName = destLabel,
                maneuverType = ManeuverType.ARRIVE
            )
        )

        val majorStreet = allSegments
            .filter { it.streetName.isNotBlank() }
            .groupBy { it.streetName }
            .maxByOrNull { (_, list) -> list.sumOf { it.distanceM } }
            ?.key
            ?.let { "عبر $it" }
            ?: "مسار محلي دون إنترنت"

        val distMeters = totalDistM.roundToLong()
        val durSeconds = totalDurS.roundToLong().coerceAtLeast(30L)
        return ShamRouteOption(
            summary = majorStreet,
            distanceText = MapsGeoMath.formatDistanceAr(distMeters.toDouble()),
            distanceMeters = distMeters,
            durationText = MapsGeoMath.formatDurationAr(durSeconds),
            durationSeconds = durSeconds,
            polylinePoints = fullPolyline,
            steps = steps,
            isOffline = true,
            modeKey = mode.apiValue,
            labelAr = "دون إنترنت"
        )
    }

    private fun findNearestRoutableNode(
        graph: OfflineRoadGraph,
        lat: Double,
        lng: Double,
        allowed: BooleanArray,
        maxMeters: Double
    ): Int? {
        var bestIdx = -1
        var bestDist = maxMeters
        for (i in 0 until graph.nodeCount) {
            if (!allowed[i]) continue
            // Quick degree rejection before haversine
            if (abs(graph.nodeLats[i] - lat) > 0.025 || abs(graph.nodeLngs[i] - lng) > 0.03) continue
            val d = MapsGeoMath.haversineMeters(lat, lng, graph.nodeLats[i], graph.nodeLngs[i])
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestIdx >= 0) bestIdx else null
    }

    private data class QueueNode(val idx: Int, val fScore: Double) : Comparable<QueueNode> {
        override fun compareTo(other: QueueNode): Int = fScore.compareTo(other.fScore)
    }

    private fun aStar(
        graph: OfflineRoadGraph,
        start: Int,
        goal: Int,
        mode: ShamTravelMode,
        modeFlag: Int
    ): List<GraphEdge>? {
        if (start == goal) return emptyList()
        val n = graph.nodeCount
        val gScore = DoubleArray(n) { Double.POSITIVE_INFINITY }
        val cameFrom = IntArray(n) { -1 }
        val cameEdge = arrayOfNulls<GraphEdge>(n)
        val closed = BooleanArray(n)
        val open = PriorityQueue<QueueNode>()

        val maxSpeedMps = when (mode) {
            ShamTravelMode.DRIVING -> 110.0 / 3.6
            ShamTravelMode.BICYCLING -> 22.0 / 3.6
            ShamTravelMode.WALKING -> 5.5 / 3.6
        }
        val goalLat = graph.nodeLats[goal]
        val goalLng = graph.nodeLngs[goal]

        fun h(u: Int): Double =
            MapsGeoMath.haversineMeters(graph.nodeLats[u], graph.nodeLngs[u], goalLat, goalLng) / maxSpeedMps

        gScore[start] = 0.0
        open.add(QueueNode(start, h(start)))

        var iterations = 0
        val maxIterations = (n * 4).coerceAtLeast(15_000)

        while (open.isNotEmpty() && iterations++ < maxIterations) {
            val current = open.poll()?.idx ?: break
            if (current == goal) {
                val path = ArrayList<GraphEdge>()
                var c = goal
                while (c != start && c >= 0) {
                    val edge = cameEdge[c] ?: return null
                    path.add(edge)
                    c = cameFrom[c]
                }
                path.reverse()
                return path
            }
            if (closed[current]) continue
            closed[current] = true

            val baseG = gScore[current]
            for (edge in graph.adjacency[current]) {
                if ((edge.flags.toInt() and modeFlag) == 0) continue
                val next = edge.to
                if (closed[next]) continue
                val tentativeG = baseG + (edge.distanceM / edgeSpeedMps(edge, mode))
                if (tentativeG < gScore[next]) {
                    cameFrom[next] = current
                    cameEdge[next] = edge
                    gScore[next] = tentativeG
                    open.add(QueueNode(next, tentativeG + h(next)))
                }
            }
        }
        return null
    }

    private fun edgeSpeedMps(edge: GraphEdge, mode: ShamTravelMode): Double = when (mode) {
        ShamTravelMode.DRIVING -> edge.speedKmhCar.toDouble().coerceIn(10.0, 110.0) / 3.6
        ShamTravelMode.BICYCLING -> 16.0 / 3.6
        ShamTravelMode.WALKING -> 4.8 / 3.6
    }

    private data class HighwayProfile(val fwdFlags: Int, val carSpeed: Int)

    private fun highwayProfile(hw: String, maxSpeed: Int?, foot: String, bicycle: String): HighwayProfile {
        var car = false
        var bike = false
        var walk = false
        var major = false
        var defaultSpeed = 35
        when (hw) {
            "motorway", "motorway_link" -> { car = true; major = true; defaultSpeed = 90 }
            "trunk", "trunk_link" -> { car = true; major = true; defaultSpeed = 75 }
            "primary", "primary_link" -> { car = true; bike = true; walk = true; major = true; defaultSpeed = 55 }
            "secondary", "secondary_link" -> { car = true; bike = true; walk = true; major = true; defaultSpeed = 48 }
            "tertiary", "tertiary_link" -> { car = true; bike = true; walk = true; major = true; defaultSpeed = 40 }
            "residential", "unclassified", "roundabout" -> { car = true; bike = true; walk = true; defaultSpeed = 32 }
            "living_street" -> { car = true; bike = true; walk = true; defaultSpeed = 18 }
            "service" -> { car = true; bike = true; walk = true; defaultSpeed = 18 }
            "track" -> { bike = true; walk = true; defaultSpeed = 15 }
            "cycleway" -> { bike = true; walk = true; defaultSpeed = 16 }
            "footway", "pedestrian", "path", "steps" -> { walk = true; bike = hw == "pedestrian" || hw == "path"; defaultSpeed = 5 }
            else -> return HighwayProfile(0, 0)
        }
        if (foot == "no") walk = false
        if (bicycle == "no") bike = false
        var flags = 0
        if (car) flags = flags or FLAG_CAR
        if (bike) flags = flags or FLAG_BIKE
        if (walk) flags = flags or FLAG_FOOT
        if (major) flags = flags or FLAG_MAJOR
        return HighwayProfile(flags, (maxSpeed ?: defaultSpeed).coerceIn(10, 110))
    }

    private fun parseMaxSpeed(raw: String): Int? {
        if (raw.isBlank()) return null
        val digits = Regex("""(\d{2,3})""").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return if (raw.contains("mph", ignoreCase = true)) (digits * 1.609).roundToInt() else digits
    }

    private fun emptyGraph() = OfflineRoadGraph(
        nodeLats = DoubleArray(0),
        nodeLngs = DoubleArray(0),
        names = arrayOf(""),
        adjacency = emptyArray(),
        bounds = BoundingBox(0.0, 0.0, 0.0, 0.0),
        wayCount = 0
    )

    private val EXCLUDED_HIGHWAYS = setOf(
        "proposed", "construction", "abandoned", "raceway", "bridleway", "corridor", "elevator", "platform", "bus_stop"
    )
}
