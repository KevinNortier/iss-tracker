package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

class TonightTest {

    private val greenwich = GeodeticLocation(51.4769, -0.0005, 46.0)
    private val tromso = GeodeticLocation(69.6496, 18.9560, 10.0)

    private fun skyfield(observer: String, type: String, after: Instant): Instant = Instant.ofEpochMilli(
        SkyReferenceData.events.first {
            it.observer == observer && it.body == "SUN" && it.type == type && it.epochMillis > after.toEpochMilli()
        }.epochMillis,
    )

    private fun assertClose(expected: Instant, actual: Instant?, seconds: Long = 60) {
        assertNotNull(actual)
        assertTrue("$actual vs $expected", abs(Duration.between(expected, actual).seconds) <= seconds)
    }

    @Test
    fun `in the daytime tonight runs from sunset to sunrise`() {
        val noon = Instant.parse("2027-03-01T12:00:00Z")
        val report = Tonight.report(greenwich, noon)
        assertEquals(SunTonight.Kind.NIGHT, report.sun.kind)
        val sunset = skyfield("Greenwich", "SET", noon)
        assertClose(sunset, report.sun.sunset)
        assertClose(skyfield("Greenwich", "RISE", sunset), report.sun.sunrise)
        assertEquals(report.sun.sunset, report.start)
        assertEquals(report.sun.sunrise, report.end)
        // Astronomical darkness about 1¾ h after sunset and before sunrise in March.
        assertTrue(report.sun.fullyDark)
        val darkAfter = Duration.between(report.sun.sunset, report.sun.darkFrom).toMinutes()
        assertTrue("dark $darkAfter min after sunset", darkAfter in 90..130)
        assertTrue(report.sun.darkUntil!!.isBefore(report.sun.sunrise))
    }

    @Test
    fun `at night tonight starts now`() {
        val now = Instant.parse("2027-03-01T22:00:00Z")
        val report = Tonight.report(greenwich, now)
        assertEquals(now, report.start)
        assertNull(report.sun.sunset)
        assertEquals(now, report.sun.darkFrom) // already dark
        assertClose(skyfield("Greenwich", "RISE", now), report.end)
    }

    @Test
    fun `midsummer in London never gets fully dark`() {
        val report = Tonight.report(greenwich, Instant.parse("2027-06-21T12:00:00Z"))
        assertEquals(SunTonight.Kind.NIGHT, report.sun.kind)
        assertFalse(report.sun.fullyDark)
        assertNull(report.sun.darkFrom)
        assertEquals(15.0, report.sun.lowestBelowHorizonDeg, 0.5) // 90° − 51.5° − 23.4°
    }

    @Test
    fun `midnight sun and polar night in Tromso`() {
        assertEquals(SunTonight.Kind.MIDNIGHT_SUN, Tonight.report(tromso, Instant.parse("2027-06-21T12:00:00Z")).sun.kind)
        val winter = Tonight.report(tromso, Instant.parse("2027-12-21T10:00:00Z"))
        assertEquals(SunTonight.Kind.POLAR_NIGHT, winter.sun.kind)
        assertEquals(Duration.ofHours(24), Duration.between(winter.start, winter.end))
    }

    @Test
    fun `objects tonight`() {
        val report = Tonight.report(greenwich, Instant.parse("2027-01-15T12:00:00Z"))
        assertEquals(Planet.entries.size, report.planets.size)
        assertTrue(report.constellations.isNotEmpty())
        for (c in report.constellations) {
            val el = SkyCatalog.constellation((c.target as SkyTarget.OfConstellation).abbreviation)!!
                .position(greenwich, report.middle).apparentElevationDeg
            assertTrue("${c.name} at $el°", el >= Tonight.HIGH_CONSTELLATION_DEG)
        }
        assertTrue(report.stars.all { (it.magnitude ?: 9.0) <= Tonight.BRIGHT_STAR_MAGNITUDE })
        assertTrue(report.stars.any { it.name == "Sirius" }) // a winter evening
        assertTrue(report.stars.none { it.name == "Canopus" }) // never up from London
    }

    @Test
    fun `Polaris is up all night and Canopus never`() {
        val start = Instant.parse("2027-01-15T17:00:00Z")
        val end = start.plus(Duration.ofHours(14))
        val polaris = Tonight.visibility(CelestialObject.OfStar(SkyCatalog.star(11767)!!), greenwich, start, end)
        assertTrue(polaris.upAllPeriod)
        assertEquals(51.5, polaris.highest.elevationDeg, 1.0)
        val canopus = Tonight.visibility(CelestialObject.OfStar(SkyCatalog.star(30438)!!), greenwich, start, end)
        assertFalse(canopus.upAtAll)
    }

    @Test
    fun `phase names`() {
        fun name(e: Double) = Tonight.phaseName(Moon.Phase(0.5, e < 180, e))
        assertEquals("New Moon", name(2.0))
        assertEquals("New Moon", name(355.0))
        assertEquals("Waxing crescent", name(45.0))
        assertEquals("First quarter", name(90.0))
        assertEquals("Waxing gibbous", name(135.0))
        assertEquals("Full Moon", name(180.0))
        assertEquals("Waning gibbous", name(225.0))
        assertEquals("Last quarter", name(270.0))
        assertEquals("Waning crescent", name(315.0))
    }
}
