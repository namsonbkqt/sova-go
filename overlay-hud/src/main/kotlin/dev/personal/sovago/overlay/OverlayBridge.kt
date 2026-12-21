package dev.personal.sovago.overlay

import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.coregeo.SignalState
import dev.personal.sovago.coregeo.VehicleProfile
import dev.personal.sovago.voicealert.AudioMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OverlaySnapshot(
    val speedKmh: Int = 0,
    /** null = chưa có dữ liệu maxspeed → hiển thị `--` */
    val limitKmh: Int? = null,
    val isOverspeed: Boolean = false,
    val upcomingTitle: String? = null,
    val upcomingDistanceMeters: Int? = null,
    val nextTurnText: String? = null,
    val signalState: SignalState = SignalState.LOST_TUNNEL,
    val profile: VehicleProfile = VehicleProfile.CAR,
    val audioMode: AudioMode = AudioMode.VOICE_AND_BEEP,
    val isServiceRunning: Boolean = false,
    val overlayOpacity: Float = 0.94f,
)

/** Cầu nối trạng thái nhẹ trong cùng tiến trình giữa App, NavAlertService và Overlay. */
object OverlayBridge {
    private val _snapshot = MutableStateFlow(OverlaySnapshot())
    val snapshot: StateFlow<OverlaySnapshot> = _snapshot.asStateFlow()

    var onQuickPin: ((type: AlertType, speedLimitKmh: Int?) -> Unit)? = null
    var onToggleMute: (() -> Unit)? = null
    var onStopRequested: (() -> Unit)? = null
    var openAppClassName: String? = null

    fun update(snapshot: OverlaySnapshot) {
        _snapshot.value = snapshot
    }
}
