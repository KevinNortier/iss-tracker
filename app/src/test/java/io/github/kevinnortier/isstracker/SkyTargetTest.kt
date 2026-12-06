package io.github.kevinnortier.isstracker

import io.github.kevinnortier.isstracker.astro.CelestialObject
import io.github.kevinnortier.isstracker.astro.Planet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTargetTest {

    @Test
    fun `codes read back to the same target`() {
        val targets = listOf(
            SkyTarget.OfSatellite(25544),
            SkyTarget.TheMoon,
            SkyTarget.OfPlanet(Planet.JUPITER),
            SkyTarget.OfStar(32349),
            SkyTarget.OfConstellation("Ori"),
        )
        for (t in targets) assertEquals(t, SkyTarget.parse(t.code))
        assertEquals(listOf("sat:25544", "moon", "planet:jupiter", "star:32349", "con:Ori"), targets.map { it.code })
    }

    @Test
    fun `a bare number is a satellite, as in old routes`() {
        assertEquals(SkyTarget.OfSatellite(25544), SkyTarget.parse("25544"))
    }

    @Test
    fun `invalid codes are rejected`() {
        for (code in listOf("", "sat:", "sat:-1", "0", "planet:pluto", "star:1", "con:Xyz", "sun", "moon:1")) {
            assertNull(code, SkyTarget.parse(code))
        }
    }

    @Test
    fun `constellation codes ignore case`() {
        assertEquals(SkyTarget.OfConstellation("UMa"), SkyTarget.parse("con:uma"))
        // Every abbreviation is unique even ignoring case, so each reads back to itself.
        for (c in io.github.kevinnortier.isstracker.astro.SkyCatalog.constellations) {
            assertEquals(SkyTarget.OfConstellation(c.abbreviation), SkyTarget.parse("con:${c.abbreviation.lowercase()}"))
        }
    }

    @Test
    fun `sky targets resolve to objects to calculate`() {
        assertNull(SkyTarget.OfSatellite(25544).celestial())
        assertEquals(CelestialObject.TheMoon, SkyTarget.TheMoon.celestial())
        assertEquals("Sirius", SkyTarget.OfStar(32349).celestial()!!.name)
        assertTrue(SkyTarget.OfConstellation("Ori").celestial() is CelestialObject.OfConstellation)
        assertNull(SkyTarget.OfStar(1).celestial())
    }
}
