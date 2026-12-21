# Spec: SOVA Go — V1

> Tài liệu đặc tả tổng thể (umbrella spec) cho ứng dụng Android **SOVA Go** (`dev.personal.sovago`) — dẫn đường & cảnh báo giao thông cá nhân, sử dụng **100% mã nguồn và dữ liệu mở hợp pháp**.

## Objective
Xây dựng ứng dụng Android gọn nhẹ, tối ưu pin cho nhu cầu lái xe cá nhân (cả **ô tô** và **xe máy**), không quảng cáo, không đăng nhập/billing, hoạt động ổn định cả khi có mạng lẫn sóng yếu:
- Hiển thị bản đồ vector **MapLibre Native** (nền OpenStreetMap / PMTiles offline) và tuyến đường tối ưu theo phương tiện.
- Tìm đường & tìm địa chỉ theo mô hình **Hybrid** (Geoapify / Valhalla API + Photon/Geoapify geocoding, thiết kế qua interface để dễ thay thế sang self-host sau).
- Cảnh báo tốc độ giới hạn, khu dân cư (`R.420` / `R.421`), camera phạt nguội, trạm thu phí, đường sắt, cấm vượt bằng giọng nói tiếng Việt và hình ảnh biển báo SVG chuẩn QCVN 41.
- Cửa sổ nổi (overlay) đè được lên app khác (Google Maps, v.v.), chế độ **HUD hắt kính** (lật gương), và nút **Lưu nhanh điểm 1 chạm** để tự hoàn thiện bộ dữ liệu cá nhân theo các cung đường hay đi.

## Tech Stack
- **Ngôn ngữ & UI:** Kotlin `2.1.0`, KSP `2.1.0-1.0.29`, Jetpack Compose (BOM `2025.02.00`, Material 3), Coroutines + StateFlow, manual DI container nhẹ (tránh gánh nặng reflection/kapt/Hilt ở V1).
- **Android Target:** `AGP 8.8.2`, `Gradle 8.10.2`, `minSdk = 26` (Android 8.0), `targetSdk = 35` (Android 15), `compileSdk = 35`, `jvmTarget = 17` (chạy CI trên JDK 21).
- **Bản đồ:** `org.maplibre.gl:android-sdk:13.8.0` (hỗ trợ sẵn `pmtiles://https://...` và `pmtiles://file://...` offline). Bản đồ `.pmtiles` Việt Nam được cắt & xuất bản tự động qua workflow `.github/workflows/update-pmtiles.yml` (Protomaps daily build → GitHub Release `pmtiles-latest`).
- **Định vị & Chạy nền:** Google Play Services `play-services-location` (`FusedLocationProviderClient`) + fallback `LocationManager`, Foreground Service (`foregroundServiceType="location"`), `SYSTEM_ALERT_WINDOW`.
- **Lưu trữ cục bộ:** Room (SQLite) + Spatial index đơn giản bằng bounding box / tile cell key (`gridKey`) để tra cứu nhanh không tốn pin; DataStore Preferences cho cấu hình & API key.
- **Mạng & JSON:** OkHttp + Kotlinx Serialization (cache tuyến đường cục bộ để tiết kiệm quota API).
- **Âm thanh:** Android `TextToSpeech` (tiếng Việt) + `SoundPool`/`MediaPlayer` cho âm báo ngắn (ting / vượt tốc độ).
- **CI/CD Build:** GitHub Actions (`ubuntu-latest`, JDK 21, `gradle/actions/setup-gradle@v4` với Gradle `8.10.2`) tự động chạy unit test, lint và xuất APK debug/release artifact. Không commit binary `gradle-wrapper.jar` khi repo khởi tạo trên thiết bị không có Gradle SDK.

## Commands

```bash
# Chạy unit test toàn bộ module JVM (logic GPS, bearing, luật cảnh báo, GeoJSON parser)
gradle testDebugUnitTest

# Kiểm tra lint & static checks
gradle lintDebug

# Build APK debug cài thử nghiệm trực tiếp lên điện thoại
gradle assembleDebug

# Build APK release (yêu cầu biến môi trường keystore trên GitHub Secrets)
gradle assembleRelease

# Kiểm tra nhanh bộ lọc/nhập dữ liệu OSM -> GeoJSON (script công cụ)
python3 tools/osm_to_alerts.py --input data/vietnam-latest.osm.pbf --output data/alerts_vn.geojson
```

