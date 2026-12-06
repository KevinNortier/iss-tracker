package io.github.kevinnortier.isstracker

import io.github.kevinnortier.isstracker.astro.CelestialObject
import io.github.kevinnortier.isstracker.astro.Planet
import io.github.kevinnortier.isstracker.astro.SkyCatalog
import java.util.Locale

/**
 * Something Find in sky can aim at: a tracked satellite, the Moon, a planet, a bright star or a constellation.
 * [code] is a short text form for navigation routes, e.g. `sat:25544`, `moon`, `planet:jupiter`, `star:32349`
 * (Hipparcos number) or `con:Ori` (IAU abbreviation).
 */
sealed interface SkyTarget {
    val code: String

    data class OfSatellite(val noradId: Int) : SkyTarget {
        override val code get() = "sat:$noradId"
    }

    data object TheMoon : SkyTarget {
        override val code = "moon"
    }

    data class OfPlanet(val planet: Planet) : SkyTarget {
        override val code get() = "planet:${planet.name.lowercase(Locale.ROOT)}"
    }

    data class OfStar(val hip: Int) : SkyTarget {
        override val code get() = "star:$hip"
    }

    data class OfConstellation(val abbreviation: String) : SkyTarget {
        override val code get() = "con:$abbreviation"
    }

    /** The object to calculate positions for; null for satellites and for stars/constellations not in the catalogue. */
    fun celestial(): CelestialObject? = when (this) {
        is OfSatellite -> null
        TheMoon -> CelestialObject.TheMoon
        is OfPlanet -> CelestialObject.OfPlanet(planet)
        is OfStar -> SkyCatalog.star(hip)?.let { CelestialObject.OfStar(it) }
        is OfConstellation -> SkyCatalog.constellation(abbreviation)?.let { CelestialObject.OfConstellation(it) }
    }

    companion object {
        /** Reads a [code]; a bare number is a satellite (routes from before other targets existed). Null if invalid. */
        fun parse(code: String): SkyTarget? {
            val kind = code.substringBefore(':')
            val value = code.substringAfter(':', missingDelimiterValue = "")
            return when {
                code.toIntOrNull() != null -> code.toInt().takeIf { it > 0 }?.let { OfSatellite(it) }
                kind == "sat" -> value.toIntOrNull()?.takeIf { it > 0 }?.let { OfSatellite(it) }
                code == "moon" -> TheMoon
                kind == "planet" -> Planet.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                    ?.let { OfPlanet(it) }
                kind == "star" -> value.toIntOrNull()?.takeIf { SkyCatalog.star(it) != null }?.let { OfStar(it) }
                kind == "con" -> SkyCatalog.constellations
                    .firstOrNull { it.abbreviation.equals(value, ignoreCase = true) }
                    ?.let { OfConstellation(it.abbreviation) }
                else -> null
            }
        }
    }
}
