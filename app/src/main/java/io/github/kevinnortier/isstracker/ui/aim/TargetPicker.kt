package io.github.kevinnortier.isstracker.ui.aim

import io.github.kevinnortier.isstracker.Satellite
import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.astro.CelestialObject
import io.github.kevinnortier.isstracker.astro.Moon
import io.github.kevinnortier.isstracker.astro.Planet
import io.github.kevinnortier.isstracker.astro.SkyCatalog
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.ui.Format
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

/** One choice in the target picker. */
data class PickerEntry(
    val target: SkyTarget,
    val title: String,
    val subtitle: String,
    /** Apparent elevation now (degrees), or null if not calculated (satellites, no location). */
    val elevationDeg: Double? = null,
    /** The satellite's colour, for satellites. */
    val colorIndex: Int? = null,
    /** Lower-case text the search matches against. */
    val searchText: String = "",
) {
    val isUp: Boolean get() = (elevationDeg ?: -1.0) > 0.0
}

data class PickerSection(val title: String, val entries: List<PickerEntry>)

/** Builds and filters the target picker's lists. */
object TargetPicker {

    private val GREEK = mapOf(
        'α' to "alpha", 'β' to "beta", 'γ' to "gamma", 'δ' to "delta", 'ε' to "epsilon", 'ζ' to "zeta",
        'η' to "eta", 'θ' to "theta", 'ι' to "iota", 'κ' to "kappa", 'λ' to "lambda", 'μ' to "mu",
        'ν' to "nu", 'ξ' to "xi", 'ο' to "omicron", 'π' to "pi", 'ρ' to "rho", 'σ' to "sigma",
        'τ' to "tau", 'υ' to "upsilon", 'φ' to "phi", 'χ' to "chi", 'ψ' to "psi", 'ω' to "omega",
    )

    fun constellationName(abbreviation: String): String =
        SkyCatalog.constellation(abbreviation)?.name ?: abbreviation

    /** All targets: tracked satellites, the Moon and planets, stars (brightest first), constellations (A–Z). */
    fun sections(satellites: List<Satellite>, location: GeodeticLocation?, now: Instant): List<PickerSection> {
        fun elevation(obj: CelestialObject): Double? = location?.let { obj.position(it, now).apparentElevationDeg }

        val sats = satellites.map { s ->
            PickerEntry(
                SkyTarget.OfSatellite(s.noradId),
                s.displayName,
                "Satellite · NORAD ${s.noradId}",
                colorIndex = s.colorIndex,
                searchText = searchKey(s.displayName, "satellite", s.noradId.toString()),
            )
        }
        val moonLit = (Moon.phase(now).illuminatedFraction * 100).roundToInt()
        val solarSystem = listOf(
            PickerEntry(
                SkyTarget.TheMoon,
                "Moon",
                "$moonLit% lit",
                elevation(CelestialObject.TheMoon),
                searchText = searchKey("moon"),
            ),
        ) + Planet.entries.map { planet ->
            PickerEntry(
                SkyTarget.OfPlanet(planet),
                planet.displayName,
                "Planet · magnitude ${Format.magnitude(planet.state(now).magnitude)}",
                elevation(CelestialObject.OfPlanet(planet)),
                searchText = searchKey(planet.displayName, "planet"),
            )
        }
        val stars = SkyCatalog.stars.map { star ->
            val constellation = constellationName(star.constellation)
            val designation = star.designation?.takeIf { star.iauName != null }
            PickerEntry(
                SkyTarget.OfStar(star.hip),
                star.displayName,
                listOfNotNull(designation, constellation, "magnitude ${Format.magnitude(star.magnitude)}").joinToString(" · "),
                elevation(CelestialObject.OfStar(star)),
                searchText = searchKey(
                    star.displayName, star.designation.orEmpty(), constellation, star.constellation, "hip ${star.hip}",
                ),
            )
        }
        val constellations = SkyCatalog.constellations.map { c ->
            PickerEntry(
                SkyTarget.OfConstellation(c.abbreviation),
                c.name,
                "Constellation · " + c.stars.take(3).joinToString(", ") { it.displayName },
                elevation(CelestialObject.OfConstellation(c)),
                searchText = searchKey(c.name, c.abbreviation, "constellation"),
            )
        }
        return listOf(
            PickerSection("Satellites", sats),
            PickerSection("Moon and planets", solarSystem),
            PickerSection("Stars", stars),
            PickerSection("Constellations", constellations),
        ).filter { it.entries.isNotEmpty() }
    }

    /**
     * The sections with only entries matching every word of [query] (anywhere in a name, designation or
     * constellation; Greek letters can be typed as "alpha") and, if [upOnly], above the horizon.
     * Empty sections are left out.
     */
    fun filter(sections: List<PickerSection>, query: String, upOnly: Boolean): List<PickerSection> {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        return sections.map { section ->
            section.copy(
                entries = section.entries.filter { e ->
                    words.all { it in e.searchText } && (!upOnly || e.isUp || e.target is SkyTarget.OfSatellite)
                },
            )
        }.filter { it.entries.isNotEmpty() }
    }

    private fun searchKey(vararg parts: String) = parts.joinToString(" ") { normalize(it) }

    /** Lower case, Greek letters spelled out, accents and superscript digits removed. */
    internal fun normalize(text: String): String {
        val spelled = buildString {
            text.lowercase(Locale.ROOT).forEach { ch -> GREEK[ch]?.let { append(it).append(' ') } ?: append(ch) }
        }
        return Normalizer.normalize(spelled, Normalizer.Form.NFKD) // "¹" → "1", "é" → "e" + accent
            .replace(Regex("\\p{M}"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
