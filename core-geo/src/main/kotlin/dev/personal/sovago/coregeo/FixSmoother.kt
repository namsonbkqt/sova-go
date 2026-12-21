package dev.personal.sovago.coregeo

import kotlin.math.abs

/**
 * Bộ lọc nhiễu GPS thuần Kotlin (chạy tốt trên JUnit JVM).
 * - Bỏ qua điểm có accuracy > maxAccuracyMeters.
 * - Hạn chế spike tốc độ bất hợp lý khi tín hiệu yếu.
 * - Làm mượt tốc độ bằng EMA + ngưỡng chết 2.5 km/h -> 0.
 * - Tự suy ra bearingDeg từ chuyển động >= 6m nếu chip không trả hướng hợp lệ.
 * - Chuyển trạng thái LOST_TUNNEL nếu quá 5 giây không có fix hợp lệ.
 */
class FixSmoother(
    private val maxAccuracyMeters: Float = 50f,
    private val goodAccuracyMeters: Float = 15f,
    private val emaAlpha: Float = 0.45f,
    private val stationaryDeadzoneKmh: Float = 2.5f,
    private val minBearingDistanceMeters: Double = 6.0,
    private val tunnelTimeoutMs: Long = 5_000L,
) {
    private var lastAccepted: FilteredFix? = null
    private var smoothedSpeedKmh: Float = 0f
    private var bearingAnchor: LatLon? = null
    private var lastBearingDeg: Float? = null

    fun reset() {
        lastAccepted = null
        smoothedSpeedKmh = 0f
        bearingAnchor = null
        lastBearingDeg = null
    }

    fun process(raw: RawFix): FilteredFix? {
        if (!raw.accuracyMeters.isFinite() || raw.accuracyMeters <= 0f || raw.accuracyMeters > maxAccuracyMeters) {
            return null
        }

        val prev = lastAccepted
        val rawSpeedKmh = resolveRawSpeedKmh(raw, prev)
        if (prev != null) {
            val dtSec = ((raw.timestampMs - prev.timestampMs).coerceAtLeast(1L)) / 1000.0
            val speedJump = abs(rawSpeedKmh - prev.speedKmh)
            // Khi tín hiệu GPS yếu (> 15m), loại bỏ cú nhảy vận tốc phi lý (> 30 km/h trong 1s)
            if (raw.accuracyMeters > goodAccuracyMeters && dtSec <= 2.5 && speedJump > 30f * dtSec.coerceAtLeast(1.0)) {
                return null
            }
        }

        val candidateSpeed = if (prev == null) {
            rawSpeedKmh
        } else {
            emaAlpha * rawSpeedKmh + (1f - emaAlpha) * smoothedSpeedKmh
        }
        smoothedSpeedKmh = if (candidateSpeed < stationaryDeadzoneKmh) 0f else candidateSpeed

        val resolvedBearing = resolveBearing(raw, smoothedSpeedKmh)
        val signalState = if (raw.accuracyMeters <= goodAccuracyMeters) {
            SignalState.GOOD
        } else {
            SignalState.DEGRADED
        }

        val fix = FilteredFix(
            latitude = raw.latitude,
            longitude = raw.longitude,
            speedKmh = smoothedSpeedKmh,
            bearingDeg = resolvedBearing,
            accuracyMeters = raw.accuracyMeters,
            timestampMs = raw.timestampMs,
            signalState = signalState,
        )
        lastAccepted = fix
        return fix
    }

    /** Kiểm tra timeout mất tín hiệu (vd: đi vào hầm hoặc mất vệ tinh). */
    fun checkTimeout(nowMs: Long): SignalState {
        val prev = lastAccepted ?: return SignalState.LOST_TUNNEL
        return if (nowMs - prev.timestampMs > tunnelTimeoutMs) {
            SignalState.LOST_TUNNEL
        } else {
            prev.signalState
        }
    }

    private fun resolveRawSpeedKmh(raw: RawFix, prev: FilteredFix?): Float {
        val chipSpeed = raw.speedMps
        if (chipSpeed != null && chipSpeed.isFinite() && chipSpeed >= 0f) {
            return (chipSpeed * 3.6f).coerceAtMost(220f)
        }
        if (prev == null) return 0f
        val dtSec = (raw.timestampMs - prev.timestampMs) / 1000.0
        if (dtSec <= 0.1) return prev.speedKmh
        val distM = GeoMath.haversineMeters(prev.latitude, prev.longitude, raw.latitude, raw.longitude)
        return ((distM / dtSec) * 3.6).toFloat().coerceIn(0f, 220f)
    }

    private fun resolveBearing(raw: RawFix, speedKmh: Float): Float? {
        val anchor = bearingAnchor
        val current = LatLon(raw.latitude, raw.longitude)

        if (raw.bearingDeg != null && raw.bearingDeg.isFinite() && speedKmh >= 4f) {
            lastBearingDeg = GeoMath.normalizeBearingDeg(raw.bearingDeg)
            bearingAnchor = current
            return lastBearingDeg
        }

        if (anchor == null) {
            bearingAnchor = current
            return lastBearingDeg
        }

        val movedMeters = GeoMath.haversineMeters(anchor.latitude, anchor.longitude, raw.latitude, raw.longitude)
        if (movedMeters >= minBearingDistanceMeters && speedKmh >= stationaryDeadzoneKmh) {
            lastBearingDeg = GeoMath.bearingDeg(anchor.latitude, anchor.longitude, raw.latitude, raw.longitude)
            bearingAnchor = current
        }
        return lastBearingDeg
    }
}
