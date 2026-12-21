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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.personal.sovago.AppContainer
import dev.personal.sovago.mapengine.PmTilesDownloadState
import dev.personal.sovago.overlay.PermissionHelper
import dev.personal.sovago.voicealert.AudioMode
import dev.personal.sovago.voicealert.TtsStatus
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.currentSettings.collectAsState()
    val downloadState by container.pmTilesManager.downloadState.collectAsState()
    val ttsStatus by container.alertSpeaker.ttsStatus.collectAsState()
    val availableVoices by container.alertSpeaker.availableVoices.collectAsState()

    var apiKeyInput by remember(settings.geoapifyApiKey) { mutableStateOf(settings.geoapifyApiKey) }
    var photonInput by remember(settings.photonBaseUrl) { mutableStateOf(settings.photonBaseUrl) }
    var pmtilesUrlInput by remember(settings.pmtilesReleaseUrl) { mutableStateOf(settings.pmtilesReleaseUrl) }
    var permStatus by remember { mutableStateOf(PermissionHelper.status(context)) }

    LaunchedEffect(Unit) {
        permStatus = PermissionHelper.status(context)
    }

    val pickPmTilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch { container.pmTilesManager.importFromUri(uri) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Cài đặt SOVA Go", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        // 1. Bản đồ offline PMTiles Việt Nam
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bản đồ offline Việt Nam (.pmtiles)", fontWeight = FontWeight.Bold)
                val localReady = container.pmTilesManager.hasValidLocalMap()
                val sizeMb = if (localReady) container.pmTilesManager.defaultLocalFile.length() / (1024f * 1024f) else 0f
                Text(
                    text = if (localReady) "Đã có bản đồ cục bộ (%.1f MB)".format(sizeMb) else "Chưa tải bản đồ cục bộ.",
                    fontSize = 12.sp,
                    color = if (localReady) Color(0xFF4ADE80) else Color(0xFFFCD34D),
                )
                OutlinedTextField(
                    value = pmtilesUrlInput,
                    onValueChange = { pmtilesUrlInput = it },
                    label = { Text("URL Release vietnam.pmtiles") },
                    placeholder = { Text("https://github.com/<user>/<repo>/releases/download/pmtiles-latest/vietnam.pmtiles") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            scope.launch {
                                container.settingsRepository.setPmTilesReleaseUrl(pmtilesUrlInput)
                                container.pmTilesManager.downloadFromUrl(pmtilesUrlInput)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Tải / Cập nhật", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { pickPmTilesLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Chọn file máy", fontSize = 12.sp) }
                }
                when (val s = downloadState) {
                    is PmTilesDownloadState.Downloading -> {
                        LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text(
                            "Đang tải ${s.percent}% (%.1f MB)".format(s.downloadedMb),
                            fontSize = 11.sp,
                        )
                    }
                    is PmTilesDownloadState.Completed -> Text("Tải xong (%.1f MB)".format(s.sizeMb), fontSize = 12.sp, color = Color(0xFF4ADE80))
                    is PmTilesDownloadState.Error -> Text(s.messageVi, fontSize = 12.sp, color = Color(0xFFEF4444))
                    PmTilesDownloadState.Idle -> Unit
                }
                ToggleRow(
                    label = "Dùng stream PMTiles thay cho OpenFreeMap (khi chưa tải file)",
                    checked = settings.useRemotePmTilesStream,
                    onChange = { scope.launch { container.settingsRepository.setUseRemotePmTilesStream(it) } },
                )
                ToggleRow(
                    label = "Giao diện bản đồ ban đêm (Tối)",
                    checked = settings.darkMode,
                    onChange = { scope.launch { container.settingsRepository.setDarkMode(it) } },
                )
            }
        }

        // 2. API Key & Tìm đường Hybrid
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tìm đường & Geocoding (Hybrid)", fontWeight = FontWeight.Bold)
                Text(
                    "Mặc định đã có tìm kiếm Photon + dẫn đường OSRM cơ bản miễn phí. Nhập Geoapify key (miễn phí tại geoapify.com) để bật Valhalla chuyên biệt cho Ô tô/Xe máy.",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8),
                )
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Geoapify API Key (miễn phí)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = photonInput,
                    onValueChange = { photonInput = it },
                    label = { Text("Photon URL dự phòng (mặc định: photon.komoot.io)") },
                    placeholder = { Text("https://photon.komoot.io") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = {
                    scope.launch {
                        container.settingsRepository.setGeoapifyApiKey(apiKeyInput)
                        container.settingsRepository.setPhotonBaseUrl(photonInput)
                        container.showMessage("Đã lưu cấu hình API")
                    }
                }) { Text("Lưu cấu hình API") }
            }
        }

        // 3. Cảnh báo & Giọng nói
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cảnh báo & Giọng nói", fontWeight = FontWeight.Bold)
                Text(
                    text = "Trạng thái TTS: ${ttsStatus.labelVi}",
                    fontSize = 12.sp,
                    color = when (ttsStatus) {
                        TtsStatus.READY_VI -> Color(0xFF4ADE80)
                        TtsStatus.MISSING_VI_DATA, TtsStatus.ERROR -> Color(0xFFEF4444)
                        TtsStatus.INITIALIZING -> Color(0xFFFCD34D)
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val msg = container.alertSpeaker.testVoice(settings.toAlertPreferences())
                            container.showMessage(msg)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Nghe thử giọng & bíp", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            container.alertSpeaker.openAndroidTtsSettings()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Cài đặt TTS máy", fontSize = 12.sp) }
                }
                if (availableVoices.isNotEmpty()) {
                    Text("Chọn giọng tiếng Việt có sẵn trên máy:", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    FilterChip(
                        selected = settings.selectedVoiceName == null,
                        onClick = { scope.launch { container.settingsRepository.setSelectedVoiceName(null) } },
                        label = { Text("Mặc định hệ thống", fontSize = 12.sp) },
                    )
                    availableVoices.take(6).forEach { voice ->
                        FilterChip(
                            selected = settings.selectedVoiceName == voice.name,
                            onClick = { scope.launch { container.settingsRepository.setSelectedVoiceName(voice.name) } },
                            label = { Text(voice.labelVi, fontSize = 12.sp) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.audioMode == mode,
                            onClick = { scope.launch { container.settingsRepository.setAudioMode(mode) } },
                            label = { Text(mode.labelVi, fontSize = 11.sp) },
                        )
                    }
                }
                ToggleRow("Đọc chỉ dẫn rẽ turn-by-turn (200m & 50m)", settings.enableTurnVoice) {
                    scope.launch { container.settingsRepository.setTurnVoice(it) }
                }
                Text("Ngưỡng cộng thêm quá tốc độ: +${settings.overspeedToleranceKmh} km/h", fontSize = 12.sp)
                Slider(
                    value = settings.overspeedToleranceKmh.toFloat(),
                    onValueChange = { scope.launch { container.settingsRepository.setTolerance(it.toInt()) } },
                    valueRange = 0f..10f,
                    steps = 9,
                )
                Text("Tốc độ đọc TTS: %.2fx".format(settings.speechRate), fontSize = 12.sp)
                Slider(
                    value = settings.speechRate,
                    onValueChange = { scope.launch { container.settingsRepository.setSpeechRate(it) } },
                    valueRange = 0.8f..1.4f,
                )
                ToggleRow("Camera tốc độ / đèn đỏ", settings.enableCameraAlerts) {
                    scope.launch { container.settingsRepository.setCameraAlerts(it) }
                }
                ToggleRow("Khu dân cư (R.420 / R.421)", settings.enableResidentialAlerts) {
                    scope.launch { container.settingsRepository.setResidentialAlerts(it) }
                }
                ToggleRow("Trạm thu phí", settings.enableTollAlerts) {
                    scope.launch { container.settingsRepository.setTollAlerts(it) }
                }
                ToggleRow("Đèn tín hiệu giao thông", settings.enableTrafficSignalAlerts) {
                    scope.launch { container.settingsRepository.setTrafficSignalAlerts(it) }
                }
            }
        }

        // 4. Quyền chạy nền & tối ưu pin ColorOS/OPPO
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quyền chạy nền & ColorOS / OPPO", fontWeight = FontWeight.Bold)
                Text(
                    "GPS: ${if (permStatus.fineLocation) "✓" else "✗"}  •  Nền: ${if (permStatus.backgroundLocation) "✓" else "✗"}  •  Overlay: ${if (permStatus.drawOverlays) "✓" else "✗"}  •  Pin: ${if (permStatus.ignoringBatteryOptimization) "✓" else "✗"}",
                    fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { PermissionHelper.openOverlaySettings(context) }, modifier = Modifier.weight(1f)) {
                        Text("Quyền Overlay", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }, modifier = Modifier.weight(1f)) {
                        Text("Bỏ tối ưu pin", fontSize = 12.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { PermissionHelper.openColorOsAutoStart(context) }, modifier = Modifier.weight(1f)) {
                        Text("Tự khởi chạy ColorOS", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { permStatus = PermissionHelper.status(context) }, modifier = Modifier.weight(1f)) {
                        Text("Kiểm tra lại", fontSize = 12.sp)
                    }
                }
            }
        }

        Text(
            "Dữ liệu bản đồ © OpenStreetMap contributors (ODbL). Biển báo thực tế trên đường luôn là căn cứ pháp lý cao nhất.",
            fontSize = 11.sp,
            color = Color(0xFF64748B),
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
