# Spec: `core-geo` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Cung cấp luồng định vị GPS sạch, mượt, tiết kiệm pin và nhất quán cho toàn bộ ứng dụng — tách biệt hoàn toàn toán học địa lý khỏi Android Framework để kiểm thử JUnit thuần.

## Responsibilities & Public Contract
- **Thu thập vị trí (`LocationProvider`):**
  - Ưu tiên `FusedLocationProviderClient` (độ chính xác cao khi di chuyển), fallback `LocationManager.GPS_PROVIDER` nếu máy không có GMS.
  - Chu kỳ thích ứng để tiết kiệm pin:
    - Khi di chuyển (`>= 5 km/h`) hoặc đang dẫn đường: `1000 ms` (ưu tiên `PRIORITY_HIGH_ACCURACY`).
    - Khi đứng yên (`< 3 km/h` quá `15s` và không có overlay/alert khẩn): giảm xuống `3000 ms`.
- **Lọc nhiễu (`FixSmoother` — thuần Kotlin):**
  - Loại bỏ mẫu `accuracyMeters > 35m` (hoặc nhảy tốc độ phi lý `> 30 km/h` trong `1s` khi GPS yếu).
  - Làm mượt tốc độ bằng EMA (Exponential Moving Average) có ngưỡng chết `< 2.5 km/h` → `0 km/h` để không nhảy số khi dừng đèn đỏ.
  - Suy ra `bearingDeg` ổn định từ 2 điểm đủ xa (`>= 6m`) khi chip GPS không trả hướng hợp lệ.
  - Chuyển `SignalState`: `GOOD` (`acc <= 15m`), `DEGRADED` (`15m < acc <= 35m`), `LOST_TUNNEL` (không có fix hợp lệ `> 5s`).
- **Tiện ích hình học (`GeoMath` — thuần Kotlin):**
  - `haversineMeters(lat1, lon1, lat2, lon2)`
  - `bearingDeg(lat1, lon1, lat2, lon2)`
  - `angleDiffDeg(a, b)` trả về `[0, 180]`
  - `distanceToPolylineMeters(lat, lon, polyline)` (phục vụ kiểm tra lệch tuyến và khớp đoạn đường)
  - `gridCellKey(lat, lon, cellDeg = 0.01)` (~1.1 km/ô) phục vụ truy vấn không gian trong `alerts-db`.
- **Profile phương tiện (`VehicleProfile`):** `CAR` và `MOTORCYCLE` lưu qua `StateFlow`, dùng chung giữa `alerts-db`, `routing-search`, `voice-alert`, `map-engine`.

## Project Structure
- `core-geo/src/main/kotlin/dev/personal/sovago/coregeo/`
- `core-geo/src/test/kotlin/dev/personal/sovago/coregeo/`

## Boundaries (Delta)
- Không gọi mạng, không truy cập DB, không phụ thuộc UI/Compose.
- Không giữ lịch sử tọa độ người dùng trên đĩa (chỉ giữ buffer RAM ngắn ~10 mẫu gần nhất để làm mượt).

## Success Criteria
- [ ] Unit test cho `GeoMath` sai số khoảng cách `< 0.5%` và góc `angleDiffDeg` đúng qua mốc `0°/360°` (VD: `350°` và `10°` → `20°`).
- [ ] `FixSmoother` triệt tiêu được điểm nhảy đột biến (`accuracy = 80m`), ép tốc độ về `0` khi đứng yên dao động `< 2 km/h`, và chuyển `LOST_TUNNEL` sau `5000 ms` không có fix.
- [ ] Đổi `VehicleProfile` (`CAR` ↔ `MOTORCYCLE`) phát ra qua `StateFlow` ngay lập tức mà không restart GPS.
