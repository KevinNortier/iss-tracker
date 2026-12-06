package io.github.kevinnortier.isstracker.ui.aim

import io.github.kevinnortier.isstracker.astro.CelestialObject
import io.github.kevinnortier.isstracker.astro.Planet
import io.github.kevinnortier.isstracker.astro.SkyEvent
import io.github.kevinnortier.isstracker.astro.SkyPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ChooseSkyTargetTest {

    private val now = Instant.parse("2027-01-15T21:00:00Z")
    private val jupiter = CelestialObject.OfPlanet(Planet.JUPITER)
    private fun event(type: SkyEvent.Type, minutes: Long, az: Double) =
        SkyEvent(type, now.plusSeconds(minutes * 60), az, -0.57)

    private val events = listOf(
        event(SkyEvent.Type.SET, -300, 290.0),
        event(SkyEvent.Type.RISE, 120, 70.0),
        event(SkyEvent.Type.SET, 700, 290.0),
    )

    @Test
    fun `above the horizon aims at it as seen, with the next setting`() {
        val target = chooseSkyTarget(jupiter, SkyPosition(150.0, 0.2, 6e8), events, now)
        assertTrue(target is AimTarget.SkyAbove)
        target as AimTarget.SkyAbove
        assertEquals(150.0, target.direction.azimuthDeg, 0.0)
        assertTrue("refraction lifts it", target.direction.elevationDeg > 0.5)
        assertEquals(now.plusSeconds(700 * 60), target.set!!.time)
    }

    @Test
    fun `just below the geometric horizon but rising-elevation up still counts as up`() {
        // −0.3° geometric is above the −34′ rising elevation: it's visible thanks to refraction.
        assertTrue(chooseSkyTarget(jupiter, SkyPosition(80.0, -0.3, 6e8), events, now) is AimTarget.SkyAbove)
    }

    @Test
    fun `below the horizon aims at the next rise point on the horizon`() {
        val target = chooseSkyTarget(jupiter, SkyPosition(40.0, -20.0, 6e8), events, now)
        assertTrue(target is AimTarget.SkyRise)
        target as AimTarget.SkyRise
        assertEquals(70.0, target.direction.azimuthDeg, 0.0)
        assertEquals(0.0, target.direction.elevationDeg, 0.0)
        assertEquals(now.plusSeconds(120 * 60), target.rise.time)
    }

    @Test
    fun `nothing to aim at when it is down and doesn't rise`() {
        assertNull(chooseSkyTarget(jupiter, SkyPosition(180.0, -40.0, 6e8), emptyList(), now))
    }
}
