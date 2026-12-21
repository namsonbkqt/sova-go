# Spec: `map-engine` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Hiển thị bản đồ vector **MapLibre Native** mượt, rõ ràng cho cả ban ngày lẫn ban đêm, hỗ trợ **PMTiles offline cục bộ và streaming**, hiển thị tuyến dẫn đường và **bộ biểu tượng biển báo SVG tự thiết kế theo quy chuẩn QCVN 41**.

## Responsibilities & Public Contract
- **Tích hợp MapLibre Native (`org.maplibre.gl:android-sdk:13.8.0`):**
  - Nguồn nền ưu tiên 1: file `.pmtiles` offline chọn từ bộ nhớ máy hoặc tải tự động từ GitHub Release `pmtiles-latest` (URL cấu hình được trong Settings; đọc bằng `pmtiles://file://<path>`).
  - Nguồn nền ưu tiên 2 (fallback khi chưa tải file): stream `pmtiles://https://...` do người dùng cấu hình (hoặc style OpenStreetMap vector miễn phí có ghi chú attribution).
  - Workflow `.github/workflows/update-pmtiles.yml` tự động lấy build mới nhất từ `https://build-metadata.protomaps.dev/builds.json`, chạy `pmtiles extract --bbox=102.10,6.50,117.90,23.50 --maxzoom=14` và đăng `vietnam.pmtiles` lên Release `pmtiles-latest`.
  - Ghi chú bắt buộc góc bản đồ: `© OpenStreetMap contributors`.
- **Chế độ hiển thị:**
  - Theme Sáng / Tối / Tự động theo giờ hoặc cảm biến ánh sáng.
  - Camera bám xe (2D Bắc lên / 3D nghiêng xoay theo `bearingDeg` khi di chuyển); chạm kéo bản đồ sẽ tạm rời chế độ bám kèm nút **Về vị trí xe**.
- **Layers dữ liệu:**
  - Lớp tuyến đường chính + đường đã đi qua (phân biệt màu rõ ràng).
  - Lớp điểm cảnh báo (biển tốc độ, camera, `R.420`/`R.421`, thu phí, điểm `PERSONAL`) gom cụm (clustering) khi zoom nhỏ để không lag.
  - Hiển thị phân biệt viền/badge nhỏ giữa điểm `PERSONAL` (đã xác minh) và điểm `OSM`.
- **Bộ Vector Drawable / SVG biển báo tự tạo:**
  - Tạo mới tối giản, rõ nét theo quy chuẩn hình học QCVN 41: biển tốc độ tròn viền đỏ (`20..120`), khu dân cư (`R.420`, `R.421`), cấm vượt (`P.125`, `DP.133`), camera phạt nguội, đèn tín hiệu, đường sắt, trạm thu phí.

## Project Structure
- `map-engine/src/main/kotlin/dev/personal/sovago/mapengine/`
- `map-engine/src/main/res/drawable/` (vector XML biển báo tự vẽ)
- `map-engine/src/main/assets/styles/` (style JSON sáng/tối)

## Boundaries (Delta)
- **Never** sử dụng SVG, PNG, model 3D `.glb` hay style JSON sao chép từ Wyn.
- **Never** gói sẵn file `.pmtiles` toàn Việt Nam vào trong APK (giữ APK gọn nhẹ `< 40 MB`; người dùng chọn/tải file ngoài).

## Success Criteria
- [ ] Mở được bản đồ từ file `.pmtiles` nội bộ khi bật chế độ máy bay (offline hoàn toàn).
- [ ] Chuyển theme Sáng ↔ Tối không mất tuyến đường đang vẽ và không crash lifecycle khi xoay màn hình / thu nhỏ app.
- [ ] Zoom & pan mượt ở danh sách `>= 10.000` điểm cảnh báo nhờ clustering / cập nhật GeoJSON theo viewport.
