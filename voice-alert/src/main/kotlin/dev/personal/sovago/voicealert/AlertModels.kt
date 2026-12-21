package dev.personal.sovago.voicealert

import dev.personal.sovago.alertsdb.AlertPoint
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.alertsdb.DataSource

enum class AlertPriority(val rank: Int) {
    NAV_TURN(10),
    TOLL_OR_RAILWAY(20),
    RESIDENTIAL(30),
    SPEED_OR_OVERTAKING(40),
    CAMERA(50),
    OVERSPEED(60),
}

enum class AudioMode(val labelVi: String) {
    VOICE_AND_BEEP("Giọng nói + bíp"),
    BEEP_ONLY("Chỉ bíp"),
    SILENT("Im lặng"),
}

data class VoiceOption(
    val name: String,
    val labelVi: String,
    val localeTag: String,
    val requiresNetwork: Boolean,
)

enum class TtsStatus(val labelVi: String) {
    INITIALIZING("Đang khởi tạo giọng đọc..."),
    READY_VI("Đã sẵn sàng giọng tiếng Việt"),
    MISSING_VI_DATA("Máy chưa có gói giọng tiếng Việt (vi-VN)"),
    ERROR("Không khởi tạo được TTS"),
}

data class AlertPreferences(
    val overspeedToleranceKmh: Int = 3,
    val audioMode: AudioMode = AudioMode.VOICE_AND_BEEP,
    val speechRate: Float = 1.05f,
    val selectedVoiceName: String? = null,
    val enableTurnVoice: Boolean = true,
    val enableCameraAlerts: Boolean = true,
    val enableTrafficSignalAlerts: Boolean = false,
    val enableTollAlerts: Boolean = true,
    val enableResidentialAlerts: Boolean = true,
)

data class AlertEvent(
    val id: String,
    val priority: AlertPriority,
    val alertType: AlertType?,
    val titleVi: String,
    val spokenTextVi: String,
    val distanceMeters: Double,
    val source: DataSource?,
    val verified: Boolean,
    val createdAtMs: Long,
    val isBeepUrgent: Boolean = false,
)

data class AlertEvaluation(
    /** null = chưa có dữ liệu `maxspeed` trên đoạn đường → UI hiển thị `--`. */
    val currentLimitKmh: Int?,
    val currentLimitSource: DataSource?,
    val currentLimitVerified: Boolean,
    val isOverspeed: Boolean,
    val upcomingAlert: AlertEvent?,
    /** Các sự kiện mới cần phát ra loa ngay lúc này (đã sắp xếp ưu tiên giảm dần). */
    val eventsToSpeak: List<AlertEvent>,
)

fun AlertPoint.priority(): AlertPriority = when (type) {
    AlertType.SPEED_CAMERA, AlertType.RED_LIGHT_CAMERA -> AlertPriority.CAMERA
    AlertType.SPEED_LIMIT, AlertType.NO_OVERTAKING, AlertType.NO_OVERTAKING_END -> AlertPriority.SPEED_OR_OVERTAKING
    AlertType.RESIDENTIAL_START, AlertType.RESIDENTIAL_END -> AlertPriority.RESIDENTIAL
    AlertType.TOLL_GATE, AlertType.RAILWAY_CROSSING, AlertType.HAZARD_CUSTOM -> AlertPriority.TOLL_OR_RAILWAY
    AlertType.TRAFFIC_SIGNAL -> AlertPriority.NAV_TURN
}
