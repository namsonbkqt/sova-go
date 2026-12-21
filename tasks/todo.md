# Task Checklist: SOVA Go — V1

Source plan: [tasks/plan.md](plan.md)

### Phase 1: Foundation & CI — Status: Done
- [x] Task 1: Khởi tạo khung đa mô-đun Gradle (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `.gitignore`)
- [x] Task 2: Tạo 2 GitHub Actions workflows (`.github/workflows/android-ci.yml`, `.github/workflows/update-pmtiles.yml`) và script `tools/osm_to_alerts.py` kèm test Python

## Checkpoint: Foundation (Tasks 1-2)
- [x] `tomllib` đọc sạch `libs.versions.toml`
- [x] `tools/test_osm_to_alerts.py` pass 100%

### Phase 2–4: Modules, App & Review — Status: Done
- [x] Task 3: Triển khai `core-geo` (`GeoMath`, `FixSmoother`, `LocationProvider`) + JUnit tests
- [x] Task 4: Triển khai `alerts-db` (Room DB, `GeoJsonCodec`, `CsvCodec`, `AlertRepository`) + JUnit tests
- [x] Task 5: Triển khai `routing-search` (Geoapify/Valhalla, Photon fallback, `RouteCacheStore`, `RouteTracker`) + JUnit tests
- [x] Task 6: Triển khai `voice-alert` (`AlertEngine`, `AlertSpeaker` TTS + AudioFocus ducking) + JUnit tests
- [x] Task 7: Triển khai `map-engine` (MapLibre Native `13.8.0`, `PmTilesManager`, `MapStyleFactory`, icon biển báo tự vẽ)
- [x] Task 8: Triển khai `overlay-hud` (`NavAlertService`, `FloatingAlertOverlay`, `HudScreen`, `PermissionHelper`)
- [x] Task 9: Lắp ráp module `app` (`SOVA Go` — `AppContainer`, `SettingsRepository`, `MainActivity`, 4 màn Compose)
- [x] Task 10: Rà soát tĩnh toàn dự án & viết `README.md`

## Checkpoint: V1 Complete (chờ GitHub Actions xác nhận biên dịch Gradle/APK)
- [x] Đủ 7 module + 2 GitHub Actions workflows + `tools/osm_to_alerts.py` + `README.md`
- [x] Kiểm tra tĩnh cục bộ sạch (18 XML, 49 `.kt`/`.kts`, TOML, JSON style, DAG không vòng lặp, 0 secret hardcode, 3/3 test Python)
- [ ] Chưa biên dịch Gradle/APK cục bộ (thiết bị Android không cài Android SDK/Gradle) — chạy lần đầu trên GitHub Actions (`Android CI`) sau khi đẩy repo.
