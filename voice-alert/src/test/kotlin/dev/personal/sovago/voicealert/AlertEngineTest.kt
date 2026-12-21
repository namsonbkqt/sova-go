package dev.personal.sovago.voicealert

import dev.personal.sovago.alertsdb.AlertPoint
import dev.personal.sovago.alertsdb.AlertType
import dev.personal.sovago.alertsdb.DataSource
import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.SignalState
import dev.personal.sovago.coregeo.VehicleProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEngineTest {
    private val prefs = AlertPreferences(overspeedToleranceKmh = 3)

    @Test
    fun ignoresOppositeDirectionPointAndKeepsUnknownLimitNull() {
        val engine = AlertEngine()
        val oppositeCam = AlertPoint(
            id = "cam-opp",
            latitude = 21.0010,
            longitude = 105.8000,
            bearingDeg = 180f, // Đi về Nam
            type = AlertType.SPEED_CAMERA,
            speedLimitCarKmh = 60,
            source = DataSource.OSM,
        )
        // Xe đi về Bắc (bearing = 0°)
        val fix = FilteredFix(21.0000, 105.8000, 50f, 0f, 8f, 1_000L, SignalState.GOOD)
        val eval = engine.evaluate(fix, listOf(oppositeCam), VehicleProfile.CAR, prefs)
        assertNull(eval.currentLimitKmh) // Không đoán -> hiển thị `--`
        assertTrue(eval.eventsToSpeak.isEmpty())
    }

    @Test
    fun prioritizesCameraOverTollGateAndAppliesCooldown() {
        val engine = AlertEngine()
        val toll = AlertPoint("t1", 21.0012, 105.8000, 0f, AlertType.TOLL_GATE, source = DataSource.OSM)
        val cam = AlertPoint("c1", 21.0015, 105.8000, 0f, AlertType.SPEED_CAMERA, speedLimitCarKmh = 80, source = DataSource.PERSONAL)
        val fix1 = FilteredFix(21.0000, 105.8000, 60f, 0f, 8f, 10_000L, SignalState.GOOD)

        val eval1 = engine.evaluate(fix1, listOf(toll, cam), VehicleProfile.CAR, prefs)
        assertEquals(2, eval1.eventsToSpeak.size)
        assertEquals("c1", eval1.eventsToSpeak[0].id)

        // Sau 5s gọi lại -> bị chặn bởi cooldown 90s
        val fix2 = fix1.copy(timestampMs = 15_000L)
        val eval2 = engine.evaluate(fix2, listOf(toll, cam), VehicleProfile.CAR, prefs)
        assertTrue(eval2.eventsToSpeak.isEmpty())
    }

    @Test
    fun overspeedUsesToleranceAndTwoSecondHold() {
        val engine = AlertEngine()
        val sign = AlertPoint("s1", 21.0000, 105.8000, 0f, AlertType.SPEED_LIMIT, speedLimitCarKmh = 60, source = DataSource.PERSONAL)
        // Đi qua biển để cập nhật giới hạn 60
        engine.evaluate(FilteredFix(21.0000, 105.8000, 58f, 0f, 8f, 1_000L, SignalState.GOOD), listOf(sign), VehicleProfile.CAR, prefs)

        // Dao động 61 km/h (trong tolerance +3) -> không báo vượt
        val evalOk = engine.evaluate(FilteredFix(21.0001, 105.8000, 61f, 0f, 8f, 2_000L, SignalState.GOOD), emptyList(), VehicleProfile.CAR, prefs)
        assertEquals(60, evalOk.currentLimitKmh)
        assertFalse(evalOk.isOverspeed)

        // Lên 66 km/h lúc t=3s -> chưa đủ 2s giữ
        val evalHold = engine.evaluate(FilteredFix(21.0002, 105.8000, 66f, 0f, 8f, 3_000L, SignalState.GOOD), emptyList(), VehicleProfile.CAR, prefs)
        assertFalse(evalHold.isOverspeed)

        // Vẫn 66 km/h lúc t=5.5s -> kích hoạt báo quá tốc độ
        val evalOver = engine.evaluate(FilteredFix(21.0003, 105.8000, 66f, 0f, 8f, 5_500L, SignalState.GOOD), emptyList(), VehicleProfile.CAR, prefs)
        assertTrue(evalOver.isOverspeed)
        assertNotNull(evalOver.eventsToSpeak.firstOrNull { it.priority == AlertPriority.OVERSPEED })
    }
}
