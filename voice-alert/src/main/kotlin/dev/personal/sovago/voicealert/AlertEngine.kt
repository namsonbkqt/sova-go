package dev.personal.sovago.voicealert

import dev.personal.sovago.alertsdb.AlertPoint
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.alertsdb.DataSource
import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.GeoMath
import dev.personal.sovago.coregeo.VehicleProfile

/**
 * Bộ máy đánh giá cảnh báo giao thông thuần Kotlin.
 * - Lọc hướng di chuyển: bỏ qua điểm có bearing lệch > 65°.
 * - Lọc hình quạt đón phía trước: góc lệch tới điểm <= 55° (hoặc đã rất gần < 40m).
 * - Khoảng cách báo sớm động theo tốc độ: 180m / 300m / 500m.
 * - Cooldown chống báo lặp: 90s hoặc khi đi xa > 250m.
 * - Hysteresis quá tốc độ: vượt ngưỡng `limit + tolerance` >= 2s mới kêu, hết khi `<= limit`.
 * - Khi chưa có dữ liệu `maxspeed`: giữ `currentLimitKmh = null` để UI hiển thị `--`.
 */
class AlertEngine(
    private val maxBearingDiffDeg: Float = 65f,
    private val maxForwardConeDeg: Float = 55f,
    private val cooldownMs: Long = 90_000L,
    private val overspeedHoldMs: Long = 2_000L,
    private val overspeedBeepCooldownMs: Long = 10_000L,
) {
    private val spokenAtMsById = HashMap<String, Long>()
    private var activeLimitKmh: Int? = null
    private var activeLimitSource: DataSource? = null
    private var activeLimitVerified: Boolean = false
    private var overspeedStartMs: Long? = null
    private var lastOverspeedBeepMs: Long? = null
    private var isOverspeedActive: Boolean = false

    fun reset() {
        spokenAtMsById.clear()
        activeLimitKmh = null
        activeLimitSource = null
        activeLimitVerified = false
        overspeedStartMs = null
        lastOverspeedBeepMs = null
        isOverspeedActive = false
    }

    fun evaluate(
        fix: FilteredFix,
        nearbyPoints: List<AlertPoint>,
        profile: VehicleProfile,
        prefs: AlertPreferences,
    ): AlertEvaluation {
        val leadDistanceM = leadDistanceMeters(fix.speedKmh)
        val candidates = ArrayList<Pair<AlertPoint, Double>>()

        for (p in nearbyPoints) {
            if (p.deleted || !isEnabled(p.type, prefs)) continue
            val dist = GeoMath.haversineMeters(fix.latitude, fix.longitude, p.latitude, p.longitude)
            if (dist > leadDistanceM + 60.0) continue

            val vehicleBearing = fix.bearingDeg
            val pointBearing = p.bearingDeg
            if (vehicleBearing != null) {
                if (pointBearing != null && GeoMath.angleDiffDeg(vehicleBearing, pointBearing) > maxBearingDiffDeg) {
                    continue
                }
                if (dist >= 40.0) {
                    val toPoint = GeoMath.bearingDeg(fix.latitude, fix.longitude, p.latitude, p.longitude)
                    if (GeoMath.angleDiffDeg(vehicleBearing, toPoint) > maxForwardConeDeg) {
                        continue
                    }
                }
            }
            candidates.add(p to dist)

            // Khi đã đi qua rất gần (< 35m) biển tốc độ có dữ liệu rõ thì cập nhật giới hạn hiện hành
            if (dist <= 35.0) {
                val explicitLimit = p.limitFor(profile)
                if (explicitLimit != null && (p.type == AlertType.SPEED_LIMIT || p.type == AlertType.RESIDENTIAL_START || p.type == AlertType.RESIDENTIAL_END || p.type == AlertType.SPEED_CAMERA)) {
                    activeLimitKmh = explicitLimit
                    activeLimitSource = p.source
                    activeLimitVerified = p.verified
                }
            }
        }

        // Sắp xếp ưu tiên cao trước, khoảng cách gần trước
        candidates.sortWith(
            compareByDescending<Pair<AlertPoint, Double>> { it.first.priority().rank }
                .thenBy { it.second },
        )

        val upcomingPair = candidates.firstOrNull { it.second <= leadDistanceM }
        val upcomingEvent = upcomingPair?.let { (point, dist) -> buildEvent(point, dist, profile, fix.timestampMs) }

        val eventsToSpeak = ArrayList<AlertEvent>()
        // Cập nhật trạng thái quá tốc độ (hysteresis)
        val limit = activeLimitKmh
        if (limit != null && fix.speedKmh > limit + prefs.overspeedToleranceKmh) {
            if (overspeedStartMs == null) overspeedStartMs = fix.timestampMs
            if (fix.timestampMs - (overspeedStartMs ?: fix.timestampMs) >= overspeedHoldMs) {
                isOverspeedActive = true
                val prevBeep = lastOverspeedBeepMs
                if (prevBeep == null || fix.timestampMs - prevBeep >= overspeedBeepCooldownMs) {
                    lastOverspeedBeepMs = fix.timestampMs
                    eventsToSpeak.add(
                        AlertEvent(
                            id = "overspeed:$limit",
                            priority = AlertPriority.OVERSPEED,
                            alertType = AlertType.SPEED_LIMIT,
                            titleVi = "Vượt tốc độ $limit km/h",
                            spokenTextVi = "Bạn đang chạy quá tốc độ giới hạn $limit ki lô mét một giờ",
                            distanceMeters = 0.0,
                            source = activeLimitSource,
                            verified = activeLimitVerified,
                            createdAtMs = fix.timestampMs,
                            isBeepUrgent = true,
                        ),
                    )
                }
            }
        } else {
            if (limit == null || fix.speedKmh <= limit) {
                overspeedStartMs = null
                isOverspeedActive = false
            }
        }

        // Xét các điểm trong vùng báo sớm chưa bị cooldown
        for ((point, dist) in candidates) {
            if (dist > leadDistanceM) continue
            val lastSpoken = spokenAtMsById[point.id]
            if (lastSpoken != null && fix.timestampMs - lastSpoken < cooldownMs) continue
            spokenAtMsById[point.id] = fix.timestampMs
            eventsToSpeak.add(buildEvent(point, dist, profile, fix.timestampMs))
        }

        // Dọn cache cooldown cũ để không phình bộ nhớ RAM
        val expireBefore = fix.timestampMs - cooldownMs * 3
        val iter = spokenAtMsById.entries.iterator()
        while (iter.hasNext()) {
            if (iter.next().value < expireBefore) iter.remove()
        }

        eventsToSpeak.sortByDescending { it.priority.rank }

        return AlertEvaluation(
            currentLimitKmh = activeLimitKmh,
            currentLimitSource = activeLimitSource,
            currentLimitVerified = activeLimitVerified,
            isOverspeed = isOverspeedActive,
            upcomingAlert = upcomingEvent,
            eventsToSpeak = eventsToSpeak,
        )
    }

    /** Cho phép người dùng xóa nhanh tốc độ đoạn đang hiển thị (quay về `--`). */
    fun clearCurrentLimit() {
        activeLimitKmh = null
        activeLimitSource = null
        activeLimitVerified = false
        isOverspeedActive = false
        overspeedStartMs = null
    }

    private fun isEnabled(type: AlertType, prefs: AlertPreferences): Boolean = when (type) {
        AlertType.SPEED_CAMERA, AlertType.RED_LIGHT_CAMERA -> prefs.enableCameraAlerts
        AlertType.TRAFFIC_SIGNAL -> prefs.enableTrafficSignalAlerts
        AlertType.TOLL_GATE -> prefs.enableTollAlerts
        AlertType.RESIDENTIAL_START, AlertType.RESIDENTIAL_END -> prefs.enableResidentialAlerts
        else -> true
    }

    private fun leadDistanceMeters(speedKmh: Float): Double = when {
        speedKmh < 40f -> 180.0
        speedKmh <= 70f -> 300.0
        else -> 500.0
    }

    private fun buildEvent(
        point: AlertPoint,
        distanceM: Double,
        profile: VehicleProfile,
        nowMs: Long,
    ): AlertEvent {
        val distRounded = ((distanceM / 10.0).toInt() * 10).coerceAtLeast(10)
        val limit = point.limitFor(profile)
        val title = when (point.type) {
            AlertType.SPEED_LIMIT -> if (limit != null) "Tốc độ tối đa $limit" else "Biển tốc độ"
            AlertType.SPEED_CAMERA -> if (limit != null) "Camera tốc độ $limit" else "Camera tốc độ"
            else -> point.type.labelVi
        }
        val spoken = when (point.type) {
            AlertType.SPEED_LIMIT ->
                if (limit != null) "Phía trước $distRounded mét, giới hạn $limit ki lô mét một giờ"
                else "Phía trước có biển báo tốc độ"
            AlertType.SPEED_CAMERA ->
                if (limit != null) "Phía trước $distRounded mét có camera tốc độ $limit"
                else "Phía trước $distRounded mét có camera tốc độ"
            AlertType.RED_LIGHT_CAMERA -> "Phía trước có camera phạt nguội đèn đỏ"
            AlertType.RESIDENTIAL_START ->
                if (limit != null) "Sắp vào khu dân cư, tốc độ tối đa $limit"
                else "Sắp vào khu đông dân cư"
            AlertType.RESIDENTIAL_END -> "Hết khu vực đông dân cư"
            AlertType.NO_OVERTAKING -> "Phía trước có biển cấm vượt"
            AlertType.NO_OVERTAKING_END -> "Hết đoạn cấm vượt"
            AlertType.TOLL_GATE -> "Phía trước $distRounded mét có trạm thu phí"
            AlertType.RAILWAY_CROSSING -> "Chú ý, phía trước giao cắt đường sắt"
            AlertType.TRAFFIC_SIGNAL -> "Phía trước có đèn tín hiệu giao thông"
            AlertType.HAZARD_CUSTOM -> point.note ?: "Chú ý điểm cảnh báo phía trước"
        }
        return AlertEvent(
            id = point.id,
            priority = point.priority(),
            alertType = point.type,
            titleVi = title,
            spokenTextVi = spoken,
            distanceMeters = distanceM,
            source = point.source,
            verified = point.verified,
            createdAtMs = nowMs,
            isBeepUrgent = point.type == AlertType.SPEED_CAMERA || point.type == AlertType.RED_LIGHT_CAMERA,
        )
    }
}
