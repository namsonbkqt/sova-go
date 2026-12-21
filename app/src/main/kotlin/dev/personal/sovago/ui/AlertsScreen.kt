package dev.personal.sovago.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.personal.sovago.AppContainer
import dev.personal.sovago.alertsdb.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AlertsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val points by container.alertRepository.observeAllActive().collectAsState(initial = emptyList())
    val settings by container.currentSettings.collectAsState()
    var infoBanner by remember { mutableStateOf<String?>(null) }
    var isDownloadingOsm by remember { mutableStateOf(false) }
    var alertsUrl by remember(settings.alertsGeoJsonUrl) { mutableStateOf(settings.alertsGeoJsonUrl) }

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
            .padding(16.dp),
    ) {
        Text("Điểm cảnh báo (${points.size})", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Điểm Cá nhân luôn ưu tiên cao hơn dữ liệu OSM. Điểm OSM bị xoá sẽ không hồi sinh khi nhập lại.",
            fontSize = 12.sp,
            color = Color(0xFF94A3B8),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dữ liệu cảnh báo mở Việt Nam (OSM)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "Gồm camera tốc độ/đèn đỏ, khu dân cư R.420/R.421, cấm vượt, thu phí, đường sắt & maxspeed trên đường chính. Dữ liệu OSM còn thiếu ở nhiều tuyến — nên bổ sung thêm bằng nút + ngoài đường.",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8),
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
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isDownloadingOsm) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang tải & nạp điểm OSM...", fontSize = 12.sp)
                    } else {
                        Text("Tải & nạp cảnh báo mở VN (1 chạm)", fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { importGeoJsonLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
            ) { Text("Nhập GeoJSON", fontSize = 12.sp) }
            OutlinedButton(
                onClick = { importCsvLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
            ) { Text("Nhập CSV", fontSize = 12.sp) }
            OutlinedButton(
                onClick = { exportGeoJsonLauncher.launch("sova-go-alerts.geojson") },
                modifier = Modifier.weight(1f),
            ) { Text("Xuất", fontSize = 12.sp) }
        }

        val banner = infoBanner
        if (banner != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(banner, fontSize = 12.sp, color = Color(0xFF4ADE80))
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (points.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Chưa có điểm cảnh báo nào. Bạn có thể bấm nút + trên Bản đồ khi đi đường hoặc nhập file GeoJSON lọc từ OpenStreetMap (bằng tools/osm_to_alerts.py).",
                    modifier = Modifier.padding(16.dp),
                    fontSize = 13.sp,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(points, key = { it.id }) { p ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${p.type.labelVi}${p.speedLimitCarKmh?.let { " • Ô tô $it" } ?: ""}${p.speedLimitMotoKmh?.let { " / XM $it" } ?: ""}",
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${p.source.labelVi}${if (p.verified) " (Đã xác minh)" else ""} • %.5f, %.5f".format(p.latitude, p.longitude) +
                                        (p.bearingDeg?.let { " • ${it.toInt()}°" } ?: " • 2 chiều"),
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8),
                                )
                                val note = p.note
                                if (!note.isNullOrBlank()) {
                                    Text(note, fontSize = 12.sp, color = Color(0xFFCBD5E1))
                                }
                            }
                            IconButton(onClick = { scope.launch { container.alertRepository.deletePoint(p.id) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xoá", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }
        }
    }
}
