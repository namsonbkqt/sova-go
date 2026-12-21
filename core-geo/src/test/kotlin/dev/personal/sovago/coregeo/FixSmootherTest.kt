package dev.personal.sovago.coregeo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FixSmootherTest {
    @Test
    fun rejectsInaccurateSpikeAndAppliesStationaryDeadzone() {
        val smoother = FixSmoother()
        val rejected = smoother.process(
            RawFix(21.0285, 105.8542, speedMps = 20f, bearingDeg = 90f, accuracyMeters = 80f, timestampMs = 1_000L),
        )
        assertNull(rejected)

        val stationary = smoother.process(
            RawFix(21.0285, 105.8542, speedMps = 0.4f, bearingDeg = null, accuracyMeters = 8f, timestampMs = 2_000L),
        )
        assertNotNull(stationary)
        assertEquals(0f, stationary!!.speedKmh, 0.001f)
        assertEquals(SignalState.GOOD, stationary.signalState)
    }

    @Test
    fun detectsTunnelTimeoutAfterFiveSeconds() {
        val smoother = FixSmoother(tunnelTimeoutMs = 5_000L)
        smoother.process(
            RawFix(21.0285, 105.8542, speedMps = 12f, bearingDeg = 0f, accuracyMeters = 10f, timestampMs = 10_000L),
        )
        assertEquals(SignalState.GOOD, smoother.checkTimeout(14_000L))
        assertEquals(SignalState.LOST_TUNNEL, smoother.checkTimeout(15_500L))
    }

    @Test
    fun infersBearingWhenChipDoesNotProvideIt() {
        val smoother = FixSmoother()
        val f1 = smoother.process(
            RawFix(21.0000, 105.8000, speedMps = 10f, bearingDeg = null, accuracyMeters = 6f, timestampMs = 1_000L),
        )
        assertNull(f1!!.bearingDeg)

        val f2 = smoother.process(
            RawFix(21.0002, 105.8000, speedMps = 10f, bearingDeg = null, accuracyMeters = 6f, timestampMs = 3_000L),
        )
        assertNotNull(f2!!.bearingDeg)
        assertEquals(0f, GeoMath.angleDiffDeg(0f, f2.bearingDeg!!), 5f)
    }
}
