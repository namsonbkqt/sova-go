package dev.personal.sovago.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.personal.sovago.AppContainer
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.alertsdb.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AlertFilter(val label: String) {
    ALL("Tất cả"),
    PERSONAL("Cá nhân"),
    CAMERA("Camera"),
    SPEED("Tốc độ"),
    RESIDENTIAL("KDC"),
    TOLL("Thu phí"),
    RAILWAY("Đường sắt"),
}

@Composable
fun AlertsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val points by container.alertRepository.observeAllActive().collectAsState(initial = emptyList())
    val settings by container.currentSettings.collectAsState()
    var infoBanner by remember { mutableStateOf<String?>(null) }
    var isDownloadingOsm by remember { mutableStateOf(false) }
    var alertsUrl by remember(settings.alertsGeoJsonUrl) { mutableStateOf(settings.alertsGeoJsonUrl) }
    var activeFilter by remember { mutableStateOf(AlertFilter.ALL) }

    val personalCount = remember(points) { points.count { it.source == DataSource.PERSONAL } }
    val cameraCount = remember(points) { points.count { it.type == AlertType.SPEED_CAMERA || it.type == AlertType.RED_LIGHT_CAMERA } }
    val speedCount = remember(points) { points.count { it.type == AlertType.SPEED_LIMIT } }

    val filteredPoints = remember(points, activeFilter) {
        val list = when (activeFilter) {
            AlertFilter.ALL -> points
            AlertFilter.PERSONAL -> points.filter { it.source == DataSource.PERSONAL }
            AlertFilter.CAMERA -> points.filter { it.type == AlertType.SPEED_CAMERA || it.type == AlertType.RED_LIGHT_CAMERA }
            AlertFilter.SPEED -> points.filter { it.type == AlertType.SPEED_LIMIT }
            AlertFilter.RESIDENTIAL -> points.filter { it.type == AlertType.RESIDENTIAL_START || it.type == AlertType.RESIDENTIAL_END }
            AlertFilter.TOLL -> points.filter { it.type == AlertType.TOLL_GATE }
            AlertFilter.RAILWAY -> points.filter { it.type == AlertType.RAILWAY_CROSSING }
        }
        // Sắp xếp điểm Cá nhân & Camera lên đầu danh sách cho dễ quản lý
        list.sortedWith(
            compareByDescending<dev.personal.sovago.alertsdb.AlertPoint> { it.source == DataSource.PERSONAL }
                .thenByDescending { it.type == AlertType.SPEED_CAMERA || it.type == AlertType.RED_LIGHT_CAMERA }
                .thenByDescending { it.updatedAtMs },
        )
    }

    val importGeoJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val summary = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    container.alertRepository.importGeoJson(stream, fallbackSource = DataSource.IMPORTED)
                }
            }
            infoBanner = if (summary != null) {
                "Đã nhập ${summary.insertedOrUpdated} điểm (bỏ qua ghi đè: ${summary.skippedOverridden}, lỗi: ${summary.skippedInvalid})."
            } else {
                "Không đọc được file GeoJSON."
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val summary = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    container.alertRepository.importCsv(stream, source = DataSource.PERSONAL)
                }
            }
            infoBanner = if (summary != null) {
                "Đã nhập CSV: ${summary.insertedOrUpdated} điểm (lỗi: ${summary.skippedInvalid})."
            } else {
                "Không đọc được file CSV."
            }
        }
    }

    val exportGeoJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/geo+json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    container.alertRepository.exportGeoJson(stream, personalOnly = false)
                }
            }
            infoBanner = "Đã xuất ${points.size} điểm sang GeoJSON."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Điểm cảnh báo", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatBadge("Tổng", points.size.toString(), scheme.surfaceVariant, scheme.onSurfaceVariant, Modifier.weight(1f))
            StatBadge("Cá nhân", personalCount.toString(), scheme.secondaryContainer, scheme.onSecondaryContainer, Modifier.weight(1f))
            StatBadge("Camera", cameraCount.toString(), scheme.errorContainer, scheme.onErrorContainer, Modifier.weight(1f))
            StatBadge("Tốc độ", speedCount.toString(), scheme.primaryContainer, scheme.onPrimaryContainer, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cập nhật dữ liệu mở Việt Nam (OSM)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = scheme.onSurface)
                Text(
                    "Gồm tốc độ đoạn đường, đường sắt, trạm thu phí và một số camera OSM. Nên bấm + ngoài đường để bổ sung camera & khu dân cư chính xác.",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = alertsUrl,
                    onValueChange = { alertsUrl = it },
                    label = { Text("URL alerts_vn.geojson") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = !isDownloadingOsm,
                    onClick = {
                        isDownloadingOsm = true
                        scope.launch {
                            container.settingsRepository.setAlertsGeoJsonUrl(alertsUrl)
                            infoBanner = container.downloadAndImportOsmAlerts(alertsUrl)
                            isDownloadingOsm = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isDownloadingOsm) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang tải & nạp điểm OSM...", fontSize = 13.sp)
                    } else {
                        Text("Tải & nạp cảnh báo mở VN (1 chạm)", fontSize = 13.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { importGeoJsonLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                        Text("GeoJSON", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { importCsvLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                        Text("CSV", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { exportGeoJsonLauncher.launch("sova-go-alerts.geojson") }, modifier = Modifier.weight(1f)) {
                        Text("Xuất file", fontSize = 12.sp)
                    }
                }
            }
        }

        val banner = infoBanner
        if (banner != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(12.dp), color = scheme.secondaryContainer) {
                Text(
                    banner,
                    fontSize = 12.sp,
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AlertFilter.entries.forEach { filter ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter },
                    label = { Text(filter.label, fontSize = 12.sp) },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        if (filteredPoints.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
            ) {
                Text(
                    "Chưa có điểm nào khớp bộ lọc \"${activeFilter.label}\". Bấm nút + trên Bản đồ khi đi đường hoặc chọn mục khác.",
                    modifier = Modifier.padding(16.dp),
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            val preview = remember(filteredPoints) { filteredPoints.take(200) }
            if (filteredPoints.size > 200) {
                Text(
                    "Đang hiển thị 200 / ${filteredPoints.size} điểm (lọc theo loại để xem nhanh).",
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(preview, key = { it.id }) { p ->
                    val isPersonal = p.source == DataSource.PERSONAL
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = scheme.surface),
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isPersonal) scheme.secondaryContainer else scheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = if (isPersonal) "Cá nhân" else p.source.labelVi,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPersonal) scheme.onSecondaryContainer else scheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        "${p.type.labelVi}${p.speedLimitCarKmh?.let { " • Ô tô $it" } ?: ""}${p.speedLimitMotoKmh?.let { " / XM $it" } ?: ""}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        fontSize = 14.sp,
                                    )
                                }
                                Text(
                                    "%.5f, %.5f".format(p.latitude, p.longitude) +
                                        (p.bearingDeg?.let { " • ${it.toInt()}°" } ?: " • 2 chiều"),
                                    fontSize = 12.sp,
                                    color = scheme.onSurfaceVariant,
                                )
                                val note = p.note
                                if (!note.isNullOrBlank()) {
                                    Text(note, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { scope.launch { container.alertRepository.deletePoint(p.id) } }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Xoá", tint = scheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(14.dp), color = bg) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = fg)
            Text(label, fontSize = 11.sp, color = fg)
        }
    }
}
