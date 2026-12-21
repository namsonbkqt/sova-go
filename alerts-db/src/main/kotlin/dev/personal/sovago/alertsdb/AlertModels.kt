package dev.personal.sovago.alertsdb

import dev.personal.sovago.coregeo.VehicleProfile

enum class AlertType(val labelVi: String) {
    SPEED_LIMIT("Biển tốc độ"),
    SPEED_CAMERA("Camera tốc độ"),
    RED_LIGHT_CAMERA("Camera đèn đỏ"),
    RESIDENTIAL_START("Vào khu dân cư"),
    RESIDENTIAL_END("Hết khu dân cư"),
    NO_OVERTAKING("Cấm vượt"),
    NO_OVERTAKING_END("Hết cấm vượt"),
    TOLL_GATE("Trạm thu phí"),
    RAILWAY_CROSSING("Giao cắt đường sắt"),
    TRAFFIC_SIGNAL("Đèn tín hiệu"),
    HAZARD_CUSTOM("Điểm cảnh báo"),
}

enum class DataSource(val labelVi: String) {
    OSM("OSM"),
    PERSONAL("Cá nhân"),
    IMPORTED("Nhập tay"),
}

data class AlertPoint(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDeg: Float? = null,
    val type: AlertType,
    val speedLimitCarKmh: Int? = null,
    val speedLimitMotoKmh: Int? = null,
    val source: DataSource = DataSource.PERSONAL,
    val verified: Boolean = source == DataSource.PERSONAL,
    val note: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
) {
    /** Trả về giới hạn tốc độ theo phương tiện; null nghĩa là thiếu dữ liệu (hiển thị `--`). */
    fun limitFor(profile: VehicleProfile): Int? = when (profile) {
        VehicleProfile.CAR -> speedLimitCarKmh
        VehicleProfile.MOTORCYCLE -> speedLimitMotoKmh ?: speedLimitCarKmh
    }
}

data class DecodeReport(
    val points: List<AlertPoint>,
    val skippedCount: Int,
    val outsideVietnamCount: Int,
)

data class ImportSummary(
    val insertedOrUpdated: Int,
    val skippedOverridden: Int,
    val skippedInvalid: Int,
    val outsideVietnamCount: Int,
)
