# Spec: `routing-search` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Cung cấp tìm kiếm địa điểm (geocoding) và tính tuyến đường turn-by-turn cho cả **ô tô** và **xe máy** theo kiến trúc **Hybrid có interface cắm rời**, tối ưu quota miễn phí và chịu được mất mạng tạm thời.

## Responsibilities & Public Contract
- **Interface cắm rời (dễ đổi sang VPS tự host Valhalla/Photon sau):**
  - `GeocodingProvider.search(query, nearLat, nearLon, limit): Result<List<PlaceResult>>`
  - `RoutingProvider.computeRoute(waypoints, profile: VehicleProfile): Result<RoutePlan>`
- **Provider mặc định V1:**
  - `GeoapifyRoutingProvider`: gọi Geoapify Routing API (nền Valhalla) với `mode=drive` (`CAR`) hoặc `mode=motorcycle` (`MOTORCYCLE`), `lang=vi`, lấy geometry + danh sách maneuver (`instruction`, `distanceM`, `durationS`, `type`, `bearingAfter`).
  - `GeoapifyGeocodingProvider` + fallback tùy chọn `PhotonGeocodingProvider` (endpoint do người dùng cấu hình trong Settings).
  - Yêu cầu người dùng nhập API key trong Cài đặt (hoặc nạp từ `local.properties` / GitHub Secret `GEOAPIFY_API_KEY` khi build — **không** hardcode key vào source). Khi chưa cấu hình key, `RoutingProvider` trả về trạng thái `MissingApiKey` kèm hướng dẫn rõ trong UI (không crash, không chặn GPS/cảnh báo/bản đồ offline).
- **Cache cục bộ & Chống spam quota:**
  - Cache kết quả tuyến đường gần đây & địa điểm yêu thích (`Home`, `Work`, đã đi) trong Room/file JSON.
  - Debounce ô tìm kiếm `450 ms`, chỉ gửi request khi query `>= 2` ký tự.
- **Theo dõi tiến độ & Lệch tuyến (`RouteTracker` — thuần Kotlin):**
  - Theo dõi bước rẽ hiện tại, khoảng cách còn lại, ETA.
  - Phát hiện lệch tuyến (`offRoute = true`) khi `distanceToPolylineMeters > 45m` (hoặc `> 60m` trên cao tốc/GPS `DEGRADED`) trong `2` mẫu liên tiếp; cooldown gọi reroute tối thiểu `8s` để không đốt quota API.

## Project Structure
- `routing-search/src/main/kotlin/dev/personal/sovago/routing/`
- `routing-search/src/test/kotlin/dev/personal/sovago/routing/`

## Boundaries (Delta)
- **Never** hardcode API key trong mã nguồn hoặc log URL chứa `apiKey` ra Logcat ở bản release.
- **Never** tự động gọi lặp public Photon/OSRM endpoint nếu mất mạng (dùng backoff + hiển thị trạng thái offline rõ ràng, giữ nguyên tuyến đang cache).

## Success Criteria
- [ ] Unit test parse đúng JSON mẫu Geoapify cho cả `drive` và `motorcycle`, xử lý graceful HTTP `401`/`429`/timeout.
- [ ] `RouteTracker` phát hiện chính xác lệch tuyến sau 2 fix vượt ngưỡng, tôn trọng cooldown `8s` trước khi kích hoạt reroute mới.
- [ ] Khi đang dẫn đường mà mất mạng đột ngột, tuyến hiện tại, khoảng cách tới điểm rẽ tiếp theo và cảnh báo GPS offline vẫn tiếp tục hoạt động.
