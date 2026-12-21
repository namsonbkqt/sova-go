package dev.personal.sovago.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Signpost
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.personal.sovago.AppContainer
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.coregeo.LatLon
import dev.personal.sovago.coregeo.SignalState
import dev.personal.sovago.coregeo.VehicleProfile
import dev.personal.sovago.mapengine.SovaMapView
import dev.personal.sovago.overlay.OverlayBridge
import dev.personal.sovago.routing.PlaceResult
import dev.personal.sovago.routing.RoutingResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class QuickSearchChip(
    val label: String,
    val icon: ImageVector,
    val query: String? = null,
    val openAlerts: Boolean = false,
)

private val QUICK_CHIPS = listOf(
    QuickSearchChip("Biển báo", Icons.Rounded.Signpost, openAlerts = true),
    QuickSearchChip("Trạm xăng", Icons.Rounded.LocalGasStation, query = "trạm xăng"),
    QuickSearchChip("Sửa xe", Icons.Rounded.Build, query = "sửa xe"),
    QuickSearchChip("Cà phê", Icons.Rounded.LocalCafe, query = "cà phê"),
    QuickSearchChip("Khách sạn", Icons.Rounded.Hotel, query = "khách sạn"),
    QuickSearchChip("Bệnh viện", Icons.Rounded.LocalHospital, query = "bệnh viện"),
)

