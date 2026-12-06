package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.Vector3
import java.time.Instant
import kotlin.math.cos

/** A bright star from the built-in catalogue. */
data class Star(
    /** Hipparcos catalogue number, the star's stable id. */
    val hip: Int,
    /** IAU name (e.g. "Betelgeuse"), or null if it has none. */
    val iauName: String?,
    /** Bayer or Flamsteed designation (e.g. "α Ori", "13 CMa"), or null. */
    val designation: String?,
    val raJ2000Deg: Double,
    val decJ2000Deg: Double,
    /** Proper motion in RA × cos(Dec) and in Dec, milliarcseconds per year. */
    val pmRaMasPerYear: Double,
    val pmDecMasPerYear: Double,
    val magnitude: Double,
    /** B−V colour index (blue < 0 < red), or null. */
    val colorIndex: Double?,
    /** IAU abbreviation of the constellation it lies in, e.g. "Ori". */
    val constellation: String,
) {
    /** What to call it: the IAU name, else the designation, else the catalogue number. */
    val displayName: String get() = iauName ?: designation ?: "HIP $hip"

    /** Unit vector towards the star, mean equator and equinox of date (proper motion applied). */
    fun directionOfDate(time: Instant): Vector3 {
        val t = AstroTime.centuriesSinceJ2000(time)
        val years = t * 100.0
        val dec = decJ2000Deg + pmDecMasPerYear * years / 3.6e6
        val ra = raJ2000Deg + pmRaMasPerYear * years / 3.6e6 / cos(decJ2000Deg * DEG)
        return Coordinates.precessFromJ2000(Coordinates.unitVector(ra, dec), t)
    }

    fun position(observer: GeodeticLocation, time: Instant): SkyPosition =
        Sky.look(observer, directionOfDate(time) * STAR_DISTANCE_KM, time)

    private companion object {
        /** Stars are placed this far away (km) so their parallax from the observer's position is nil. */
        const val STAR_DISTANCE_KM = 1e13
    }
}

/** One of the 88 IAU constellations. */
data class Constellation(
    /** IAU abbreviation, e.g. "Ori". */
    val abbreviation: String,
    val name: String,
    /** Centre of its area on the sky (J2000), where Find in sky aims. */
    val centreRaJ2000Deg: Double,
    val centreDecJ2000Deg: Double,
) {
    fun directionOfDate(time: Instant): Vector3 = Coordinates.precessFromJ2000(
        Coordinates.unitVector(centreRaJ2000Deg, centreDecJ2000Deg),
        AstroTime.centuriesSinceJ2000(time),
    )

    fun position(observer: GeodeticLocation, time: Instant): SkyPosition =
        Sky.look(observer, directionOfDate(time) * 1e13, time)

    /** Its stars from the catalogue, brightest first. */
    val stars: List<Star> get() = SkyCatalog.starsIn(abbreviation)
}

/** The built-in star and constellation catalogue (see tools/generate_sky_catalog.py). */
object SkyCatalog {

    /** All stars, brightest first. */
    val stars: List<Star> by lazy {
        SkyCatalogData.STARS.lineSequence().filter { it.isNotBlank() }.map { line ->
            val f = line.split('|')
            Star(
                hip = f[0].toInt(),
                iauName = f[1].ifEmpty { null },
                designation = f[2].ifEmpty { null },
                raJ2000Deg = f[3].toDouble(),
                decJ2000Deg = f[4].toDouble(),
                pmRaMasPerYear = f[5].toDouble(),
                pmDecMasPerYear = f[6].toDouble(),
                magnitude = f[7].toDouble(),
                colorIndex = f[8].toDoubleOrNull(),
                constellation = f[9],
            )
        }.toList()
    }

    /** All 88 constellations, alphabetical by name. */
    val constellations: List<Constellation> by lazy {
        SkyCatalogData.CONSTELLATIONS.lineSequence().filter { it.isNotBlank() }.map { line ->
            val f = line.split('|')
            Constellation(f[0], f[1], f[2].toDouble(), f[3].toDouble())
        }.sortedBy { it.name }.toList()
    }

    private val byHip: Map<Int, Star> by lazy { stars.associateBy { it.hip } }
    private val byConstellation: Map<String, List<Star>> by lazy { stars.groupBy { it.constellation } }
    private val constellationByAbbreviation: Map<String, Constellation> by lazy {
        constellations.associateBy { it.abbreviation }
    }

    fun star(hip: Int): Star? = byHip[hip]

    fun constellation(abbreviation: String): Constellation? = constellationByAbbreviation[abbreviation]

    fun starsIn(abbreviation: String): List<Star> = byConstellation[abbreviation].orEmpty()
}
