package dev.personal.sovago.alertsdb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoJsonCodecTest {
    @Test
    fun roundTripPreservesAllFields() {
        val original = listOf(
            AlertPoint(
                id = "p-1",
                latitude = 21.0285,
                longitude = 105.8542,
                bearingDeg = 90f,
                type = AlertType.SPEED_CAMERA,
                speedLimitCarKmh = 60,
                speedLimitMotoKmh = 50,
                source = DataSource.PERSONAL,
                verified = true,
                note = "Ngã tư mẫu",
                updatedAtMs = 123456L,
            ),
        )
        val encoded = GeoJsonCodec.encode(original)
        val decoded = GeoJsonCodec.decode(encoded)
        assertEquals(0, decoded.skippedCount)
        assertEquals(0, decoded.outsideVietnamCount)
        assertEquals(1, decoded.points.size)
        assertEquals(original[0], decoded.points[0])
    }

    @Test
    fun skipsInvalidFeaturesAndCountsOutsideVietnam() {
        val raw = """
        {
          "type": "FeatureCollection",
          "features": [
            {"type":"Feature","geometry":{"type":"LineString","coordinates":[]},"properties":{}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[139.65,35.67]},"properties":{"type":"SPEED_LIMIT","speedLimitCarKmh":60}}
          ]
        }
        """.trimIndent()
        val decoded = GeoJsonCodec.decode(raw)
        assertEquals(1, decoded.skippedCount)
        assertEquals(1, decoded.outsideVietnamCount)
        assertEquals(1, decoded.points.size)
    }

    @Test
    fun csvRoundTripHandlesQuotedNote() {
        val point = AlertPoint(
            id = "c-1",
            latitude = 16.0544,
            longitude = 108.2022,
            bearingDeg = 180f,
            type = AlertType.TOLL_GATE,
            speedLimitCarKmh = null,
            speedLimitMotoKmh = null,
            source = DataSource.PERSONAL,
            note = "Trạm A, nhánh 1",
        )
        val csv = CsvCodec.encode(listOf(point))
        val decoded = CsvCodec.decode(csv, source = DataSource.PERSONAL)
        assertEquals(0, decoded.skippedCount)
        assertEquals(1, decoded.points.size)
        assertTrue(decoded.points[0].note == "Trạm A, nhánh 1")
    }
}
