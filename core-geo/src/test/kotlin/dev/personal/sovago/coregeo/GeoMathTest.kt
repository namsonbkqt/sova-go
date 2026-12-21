package dev.personal.sovago.coregeo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {
    @Test
    fun haversineMatchesKnownHanoiToHcmcDistanceWithinTolerance() {
        val dist = GeoMath.haversineMeters(21.0285, 105.8542, 10.7769, 106.7009)
        assertTrue("Expected ~1143km, got $dist", dist in 1_135_000.0..1_155_000.0)
    }

    @Test
    fun angleDiffHandlesZeroWrapAround() {
        assertEquals(20f, GeoMath.angleDiffDeg(350f, 10f), 0.001f)
        assertEquals(20f, GeoMath.angleDiffDeg(10f, 350f), 0.001f)
        assertEquals(180f, GeoMath.angleDiffDeg(0f, 180f), 0.001f)
        assertEquals(0f, GeoMath.angleDiffDeg(360f, 0f), 0.001f)
    }

    @Test
    fun distanceToPolylineZeroOnSegmentAndPositiveOffSegment() {
        val line = listOf(
            LatLon(21.0000, 105.8000),
            LatLon(21.0000, 105.8100),
        )
        val onLine = GeoMath.distanceToPolylineMeters(21.0000, 105.8050, line)
        assertTrue("Expected ~0m, got $onLine", onLine < 1.0)

        val offLine = GeoMath.distanceToPolylineMeters(21.0005, 105.8050, line)
        assertTrue("Expected ~55m, got $offLine", offLine in 50.0..62.0)
    }

    @Test
    fun surroundingGridKeysReturnsAtLeastNineCellsIncludingCenter() {
        val center = GeoMath.gridCellKey(21.0285, 105.8542)
        val keys = GeoMath.surroundingGridKeys(21.0285, 105.8542, radiusMeters = 1_000f)
        assertTrue(keys.size >= 9)
        assertTrue(keys.contains(center))
    }
}
