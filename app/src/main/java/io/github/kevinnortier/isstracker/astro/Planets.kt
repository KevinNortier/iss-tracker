package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.Vector3
import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Keplerian elements at J2000 and their rates per Julian century, from E. M. Standish, "Keplerian Elements
 * for Approximate Positions of the Major Planets" (JPL), table 1, valid 1800–2050. Semi-major axis in AU,
 * angles in degrees: inclination, mean longitude, longitude of perihelion, longitude of the ascending node.
 */
private class Elements(
    val a: Double, val aRate: Double,
    val e: Double, val eRate: Double,
    val i: Double, val iRate: Double,
    val l: Double, val lRate: Double,
    val peri: Double, val periRate: Double,
    val node: Double, val nodeRate: Double,
) {
    /** Heliocentric position (AU), ecliptic and equinox of J2000. */
    fun heliocentric(t: Double): Vector3 {
        val a = a + aRate * t
        val e = e + eRate * t
        val inc = (i + iRate * t) * DEG
        val meanLongitude = l + lRate * t
        val perihelion = peri + periRate * t
        val ascNode = node + nodeRate * t
        val argPerihelion = (perihelion - ascNode) * DEG
        var meanAnomaly = Coordinates.normalizeDeg(meanLongitude - perihelion)
        if (meanAnomaly > 180.0) meanAnomaly -= 360.0
        val ea = Coordinates.eccentricAnomaly(meanAnomaly * DEG, e)
        val xp = a * (cos(ea) - e)
        val yp = a * sqrt(1.0 - e * e) * sin(ea)
        val cw = cos(argPerihelion); val sw = sin(argPerihelion)
        val cn = cos(ascNode * DEG); val sn = sin(ascNode * DEG)
        val ci = cos(inc); val si = sin(inc)
        return Vector3(
            (cw * cn - sw * sn * ci) * xp + (-sw * cn - cw * sn * ci) * yp,
            (cw * sn + sw * cn * ci) * xp + (-sw * sn + cw * cn * ci) * yp,
            (sw * si) * xp + (cw * si) * yp,
        )
    }
}

private val EARTH_MOON_BARYCENTER = Elements(
    1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668,
    100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0,
)

/** The planets, with their orbits and brightness formulas. */
enum class Planet(val displayName: String, private val elements: Elements) {
    MERCURY("Mercury", Elements(
        0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749,
        252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081,
    )),
    VENUS("Venus", Elements(
        0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890,
        181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418,
    )),
    MARS("Mars", Elements(
        1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131,
        -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343,
    )),
    JUPITER("Jupiter", Elements(
        5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714,
        34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106,
    )),
    SATURN("Saturn", Elements(
        9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609,
        49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794,
    )),
    URANUS("Uranus", Elements(
        19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939,
        313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589,
    )),
    NEPTUNE("Neptune", Elements(
        30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372,
        -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664,
    ));

    /** Everything about where the planet is and how bright it looks at one moment. */
    data class State(
        /** Geocentric position (km), mean equator and equinox of date. */
        val positionOfDate: Vector3,
        /** Distance from the Sun and from the Earth (AU). */
        val sunDistanceAu: Double,
        val earthDistanceAu: Double,
        /** Angle Sun–planet–Earth (degrees). */
        val phaseAngleDeg: Double,
        /** Angle between the planet and the Sun as seen from the Earth (degrees). */
        val elongationDeg: Double,
        val magnitude: Double,
    )

    fun state(time: Instant): State {
        val t = AstroTime.centuriesSinceJ2000(time)
        val earth = EARTH_MOON_BARYCENTER.heliocentric(t)
        // Light time: see the planet where it was when the light left it.
        var planet = elements.heliocentric(t)
        repeat(2) {
            val lightDays = (planet - earth).magnitude * AU_KM / 299_792.458 / 86400.0
            planet = elements.heliocentric(t - lightDays / 36525.0)
        }
        val geo = planet - earth
        val r = planet.magnitude
        val delta = geo.magnitude
        val phaseAngle = Sky.separationDeg(planet * -1.0, geo * -1.0) // at the planet: towards Sun and Earth
        val elongation = Sky.separationDeg(geo, earth * -1.0)
        val geoEquatorialJ2000 = Coordinates.eclipticToEquatorial(geo, Coordinates.OBLIQUITY_J2000_DEG)
        return State(
            positionOfDate = Coordinates.precessFromJ2000(geoEquatorialJ2000, t) * AU_KM,
            sunDistanceAu = r,
            earthDistanceAu = delta,
            phaseAngleDeg = phaseAngle,
            elongationDeg = elongation,
            magnitude = magnitude(r, delta, phaseAngle, geoEquatorialJ2000),
        )
    }

    fun position(observer: GeodeticLocation, time: Instant): SkyPosition =
        Sky.look(observer, state(time).positionOfDate, time)

    /**
     * Visual magnitude from the classic formulas (Explanatory Supplement / Meeus ch. 41), with the tilt of
     * Saturn's rings. Good to a few tenths of a magnitude.
     */
    private fun magnitude(r: Double, delta: Double, i: Double, geoEquatorialJ2000: Vector3): Double {
        val base = 5.0 * log10(r * delta)
        return base + when (this) {
            MERCURY -> -0.42 + 0.0380 * i - 0.000273 * i * i + 0.000002 * i * i * i
            VENUS -> -4.40 + 0.0009 * i + 0.000239 * i * i - 0.00000065 * i * i * i
            MARS -> -1.52 + 0.016 * i
            JUPITER -> -9.40 + 0.005 * i
            SATURN -> {
                // Saturnicentric latitude of the Earth, from the ring pole (RA 40.589°, Dec 83.537°, J2000).
                val pole = Coordinates.unitVector(40.589, 83.537)
                val sinB = abs(geoEquatorialJ2000.normalized() dot pole)
                -8.88 + 0.044 * i - 2.60 * sinB + 1.25 * sinB * sinB
            }
            URANUS -> -7.19
            NEPTUNE -> -6.87
        }
    }
}
