# Spec: `voice-alert` — V1

Kế thừa tech stack, commands, testing strategy và boundaries từ [SPEC.md](../SPEC.md).

## Objective
Chuyển dữ liệu GPS (`FilteredFix`) + điểm gần xe (`alerts-db`) + trạng thái dẫn đường thành **cảnh báo trực quan & giọng nói tiếng Việt đúng lúc, đúng chiều, không làm phiền**.

## Alert Rules Engine (`AlertEngine` — thuần Kotlin)
- **Lọc theo chiều di chuyển (`bearing`):**
  - Nếu `point.bearingDeg != null` và xe có `fix.bearingDeg != null`: bỏ qua nếu `angleDiffDeg(fix.bearingDeg, point.bearingDeg) > 65°`.
  - Lọc góc đón phía trước: chỉ kích hoạt điểm nằm trong hình quạt phía trước xe (`angleDiffDeg(fix.bearingDeg, bearingToPoint) <= 55°` hoặc đã rất gần `< 40m`).
- **Khoảng cách báo sớm thích ứng theo tốc độ:**
  - `speed < 40 km/h`: báo sớm `180 m`.
  - `40–70 km/h`: báo sớm `300 m`.
  - `> 70 km/h` (quốc lộ/cao tốc): báo sớm `500 m`.
- **Chống báo lặp (Deduplication & Cooldown):**
  - Mỗi `(point.id, phase)` chỉ đọc tối đa 1 lần trong `90 s` (hoặc cho tới khi xe rời xa `> 250 m`).
  - Hàng đợi ưu tiên: `OVERSPEED` > `SPEED_CAMERA` / `RED_LIGHT_CAMERA` > `SPEED_LIMIT` / `NO_OVERTAKING` > `RESIDENTIAL_*` > `TOLL_GATE` / `RAILWAY_CROSSING` > `NAV_TURN`.
- **Cảnh báo quá tốc độ ( hysteresis tránh kêu liên tục sát ngưỡng):**
  - Kích hoạt khi `fix.speedKmh > limit + toleranceKmh` (mặc định cấu hình `+3 km/h` hoặc `+0/+5`) duy trì `>= 2 s`.
  - Tắt trạng thái kêu khi `fix.speedKmh <= limit` (hoặc cooldown âm bíp `10 s`).
- **Độ tin cậy & tốc độ hiện hành:**
  - Nếu đoạn đường chưa có dữ liệu `maxspeed` (cả `OSM` lẫn `PERSONAL`): trả về `currentLimitKmh = null` để UI / overlay / HUD hiển thị **`--`** (không đoán tốc độ mặc định, tránh báo sai).
  - Nếu điểm thuộc nguồn `OSM` chưa kiểm chứng: UI hiển thị nhãn nhỏ phân biệt với `PERSONAL`/`verified`.

## Audio Output (`AlertSpeaker`)
- Dùng Android `TextToSpeech` (locale `vi-VN`, tốc độ đọc cấu hình được, tự ducking âm nhạc qua `AudioFocusRequest.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` để giảm nhỏ nhạc/Google Maps khi đọc rồi trả lại).
- Âm thanh ngắn (ting cảnh báo / vượt tốc độ) dùng `SoundPool` độ trễ thấp (tự tạo sóng `.wav`/`.ogg` đơn giản không bản quyền).
- Cho phép bật/tắt riêng từng nhóm cảnh báo & chế độ chỉ bíp/chỉ im lặng ban đêm.

## Project Structure
- `voice-alert/src/main/kotlin/dev/personal/sovago/voicealert/`
- `voice-alert/src/test/kotlin/dev/personal/sovago/voicealert/`

## Boundaries (Delta)
- Không dùng file âm thanh lấy từ Wyn hoặc app thương mại khác.
- Không đọc dồn câu cũ: nếu câu dẫn đường/cảnh báo đã quá hạn > 6s trong hàng đợi thì bỏ.

## Success Criteria
- [ ] Unit test xác nhận: điểm ngược chiều (`bearingDiff = 175°`) KHÔNG kích hoạt; điểm phía sau xe đã qua không đọc lại.
- [ ] Unit test xác nhận hysteresis quá tốc độ không nhấp nháy khi tốc độ dao động `59–61 km/h` ở biển `60`.
- [ ] Unit test xác nhận thứ tự ưu tiên: khi trùng lúc có camera và nhắc thu phí, phát cảnh báo camera trước.
- [ ] Khi phát giọng nói qua Bluetooth ô tô / loa máy, nhạc nền tự nhỏ xuống (audio ducking) rồi tự trở lại bình thường.
