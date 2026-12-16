package com.example.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDeg: Float?
)

/**
 * Battery-aware, foreground-only GPS tracker using FusedLocationProviderClient with automatic
 * fallback to Android's native LocationManager for devices without Google Play Services or
 * when operating offline in remote areas.
 */
class MapsLocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient? = runCatching {
        LocationServices.getFusedLocationProviderClient(appContext)
    }.getOrNull()
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var activeCallback: LocationCallback? = null
    private var activeLegacyListener: LocationListener? = null
    private var currentHighAccuracy: Boolean? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun requestSingleFix(onFix: (GpsFix) -> Unit, onUnavailable: () -> Unit) {
        if (!hasLocationPermission()) {
            onUnavailable()
            return
        }
        val legacyBest = bestLastKnownLegacyLocation()
        if (legacyBest != null) {
            onFix(legacyBest.toGpsFix())
        }
        val fused = fusedClient
        if (fused == null) {
            if (legacyBest == null) onUnavailable()
            return
        }
        runCatching {
            fused.lastLocation
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        onFix(loc.toGpsFix())
                    } else if (legacyBest == null) {
                        runCatching {
                            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                                .addOnSuccessListener { cur ->
                                    if (cur != null) onFix(cur.toGpsFix()) else onUnavailable()
                                }
                                .addOnFailureListener { onUnavailable() }
                        }.onFailure { onUnavailable() }
                    }
                }
                .addOnFailureListener {
                    if (legacyBest == null) onUnavailable()
                }
        }.onFailure {
            if (legacyBest == null) onUnavailable()
        }
    }

    @SuppressLint("MissingPermission")
    fun startUpdates(highAccuracy: Boolean, onFix: (GpsFix) -> Unit) {
        if (!hasLocationPermission()) return
        if ((activeCallback != null || activeLegacyListener != null) && currentHighAccuracy == highAccuracy) {
            return
        }
        stopUpdates()
        currentHighAccuracy = highAccuracy

        val intervalMs = if (highAccuracy) 1_500L else 8_000L
        val minIntervalMs = if (highAccuracy) 1_000L else 4_000L
        val priority = if (highAccuracy) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY

        var fusedStarted = false
        val fused = fusedClient
        if (fused != null) {
            val req = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(minIntervalMs)
                .setWaitForAccurateLocation(false)
                .build()
            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    onFix(loc.toGpsFix())
                }
            }
            fusedStarted = runCatching {
                fused.requestLocationUpdates(req, cb, Looper.getMainLooper())
                activeCallback = cb
                true
            }.getOrDefault(false)
        }

        if (!fusedStarted) {
            startLegacyUpdates(intervalMs, if (highAccuracy) 2f else 15f, onFix)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLegacyUpdates(minTimeMs: Long, minDistanceM: Float, onFix: (GpsFix) -> Unit) {
        val lm = locationManager ?: return
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onFix(location.toGpsFix())
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        var registered = false
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (p in providers) {
            runCatching {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, minTimeMs, minDistanceM, listener, Looper.getMainLooper())
                    registered = true
                }
            }
        }
        if (registered) {
            activeLegacyListener = listener
        }
    }

    fun stopUpdates() {
        activeCallback?.let { cb ->
            runCatching { fusedClient?.removeLocationUpdates(cb) }
        }
        activeCallback = null
        activeLegacyListener?.let { listener ->
            runCatching { locationManager?.removeUpdates(listener) }
        }
        activeLegacyListener = null
        currentHighAccuracy = null
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLegacyLocation(): Location? {
        val lm = locationManager ?: return null
        val providers = runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.accuracy < best.accuracy || loc.time > best.time + 120_000L) {
                best = loc
            }
        }
        return best
    }

    private fun Location.toGpsFix(): GpsFix = GpsFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else 25f,
        speedMps = if (hasSpeed()) speed.coerceAtLeast(0f) else 0f,
        bearingDeg = if (hasBearing()) bearing else null
    )
}

/**
 * Lazy on-device Android TextToSpeech helper for offline Arabic turn-by-turn voice prompts.
 */
class MapsVoiceAnnouncer(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    private var pendingUtterance: String? = null

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (tts == null) {
            pendingUtterance = clean
            runCatching {
                tts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ready = true
                        runCatching {
                            val arLocale = Locale.forLanguageTag("ar")
                            val res = tts?.setLanguage(arLocale)
                            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts?.language = Locale.getDefault()
                            }
                            tts?.setSpeechRate(1.02f)
                            pendingUtterance?.let { pending ->
                                pendingUtterance = null
                                tts?.speak(pending, TextToSpeech.QUEUE_FLUSH, null, "sham_nav_init")
                            }
                        }
                    }
                }
            }
            return
        }
        if (!ready) {
            pendingUtterance = clean
            return
        }
        runCatching {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "sham_nav_${System.currentTimeMillis()}")
        }
    }

    fun stop() {
        pendingUtterance = null
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        pendingUtterance = null
        ready = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}

data class NavigationStepUpdate(
    val nextState: ActiveNavigationState,
    val shouldReroute: Boolean,
    val spokenPrompt: String?,
    val justArrived: Boolean
)

/**
 * Pure turn-by-turn navigation progress evaluator: snaps GPS fixes to the route polyline,
 * advances steps, formats Arabic voice prompts, checks off-route thresholds, and detects arrival.
 */
class NavigationProgressTracker {
    private var consecutiveOffRoute = 0
    private var lastRerouteAtMs = 0L
    private var lastAnnouncedStep = -1
    private var announced200mForStep = -1
    private var announced50mForStep = -1
    private var announcedArrival = false

