# SOVA Go — V1 (`dev.personal.sovago`)

Ứng dụng Android dẫn đường & cảnh báo giao thông cá nhân, sử dụng **100% mã nguồn và dữ liệu mở hợp pháp** (Kotlin + Jetpack Compose + MapLibre Native `13.8.0` + OpenStreetMap / Protomaps PMTiles + Geoapify/Valhalla).

## Tính năng V1
- **Ô tô & Xe máy:** chuyển đổi nhanh profile tốc độ & tuyến đường (`drive` / `motorcycle`).
- **Định vị mượt, tiết kiệm pin:** lọc nhiễu GPS, ngưỡng chết khi dừng đèn đỏ, chu kỳ thích ứng `1s` / `3s`, phát hiện mất sóng hầm (`LOST_TUNNEL`).
- **Bản đồ vector offline `.pmtiles`:** tích hợp sẵn `pmtiles://file://` & `pmtiles://https://` trong MapLibre Native, chế độ Sáng/Tối, gom cụm (clustering) điểm cảnh báo.
- **Tự động cắt bản đồ Việt Nam:** workflow `.github/workflows/update-pmtiles.yml` lấy build mới nhất từ Protomaps (`102.10,6.50,117.90,23.50`, `maxzoom=14` — gồm đất liền, Phú Quốc, Côn Đảo, Hoàng Sa, Trường Sa) và đăng lên GitHub Release `pmtiles-latest`.
- **Cảnh báo thông minh & giọng nói tiếng Việt:** lọc hướng ngược chiều (`> 65°`), khoảng cách báo sớm động (`180/300/500 m`), chống lặp (`90 s`), hysteresis quá tốc độ, audio ducking. **Khi đoạn đường không có dữ liệu `maxspeed`, app luôn hiển thị `--`** (không đoán tốc độ mặc định).
- **Bong bóng nổi (Overlay) & HUD hắt kính:** chạy nền đè lên Google Maps, kéo thả hít cạnh, nút **Lưu nhanh 1 chạm** điểm cá nhân (`PERSONAL` luôn ưu tiên cao hơn `OSM`), chế độ HUD OLED lật gương ngang.
- **Không quảng cáo, không đăng nhập, không commit secret.**

> **Lưu ý an toàn:** Mọi cảnh báo tốc độ/camera từ OSM hay dữ liệu cá nhân chỉ mang tính tham khảo. Biển báo thực tế trên đường luôn là căn cứ pháp lý cao nhất.

---

## 1. Cấu trúc mô-đun
- `core-geo`: GPS filter, `GeoMath`, `FixSmoother`, `VehicleProfile`, `LocationProvider`.
- `alerts-db`: Room DB đánh index lưới không gian (`gridKey`), `GeoJsonCodec`, `CsvCodec`, ưu tiên `PERSONAL` > `OSM`, soft-delete.
- `routing-search`: `GeoapifyRoutingProvider` (Valhalla), `GeoapifyGeocodingProvider` + `PhotonGeocodingProvider` fallback, `RouteCacheStore`, `RouteTracker`.
- `voice-alert`: `AlertEngine`, `AlertSpeaker` (Android TTS `vi-VN` + AudioFocus ducking).
- `map-engine`: `SovaMapView` (MapLibre Native), `PmTilesManager`, `MapStyleFactory`, icon biển báo QCVN 41 tự thiết kế.
- `overlay-hud`: `NavAlertService` (foreground `location`), `FloatingAlertOverlay`, `HudScreen`, `PermissionHelper`.
- `app`: `SOVA Go` UI (4 tab: **Bản đồ**, **Điểm báo**, **HUD**, **Cài đặt**).
- `tools/osm_to_alerts.py`: script chuyển `.osm` / `.osm.pbf` sang GeoJSON chuẩn của app.

---

## 2. Hướng dẫn build APK bằng GitHub Actions (cho người chưa có repo)
Máy Android hiện tại không cài sẵn Android SDK/Gradle, nên cách nhẹ và sạch nhất là build tự động trên GitHub Actions:

1. Tạo một repository mới trên GitHub (ví dụ: `sova-go`, chọn **Private** nếu chỉ dùng cá nhân).
2. Đẩy toàn bộ thư mục dự án này lên nhánh `main`:
   ```bash
   git init -b main
   git add .
   git commit -m "feat: initial SOVA Go V1"
   git remote add origin https://github.com/<tai-khoan>/sova-go.git
   git push -u origin main
   ```
