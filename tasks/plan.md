# Implementation Plan: SOVA Go — V1

Source spec: [SPEC.md](../SPEC.md) + [spec/capability-map.md](../spec/capability-map.md)

## Overview
Xây dựng ứng dụng Android **SOVA Go** (`dev.personal.sovago`) theo kiến trúc đa mô-đun Kotlin Native + Jetpack Compose + MapLibre Native `13.8.0` (`pmtiles://` offline/online), kết hợp định vị GPS lọc nhiễu, CSDL cảnh báo Room DB có spatial grid index, cảnh báo giọng nói tiếng Việt đúng chiều đi, dẫn đường Hybrid (Geoapify/Valhalla + Photon fallback), bong bóng nổi đè Google Maps, HUD hắt kính và tự động cắt bản đồ `.pmtiles` Việt Nam bằng GitHub Actions.

## Architecture Decisions
- **Manual DI container (`AppContainer`) thay cho Hilt/Kapt:** giảm độ phức tạp cấu hình Gradle/KSP, tăng tốc CI, dễ đọc và không gây lỗi version plugin trên AGP `8.8.2` + Kotlin `2.1.0`.
- **Single-version catalog (`gradle/libs.versions.toml`):** khóa phiên bản tương thích (`AGP 8.8.2`, `Gradle 8.10.2`, `Kotlin 2.1.0`, `KSP 2.1.0-1.0.29`, `Compose BOM 2025.02.00`, `Room 2.7.2`, `MapLibre 13.8.0`, `OkHttp 4.12.0`, `kotlinx-serialization-json 1.7.3`, `play-services-location 21.3.0`, `datastore-preferences 1.1.2`).
- **Tách pure-Kotlin logic khỏi Android Framework:** `GeoMath`, `FixSmoother`, `GeoJsonCodec`, `RouteTracker`, `AlertEngine`, parser JSON đều chạy trực tiếp JUnit 4 trên CI mà không cần emulator.
- **GitHub Actions không phụ thuộc `gradle-wrapper.jar` binary:** dùng `gradle/actions/setup-gradle@v4` với `gradle-version: 8.10.2` (chạy lệnh `gradle`), đảm bảo repo clone từ điện thoại build sạch ngay lần đầu trên GitHub.
- **Build & chạy không cần secret bắt buộc:** `GEOAPIFY_API_KEY` mặc định rỗng trong `BuildConfig`; người dùng nhập trực tiếp trong màn Cài đặt (lưu bằng DataStore) hoặc cấu hình GitHub Secret sau.
- **Tự động phát hành bản đồ offline:** `.github/workflows/update-pmtiles.yml` chạy hàng tháng (và `workflow_dispatch`), lấy build mới nhất từ `https://build-metadata.protomaps.dev/builds.json`, dùng `go-pmtiles` cắt `--bbox=102.10,6.50,117.90,23.50 --maxzoom=14` (gồm đất liền, Phú Quốc, Côn Đảo, Hoàng Sa, Trường Sa) và tải lên GitHub Release `pmtiles-latest` (kèm `SHA256SUMS.txt`).

## Module Structure & Build Order
`core-geo` → `alerts-db`, `routing-search` → `voice-alert` → `map-engine`, `overlay-hud` → `app`

## Task List

### Phase 1: Foundation & CI
- [ ] Task 1: Khởi tạo khung đa mô-đun Gradle (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `.gitignore`)
- [ ] Task 2: Tạo 2 GitHub Actions workflows (`.github/workflows/android-ci.yml`, `.github/workflows/update-pmtiles.yml`) và script `tools/osm_to_alerts.py` kèm test Python

### Checkpoint: Foundation
- [ ] Kiểm tra cú pháp YAML workflows, Python unit test cho `osm_to_alerts.py`, rà soát version catalog không xung đột.

### Phase 2: Core Logic (`core-geo`, `alerts-db`, `routing-search`)
- [ ] Task 3: Triển khai module `core-geo` (`GeoMath`, `FixSmoother`, `FilteredFix`, `VehicleProfile`, `LocationProvider`) + JUnit tests
- [ ] Task 4: Triển khai module `alerts-db` (Room DB, `AlertPointEntity`, `AlertDao`, `AlertRepository`, `GeoJsonCodec`, `CsvCodec`) + JUnit tests
- [ ] Task 5: Triển khai module `routing-search` (`RoutingProvider`, `GeocodingProvider`, `GeoapifyRoutingProvider`, `GeoapifyGeocodingProvider`, `PhotonGeocodingProvider`, `RouteCacheStore`, `RouteTracker`) + JUnit tests