@Composable
fun DriveScreen(
    container: AppContainer,
    onRequestLocationPermission: () -> Unit,
    onOpenAlertsTab: () -> Unit,
) {
    val realFix by container.locationProvider.currentFix.collectAsState()
    val simulatedFix by container.simulatedFix.collectAsState()
    val isSimulating by container.isSimulating.collectAsState()
    val fix = simulatedFix ?: realFix
    val signalState by container.locationProvider.signalState.collectAsState()
    val settings by container.currentSettings.collectAsState()
    val allPoints by container.alertRepository.observeAllActive().collectAsState(initial = emptyList())
    val activeRoute by container.activeRoute.collectAsState()
    val routeProgress by container.routeProgress.collectAsState()
    val eval by container.lastEvaluation.collectAsState()
    val overlaySnap by OverlayBridge.snapshot.collectAsState()
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var followVehicle by remember { mutableStateOf(true) }
    var tilt3d by remember { mutableStateOf(false) }
    var showQuickPin by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var focusPin by remember { mutableStateOf<LatLon?>(null) }
    var pinnedPlace by remember { mutableStateOf<PlaceResult?>(null) }

    LaunchedEffect(searchQuery, settings.geoapifyApiKey, settings.photonBaseUrl) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            searchMessage = null
            return@LaunchedEffect
        }
        delay(450L)
        val near = fix?.let { LatLon(it.latitude, it.longitude) }
        when (val res = container.geocodingProvider.search(q, near, limit = 8)) {
            is RoutingResult.Success -> {
                searchResults = res.data
                searchMessage = if (res.data.isEmpty()) "Không tìm thấy địa điểm phù hợp." else null
            }
            is RoutingResult.Failure -> {
                searchResults = emptyList()
                searchMessage = res.error.messageVi
            }
        }
    }

    val localPmTiles = if (container.pmTilesManager.hasValidLocalMap()) {
        container.pmTilesManager.defaultLocalFile
    } else {
        null
    }
    val mapModeLabel = remember(localPmTiles, settings.useRemotePmTilesStream, settings.pmtilesReleaseUrl) {
        when {
            localPmTiles != null -> "Offline PMTiles"
            settings.useRemotePmTilesStream && settings.pmtilesReleaseUrl.startsWith("https://") -> "Stream PMTiles"
            else -> "OpenFreeMap"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SovaMapView(
            fix = fix,
            alertPoints = allPoints,
            activeRoute = activeRoute,
            focusTarget = focusPin,
            localPmTiles = localPmTiles,
            remotePmTilesUrl = settings.pmtilesReleaseUrl,
            useRemotePmTilesStream = settings.useRemotePmTilesStream,
            darkMode = settings.darkMode,
            followVehicle = followVehicle,
            tilt3d = tilt3d,
            onUserPan = { followVehicle = false },
            modifier = Modifier.fillMaxSize(),
        )

        // === Cụm trên: Thanh tìm kiếm dạng viên thuốc + dải chip nhanh + banner dẫn đường ===
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Pill Search Bar + nút chuyển nhanh Ô tô / Xe máy
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Tìm địa điểm, địa chỉ...",
                                color = scheme.onSurfaceVariant,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp),
                            cursorBrush = SolidColor(scheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            searchResults = emptyList()
                            searchMessage = null
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Xoá", tint = scheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.primaryContainer,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clickable {
                                val next = if (settings.vehicleProfile == VehicleProfile.CAR) {
                                    VehicleProfile.MOTORCYCLE
                                } else {
                                    VehicleProfile.CAR
                                }
                                scope.launch { container.settingsRepository.setVehicleProfile(next) }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                if (settings.vehicleProfile == VehicleProfile.CAR) {
                                    Icons.Rounded.DirectionsCar
                                } else {
                                    Icons.Rounded.TwoWheeler
                                },
                                contentDescription = settings.vehicleProfile.displayNameVi,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = settings.vehicleProfile.displayNameVi,
                                color = scheme.onPrimaryContainer,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Dải chip nhanh kiểu bản đồ hiện đại
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Trạng thái GPS gọn gàng
                if (fix == null || signalState == SignalState.LOST_TUNNEL) {
                    val isWaiting = fix == null
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isWaiting) scheme.tertiary else scheme.error,
                        shadowElevation = 3.dp,
                    ) {
                        Text(
                            text = if (isWaiting) "Đang tìm GPS" else "Mất GPS",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                QUICK_CHIPS.forEach { chip ->
                    val isActive = chip.openAlerts && allPoints.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isActive) scheme.primary else scheme.surface.copy(alpha = 0.95f),
                        shadowElevation = 3.dp,
                        border = if (isActive) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clickable {
                                if (chip.openAlerts) {
                                    onOpenAlertsTab()
                                } else if (chip.query != null) {
                                    searchQuery = chip.query
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                chip.icon,
                                contentDescription = null,
                                tint = if (isActive) scheme.onPrimary else scheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (chip.openAlerts && allPoints.isNotEmpty()) {
                                    "${chip.label} (${allPoints.size})"
                                } else {
                                    chip.label
                                },
                                color = if (isActive) scheme.onPrimary else scheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Thông báo kết quả tìm / cảnh báo
            val msg = searchMessage
            AnimatedVisibility(visible = msg != null, enter = fadeIn(), exit = fadeOut()) {
                if (msg != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = scheme.surface.copy(alpha = 0.96f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = msg,
                            color = scheme.onSurface,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Danh sách gợi ý tìm kiếm
            AnimatedVisibility(visible = searchResults.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surface.copy(alpha = 0.98f),
                    shadowElevation = 8.dp,
                ) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(searchResults, key = { it.id }) { place ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val destLatLon = LatLon(place.latitude, place.longitude)
                                        focusPin = destLatLon
                                        pinnedPlace = place
                                        followVehicle = false
                                        searchResults = emptyList()
                                        searchQuery = place.name
                                        val origin = fix?.let { LatLon(it.latitude, it.longitude) }
                                        if (origin == null) {
                                            searchMessage = "Đã ghim ${place.name}. Chờ GPS hoặc bấm 'Mô phỏng' để chạy thử."
                                            onRequestLocationPermission()
                                            return@clickable
                                        }
                                        scope.launch {
                                            when (
                                                val routeRes = container.routingProvider.computeRoute(
                                                    origin = origin,
                                                    destination = destLatLon,
                                                    destinationLabel = place.name,
                                                    profile = settings.vehicleProfile,
                                                )
                                            ) {
                                                is RoutingResult.Success -> {
                                                    container.setRoute(routeRes.data, place)
                                                    container.routeCacheStore.saveRoute(routeRes.data)
                                                    searchMessage = if (settings.geoapifyApiKey.isBlank()) {
                                                        "Tuyến OSRM dự phòng (dán Geoapify key để tối ưu Xe máy)."
                                                    } else {
                                                        null
                                                    }
                                                    followVehicle = true
                                                }
                                                is RoutingResult.Failure -> {
                                                    searchMessage = routeRes.error.messageVi
                                                }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    place.name,
                                    color = scheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (place.address.isNotBlank()) {
                                    Text(
                                        place.address,
                                        fontSize = 12.sp,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }

            // Nút mô phỏng nhanh khi đã ghim điểm nhưng chưa có GPS trong nhà
            val pinned = pinnedPlace
            if (activeRoute == null && pinned != null && fix == null) {
                Button(
                    onClick = {
                        followVehicle = true
                        container.startDemoRouteTo(pinned)
                    },
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mô phỏng tới ${pinned.name}", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Navigation Banner chuyên nghiệp khi đang dẫn đường
            val nextTurn = routeProgress?.nextStep
            AnimatedVisibility(
                visible = activeRoute != null && nextTurn != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                if (activeRoute != null && nextTurn != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF0C4A6E),
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Directions,
                                    contentDescription = null,
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = nextTurn.instruction,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                    )
                                    val kmLeft = (routeProgress?.remainingDistanceMeters ?: 0.0) / 1000.0
                                    val minLeft = ((routeProgress?.remainingDurationSeconds ?: 0.0) / 60.0).toInt().coerceAtLeast(1)
                                    Text(
                                        text = "Còn %d phút • %.1f km • Bước tới %d m".format(
                                            minLeft,
                                            kmLeft,
                                            routeProgress?.distanceToNextStepMeters?.toInt() ?: 0,
                                        ) + if (isSimulating) " • MÔ PHỎNG" else "",
                                        color = Color(0xFFBAE6FD),
                                        fontSize = 12.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = {
                                    if (isSimulating) container.stopSimulation()
                                    else {
                                        followVehicle = true
                                        container.startSimulation(speedKmh = 54f)
                                    }
                                }) {
                                    Text(if (isSimulating) "Dừng mô phỏng" else "Mô phỏng", color = Color(0xFF4ADE80))
                                }
                                TextButton(onClick = { container.setRoute(null, null); pinnedPlace = null }) {
                                    Text("Kết thúc", color = Color(0xFFFCA5A5))
                                }
                            }
                        }
                    }
                }
            }

            // Biểu ngữ cảnh báo phía trước
            val upcoming = eval.upcomingAlert
            AnimatedVisibility(visible = upcoming != null, enter = fadeIn(), exit = fadeOut()) {
                if (upcoming != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (upcoming.verified) Color(0xFFDC2626) else Color(0xFFD97706),
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = "${upcoming.titleVi} • ${upcoming.distanceMeters.toInt()} m (${upcoming.source?.labelVi ?: "Khác"})",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // === Cột nút tròn nổi bên phải (giống app bản đồ hiện đại) ===
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MapRoundButton(
                icon = if (settings.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                contentDescription = "Đổi sáng/tối",
                active = false,
                onClick = { scope.launch { container.settingsRepository.setDarkMode(!settings.darkMode) } },
            )
            MapRoundButton(
                icon = Icons.Rounded.Layers,
                contentDescription = "Góc nhìn 3D",
                active = tilt3d,
                onClick = { tilt3d = !tilt3d },
            )
            MapRoundButton(
                icon = Icons.Rounded.MyLocation,
                contentDescription = "Về vị trí xe",
                active = followVehicle,
                onClick = { followVehicle = true },
            )
            Surface(
                shape = CircleShape,
                color = scheme.secondary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(52.dp)
                    .clickable { showQuickPin = !showQuickPin },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "Lưu nhanh điểm", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }

        // === Bảng chọn nhanh 1 chạm lưu điểm cá nhân ===
        AnimatedVisibility(
            visible = showQuickPin,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 104.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = scheme.surface.copy(alpha = 0.98f),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Lưu nhanh điểm tại vị trí & hướng hiện tại", fontWeight = FontWeight.Bold, color = scheme.onSurface, fontSize = 14.sp)
                        IconButton(onClick = { showQuickPin = false }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Đóng", tint = scheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(50, 60, 80, 90, 100, 120).forEach { spd ->
                            FilledTonalButton(
                                onClick = {
                                    container.quickSaveAtCurrentFix(AlertType.SPEED_LIMIT, spd)
                                    showQuickPin = false
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                contentPadding = PaddingValues(0.dp),
                            ) {
                                Text("$spd", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.SPEED_CAMERA, null)
                                showQuickPin = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.error),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                        ) { Text("Camera", fontSize = 12.sp) }
                        FilledTonalButton(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.RESIDENTIAL_START, null)
                                showQuickPin = false
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                        ) { Text("KDC R.420", fontSize = 12.sp) }
                        FilledTonalButton(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.HAZARD_CUSTOM, null)
                                showQuickPin = false
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                        ) { Text("Chú ý", fontSize = 12.sp) }
                    }
                }
            }
        }

        // === Thẻ đồng hồ tốc độ & điều khiển nền ở cạnh dưới ===
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(24.dp),
            color = if (eval.isOverspeed) scheme.errorContainer else scheme.surface.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (eval.isOverspeed) scheme.error else scheme.outlineVariant.copy(alpha = 0.5f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color.White, CircleShape)
                            .border(5.dp, Color(0xFFDC2626), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = eval.currentLimitKmh?.toString() ?: "--",
                            color = Color(0xFF111827),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${fix?.speedKmh?.toInt() ?: 0}",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (eval.isOverspeed) scheme.error else scheme.onSurface,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Text(
                                text = "km/h",
                                fontSize = 12.sp,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                        Text(
                            text = "$mapModeLabel • ${if (allPoints.isEmpty()) "0 điểm" else "${allPoints.size} điểm"}",
                            fontSize = 11.sp,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Button(
                    onClick = {
                        if (overlaySnap.isServiceRunning) container.stopDriveService()
                        else container.startDriveService(showOverlay = true)
                    },
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (overlaySnap.isServiceRunning) scheme.error else scheme.primary,
                    ),
                ) {
                    Icon(
                        if (overlaySnap.isServiceRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (overlaySnap.isServiceRunning) "Dừng nền" else "Chạy nền",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun MapRoundButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (active) scheme.primary else scheme.surface.copy(alpha = 0.95f),
        shadowElevation = 5.dp,
        border = if (active) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .size(46.dp)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (active) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
