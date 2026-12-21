package dev.personal.sovago.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnPromptPolicyTest {
    private val sampleRoute = RoutePlan(
        id = "route-test",
        profileName = "CAR",
        distanceMeters = 1_000.0,
        durationSeconds = 90.0,
        geometry = listOf(RoutePoint(17.750, 106.410), RoutePoint(17.758, 106.410)),
        steps = listOf(RouteStep("Rẽ phải vào Trần Hưng Đạo", 500.0, 45.0, "right", 90f, 17.754, 106.410)),
        providerName = "Test",
        createdAtMs = 1_000L,
        destinationLabel = "Ba Đồn",
    )

    @Test
    fun emitsFarNearAndArrivedOnceEach() {
        val policy = TurnPromptPolicy()
        val farProg = RouteProgress(0, sampleRoute.steps[0], 190.0, 500.0, 45.0, 2.0, false, false, false)
        val pFar = policy.evaluate(sampleRoute, farProg)
        assertNotNull(pFar)
        assertEquals(TurnPromptPhase.APPROACHING_200M, pFar!!.phase)
        assertNull(policy.evaluate(sampleRoute, farProg))

        val nearProg = farProg.copy(distanceToNextStepMeters = 40.0)
        val pNear = policy.evaluate(sampleRoute, nearProg)
        assertNotNull(pNear)
        assertEquals(TurnPromptPhase.IMMINENT_50M, pNear!!.phase)
        assertNull(policy.evaluate(sampleRoute, nearProg))

        val arrivedProg = farProg.copy(arrived = true, remainingDistanceMeters = 0.0)
        val pArrived = policy.evaluate(sampleRoute, arrivedProg)
        assertNotNull(pArrived)
        assertEquals(TurnPromptPhase.ARRIVED, pArrived!!.phase)
        assertTrue(pArrived.spokenTextVi.contains("Ba Đồn"))
    }

    @Test
    fun simulatorReachesDestination() {
        val (midFix, doneMid) = RouteSimulator.sampleAlongRoute(sampleRoute, 200.0, speedKmh = 45f)
        assertEquals(45f, midFix.speedKmh, 0.01f)
        assertTrue(!doneMid)

        val (endFix, doneEnd) = RouteSimulator.sampleAlongRoute(sampleRoute, 5_000.0, speedKmh = 45f)
        assertTrue(doneEnd)
        assertEquals(17.758, endFix.latitude, 0.0001)
    }
}
