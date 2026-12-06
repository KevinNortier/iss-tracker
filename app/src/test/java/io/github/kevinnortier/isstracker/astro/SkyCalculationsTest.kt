package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/** Moon, planets, stars, rise/set and Moon phases against Skyfield + JPL DE421 (see SkyReferenceData). */
class SkyCalculationsTest {

    private val observers = SkyReferenceData.observers.associate {
        it.name to GeodeticLocation(it.latitudeDeg, it.longitudeDeg, it.altitudeMeters)
    }

    private fun body(name: String): CelestialObject = when {
        name == "SUN" -> CelestialObject.TheSun
        name == "MOON" -> CelestialObject.TheMoon
        name.startsWith("STAR:") -> CelestialObject.OfStar(SkyCatalog.star(name.removePrefix("STAR:").toInt())!!)
        else -> CelestialObject.OfPlanet(Planet.valueOf(name))
    }

    /** Angle on the sky between two azimuth/elevation directions, degrees. */
    private fun separation(az1: Double, el1: Double, az2: Double, el2: Double): Double {
        val c = sin(el1 * DEG) * sin(el2 * DEG) + cos(el1 * DEG) * cos(el2 * DEG) * cos((az1 - az2) * DEG)
        return acos(c.coerceIn(-1.0, 1.0)) * RAD
    }

    /** Allowed error on the sky (degrees) per body; actual worst values are printed. */
    private fun tolerance(body: String): Double = when (body) {
        "SUN" -> 0.02
        "MOON" -> 0.01
        "JUPITER" -> 0.1
        "SATURN" -> 0.15
        else -> if (body.startsWith("STAR:")) 0.02 else 0.05
    }

    @Test
    fun `positions match Skyfield`() {
        val worst = sortedMapOf<String, Double>()
        for (ref in SkyReferenceData.looks) {
            val p = body(ref.body).position(observers.getValue(ref.observer), Instant.ofEpochMilli(ref.epochMillis))
            val err = separation(p.azimuthDeg, p.elevationDeg, ref.azimuthDeg, ref.elevationDeg)
            worst[ref.body] = maxOf(worst[ref.body] ?: 0.0, err)
            assertTrue(
                "${ref.body} from ${ref.observer} at ${Instant.ofEpochMilli(ref.epochMillis)}: off by $err°",
                err <= tolerance(ref.body),
            )
        }
        println("Worst position error (deg): " + worst.entries.joinToString { "${it.key} ${"%.4f".format(it.value)}" })
    }

    @Test
    fun `moon distance matches Skyfield`() {
        var worst = 0.0
        for (ref in SkyReferenceData.looks.filter { it.body == "MOON" }) {
            val p = Moon.position(observers.getValue(ref.observer), Instant.ofEpochMilli(ref.epochMillis))
            val rel = abs(p.distanceKm - ref.distanceKm) / ref.distanceKm
            worst = maxOf(worst, rel)
            assertTrue("Moon distance off by ${rel * 100}%", rel < 0.0005)
        }
        println("Worst Moon distance error: ${"%.3f".format(worst * 100)}%")
    }

    @Test
    fun `moon phase and planet magnitudes match Skyfield`() {
        var worstLit = 0.0
        val worstMag = DoubleArray(Planet.entries.size)
        for (ref in SkyReferenceData.geo) {
            val t = Instant.ofEpochMilli(ref.epochMillis)
            val lit = Moon.phase(t).illuminatedFraction
            worstLit = maxOf(worstLit, abs(lit - ref.moonIlluminated))
            assertEquals("Moon lit fraction at $t", ref.moonIlluminated, lit, 0.01)
            Planet.entries.forEachIndexed { i, planet ->
                val expected = ref.magnitudes[i]
                if (!expected.isNaN()) {
                    val m = planet.state(t).magnitude
                    worstMag[i] = maxOf(worstMag[i], abs(m - expected))
                    assertEquals("${planet.displayName} magnitude at $t", expected, m, 0.5)
                }
            }
        }
        println(
            "Worst Moon lit fraction error: ${"%.4f".format(worstLit)}; worst magnitude error: " +
                Planet.entries.mapIndexed { i, p -> "${p.displayName} ${"%.2f".format(worstMag[i])}" }.joinToString(),
        )
    }

