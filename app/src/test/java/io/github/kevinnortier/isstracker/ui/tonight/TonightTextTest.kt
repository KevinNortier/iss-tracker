package io.github.kevinnortier.isstracker.ui.tonight

import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.astro.Planet
import io.github.kevinnortier.isstracker.astro.SkyEvent
import io.github.kevinnortier.isstracker.astro.SunTonight
import io.github.kevinnortier.isstracker.astro.TonightObject
import io.github.kevinnortier.isstracker.astro.Visibility
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class TonightTextTest {

    private val utc = ZoneOffset.UTC
    /** An event on the evening of the 15th (times from 12:00) or the morning of the 16th (before 12:00). */
    private fun e(type: SkyEvent.Type, time: String, az: Double = 180.0, el: Double = 0.0): SkyEvent {
        val day = if (time < "12:00") "16" else "15"
        return SkyEvent(type, Instant.parse("2027-01-${day}T${time}:00Z"), az, el)
    }
    private val high = e(SkyEvent.Type.HIGHEST, "23:10", 180.0, 45.2)

    @Test
    fun `visibility sentences`() {
        assertEquals(
            "Up 21:14–05:02 · highest 45° in the S at 23:10",
            TonightText.visibility(Visibility(false, false, e(SkyEvent.Type.RISE, "21:14"), e(SkyEvent.Type.SET, "05:02"), high), utc),
        )
        assertEquals(
            "Up all night · highest 45° in the S at 23:10",
            TonightText.visibility(Visibility(true, true, null, null, high), utc),
        )
        assertEquals(
            "Up until 20:30 · highest 45° in the S at 23:10",
            TonightText.visibility(Visibility(true, false, null, e(SkyEvent.Type.SET, "20:30"), high), utc),
        )
        assertEquals(
            "Rises 04:15 · highest 45° in the S at 23:10",
            TonightText.visibility(Visibility(false, true, e(SkyEvent.Type.RISE, "04:15"), null, high), utc),
        )
        assertEquals(
            "Up until 18:00, rises again 04:00 · highest 45° in the S at 23:10",
            TonightText.visibility(
                Visibility(true, true, e(SkyEvent.Type.RISE, "04:00"), e(SkyEvent.Type.SET, "18:00"), high), utc,
            ),
        )
        assertEquals(
            "Not up tonight",
            TonightText.visibility(Visibility(false, false, null, null, e(SkyEvent.Type.HIGHEST, "23:00", 0.0, -10.0)), utc),
        )
    }

    @Test
    fun `darkness`() {
        val dark = SunTonight(
            SunTonight.Kind.NIGHT, null, null,
            Instant.parse("2027-01-15T17:45:00Z"), Instant.parse("2027-01-16T06:20:00Z"), 60.0,
        )
        assertEquals("17:45–06:20", TonightText.darkness(dark, Instant.parse("2027-01-15T16:00:00Z"), utc))
        // The night started before sunset was looked for (opened at night) and it is dark already.
        assertEquals("now–06:20", TonightText.darkness(dark, dark.darkFrom!!, utc))
        val light = SunTonight(SunTonight.Kind.NIGHT, null, null, null, null, 14.2)
        assertEquals("Not fully dark (Sun at most 14° below)", TonightText.darkness(light, Instant.EPOCH, utc))
    }

    @Test
    fun `planet lines`() {
        val up = Visibility(true, true, null, null, high)
        fun planet(magnitude: Double, glare: Boolean = false) =
            TonightObject(SkyTarget.OfPlanet(Planet.NEPTUNE), "Neptune", "Planet", up, magnitude, glare)
        assertEquals("Up all night · highest 45° in the S at 23:10", TonightText.planet(planet(5.7), utc))
        assertEquals("Up all night · highest 45° in the S at 23:10 · needs binoculars", TonightText.planet(planet(7.9), utc))
        assertEquals("Too close to the Sun to see", TonightText.planet(planet(-1.0, glare = true), utc))
    }
}