3. Mở tab **Actions** → chọn workflow **Android CI** → chờ chạy xong (~5–8 phút lần đầu).
4. Tải file APK tại mục **Artifacts → `sova-go-debug-apk`**, giải nén và cài lên điện thoại Android.

*(Tuỳ chọn ký Release APK)*: vào **Settings → Secrets and variables → Actions** thêm 4 secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## 3. Tự động tạo & tải bản đồ offline Việt Nam (`.pmtiles`)
1. Trên GitHub → **Actions → Update Vietnam PMTiles → Run workflow** (để `maxzoom = 14`, sau đó workflow sẽ tự chạy định kỳ ngày 1 hàng tháng).
2. Khi chạy xong, file `vietnam.pmtiles` sẽ nằm tại mục **Releases → `pmtiles-latest`**.
3. Copy URL file `vietnam.pmtiles` (dạng `https://github.com/<tai-khoan>/sova-go/releases/download/pmtiles-latest/vietnam.pmtiles`).
4. Trong app **SOVA Go → Cài đặt → Bản đồ offline Việt Nam**, dán URL và bấm **Tải / Cập nhật** *(hoặc bấm **Chọn file máy** nếu bạn tải sẵn qua trình duyệt)*.

> Nếu repository để chế độ **Private**, link tải Release công khai sẽ bị HTTP 404 khi tải thẳng từ app — bạn có thể tải file `vietnam.pmtiles` về máy rồi bấm **Chọn file máy** trong SOVA Go.

---

## 4. Đăng ký Geoapify API key miễn phí (cho tìm địa chỉ & tính đường)
- Không bắt buộc nếu bạn chỉ cần đồng hồ GPS + bản đồ offline + cảnh báo cá nhân + overlay/HUD.
- Khi muốn bật tìm đường ô tô/xe máy:
  1. Đăng ký tài khoản miễn phí tại `https://www.geoapify.com/` (không cần thẻ).
  2. Tạo API key và dán trực tiếp vào **SOVA Go → Cài đặt → Tìm đường & Geocoding** *(chỉ lưu cục bộ trong DataStore trên máy)* — hoặc thêm vào GitHub Secret `GEOAPIFY_API_KEY`.

---

## 5. Nhập dữ liệu cảnh báo mở từ OpenStreetMap
```bash
# Nếu dùng file .osm XML (không cần cài thêm thư viện):
python3 tools/osm_to_alerts.py --input duong-mau.osm --output alerts_vn.geojson

# Nếu dùng file .osm.pbf toàn Việt Nam từ Geofabrik:
pip install osmium
python3 tools/osm_to_alerts.py --input vietnam-latest.osm.pbf --output alerts_vn.geojson
```
Sau đó mở **SOVA Go → Điểm báo → Nhập GeoJSON** để nạp vào máy.

---

## 6. Lưu ý quan trọng trên máy ColorOS / OPPO
Để dịch vụ GPS nền và bong bóng nổi không bị hệ thống tắt khi mở Google Maps hoặc khoá màn hình:
1. Vào **Cài đặt trong SOVA Go** → cấp đủ **Vị trí (Luôn cho phép)**, **Thông báo**, **Quyền Overlay**.
2. Bấm **Bỏ tối ưu pin** và chọn **Không hạn chế**.
3. Bấm **Tự khởi chạy ColorOS** và bật cho **SOVA Go** (đồng thời khoá app trong màn đa nhiệm nếu máy hay dọn RAM).

---

## Tài liệu liên quan
- Đặc tả V1: [SPEC.md](SPEC.md)
- Bản đồ mô-đun: [spec/capability-map.md](spec/capability-map.md)
- Kế hoạch & tiến độ: [tasks/plan.md](tasks/plan.md), [tasks/todo.md](tasks/todo.md)

## Ghi nhận nguồn mở
- Dữ liệu bản đồ: `© OpenStreetMap contributors` (ODbL), Protomaps PMTiles.
- Hiển thị bản đồ: MapLibre Native Android (`BSD-2-Clause`).
- Định tuyến: Geoapify Routing API (nền Valhalla) / Photon (tự cấu hình).