    @Test
    fun `rise, highest and set times match Skyfield`() {
        val worst = sortedMapOf<String, Long>()
        for (w in SkyReferenceData.windows) {
            val observer = observers.getValue(w.observer)
            val start = Instant.ofEpochMilli(w.startMillis)
            val end = Instant.ofEpochMilli(w.endMillis)
            val refs = SkyReferenceData.events.filter { it.observer == w.observer }
            for (name in refs.map { it.body }.distinct()) {
                val ours = RiseSet.events(body(name), observer, start, end)
                for (type in listOf("RISE", "SET", "HIGHEST")) {
                    val expected = refs.filter { it.body == name && it.type == type }
                    val got = ours.filter { it.type.name == type }
                    // Skyfield's "transit" is the meridian crossing; for circumpolar or never-rising objects we
                    // also find a highest point only when it's a maximum inside the window, so compare counts
                    // for rise/set only.
                    if (type != "HIGHEST") {
                        assertEquals("$name ${w.observer} $type count", expected.size, got.size)
                    }
                    for (e in expected) {
                        val match = got.minByOrNull { abs(it.time.toEpochMilli() - e.epochMillis) } ?: continue
                        val diff = abs(match.time.toEpochMilli() - e.epochMillis) / 1000
                        val key = "$name $type"
                        worst[key] = maxOf(worst[key] ?: 0L, diff)
                        val allowed = when {
                            // Skyfield gives the meridian transit; the highest point is off it when the
                            // declination changes fast (the Moon, ~10 min at 70° N).
                            type == "HIGHEST" && name == "MOON" -> 900L
                            type == "HIGHEST" -> 180L
                            else -> 60L
                        }
                        assertTrue("$name ${w.observer} $type off by $diff s", diff <= allowed)
                        if (type == "HIGHEST") {
                            val atTransit = body(name).position(observer, Instant.ofEpochMilli(e.epochMillis))
                            assertTrue(
                                "$name ${w.observer} highest point lower than at transit",
                                match.elevationDeg >= atTransit.elevationDeg - 1e-4,
                            )
                        }
                    }
                }
            }
        }
        println("Worst event time error (s): " + worst.entries.joinToString { "${it.key} ${it.value}" })
    }

    @Test
    fun `moon phases match Skyfield`() {
        val refs = SkyReferenceData.phases
        val start = Instant.ofEpochMilli(refs.first().epochMillis).minus(Duration.ofDays(2))
        val end = Instant.ofEpochMilli(refs.last().epochMillis).plus(Duration.ofDays(2))
        val ours = RiseSet.moonPhases(start, end)
        assertEquals(refs.size, ours.size)
        var worst = 0L
        refs.zip(ours).forEach { (ref, got) ->
            assertEquals(ref.phase, got.phase.ordinal)
            val diff = abs(got.time.toEpochMilli() - ref.epochMillis) / 1000
            worst = maxOf(worst, diff)
            assertTrue("${got.phase} at ${got.time} off by $diff s", diff <= 120)
        }
        println("Worst Moon phase time error: $worst s")
    }

    @Test
    fun `refraction matches Skyfield`() {
        for (ref in SkyReferenceData.refraction.filter { it.geometricDeg >= 0.0 }) {
            val apparent = ref.geometricDeg + Refraction.correctionDeg(ref.geometricDeg)
            assertEquals("refraction at ${ref.geometricDeg}°", ref.apparentDeg, apparent, 0.02)
        }
        assertEquals(0.0, Refraction.correctionDeg(-5.0), 0.0)
    }

    @Test
    fun `catalogue has every constellation and its stars`() {
        assertEquals(88, SkyCatalog.constellations.size)
        assertTrue(SkyCatalog.stars.size > 400)
        assertEquals(SkyCatalog.stars.size, SkyCatalog.stars.map { it.hip }.toSet().size)
        for (c in SkyCatalog.constellations) {
            assertTrue("${c.name} has no stars", c.stars.isNotEmpty())
        }
        val betelgeuse = SkyCatalog.stars.first { it.iauName == "Betelgeuse" }
        assertEquals("Ori", betelgeuse.constellation)
        assertEquals("α Ori", betelgeuse.designation)
        assertEquals("Sirius", SkyCatalog.stars.first().displayName) // brightest first
        assertEquals("Orion", SkyCatalog.constellation("Ori")!!.name)
    }
}
