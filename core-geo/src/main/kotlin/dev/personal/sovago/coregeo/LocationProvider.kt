package dev.personal.sovago.coregeo

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Nguồn định vị trung tâm của SOVA Go.
 * Tự chuyển đổi chu kỳ 1000ms (đang di chuyển) / 3000ms (đứng yên > 15s) để tiết kiệm pin.
 */
class LocationProvider(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val smoother = FixSmoother()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _currentFix = MutableStateFlow<FilteredFix?>(null)
    val currentFix: StateFlow<FilteredFix?> = _currentFix.asStateFlow()

    private val _signalState = MutableStateFlow(SignalState.LOST_TUNNEL)
    val signalState: StateFlow<SignalState> = _signalState.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private var watchdogJob: Job? = null
    private var lastMovingAtMs: Long = 0L
    private var activeIntervalMs: Long = MOVING_INTERVAL_MS
    private var usingFallbackManager = false

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { onAndroidLocation(it) }
        }
    }

    private val fallbackListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onAndroidLocation(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) {
            _signalState.value = SignalState.LOST_TUNNEL
        }
    }

    @SuppressLint("MissingPermission")
    fun start(highAccuracyAlways: Boolean = false) {
        if (_isRunning.value) return
        smoother.reset()
        lastMovingAtMs = System.currentTimeMillis()
        activeIntervalMs = MOVING_INTERVAL_MS
        _isRunning.value = true

        try {
            requestFusedUpdates(MOVING_INTERVAL_MS)
            usingFallbackManager = false
        } catch (_: Throwable) {
            startFallbackGps(MOVING_INTERVAL_MS)
            usingFallbackManager = true
        }

        watchdogJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                val now = System.currentTimeMillis()
                val state = smoother.checkTimeout(now)
                if (_signalState.value != state) {
                    _signalState.value = state
                }
                if (!highAccuracyAlways && _isRunning.value && !usingFallbackManager) {
                    val desiredInterval = if (now - lastMovingAtMs > STATIONARY_THRESHOLD_MS) {
                        STATIONARY_INTERVAL_MS
                    } else {
                        MOVING_INTERVAL_MS
                    }
                    if (desiredInterval != activeIntervalMs) {
                        activeIntervalMs = desiredInterval
                        try {
                            fusedClient.removeLocationUpdates(fusedCallback)
                            requestFusedUpdates(desiredInterval)
                        } catch (_: Throwable) {
                            // Bỏ qua nếu hệ thống tạm từ chối thay đổi request
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        if (!_isRunning.value) return
        _isRunning.value = false
        watchdogJob?.cancel()
        watchdogJob = null
        try {
            fusedClient.removeLocationUpdates(fusedCallback)
        } catch (_: Throwable) {
        }
        try {
            locationManager.removeUpdates(fallbackListener)
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestFusedUpdates(intervalMs: Long) {
        val priority = if (intervalMs <= MOVING_INTERVAL_MS) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis((intervalMs / 2).coerceAtLeast(500L))
            .setWaitForAccurateLocation(false)
            .build()
        fusedClient.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
    }

    @SuppressLint("MissingPermission")
    private fun startFallbackGps(intervalMs: Long) {
        if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                intervalMs,
                1f,
                fallbackListener,
                Looper.getMainLooper(),
            )
        }
    }

    private fun onAndroidLocation(location: Location) {
        val raw = RawFix(
            latitude = location.latitude,
            longitude = location.longitude,
            speedMps = if (location.hasSpeed()) location.speed else null,
            bearingDeg = if (location.hasBearing()) location.bearing else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 999f,
            timestampMs = if (location.time > 0L) location.time else System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L,
        )
        val filtered = smoother.process(raw) ?: return
        if (filtered.speedKmh >= 3f) {
            lastMovingAtMs = filtered.timestampMs
        }
        _currentFix.value = filtered
        _signalState.value = filtered.signalState
    }

    companion object {
        const val MOVING_INTERVAL_MS = 1_000L
        const val STATIONARY_INTERVAL_MS = 3_000L
        const val STATIONARY_THRESHOLD_MS = 15_000L
    }
}
