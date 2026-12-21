# Capability Map: SOVA Go

Bản đồ phân rã module cho ứng dụng Android dẫn đường & cảnh báo giao thông cá nhân **SOVA Go** (`dev.personal.sovago` — Kotlin Native + Jetpack Compose + MapLibre Native).

| Module id | Responsibility | Depends on | Phase |
|---|---|---|---|
| `core-geo` | Thu GPS thích ứng, lọc nhiễu vận tốc/tọa độ, tính `bearing` & khoảng cách, phát hiện mất sóng hầm | — | V1 |
| `alerts-db` | Room DB lưu biển báo/camera/điểm cá nhân, truy vấn không gian theo ô lưới, nhập/xuất GeoJSON/CSV & script khởi tạo từ OSM | `core-geo` | V1 |
| `routing-search` | Interface tìm địa điểm & tính tuyến (Geoapify/Valhalla `drive`/`motorcycle`, Photon fallback), cache tuyến & phát hiện lệch tuyến | `core-geo` | V1 |
| `voice-alert` | Máy trạng thái cảnh báo (lọc hướng, khoảng cách động theo tốc độ, chống lặp, ưu tiên) + TTS tiếng Việt & âm báo | `core-geo`, `alerts-db` | V1 |
| `map-engine` | Bản đồ MapLibre Native (`pmtiles://` offline/online), style ngày/đêm, SVG biển báo QCVN 41, lớp tuyến đường | `core-geo`, `alerts-db`, `routing-search` | V1 |
| `overlay-hud` | Foreground Service nền, bong bóng nổi đè app khác, chế độ HUD hắt kính, nút Lưu nhanh điểm 1 chạm | `core-geo`, `alerts-db`, `voice-alert`, `routing-search` | V1 |
| `car-watch-bridge` | Kết nối Android Auto (`androidx.car.app`) và/hoặc gửi chỉ dẫn sang smartwatch | `map-engine`, `routing-search`, `voice-alert` | V2 (Deferred) |

## Dependency Direction
- Phụ thuộc **một chiều (DAG)**, không có vòng lặp:
  - Tầng 0: `core-geo`
  - Tầng 1: `alerts-db`, `routing-search` *(có thể phát triển song song)*
  - Tầng 2: `voice-alert`
  - Tầng 3: `map-engine`, `overlay-hud` *(có thể phát triển song song)*
  - Tầng 4 (V2): `car-watch-bridge`

## Build Order (V1)
`core-geo` → `alerts-db`, `routing-search` → `voice-alert` → `map-engine`, `overlay-hud`

## Spec Index
- Umbrella V1: [SPEC.md](../SPEC.md)
- `core-geo`: [SPEC-core-geo.md](SPEC-core-geo.md)
- `alerts-db`: [SPEC-alerts-db.md](SPEC-alerts-db.md)
- `routing-search`: [SPEC-routing-search.md](SPEC-routing-search.md)
- `voice-alert`: [SPEC-voice-alert.md](SPEC-voice-alert.md)
- `map-engine`: [SPEC-map-engine.md](SPEC-map-engine.md)
- `overlay-hud`: [SPEC-overlay-hud.md](SPEC-overlay-hud.md)
