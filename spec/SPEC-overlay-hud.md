# Spec: `overlay-hud` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Đảm bảo ứng dụng chạy nền GPS + cảnh báo liên tục khi người dùng chuyển sang app khác (như Google Maps), cung cấp **bong bóng nổi (Overlay)** gọn dễ nhìn, **chế độ HUD hắt kính lái**, và thao tác **Lưu nhanh điểm 1 chạm** an toàn khi lái xe.

## Responsibilities & Public Contract
- **Foreground Service (`NavAlertService`):**
  - Chạy `foregroundServiceType="location"`, notification cố định gọn hiển thị tốc độ hiện tại + biển giới hạn + nút **Dừng** / **Tắt tiếng**.
  - `START_STICKY` để khôi phục hợp lý khi bị hệ thống dọn nền; giữ `WakeLock` ngắn hạn chỉ khi cần thiết (tránh hao pin bất thường).
  - Xin đầy đủ quyền theo từng bước rõ ràng (`ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `POST_NOTIFICATIONS`, `SYSTEM_ALERT_WINDOW`) kèm màn hình hướng dẫn tắt tối ưu pin cho **ColorOS/OPPO** (và Android chuẩn).
- **Bong bóng nổi (`FloatingAlertOverlay`):**
  - Kéo thả tự do, tự hít cạnh trái/phải màn hình, nhớ vị trí cũ.
  - Hiển thị tối giản: **tốc độ hiện tại (số to)** + **biển tốc độ / cảnh báo sắp tới + khoảng cách** + (khi đang dẫn đường) **mũi tên rẽ tiếp theo**.
  - Nhấn đúp hoặc chạm nút nhỏ **+** để **Lưu nhanh điểm cá nhân 1 chạm** tại tọa độ + hướng hiện tại (hiện bảng chọn nhanh icon to: `Tốc độ 50/60/80/90/100/120`, `Camera`, `Khu dân cư`, `Nguy hiểm`).
  - Đổi kích thước & độ mờ (`alpha`), chạm giữ để mở lại app chính.
- **Chế độ HUD hắt kính (`HudScreen`):**
  - Nền đen tuyền `#000000` (tiết kiệm pin OLED, không loá kính ban đêm), chữ/biển số tương phản cao màu trắng/vàng/đỏ.
  - Nút bật/tắt **Lật gương ngang (Mirror)** để đặt điện thoại trên táp-lô phản chiếu lên kính lái, giữ màn hình luôn sáng (`FLAG_KEEP_SCREEN_ON`) chỉ khi đang ở màn HUD.

## Project Structure
- `overlay-hud/src/main/kotlin/dev/personal/sovago/overlay/`

## Boundaries (Delta)
- Không chặn thao tác chạm của app bên dưới (`FLAG_NOT_FOCUSABLE`, vùng touch gọn chỉ đúng khung bong bóng).
- Không dùng kỹ thuật ẩn/lách quyền hệ thống (chỉ dùng API chính thức Android + hướng dẫn người dùng cấp quyền).

## Success Criteria
- [ ] Chạy nền cùng Google Maps trên màn hình chính liên tục `>= 30 phút`, overlay không biến mất và giọng cảnh báo vẫn đọc đúng lúc (sau khi đã cấp quyền & tắt tối ưu pin ColorOS).
- [ ] Kéo thả + hít cạnh mượt, không che liệt vùng chạm của app bên dưới.
- [ ] Nút **Lưu nhanh 1 chạm** tạo bản ghi `PERSONAL` trong `alerts-db` trong `< 200 ms`, hiển thị toast/phản hồi âm thanh nhẹ xác nhận đã lưu.
- [ ] Chế độ HUD lật gương đúng chiều ngang, đọc rõ cả ban đêm, không gây crash khi tắt/mở màn hình.