## Project Structure
```text
sova-go/ (thư mục hiện tại: vn-nav-alert/)
├── .github/workflows/
│   ├── android-ci.yml                 # Build APK + unit test + lint tự động
│   └── update-pmtiles.yml             # Tự động cắt bản đồ .pmtiles Việt Nam từ Protomaps → Release
├── SPEC.md                            # Umbrella spec V1 (tài liệu này)
├── tasks/                             # Plan & checklist triển khai
│   ├── plan.md
│   └── todo.md
├── spec/                              # Capability map & đặc tả từng module
│   ├── capability-map.md
│   ├── SPEC-core-geo.md
│   ├── SPEC-alerts-db.md
│   ├── SPEC-routing-search.md
│   ├── SPEC-voice-alert.md
│   ├── SPEC-map-engine.md
│   └── SPEC-overlay-hud.md
├── tools/
│   └── osm_to_alerts.py               # Script lọc thẻ OSM (maxspeed, enforcement, R.420/421) → GeoJSON
├── app/                               # Ứng dụng chính (MainActivity, navigation, settings, DI)
├── core-geo/                          # Module thuần Kotlin/Android: GPS filter, bearing, speed, tunnel state
├── alerts-db/                         # Module Room DB, spatial query, OSM/GeoJSON/CSV import-export
├── routing-search/                    # Module RoutingProvider / GeocodingProvider (Geoapify/Valhalla, Photon) + cache
├── voice-alert/                       # Module AlertEngine (lọc hướng/khoảng cách/cooldown) + TTS/beep
├── map-engine/                        # Module MapLibre Native, PMTiles loader, style ngày/đêm, SVG biển báo
└── overlay-hud/                       # Module Foreground Service, Floating Overlay Bubble, HUD Mirror, Quick-Pin
```

## Code Style
- Kotlin idiomatic, immutable `data class`, `StateFlow` một chiều (UDF), **không** dùng global mutable singleton ngoài DI.
- Tên gói chuẩn: `dev.personal.sovago.<module>`.
- Mọi logic toán học/lọc tín hiệu (`bearing`, khoảng cách haversine, cooldown, parse GeoJSON) tách khỏi Android Framework để chạy được JUnit thuần nhanh trên CI.

```kotlin
package dev.personal.sovago.coregeo

/** Mẫu GPS đã được lọc nhiễu để các module downstream dùng chung. */
data class FilteredFix(
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Float,
    val bearingDeg: Float?,
    val accuracyMeters: Float,
    val timestampMs: Long,
    val signalState: SignalState,
)

enum class SignalState { GOOD, DEGRADED, LOST_TUNNEL }
```

## Testing Strategy
- **Unit tests (JUnit 5/4 + Kotlinx Coroutines Test, bắt buộc):**
  - `core-geo`: lọc spike GPS, tính `bearing`, góc lệch `angleDiffDeg`, chuyển trạng thái `LOST_TUNNEL` khi mất fix > 5s.
  - `alerts-db`: import/export CSV & GeoJSON hợp lệ/lỗi, lọc theo bán kính + grid cell, giữ nguyên nhãn nguồn (`PERSONAL` ghi đè `OSM`).
  - `routing-search`: parse Geoapify/Valhalla response (cả `drive` và `motorcycle`), cache hit/miss, tính lệch tuyến (off-route > 45m trong 2 fix liên tiếp).
  - `voice-alert`: chống báo lặp (cooldown), lọc ngược chiều (`|bearingDiff| > 65°`), ưu tiên biển khẩn cấp (quá tốc độ / camera > trạm thu phí).
- **Android Lint & Build Gate:** Mọi PR/push chạy `./gradlew testDebugUnitTest lintDebug assembleDebug` trên GitHub Actions.
- **Kiểm thử thực địa thủ công:** Mô phỏng tuyến GPX (mock location trên Android Developer Options) trước khi lái xe thực tế.

## Boundaries
- **Always:**
  - Chỉ sử dụng dữ liệu mở hợp pháp (OpenStreetMap ODbL, Overture, QCVN 41 tham khảo hình vẽ SVG tự tạo) và điểm cá nhân do người dùng nhập.
  - Hiển thị ghi chú nguồn dữ liệu (`OSM` / `Cá nhân` / `Mặc định tham khảo`) để người lái biết mức độ tin cậy.
  - Ghi nhận attribution bắt buộc (`© OpenStreetMap contributors`, `Geoapify` nếu dùng).
  - Dùng `foregroundServiceType="location"` và tối ưu chu kỳ GPS khi đứng yên để tiết kiệm pin.
  - Chạy unit test + lint + build xanh trước khi coi task hoàn tất.
- **Ask first:**
  - Thêm SDK/thư viện bên thứ ba có yêu cầu phí, tài khoản, hoặc tăng dung lượng APK đáng kể (> 15 MB).
  - Thay đổi schema Room DB (cần migration giữ lại điểm cá nhân người dùng đã lưu!).
  - Đổi nhà cung cấp API mặc định hoặc cấu trúc GitHub Actions release signing.
