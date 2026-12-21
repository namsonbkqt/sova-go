# Spec: `alerts-db` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Lưu trữ, tra cứu tốc độ cao và quản lý ngoại tuyến toàn bộ điểm cảnh báo giao thông (tốc độ giới hạn, camera, khu dân cư `R.420`/`R.421`, trạm thu phí, đường sắt, cấm vượt, điểm nguy hiểm), **tách bạch rõ ràng dữ liệu mở `OSM` và dữ liệu cá nhân `PERSONAL`**.

## Data Model (Room Entities)
- `AlertPointEntity`:
  - `id: String` (UUID hoặc `osm:<type>:<id>`)
  - `gridKey: String` (đánh index theo `GeoMath.gridCellKey`, tra cứu 3×3 ô lân cận quanh xe)
  - `lat: Double`, `lon: Double`
  - `bearingDeg: Float?` (`null` = áp dụng 2 chiều; có giá trị = chỉ cảnh báo khi xe đi cùng chiều)
  - `type: AlertType` (`SPEED_LIMIT`, `SPEED_CAMERA`, `RED_LIGHT_CAMERA`, `RESIDENTIAL_START`, `RESIDENTIAL_END`, `NO_OVERTAKING`, `NO_OVERTAKING_END`, `TOLL_GATE`, `RAILWAY_CROSSING`, `TRAFFIC_SIGNAL`, `HAZARD_CUSTOM`)
  - `speedLimitCarKmh: Int?`, `speedLimitMotoKmh: Int?`
  - `source: DataSource` (`OSM`, `PERSONAL`, `IMPORTED`)
  - `verified: Boolean` (true nếu người dùng đã đi qua xác nhận)
  - `note: String?`, `updatedAtMs: Long`, `deleted: Boolean` (soft-delete để lần re-import OSM sau không hồi sinh điểm người dùng đã xoá!)
- `SpeedSegmentEntity` *(tùy chọn giai đoạn tinh chỉnh V1)*: lưu đoạn đường `maxspeed` trích từ OSM ways để suy ra tốc độ đoạn hiện tại.

## Responsibilities & Public Contract
- `queryNearby(lat, lon, radiusMeters = 1200f): List<AlertPoint>` — truy vấn SQLite theo 3×3 (hoặc 5×5) `gridKey`, không scan toàn bảng.
- `upsertPersonal(point)` — luôn ưu tiên `PERSONAL` cao hơn `OSM` khi trùng trong bán kính `25m` cùng `type` và chiều.
- `importGeoJson(inputStream, source)` / `exportGeoJson(outputStream, personalOnly)` — chuẩn GeoJSON `FeatureCollection` để người dùng sao lưu, chia sẻ nội bộ hoặc chỉnh bằng QGIS/geojson.io.
- `importCsv(inputStream)` — định dạng gọn (`lat,lon,bearing,type,car_limit,moto_limit,note`).
- **Script chuẩn bị dữ liệu (`tools/osm_to_alerts.py`):** lọc từ file `.osm.pbf` Việt Nam (Geofabrik) các thẻ `maxspeed`, `highway=traffic_signals`, `enforcement` / `man_made=surveillance`, `barrier=toll_booth`, `railway=level_crossing`, `zone:traffic` và ghi chú nguồn `OSM`.

## Project Structure
- `alerts-db/src/main/kotlin/dev/personal/sovago/alertsdb/`
- `alerts-db/src/test/kotlin/dev/personal/sovago/alertsdb/`
- `tools/osm_to_alerts.py`

## Boundaries (Delta)
- **Ask first** trước khi đổi schema bảng `AlertPointEntity` sau khi đã có dữ liệu thật — bắt buộc viết Room migration không mất điểm `PERSONAL`.
- **Never** nạp/import dữ liệu cào từ nguồn đóng (Wyn, VietMap, GSpeed).
- Soft-delete (`deleted = true`) điểm `OSM` bị người dùng xoá để cập nhật dữ liệu mới không làm mất lựa chọn đã sửa.

## Success Criteria
- [ ] Truy vấn `queryNearby` trên dataset `50.000` điểm hoàn thành `< 15 ms` trên thiết bị Android tầm trung.
- [ ] Import → Export → Re-import file GeoJSON bảo toàn `100%` tọa độ, hướng, loại biển, giới hạn `car`/`moto`, `source`, `verified` và `note`.
- [ ] Khi đồng bộ lại dữ liệu `OSM`, các điểm `PERSONAL` và các điểm `OSM` đã soft-delete không bị ghi đè/hồi sinh.
- [ ] Unit test kiểm tra parse file lỗi / thiếu trường / tọa độ ngoài phạm vi VN (cảnh báo thay vì crash).