    fun reset(initialStep: Int = 0) {
        consecutiveOffRoute = 0
        lastRerouteAtMs = 0L
        lastAnnouncedStep = initialStep
        announced200mForStep = -1
        announced50mForStep = -1
        announcedArrival = false
    }

    fun onLocation(
        state: ActiveNavigationState,
        fix: GpsFix,
        isWalking: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): NavigationStepUpdate {
        if (state.hasArrived) {
            return NavigationStepUpdate(state, false, null, false)
        }
        val route = state.route
        val poly = route.polylinePoints
        val steps = route.steps
        val snap = MapsGeoMath.snapPointToPolyline(fix.latitude, fix.longitude, poly)

        val destPt = poly.lastOrNull() ?: state.waypoints.lastOrNull()?.let { it.latitude to it.longitude }
        val distToDest = destPt?.let {
            MapsGeoMath.haversineMeters(fix.latitude, fix.longitude, it.first, it.second)
        } ?: snap.remainingMeters

        val arrivalThreshold = if (isWalking) 24.0 else 30.0
        if (distToDest <= arrivalThreshold && snap.remainingMeters <= 120.0) {
            val arrivedIdx = steps.lastIndex.coerceAtLeast(0)
            val prompt = if (!announcedArrival && !state.isVoiceMuted) {
                announcedArrival = true
                steps.lastOrNull()?.instruction?.ifBlank { "وصلت إلى وجهتك" } ?: "وصلت إلى وجهتك"
            } else {
                announcedArrival = true
                null
            }
            val next = state.copy(
                currentStepIndex = arrivedIdx,
                distanceToNextStepMeters = 0.0,
                remainingDistanceMeters = 0.0,
                remainingDurationSeconds = 0L,
                currentSpeedKmh = fix.speedMps * 3.6f,
                isOffRoute = false,
                isRerouting = false,
                hasArrived = true
            )
            return NavigationStepUpdate(next, false, prompt, justArrived = true)
        }

        // Advance current step monotonically when approaching upcoming maneuver locations
        var stepIdx = state.currentStepIndex.coerceIn(0, steps.lastIndex.coerceAtLeast(0))
        while (stepIdx < steps.lastIndex) {
            val upcoming = steps[stepIdx + 1]
            val distUpcoming = MapsGeoMath.haversineMeters(fix.latitude, fix.longitude, upcoming.startLat, upcoming.startLng)
            val advanceDist = if (isWalking) 25.0 else 36.0
            if (distUpcoming <= advanceDist) {
                stepIdx++
            } else {
                break
            }
        }

        val distToNextManeuver = if (stepIdx < steps.lastIndex) {
            val nextSt = steps[stepIdx + 1]
            MapsGeoMath.haversineMeters(fix.latitude, fix.longitude, nextSt.startLat, nextSt.startLng)
        } else {
            distToDest
        }

        val ratio = if (route.distanceMeters > 0L) {
            (snap.remainingMeters / route.distanceMeters.toDouble()).coerceIn(0.0, 1.5)
        } else 0.0
        val remainingDur = if (fix.speedMps >= 2.0f && !isWalking) {
            val liveEst = (snap.remainingMeters / fix.speedMps.toDouble()).toLong()
            val propEst = (route.durationSeconds * ratio).toLong()
            ((liveEst + propEst) / 2L).coerceAtLeast(1L)
        } else {
            (route.durationSeconds * ratio).toLong().coerceAtLeast(1L)
        }

        val offRouteThreshold = if (isWalking) 38.0 else 60.0
        val isOff = snap.distanceMeters > offRouteThreshold
        if (isOff) consecutiveOffRoute++ else consecutiveOffRoute = 0
        val shouldReroute = consecutiveOffRoute >= 2 && !state.isRerouting && (nowMs - lastRerouteAtMs >= 12_000L)
        if (shouldReroute) {
            lastRerouteAtMs = nowMs
            consecutiveOffRoute = 0
        }

        var prompt: String? = null
        if (!state.isVoiceMuted) {
            val curInstruction = steps.getOrNull(stepIdx)?.instruction.orEmpty()
            val upcomingStep = steps.getOrNull(stepIdx + 1)
            if (stepIdx != lastAnnouncedStep && curInstruction.isNotBlank()) {
                lastAnnouncedStep = stepIdx
                prompt = curInstruction
            } else if (upcomingStep != null && !isOff) {
                val upIdx = stepIdx + 1
                if (distToNextManeuver in 35.0..75.0 && announced50mForStep != upIdx) {
                    announced50mForStep = upIdx
                    prompt = "بعد 50 متر، ${upcomingStep.instruction}"
                } else if (distToNextManeuver in 160.0..240.0 && announced200mForStep != upIdx && !isWalking) {
                    announced200mForStep = upIdx
                    prompt = "بعد 200 متر، ${upcomingStep.instruction}"
                }
            }
        }

        val nextState = state.copy(
            currentStepIndex = stepIdx,
            distanceToNextStepMeters = distToNextManeuver,
            remainingDistanceMeters = snap.remainingMeters,
            remainingDurationSeconds = remainingDur,
            currentSpeedKmh = fix.speedMps * 3.6f,
            isOffRoute = isOff,
            isRerouting = if (shouldReroute) true else state.isRerouting
        )
        return NavigationStepUpdate(nextState, shouldReroute, prompt, justArrived = false)
    }
}
