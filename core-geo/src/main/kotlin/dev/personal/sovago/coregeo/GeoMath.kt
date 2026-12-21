package dev.personal.sovago.coregeo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** Cặp tọa độ địa lý đơn giản dùng chung giữa các module. */
data class LatLon(
    val latitude: Double,
    val longitude: Double,
)

/** Tiện ích hình học cầu & lưới không gian thuần Kotlin. */
object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    const val DEFAULT_CELL_DEG = 0.01 // ~1.1 km tại xích đạo / Việt Nam

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    /** Hướng di chuyển từ điểm 1 đến điểm 2 trong miền [0, 360). */
    fun bearingDeg(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val deg = atan2(y, x) * 180.0 / PI
        return normalizeBearingDeg(deg.toFloat())
    }

    fun normalizeBearingDeg(deg: Float): Float {
        var normalized = deg % 360f
        if (normalized < 0f) normalized += 360f
        return normalized
    }

    /** Góc lệch nhỏ nhất giữa 2 hướng trong miền [0, 180]. */
    fun angleDiffDeg(a: Float, b: Float): Float {
        val diff = abs(normalizeBearingDeg(a) - normalizeBearingDeg(b))
        return if (diff > 180f) 360f - diff else diff
    }

    /** Khoảng cách ngắn nhất từ điểm (lat, lon) đến đoạn thẳng (a -> b) theo phép chiếu phẳng cục bộ. */
    fun distanceToSegmentMeters(
        lat: Double,
        lon: Double,
        a: LatLon,
        b: LatLon,
    ): Double {
        val refLatRad = Math.toRadians((a.latitude + b.latitude) * 0.5)
        val metersPerDegLat = EARTH_RADIUS_METERS * PI / 180.0
        val metersPerDegLon = metersPerDegLat * cos(refLatRad)

        val px = (lon - a.longitude) * metersPerDegLon
        val py = (lat - a.latitude) * metersPerDegLat
        val bx = (b.longitude - a.longitude) * metersPerDegLon
        val by = (b.latitude - a.latitude) * metersPerDegLat

        val lenSq = bx * bx + by * by
        if (lenSq <= 1e-6) {
            return sqrt(px * px + py * py)
        }
        val t = ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val dx = px - t * bx
        val dy = py - t * by
        return sqrt(dx * dx + dy * dy)
    }

    fun distanceToPolylineMeters(
        lat: Double,
        lon: Double,
        polyline: List<LatLon>,
    ): Double {
        if (polyline.isEmpty()) return Double.POSITIVE_INFINITY
        if (polyline.size == 1) {
            return haversineMeters(lat, lon, polyline[0].latitude, polyline[0].longitude)
        }
        var best = Double.POSITIVE_INFINITY
        for (i in 0 until polyline.size - 1) {
            val d = distanceToSegmentMeters(lat, lon, polyline[i], polyline[i + 1])
            if (d < best) best = d
        }
        return best
    }

    /** Khóa ô lưới không gian dùng để đánh chỉ mục SQLite (Room). */
    fun gridCellKey(
        lat: Double,
        lon: Double,
        cellDeg: Double = DEFAULT_CELL_DEG,
    ): String {
        val row = floor(lat / cellDeg).toLong()
        val col = floor(lon / cellDeg).toLong()
        return "$row:$col"
    }

    /** Trả về danh sách các ô lưới vuông phủ hết bán kính yêu cầu (tối thiểu 3x3). */
    fun surroundingGridKeys(
        lat: Double,
        lon: Double,
        radiusMeters: Float,
        cellDeg: Double = DEFAULT_CELL_DEG,
    ): List<String> {
        val centerRow = floor(lat / cellDeg).toLong()
        val centerCol = floor(lon / cellDeg).toLong()
        val metersPerCellLat = cellDeg * 111_320.0
        val ring = kotlin.math.ceil(radiusMeters / metersPerCellLat).toLong().coerceIn(1L, 5L)
        val keys = ArrayList<String>(((ring * 2 + 1) * (ring * 2 + 1)).toInt())
        for (dr in -ring..ring) {
            for (dc in -ring..ring) {
                keys.add("${centerRow + dr}:${centerCol + dc}")
            }
        }
        return keys
    }
}
