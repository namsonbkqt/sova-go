package dev.personal.sovago.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val settings by container.currentSettings.collectAsState()
    val downloadState by container.pmTilesManager.downloadState.collectAsState()
    val ttsStatus by container.alertSpeaker.ttsStatus.collectAsState()
    val availableVoices by container.alertSpeaker.availableVoices.collectAsState()

    var apiKeyInput by remember(settings.geoapifyApiKey) { mutableStateOf(settings.geoapifyApiKey) }
    var photonInput by remember(settings.photonBaseUrl) { mutableStateOf(settings.photonBaseUrl) }
    var pmtilesUrlInput by remember(settings.pmtilesReleaseUrl) { mutableStateOf(settings.pmtilesReleaseUrl) }
    var permStatus by remember { mutableStateOf(PermissionHelper.status(context)) }
    var showLicensesSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        permStatus = PermissionHelper.status(context)
        container.alertSpeaker.refreshVoices()
    }

    val pickPmTilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch { container.pmTilesManager.importFromUri(uri) }
        }
    }

    if (showLicensesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLicensesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = scheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Nguồn dữ liệu & Giấy phép", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                LicenseItem("Đường, sông, địa danh & cảnh báo mở", "© OpenStreetMap contributors (ODbL 1.0) via Geofabrik & OpenFreeMap.")
                LicenseItem("Bản đồ vector offline", "Protomaps PMTiles (schema v4) hiển thị bằng MapLibre Native (BSD-2-Clause).")
                LicenseItem("Tìm địa chỉ & dẫn đường", "Mặc định: Photon (photon.komoot.io) + OSRM. Tuỳ chọn nâng cao: Geoapify API (Valhalla) bằng key cá nhân.")
                LicenseItem("Định hướng mở rộng dữ liệu (V2)", "Overture Maps Foundation (CDLA-Permissive-2.0) cho POI phong phú; ESA WorldCover 2021 (CC BY 4.0) & Copernicus WorldDEM-30.")
                HorizontalDivider(color = scheme.outlineVariant)
                Text("Bảng tốc độ tham khảo — Thông tư 38/2024/TT-BGTVT", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = scheme.onSurface)
                Text(
                    "Khi không có biển báo cụ thể, SOVA Go vẫn mặc định hiển thị \"--\" để tránh đoán sai. Bảng dưới chỉ để tra nhanh:",
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                )
                SpeedRefRow("Trong khu dân cư (đường đôi / ≥ 2 làn)", "Ô tô 60 • XM 60")
                SpeedRefRow("Trong khu dân cư (2 chiều / 1 làn)", "Ô tô 50 • XM 50")
                SpeedRefRow("Ngoài khu dân cư (đường đôi / ≥ 2 làn)", "Ô tô con 90 • XM 70")
                SpeedRefRow("Ngoài khu dân cư (2 chiều / 1 làn)", "Ô tô con 80 • XM 60")
                SpeedRefRow("Xe gắn máy, xe máy điện", "Tối đa 40 km/h")
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Cài đặt SOVA Go", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground)

        // 1. Bản đồ & Giao diện
        SettingsCard("Bản đồ & Giao diện") {
            ToggleRow("Giao diện tối (Ban đêm)", settings.darkMode) {
                scope.launch { container.settingsRepository.setDarkMode(it) }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            val localReady = container.pmTilesManager.hasValidLocalMap()
            val sizeMb = if (localReady) container.pmTilesManager.defaultLocalFile.length() / (1024f * 1024f) else 0f
            Text(
                text = if (localReady) "Đã có bản đồ offline VN (%.1f MB)".format(sizeMb) else "Đang dùng OpenFreeMap online (chưa tải file offline).",
                fontSize = 12.sp,
                color = if (localReady) scheme.secondary else scheme.tertiary,
            )
            OutlinedTextField(
                value = pmtilesUrlInput,
                onValueChange = { pmtilesUrlInput = it },
                label = { Text("URL vietnam.pmtiles") },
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
                    Text("Đang tải ${s.percent}% (%.1f MB)".format(s.downloadedMb), fontSize = 11.sp, color = scheme.onSurfaceVariant)
                }
                is PmTilesDownloadState.Completed -> Text("Tải xong (%.1f MB)".format(s.sizeMb), fontSize = 12.sp, color = scheme.secondary)
                is PmTilesDownloadState.Error -> Text(s.messageVi, fontSize = 12.sp, color = scheme.error)
                PmTilesDownloadState.Idle -> Unit
            }
            ToggleRow(
                label = "Dùng stream PMTiles thay cho OpenFreeMap",
                checked = settings.useRemotePmTilesStream,
                onChange = { scope.launch { container.settingsRepository.setUseRemotePmTilesStream(it) } },
            )
        }

        // 2. Cảnh báo & Giọng nói
        SettingsCard("Cảnh báo & Giọng nói") {
            Text(
                text = "Trạng thái TTS: ${ttsStatus.labelVi}",
                fontSize = 12.sp,
                color = when (ttsStatus) {
                    TtsStatus.READY_VI -> scheme.secondary
                    TtsStatus.MISSING_VI_DATA, TtsStatus.ERROR -> scheme.error
                    TtsStatus.INITIALIZING -> scheme.tertiary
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
                    onClick = { container.alertSpeaker.openAndroidTtsSettings() },
                    modifier = Modifier.weight(1f),
                ) { Text("Cài đặt TTS máy", fontSize = 12.sp) }
            }
            if (availableVoices.isNotEmpty()) {
                Text("Chọn giọng tiếng Việt trên máy:", fontSize = 12.sp, color = scheme.onSurfaceVariant)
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
            Text("Ngưỡng cộng thêm quá tốc độ: +${settings.overspeedToleranceKmh} km/h", fontSize = 12.sp, color = scheme.onSurface)
            Slider(
                value = settings.overspeedToleranceKmh.toFloat(),
                onValueChange = { scope.launch { container.settingsRepository.setTolerance(it.toInt()) } },
                valueRange = 0f..10f,
                steps = 9,
            )
            Text("Tốc độ đọc TTS: %.2fx".format(settings.speechRate), fontSize = 12.sp, color = scheme.onSurface)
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

        // 3. API Tìm đường & Geocoding
        SettingsCard("Tìm đường & Geocoding (Hybrid)") {
            Text(
                "Mặc định đã có tìm kiếm Photon + dẫn đường OSRM cơ bản miễn phí. Dán Geoapify key (miễn phí tại geoapify.com) để bật Valhalla chuyên biệt cho Ô tô/Xe máy.",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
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
                label = { Text("Photon URL dự phòng") },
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

        // 4. Quyền chạy nền & ColorOS
        SettingsCard("Quyền chạy nền & ColorOS / OPPO") {
            Text(
                "GPS: ${if (permStatus.fineLocation) "OK" else "Thiếu"}  •  Nền: ${if (permStatus.backgroundLocation) "OK" else "Thiếu"}  •  Overlay: ${if (permStatus.drawOverlays) "OK" else "Thiếu"}  •  Pin: ${if (permStatus.ignoringBatteryOptimization) "OK" else "Thiếu"}",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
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
                    Text("Tự khởi chạy", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { permStatus = PermissionHelper.status(context) }, modifier = Modifier.weight(1f)) {
                    Text("Kiểm tra lại", fontSize = 12.sp)
                }
            }
        }

        OutlinedButton(
            onClick = { showLicensesSheet = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
            Text("Nguồn dữ liệu, giấy phép & Thông tư 38/2024")
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = scheme.onSurface)
            content()
        }
    }
}

@Composable
private fun LicenseItem(title: String, detail: String) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = scheme.onSurface)
        Text(detail, fontSize = 12.sp, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SpeedRefRow(road: String, limit: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(road, fontSize = 12.sp, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(limit, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scheme.primary)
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
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
