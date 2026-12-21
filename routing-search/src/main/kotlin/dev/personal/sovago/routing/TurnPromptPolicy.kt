package dev.personal.sovago.routing

import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.GeoMath
import dev.personal.sovago.coregeo.LatLon
import dev.personal.sovago.coregeo.SignalState

enum class TurnPromptPhase {
    APPROACHING_200M,
    IMMINENT_50M,
    ARRIVED,
}

data class TurnPrompt(
    val stepIndex: Int,
    val phase: TurnPromptPhase,
    val spokenTextVi: String,
)

/**
 * Quyết định thời điểm đọc giọng nói từng bước rẽ turn-by-turn (thuần Kotlin, dễ unit test).
 * - Báo trước ở ngưỡng 220m (chỉ 1 lần / bước).
 * - Báo sát ngã rẽ ở ngưỡng 55m (chỉ 1 lần / bước).
 * - Báo "Bạn đã tới điểm đến" khi `arrived == true`.
 */
class TurnPromptPolicy(
    private val farThresholdMeters: Double = 220.0,
    private val nearThresholdMeters: Double = 55.0,
) {
    private var activeRouteId: String? = null
    private val spokenKeys = HashSet<String>()

    fun reset(routeId: String?) {
        activeRouteId = routeId
        spokenKeys.clear()
    }

    fun evaluate(route: RoutePlan, progress: RouteProgress): TurnPrompt? {
        if (activeRouteId != route.id) {
            reset(route.id)
        }
        if (progress.arrived) {
            val key = "arrived"
            if (spokenKeys.add(key)) {
                val dest = route.destinationLabel.ifBlank { "điểm đến" }
                return TurnPrompt(progress.activeStepIndex, TurnPromptPhase.ARRIVED, "Bạn đã tới $dest")
            }
            return null
        }

        val step = progress.nextStep ?: return null
        val dist = progress.distanceToNextStepMeters
        val distRounded = ((dist / 10.0).toInt() * 10).coerceAtLeast(10)

        return when {
            dist <= nearThresholdMeters -> {
                val key = "${progress.activeStepIndex}:near"
                if (spokenKeys.add(key)) {
                    TurnPrompt(
                        stepIndex = progress.activeStepIndex,
                        phase = TurnPromptPhase.IMMINENT_50M,
                        spokenTextVi = "Sắp tới, ${step.instruction.replaceFirstChar { it.lowercase() }}",
                    )
                } else {
                    null
                }
            }
            dist <= farThresholdMeters -> {
                val key = "${progress.activeStepIndex}:far"
                if (spokenKeys.add(key)) {
                    TurnPrompt(
                        stepIndex = progress.activeStepIndex,
                        phase = TurnPromptPhase.APPROACHING_200M,
                        spokenTextVi = "Còn $distRounded mét, ${step.instruction.replaceFirstChar { it.lowercase() }}",
                    )
                } else {
                    null
                }
            }
            else -> null
        }
    }
}

/**
 * Nội suy chuỗi tọa độ `FilteredFix` dọc theo tuyến đường để chạy mô phỏng ngay tại nhà
 * (test giọng đọc chỉ đường + cảnh báo biển báo + camera bản đồ + HUD/overlay).
 */
object RouteSimulator {
    fun sampleAlongRoute(
        route: RoutePlan,
        distanceFromStartMeters: Double,
        speedKmh: Float = 50f,
        timestampMs: Long = System.currentTimeMillis(),
    ): Pair<FilteredFix, Boolean> {
        val pts = route.asLatLonList()
        if (pts.size < 2) {
            val p = pts.firstOrNull() ?: LatLon(16.0544, 108.2022)
            return FilteredFix(p.latitude, p.longitude, 0f, 0f, 5f, timestampMs, SignalState.GOOD) to true
        }
        var walked = 0.0
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val segLen = GeoMath.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            if (walked + segLen >= distanceFromStartMeters) {
                val ratio = if (segLen > 0.01) ((distanceFromStartMeters - walked) / segLen).coerceIn(0.0, 1.0) else 0.0
                val lat = a.latitude + (b.latitude - a.latitude) * ratio
                val lon = a.longitude + (b.longitude - a.longitude) * ratio
                val bearing = GeoMath.bearingDeg(a.latitude, a.longitude, b.latitude, b.longitude)
                return FilteredFix(lat, lon, speedKmh, bearing, 5f, timestampMs, SignalState.GOOD) to false
            }
            walked += segLen
        }
        val last = pts.last()
        val prev = pts[pts.lastIndex - 1]
        val finalBearing = GeoMath.bearingDeg(prev.latitude, prev.longitude, last.latitude, last.longitude)
        return FilteredFix(last.latitude, last.longitude, 0f, finalBearing, 5f, timestampMs, SignalState.GOOD) to true
    }

    /** Tạo điểm xuất phát giả lập cách điểm đích ~0.012 độ (~1.3 km) khi trong nhà chưa có GPS. */
    fun demoOriginNear(destination: LatLon): LatLon =
        LatLon(destination.latitude - 0.010, destination.longitude - 0.008)
}
