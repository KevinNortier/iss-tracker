package io.github.kevinnortier.isstracker.ui.aim

import io.github.kevinnortier.isstracker.Satellite
import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.astro.Planet
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TargetPickerTest {

    private val greenwich = GeodeticLocation(51.4769, -0.0005, 46.0)
    private val now = Instant.parse("2027-01-15T21:00:00Z")
    private val sections = TargetPicker.sections(listOf(Satellite.ISS), greenwich, now)

    private fun titles(query: String, upOnly: Boolean = false) =
        TargetPicker.filter(sections, query, upOnly).flatMap { s -> s.entries.map { it.title } }

    @Test
    fun `all targets are listed in sections`() {
        assertEquals(
            listOf("Satellites", "Moon and planets", "Stars", "Constellations"),
            sections.map { it.title },
        )
        assertEquals(8, sections[1].entries.size)
        assertEquals(88, sections[3].entries.size)
        assertEquals("Sirius", sections[2].entries.first().title)
    }

    @Test
    fun `search matches names, designations and constellations`() {
        assertEquals(listOf("Jupiter"), titles("jup"))
        assertTrue("Betelgeuse" in titles("Orion"))
        assertTrue("Orion" in titles("Orion"))
        assertTrue("Betelgeuse" in titles("alpha ori"))
        assertTrue("Rigil Kentaurus" in titles("alpha cen"))
        assertEquals(listOf("ISS"), titles("25544"))
        assertTrue(titles("no such thing").isEmpty())
    }

    @Test
    fun `up now keeps satellites and what is above the horizon`() {
        val up = TargetPicker.filter(sections, "", upOnly = true)
        val entries = up.flatMap { it.entries }
        assertTrue(entries.any { it.target is SkyTarget.OfSatellite })
        assertTrue(entries.filter { it.target !is SkyTarget.OfSatellite }.all { it.isUp })
        // Sirius is up from Greenwich on a January evening; Canopus never is.
        assertTrue(entries.any { it.title == "Sirius" })
        assertTrue(entries.none { it.title == "Canopus" })
        assertTrue(entries.size < sections.sumOf { it.entries.size })
    }

    @Test
    fun `no location means no elevations`() {
        val noLocation = TargetPicker.sections(emptyList(), null, now)
        assertTrue(noLocation.flatMap { it.entries }.all { it.elevationDeg == null })
        assertEquals(SkyTarget.OfPlanet(Planet.MERCURY), noLocation[0].entries[1].target)
    }

    @Test
    fun `normalize spells out Greek letters and drops superscripts`() {
        assertEquals("alpha 1 cen", TargetPicker.normalize("α¹ Cen"))
        assertEquals("rigil kentaurus", TargetPicker.normalize("  Rigil   Kentaurus "))
    }
}
