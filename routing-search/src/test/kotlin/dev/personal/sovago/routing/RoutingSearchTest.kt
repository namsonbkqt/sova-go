package dev.personal.sovago.routing

import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.coregeo.SignalState
import dev.personal.sovago.coregeo.VehicleProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingSearchTest {
    @Test
    fun parsesGeoapifyLineStringAndSteps() {
        val sample = """
        {
          "type": "FeatureCollection",
          "features": [{
            "type": "Feature",
            "geometry": {
              "type": "LineString",
              "coordinates": [[105.850,21.028],[105.855,21.028],[105.860,21.028]]
            },
            "properties": {
              "distance": 1050.0,
              "time": 120.0,
              "legs": [{
                "steps": [
                  {"from_index": 0, "distance": 500.0, "time": 60.0, "bearing_after": 90, "instruction": {"text": "Đi thẳng", "type": "straight"}},
                  {"from_index": 1, "distance": 550.0, "time": 60.0, "bearing_after": 90, "instruction": {"text": "Rẽ phải", "type": "turn_right"}}
                ]
              }]
            }
          }]
        }
        """.trimIndent()

        val plan = GeoapifyParsers.parseRoutingResponse(sample, VehicleProfile.MOTORCYCLE, "Hồ Gươm")
        assertNotNull(plan)
        assertEquals("MOTORCYCLE", plan!!.profileName)
        assertEquals(3, plan.geometry.size)
        assertEquals(2, plan.steps.size)
        assertEquals("Rẽ phải", plan.steps[1].instruction)
    }

    @Test
    fun routeTrackerRequiresTwoOffRouteFixesAndEnforcesCooldown() {
        val plan = RoutePlan(
            id = "r1",
            profileName = VehicleProfile.CAR.name,
            distanceMeters = 2_000.0,
            durationSeconds = 200.0,
            geometry = listOf(
                RoutePoint(21.0000, 105.8000),
                RoutePoint(21.0000, 105.8200),
            ),
            steps = listOf(
                RouteStep("Đi thẳng", 2_000.0, 200.0, "straight", 90f, 21.0000, 105.8000),
            ),
            providerName = "Test",
            createdAtMs = 1_000L,
        )
        val tracker = RouteTracker()
        tracker.setRoute(plan)

        // Fix 1 lệch ~88m -> chưa reroute
        val p1 = tracker.update(FilteredFix(21.0008, 105.8050, 40f, 90f, 8f, 10_000L, SignalState.GOOD))!!
        assertFalse(p1.offRoute)
        assertFalse(p1.shouldRequestReroute)

        // Fix 2 lệch ~88m -> kích hoạt reroute
        val p2 = tracker.update(FilteredFix(21.0008, 105.8060, 40f, 90f, 8f, 12_000L, SignalState.GOOD))!!
        assertTrue(p2.offRoute)
        assertTrue(p2.shouldRequestReroute)

        // Fix 3 sau 3s -> vẫn offRoute nhưng còn cooldown 8s nên không spam API
        val p3 = tracker.update(FilteredFix(21.0008, 105.8070, 40f, 90f, 8f, 15_000L, SignalState.GOOD))!!
        assertTrue(p3.offRoute)
        assertFalse(p3.shouldRequestReroute)
    }

    @Test
    fun parsesOsrmFallbackResponse() {
        val sample = """
        {
          "code": "Ok",
          "routes": [{
            "distance": 1200.5,
            "duration": 110.0,
            "geometry": {"type": "LineString", "coordinates": [[106.417,17.752],[106.425,17.755]]},
            "legs": [{
              "steps": [
                {"distance": 1200.5, "duration": 110.0, "name": "Trần Hưng Đạo", "maneuver": {"type": "depart", "location": [106.417,17.752], "bearing_after": 65}}
              ]
            }]
          }]
        }
        """.trimIndent()
        val plan = GeoapifyParsers.parseOsrmResponse(sample, VehicleProfile.MOTORCYCLE, "Ba Đồn")
        assertNotNull(plan)
        assertEquals(2, plan!!.geometry.size)
        assertTrue(plan.steps[0].instruction.contains("Trần Hưng Đạo"))
        assertEquals("OSRM (dự phòng)", plan.providerName)
    }
}