### Checkpoint: Data & Routing Core
- [ ] Rà soát import/package/API contract giữa `core-geo`, `alerts-db`, `routing-search` khớp DAG một chiều.

### Phase 3: Alerts, Map & Overlay (`voice-alert`, `map-engine`, `overlay-hud`)
- [ ] Task 6: Triển khai module `voice-alert` (`AlertEngine`, `AlertModels`, `AlertSpeaker` TTS + AudioFocus ducking + tone generator `SoundPool`) + JUnit tests
- [ ] Task 7: Triển khai module `map-engine` (MapLibre Native Compose wrapper, `PmTilesDownloader`, style JSON sáng/tối, clustering GeoJSON, bộ vector XML biển báo QCVN 41 tự thiết kế)
- [ ] Task 8: Triển khai module `overlay-hud` (`NavAlertService` foreground location, `FloatingAlertOverlay` kéo thả + hít cạnh + bảng lưu nhanh 1 chạm, `HudScreen` lật gương, hướng dẫn pin ColorOS)

### Checkpoint: Subsystems Complete
- [ ] Đảm bảo tất cả resource XML, drawables, AndroidManifest permissions và service types nhất quán.

### Phase 4: App Assembly & Documentation (`app` + `README.md`)
- [ ] Task 9: Triển khai module `app` (`SovaGoApp`, `AppContainer`, `SettingsRepository` DataStore, `MainActivity`, Compose UI: Map/Drive, Search/Route, Alerts Manager, HUD, Settings/Setup ColorOS & PMTiles) + unit test tích hợp nhẹ
- [ ] Task 10: Kiểm tra tĩnh toàn bộ codebase (import, package, XML, YAML, Python test, check không lộ secret), viết `README.md` hướng dẫn đẩy GitHub, lấy Geoapify key & bật pin ColorOS

### Checkpoint: V1 Ready for GitHub CI
- [ ] Mọi task trong `tasks/todo.md` hoàn tất; ghi rõ phần nào đã kiểm tra cục bộ trên Android và phần nào cần GitHub Actions (`gradle testDebugUnitTest lintDebug assembleDebug`) xác nhận lần đầu.

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Thiết bị Android hiện tại không có Gradle/Android SDK nên không biên dịch APK cục bộ được | High | Giữ version catalog chuẩn xác, kiểm tra chéo package/imports/XML/YAML bằng script Python, đẩy lên GitHub Actions để CI xác nhận build & test chính xác. |
| File `vietnam.pmtiles` có thể lớn hơn giới hạn 2 GB của GitHub Release nếu zoom quá cao | Med | Khóa `--maxzoom=14` trong `update-pmtiles.yml` (thường ~150–400 MB cho vùng Việt Nam), in kích thước & tạo `SHA256SUMS.txt` kiểm tra trong workflow. |
| ColorOS/OPPO kill dịch vụ GPS nền khi tắt màn hình hoặc mở Google Maps lâu | High | Dùng `FOREGROUND_SERVICE_LOCATION`, notification cố định, chu kỳ GPS thích ứng và màn hình hướng dẫn tắt tối ưu pin / bật Tự khởi chạy ngay trong Cài đặt. |
| Quota Geoapify miễn phí bị hết khi tìm kiếm hoặc lệch tuyến liên tục | Med | Debounce search `450 ms`, cache tuyến gần đây, off-route cần 2 fix liên tiếp + cooldown reroute `8 s`, và vẫn dùng tốt offline khi hết quota/chưa có key. |
| Thiếu font PBF offline làm mất nhãn tên đường khi mất mạng hoàn toàn | Low | Style dùng glyphs Protomaps khi có mạng; đường sá, sông, ranh giới, tuyến đường và biểu tượng biển báo SVG vẫn hiển thị 100% offline từ `.pmtiles` cục bộ. |

## Open Questions
- Không còn câu hỏi chặn V1. Khi người dùng tạo repo GitHub lần đầu, chỉ cần điền `GITHUB_OWNER/REPO` trong Cài đặt app (hoặc mặc định sửa `BuildConfig.DEFAULT_PMTILES_RELEASE_URL`) để nút **Cập nhật bản đồ VN** tự tải từ Release của chính repo đó.
