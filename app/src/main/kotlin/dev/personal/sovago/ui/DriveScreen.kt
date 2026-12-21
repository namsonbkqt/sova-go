package dev.personal.sovago.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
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

@Composable
fun DriveScreen(
    container: AppContainer,
    onRequestLocationPermission: () -> Unit,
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

    var followVehicle by remember { mutableStateOf(true) }
    var tilt3d by remember { mutableStateOf(false) }
    var showQuickPin by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var focusPin by remember { mutableStateOf<LatLon?>(null) }
    var pinnedPlace by remember { mutableStateOf<PlaceResult?>(null) }

    // Debounce search 450ms để tiết kiệm quota API
    LaunchedEffect(searchQuery, settings.geoapifyApiKey, settings.photonBaseUrl) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            searchMessage = null
            return@LaunchedEffect
        }
        delay(450L)
        val near = fix?.let { LatLon(it.latitude, it.longitude) }
        when (val res = container.geocodingProvider.search(q, near, limit = 6)) {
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
            localPmTiles != null -> "Bản đồ offline (PMTiles)"
            settings.useRemotePmTilesStream && settings.pmtilesReleaseUrl.startsWith("https://") -> "Stream PMTiles"
            else -> "Bản đồ online (OpenFreeMap)"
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

        // Thanh tìm kiếm + chọn xe ở phía trên
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xEE161B22),
                tonalElevation = 4.dp,
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm địa điểm (Việt Nam)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = ""; searchResults = emptyList(); searchMessage = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Xoá")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val msg = searchMessage
            if (msg != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xEE1F2937)) {
                    Text(
                        text = msg,
                        color = Color(0xFFFCD34D),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (searchResults.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xF2161B22))) {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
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
                                            searchMessage = "Đã ghim ${place.name}. Chờ GPS hoặc bấm 'Mô phỏng tới đây' để nghe thử chỉ đường."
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
                                                    val note = if (settings.geoapifyApiKey.isBlank()) {
                                                        "Tuyến OSRM dự phòng (nhập Geoapify key để tối ưu Xe máy)"
                                                    } else {
                                                        null
                                                    }
                                                    searchMessage = note
                                                    followVehicle = true
                                                }
                                                is RoutingResult.Failure -> {
                                                    searchMessage = routeRes.error.messageVi
                                                }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(place.name, fontWeight = FontWeight.SemiBold, color = Color.White)
                                if (place.address.isNotBlank()) {
                                    Text(place.address, fontSize = 12.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = settings.vehicleProfile == VehicleProfile.CAR,
                    onClick = { scope.launch { container.settingsRepository.setVehicleProfile(VehicleProfile.CAR) } },
                    label = { Text("Ô tô") },
                    leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = settings.vehicleProfile == VehicleProfile.MOTORCYCLE,
                    onClick = { scope.launch { container.settingsRepository.setVehicleProfile(VehicleProfile.MOTORCYCLE) } },
                    label = { Text("Xe máy") },
                    leadingIcon = { Icon(Icons.Default.TwoWheeler, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                if (fix == null) {
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xCCB45309)) {
                        Text(
                            text = "Đang tìm GPS",
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                } else if (signalState == SignalState.LOST_TUNNEL) {
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xCC991B1B)) {
                        Text(
                            text = "Mất GPS",
                            fontSize = 11.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Nút mô phỏng thử tới điểm đã ghim khi chưa có GPS trong nhà
            val pinned = pinnedPlace
            if (activeRoute == null && pinned != null && fix == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = {
                    followVehicle = true
                    container.startDemoRouteTo(pinned)
                }) {
                    Text("Mô phỏng tới ${pinned.name}", fontSize = 12.sp)
                }
            }

            // Thẻ chỉ dẫn rẽ + ETA + nút Mô phỏng khi đang dẫn đường
            val nextTurn = routeProgress?.nextStep
            if (activeRoute != null && nextTurn != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xEE0C4A6E), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(nextTurn.instruction, color = Color.White, fontWeight = FontWeight.Bold)
                        val kmLeft = (routeProgress?.remainingDistanceMeters ?: 0.0) / 1000.0
                        val minLeft = ((routeProgress?.remainingDurationSeconds ?: 0.0) / 60.0).toInt().coerceAtLeast(1)
                        Text(
                            text = "Còn %d phút • %.1f km • Bước tới: %d m".format(
                                minLeft,
                                kmLeft,
                                routeProgress?.distanceToNextStepMeters?.toInt() ?: 0,
                            ) + if (isSimulating) " • ĐANG MÔ PHỎNG" else "",
                            color = Color(0xFFBAE6FD),
                            fontSize = 12.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                if (isSimulating) {
                                    container.stopSimulation()
                                } else {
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

            // Biểu ngữ cảnh báo phía trước
            val upcoming = eval.upcomingAlert
            if (upcoming != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (upcoming.verified) Color(0xEEB91C1C) else Color(0xEEB45309),
                ) {
                    Text(
                        text = "${upcoming.titleVi} • ${upcoming.distanceMeters.toInt()} m (${upcoming.source?.labelVi ?: "Khác"})",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        // Nhóm nút thao tác bên phải (Bám xe, 3D, Lưu nhanh 1 chạm)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            FloatingActionButton(
                onClick = { tilt3d = !tilt3d },
                modifier = Modifier.size(46.dp),
                containerColor = if (tilt3d) Color(0xFF0284C7) else Color(0xEE1E293B),
            ) {
                Icon(Icons.Default.Layers, contentDescription = "3D", tint = Color.White)
            }
            FloatingActionButton(
                onClick = { followVehicle = true },
                modifier = Modifier.size(46.dp),
                containerColor = if (followVehicle) Color(0xFF0284C7) else Color(0xEE1E293B),
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Về xe", tint = Color.White)
            }
            FloatingActionButton(
                onClick = { showQuickPin = !showQuickPin },
                containerColor = Color(0xFF16A34A),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Lưu nhanh điểm", tint = Color.White)
            }
        }

        // Bảng chọn nhanh 1 chạm lưu điểm cá nhân
        if (showQuickPin) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 104.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF5111827),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lưu nhanh điểm tại vị trí & hướng hiện tại", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(50, 60, 80, 90, 100, 120).forEach { spd ->
                            Button(
                                onClick = {
                                    container.quickSaveAtCurrentFix(AlertType.SPEED_LIMIT, spd)
                                    showQuickPin = false
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            ) {
                                Text("$spd", fontSize = 12.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.SPEED_CAMERA, null)
                                showQuickPin = false
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Camera", fontSize = 12.sp) }
                        Button(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.RESIDENTIAL_START, null)
                                showQuickPin = false
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("KDC R.420", fontSize = 12.sp) }
                        Button(
                            onClick = {
                                container.quickSaveAtCurrentFix(AlertType.HAZARD_CUSTOM, null)
                                showQuickPin = false
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Chú ý", fontSize = 12.sp) }
                    }
                }
            }
        }

        // Cụm đồng hồ tốc độ + biển giới hạn (-- nếu thiếu dữ liệu) + nút bật/tắt bong bóng nổi chạy nền
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (eval.isOverspeed) Color(0xEE7F1D1D) else Color(0xEE111827),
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
                            color = Color.Black,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${fix?.speedKmh?.toInt() ?: 0}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (eval.isOverspeed) Color(0xFFFCA5A5) else Color.White,
                        )
                        Text(
                            text = "km/h • $mapModeLabel",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8),
                        )
                    }
                }

                Button(
                    onClick = {
                        if (overlaySnap.isServiceRunning) {
                            container.stopDriveService()
                        } else {
                            container.startDriveService(showOverlay = true)
                        }
                    },
                ) {
                    Icon(
                        if (overlaySnap.isServiceRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (overlaySnap.isServiceRunning) "Dừng nền" else "Chạy nền", fontSize = 12.sp)
                }
            }
        }
    }
}
