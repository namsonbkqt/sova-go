package dev.personal.sovago.routing

import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.GeoMath
import dev.personal.sovago.coregeo.SignalState

/**
 * Theo dõi tiến độ dẫn đường & phát hiện lệch tuyến thuần Kotlin.
 * - Ngưỡng lệch: 45m (GOOD) / 60m (DEGRADED).
 * - Cần 2 fix liên tiếp vượt ngưỡng mới bật `offRoute`.
 * - Cooldown tối thiểu 8 giây giữa các lần gọi reroute để không đốt quota API.
 */
class RouteTracker(
    private val goodOffRouteMeters: Double = 45.0,
    private val degradedOffRouteMeters: Double = 60.0,
    private val requiredConsecutiveOffRoute: Int = 2,
    private val rerouteCooldownMs: Long = 8_000L,
    private val arrivalMeters: Double = 25.0,
) {
    private var activePlan: RoutePlan? = null
    private var polyline = emptyList<dev.personal.sovago.coregeo.LatLon>()
    private var stepIndex = 0
    private var consecutiveOffRoute = 0
    private var lastRerouteAtMs: Long? = null

    fun setRoute(plan: RoutePlan?) {
        activePlan = plan
        polyline = plan?.asLatLonList().orEmpty()
        stepIndex = 0
        consecutiveOffRoute = 0
        lastRerouteAtMs = null
    }

    fun update(fix: FilteredFix): RouteProgress? {
        val plan = activePlan ?: return null
        if (polyline.isEmpty()) return null

        val dest = polyline.last()
        val distToDest = GeoMath.haversineMeters(fix.latitude, fix.longitude, dest.latitude, dest.longitude)
        val arrived = distToDest <= arrivalMeters

        val offRouteDist = GeoMath.distanceToPolylineMeters(fix.latitude, fix.longitude, polyline)
        val threshold = if (fix.signalState == SignalState.GOOD) goodOffRouteMeters else degradedOffRouteMeters
        if (!arrived && offRouteDist > threshold) {
            consecutiveOffRoute++
        } else {
            consecutiveOffRoute = 0
        }
        val offRoute = consecutiveOffRoute >= requiredConsecutiveOffRoute
        val prevReroute = lastRerouteAtMs
        val canReroute = offRoute && (prevReroute == null || fix.timestampMs - prevReroute >= rerouteCooldownMs)
        if (canReroute) {
            lastRerouteAtMs = fix.timestampMs
        }

        // Tiến sang bước rẽ kế tiếp khi đã lại gần mốc bước hiện tại (< 35m)
        if (plan.steps.isNotEmpty() && stepIndex < plan.steps.lastIndex) {
            val currentStep = plan.steps[stepIndex]
            val distToAnchor = GeoMath.haversineMeters(
                fix.latitude,
                fix.longitude,
                currentStep.startLat,
                currentStep.startLon,
            )
            val nextStep = plan.steps[stepIndex + 1]
            val distToNext = GeoMath.haversineMeters(
                fix.latitude,
                fix.longitude,
                nextStep.startLat,
                nextStep.startLon,
            )
            if (distToNext < 40.0 || (stepIndex == 0 && distToAnchor > 40.0)) {
                stepIndex++
            }
        }

        val upcoming = plan.steps.getOrNull(stepIndex)
        val distToNextTurn = upcoming?.let {
            GeoMath.haversineMeters(fix.latitude, fix.longitude, it.startLat, it.startLon)
        } ?: distToDest

        val remainingDist = if (arrived) 0.0 else distToDest.coerceAtMost(plan.distanceMeters)
        val avgSpeedMps = if (plan.durationSeconds > 0.0) {
            (plan.distanceMeters / plan.durationSeconds).coerceAtLeast(3.0)
        } else {
            10.0
        }
        val remainingDuration = if (arrived) 0.0 else remainingDist / avgSpeedMps

        return RouteProgress(
            activeStepIndex = stepIndex,
            nextStep = upcoming,
            distanceToNextStepMeters = distToNextTurn,
            remainingDistanceMeters = remainingDist,
            remainingDurationSeconds = remainingDuration,
            distanceFromRouteMeters = offRouteDist,
            offRoute = offRoute,
            arrived = arrived,
            shouldRequestReroute = canReroute,
        )
    }
}