- **Never:**
  - Commit API key (Geoapify/Stadia/v.v.), keystore ký APK, mật khẩu vào repository Git.
  - Cào/trích xuất/giải mã dữ liệu độc quyền từ Wyn, VietMap, GSpeed hay Google Maps.
  - Đưa quảng cáo, tracking analytics hay cơ chế thu thập vị trí người dùng gửi ra bên thứ ba.
  - Tự động tắt kiểm tra test/lint hoặc xoá test lỗi để pass CI.

## Success Criteria (V1)
- [ ] GitHub Actions build thành công APK debug (`assembleDebug`) và pass toàn bộ `testDebugUnitTest` + `lintDebug`.
- [ ] Chọn được profile **Ô tô** hoặc **Xe máy**, tốc độ thực tế GPS hiển thị mượt (cập nhật ≤ 1s khi di chuyển).
- [ ] Tải/mở được bản đồ vector offline `.pmtiles` cục bộ từ bộ nhớ máy (hoặc stream `pmtiles://https://...`) không cần máy chủ riêng.
- [ ] Tìm địa chỉ và tính tuyến đường turn-by-turn qua `RoutingProvider` (Geoapify `drive`/`motorcycle`), có cache offline & tự reroute khi đi lệch.
- [ ] Bật bong bóng nổi (overlay) đè lên Google Maps hoạt động liên tục tối thiểu 30 phút chạy nền mà không bị hệ thống kill (khi đã tắt tối ưu pin trên ColorOS).
- [ ] Cảnh báo giọng nói tiếng Việt đúng chiều đi (không báo nhầm điểm ngược chiều lệch > 65°), không đọc lặp liên tục.
- [ ] Nút **Lưu nhanh điểm 1 chạm** lưu tức thì vào Room DB với tọa độ + hướng hiện tại, xuất/nhập lại được file GeoJSON giữ nguyên toàn bộ điểm.
- [ ] Chế độ **HUD hắt kính** lật gương rõ ràng, chữ/biển số tương phản cao dùng được ban đêm.

## Out of Scope (Deferred — V2 Backlog)
- **Android Auto (`car-watch-bridge`):** Hỗ trợ màn hình ô tô qua `androidx.car.app` (chờ V1 chạy ổn định trên điện thoại trước).
- **Đồng hồ thông minh (Wear OS / Huawei / Amazfit):** Đẩy mũi tên & tốc độ ra cổ tay (V2).
- **Offline routing hoàn toàn trên máy (GraphHopper/BRouter/Valhalla native):** Defer vì tăng dung lượng dữ liệu 300–600 MB và phức tạp đóng gói native; V1 dùng Hybrid API + cache tuyến + PMTiles bản đồ offline.
- **Dashcam ghi hình & đọc biển báo bằng camera AI (OCR/YOLO):** Defer vì tốn pin/nhiệt lớn và không cần thiết cho mục tiêu cảnh báo GPS V1.
- **Thiết bị BLE ngoại vi (TPMS, OBD2, HUD phần cứng):** Defer sang V2.
- **Đồng bộ đám mây đa thiết bị:** V1 ưu tiên xuất/nhập file GeoJSON thủ công (dễ sao lưu Google Drive/local, bảo mật tuyệt đối).

## Locked Decisions (Đã chốt V1)
1. **Tên app & package ID:** `SOVA Go` (`dev.personal.sovago`).
2. **Đoạn đường không có dữ liệu `maxspeed`:** luôn hiển thị **`--`** (không đoán tốc độ mặc định để tránh thông tin sai lệch).
3. **Bản đồ `.pmtiles` Việt Nam:** tự động hoá bằng `.github/workflows/update-pmtiles.yml` (lấy build mới nhất từ `https://build-metadata.protomaps.dev/builds.json`, cắt vùng Việt Nam gồm đất liền + Phú Quốc + Côn Đảo + Hoàng Sa + Trường Sa `102.10,6.50,117.90,23.50`, xuất lên GitHub Release `pmtiles-latest` và trong app có nút tải/cập nhật tự động).
4. **GitHub repo & Geoapify API key:** chưa có sẵn nên repo build sạch khi **không** có `GEOAPIFY_API_KEY`; người dùng nhập key trực tiếp trong Cài đặt app hoặc GitHub Secret sau. Khi chưa nhập key, toàn bộ tốc độ GPS, bản đồ `.pmtiles` offline, cảnh báo cá nhân/OSM, overlay, HUD và lưu nhanh 1 chạm vẫn hoạt động đầy đủ.

## Open Questions
- *(Không còn câu hỏi chặn V1. Kiểm thử thực tế trên thiết bị sẽ xác nhận tốc độ đọc TTS tiếng Việt, kích thước file `vietnam.pmtiles` ở `maxzoom=14` và độ ổn định chạy nền trên ColorOS.)*
