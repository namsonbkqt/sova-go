package dev.personal.sovago

import android.content.Context
import dev.personal.sovago.alertsdb.AlertRepository
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.alertsdb.SovaAlertsDatabase
import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.VehicleProfile
import dev.personal.sovago.coregeo.LatLon
import dev.personal.sovago.coregeo.LocationProvider
import dev.personal.sovago.mapengine.PmTilesManager
import dev.personal.sovago.overlay.NavAlertService
import dev.personal.sovago.overlay.OverlayBridge
import dev.personal.sovago.overlay.OverlaySnapshot
import dev.personal.sovago.routing.GeoapifyGeocodingProvider
import dev.personal.sovago.routing.GeoapifyRoutingProvider
import dev.personal.sovago.routing.PlaceResult
import dev.personal.sovago.routing.RouteCacheStore
import dev.personal.sovago.routing.RoutePlan
import dev.personal.sovago.routing.RouteProgress
import dev.personal.sovago.routing.RouteTracker
import dev.personal.sovago.routing.RoutingResult
import dev.personal.sovago.voicealert.AlertEngine
import dev.personal.sovago.voicealert.AlertEvaluation
import dev.personal.sovago.voicealert.AlertSpeaker
import dev.personal.sovago.voicealert.AudioMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * DI thủ công gọn nhẹ và điều phối runtime dùng chung giữa UI và Foreground Service.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settingsRepository = SettingsRepository(appContext)
    val locationProvider = LocationProvider(appContext)
    val database = SovaAlertsDatabase.getInstance(appContext)
    val alertRepository = AlertRepository(database.alertDao())
    val pmTilesManager = PmTilesManager(appContext)
    val routeCacheStore = RouteCacheStore(File(appContext.filesDir, "cache/route_cache.json"))
    val routeTracker = RouteTracker()
    val alertEngine = AlertEngine()
    val alertSpeaker = AlertSpeaker(appContext)

    private val _currentSettings = MutableStateFlow(AppSettings())
    val currentSettings: StateFlow<AppSettings> = _currentSettings.asStateFlow()

    val routingProvider = GeoapifyRoutingProvider(apiKeyProvider = { _currentSettings.value.geoapifyApiKey })
    val geocodingProvider = GeoapifyGeocodingProvider(
        apiKeyProvider = { _currentSettings.value.geoapifyApiKey },
        photonBaseUrlProvider = { _currentSettings.value.photonBaseUrl },
    )

    private val _activeRoute = MutableStateFlow<RoutePlan?>(null)
    val activeRoute: StateFlow<RoutePlan?> = _activeRoute.asStateFlow()

    private val _routeProgress = MutableStateFlow<RouteProgress?>(null)
    val routeProgress: StateFlow<RouteProgress?> = _routeProgress.asStateFlow()

    private val _lastEvaluation = MutableStateFlow(
        AlertEvaluation(
            currentLimitKmh = null,
            currentLimitSource = null,
            currentLimitVerified = false,
            isOverspeed = false,
            upcomingAlert = null,
            eventsToSpeak = emptyList(),
        ),
    )
    val lastEvaluation: StateFlow<AlertEvaluation> = _lastEvaluation.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var activeDestination: PlaceResult? = null
    private var serviceRunning = false

    init {
        OverlayBridge.openAppClassName = MainActivity::class.java.name
        OverlayBridge.onQuickPin = { type, limit -> quickSaveAtCurrentFix(type, limit) }
        OverlayBridge.onToggleMute = { toggleMute() }
        OverlayBridge.onStopRequested = { stopDriveService(fromService = true) }

        appScope.launch {
            settingsRepository.settings.collectLatest { settings ->
                _currentSettings.value = settings
                pushOverlaySnapshot(locationProvider.currentFix.value, _lastEvaluation.value, _routeProgress.value)
            }
        }
        appScope.launch {
            locationProvider.currentFix.collectLatest { fix ->
                if (fix != null) onNewFix(fix)
            }
        }
    }

    fun startDriveService(showOverlay: Boolean = true) {
        locationProvider.start()
        serviceRunning = true
        runCatching { NavAlertService.start(appContext, showOverlay) }
        pushOverlaySnapshot(locationProvider.currentFix.value, _lastEvaluation.value, _routeProgress.value)
    }

    fun stopDriveService(fromService: Boolean = false) {
        serviceRunning = false
        locationProvider.stop()
        if (!fromService) {
            runCatching { NavAlertService.stop(appContext) }
        }
        pushOverlaySnapshot(locationProvider.currentFix.value, _lastEvaluation.value, _routeProgress.value)
    }

    fun setRoute(plan: RoutePlan?, destination: PlaceResult?) {
        _activeRoute.value = plan
        activeDestination = destination
        routeTracker.setRoute(plan)
        if (plan == null) _routeProgress.value = null
        pushOverlaySnapshot(locationProvider.currentFix.value, _lastEvaluation.value, _routeProgress.value)
    }

    fun quickSaveAtCurrentFix(type: AlertType, speedLimitKmh: Int?, note: String? = null) {
        val fix = locationProvider.currentFix.value ?: run {
            _statusMessage.value = "Chưa có tín hiệu GPS để lưu điểm."
            return
        }
        val settings = _currentSettings.value
        val carLimit = speedLimitKmh?.takeIf { settings.vehicleProfile == VehicleProfile.CAR || type == AlertType.SPEED_LIMIT }
        val motoLimit = speedLimitKmh?.takeIf { settings.vehicleProfile == VehicleProfile.MOTORCYCLE || type == AlertType.SPEED_LIMIT }
        appScope.launch {
            alertRepository.upsertPersonal(
                latitude = fix.latitude,
                longitude = fix.longitude,
                bearingDeg = fix.bearingDeg,
                type = type,
                speedLimitCarKmh = carLimit,
                speedLimitMotoKmh = motoLimit,
                note = note,
            )
            alertSpeaker.playBeep(urgent = false)
            _statusMessage.value = "Đã lưu điểm cá nhân: ${type.labelVi}${speedLimitKmh?.let { " ($it)" } ?: ""}"
        }
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun toggleMute() {
        appScope.launch {
            val current = settingsRepository.settings.first().audioMode
            val next = if (current == AudioMode.SILENT) AudioMode.VOICE_AND_BEEP else AudioMode.SILENT
            settingsRepository.setAudioMode(next)
        }
    }

    private suspend fun onNewFix(fix: FilteredFix) {
        val settings = _currentSettings.value
        val nearby = alertRepository.queryNearby(fix.latitude, fix.longitude, radiusMeters = 1_200f)
        val eval = alertEngine.evaluate(fix, nearby, settings.vehicleProfile, settings.toAlertPreferences())
        _lastEvaluation.value = eval
        eval.eventsToSpeak.forEach { alertSpeaker.speak(it, settings.toAlertPreferences()) }

        val progress = routeTracker.update(fix)
        _routeProgress.value = progress
        if (progress?.shouldRequestReroute == true) {
            val dest = activeDestination
            if (dest != null) {
                requestReroute(fix, dest, settings)
            }
        }
        pushOverlaySnapshot(fix, eval, progress)
    }

    private suspend fun requestReroute(fix: FilteredFix, dest: PlaceResult, settings: AppSettings) {
        val res = routingProvider.computeRoute(
            origin = LatLon(fix.latitude, fix.longitude),
            destination = LatLon(dest.latitude, dest.longitude),
            destinationLabel = dest.name,
            profile = settings.vehicleProfile,
        )
        if (res is RoutingResult.Success) {
            _activeRoute.value = res.data
            routeTracker.setRoute(res.data)
            routeCacheStore.saveRoute(res.data)
            alertSpeaker.speakPlainText("Đã tính lại tuyến đường", settings.toAlertPreferences())
        }
    }

    private fun pushOverlaySnapshot(
        fix: FilteredFix?,
        eval: AlertEvaluation,
        progress: RouteProgress?,
    ) {
        val settings = _currentSettings.value
        OverlayBridge.update(
            OverlaySnapshot(
                speedKmh = fix?.speedKmh?.toInt() ?: 0,
                limitKmh = eval.currentLimitKmh, // null -> hiển thị "--"
                isOverspeed = eval.isOverspeed,
                upcomingTitle = eval.upcomingAlert?.titleVi,
                upcomingDistanceMeters = eval.upcomingAlert?.distanceMeters?.toInt(),
                nextTurnText = progress?.nextStep?.let { "${it.instruction} (${it.distanceMeters.toInt()} m)" },
                signalState = fix?.signalState ?: locationProvider.signalState.value,
                profile = settings.vehicleProfile,
                audioMode = settings.audioMode,
                isServiceRunning = serviceRunning,
                overlayOpacity = settings.overlayOpacity,
            ),
        )
    }
}
