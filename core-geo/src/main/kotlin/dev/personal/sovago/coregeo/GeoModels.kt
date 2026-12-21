package dev.personal.sovago.coregeo

/** Loại phương tiện đang sử dụng để chọn profile tốc độ và tuyến đường. */
enum class VehicleProfile(val displayNameVi: String, val geoapifyMode: String) {
    CAR(displayNameVi = "Ô tô", geoapifyMode = "drive"),
    MOTORCYCLE(displayNameVi = "Xe máy", geoapifyMode = "motorcycle"),
}

/** Trạng thái chất lượng tín hiệu GPS. */
enum class SignalState {
    GOOD,
    DEGRADED,
    LOST_TUNNEL,
}

/** Mẫu tọa độ thô nhận trực tiếp từ chip GPS / FusedLocationProvider. */
data class RawFix(
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float?,
    val bearingDeg: Float?,
    val accuracyMeters: Float,
    val timestampMs: Long,
)

/** Mẫu GPS đã qua bộ lọc nhiễu để các module downstream dùng chung. */
data class FilteredFix(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Float,
    val bearingDeg: Float?,
    val accuracyMeters: Float,
    val timestampMs: Long,
    val signalState: SignalState,
)
