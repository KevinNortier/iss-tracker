package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.Frames
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.Topocentric
import io.github.kevinnortier.isstracker.orbit.Vector3
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal const val DEG = PI / 180.0
internal const val RAD = 180.0 / PI

/** Kilometres per astronomical unit. */
internal const val AU_KM = 149_597_870.7

/** Time scales for the Moon, planets and stars. */
object AstroTime {
    /**
     * TT − UT (ΔT) in seconds. About 69 s in the 2020s and changing by well under a second a year, so a
     * constant is good enough here (the Moon moves 0.0005° per second).
     */
    const val DELTA_T_SECONDS = 69.2

    /** Julian date in Terrestrial Time. */
    fun julianDateTt(time: Instant): Double = Frames.julianDate(time) + DELTA_T_SECONDS / 86400.0

    /** Julian centuries (TT) since J2000.0. */
    fun centuriesSinceJ2000(time: Instant): Double = (julianDateTt(time) - 2451545.0) / 36525.0
}

/** A direction or position in the sky, plus where it is seen from the observer. */
data class SkyPosition(
    /** Degrees clockwise from true north [0, 360). */
    val azimuthDeg: Double,
    /** Geometric elevation in degrees (no refraction), negative below the horizon. */
    val elevationDeg: Double,
    /** Distance from the observer in km (very large for stars). */
    val distanceKm: Double,
) {
    /** Elevation as seen through the atmosphere (refraction lifts objects near the horizon). */
    val apparentElevationDeg: Double get() = elevationDeg + Refraction.correctionDeg(elevationDeg)
}

internal object Coordinates {

    /** Mean obliquity of the ecliptic at J2000.0. */
    const val OBLIQUITY_J2000_DEG = 23.4392911

    /** Mean obliquity of the ecliptic of date (degrees), IAU 1976. */
    fun meanObliquityDeg(t: Double): Double =
        OBLIQUITY_J2000_DEG - (46.8150 * t + 0.00059 * t * t - 0.001813 * t * t * t) / 3600.0

    /** Rotates ecliptic coordinates into equatorial ones for an obliquity [obliquityDeg]. */
    fun eclipticToEquatorial(v: Vector3, obliquityDeg: Double): Vector3 {
        val c = cos(obliquityDeg * DEG)
        val s = sin(obliquityDeg * DEG)
        return Vector3(v.x, c * v.y - s * v.z, s * v.y + c * v.z)
    }

    /** Unit vector for right ascension / declination (or longitude / latitude) in degrees. */
    fun unitVector(lonDeg: Double, latDeg: Double): Vector3 {
        val cl = cos(latDeg * DEG)
        return Vector3(cl * cos(lonDeg * DEG), cl * sin(lonDeg * DEG), sin(latDeg * DEG))
    }

    /** Longitude (or RA) in [0, 360) and latitude (or Dec) of a vector, in degrees. */
    fun angles(v: Vector3): Pair<Double, Double> {
        val lon = atan2(v.y, v.x) * RAD
        val lat = atan2(v.z, sqrt(v.x * v.x + v.y * v.y)) * RAD
        return normalizeDeg(lon) to lat
    }

    /**
     * Precession from the mean equator and equinox of J2000.0 to those of date (IAU 1976, Meeus ch. 21).
     * [t] is Julian centuries (TT) since J2000.0.
     */
    fun precessFromJ2000(v: Vector3, t: Double): Vector3 {
        val zeta = (2306.2181 * t + 0.30188 * t * t + 0.017998 * t * t * t) / 3600.0 * DEG
        val z = (2306.2181 * t + 1.09468 * t * t + 0.018203 * t * t * t) / 3600.0 * DEG
        val theta = (2004.3109 * t - 0.42665 * t * t - 0.041833 * t * t * t) / 3600.0 * DEG
        val cz = cos(zeta); val sz = sin(zeta)
        val cZ = cos(z); val sZ = sin(z)
        val ct = cos(theta); val st = sin(theta)
        return Vector3(
            (cz * ct * cZ - sz * sZ) * v.x + (-sz * ct * cZ - cz * sZ) * v.y + (-st * cZ) * v.z,
            (cz * ct * sZ + sz * cZ) * v.x + (-sz * ct * sZ + cz * cZ) * v.y + (-st * sZ) * v.z,
            (cz * st) * v.x + (-sz * st) * v.y + ct * v.z,
        )
    }

    fun normalizeDeg(deg: Double): Double {
        val r = deg % 360.0
        return if (r < 0.0) r + 360.0 else r
    }

    /** Solves Kepler's equation M = E − e·sin E (radians). */
    fun eccentricAnomaly(meanAnomalyRad: Double, e: Double): Double {
        var ea = meanAnomalyRad + e * sin(meanAnomalyRad) * (1.0 + e * cos(meanAnomalyRad))
        repeat(20) {
            val delta = (ea - e * sin(ea) - meanAnomalyRad) / (1.0 - e * cos(ea))
            ea -= delta
            if (abs(delta) < 1e-12) return ea
        }
        return ea
    }
}

/** Atmospheric refraction near the horizon (standard conditions: 10 °C, 1010 hPa). */
object Refraction {
    /**
     * How much refraction lifts an object at geometric elevation [elevationDeg] (degrees), from
     * Sæmundsson's formula. Zero well below the horizon, where it doesn't apply.
     */
    fun correctionDeg(elevationDeg: Double): Double {
        if (elevationDeg < -1.0) return 0.0
        val h = elevationDeg.coerceAtMost(90.0)
        return 1.02 / tan((h + 10.3 / (h + 5.11)) * DEG) / 60.0
    }
}

internal object Sky {
    /**
     * Where a body at [positionOfDate] (geocentric km, mean equator and equinox of date) is seen from
     * [observer]. The difference from the true equator of date (nutation, ≤ ~20″) is ignored, so the
     * existing TEME → Earth-fixed rotation (GMST) can be used; parallax comes out automatically because
     * the observer's position is subtracted.
     */
    fun look(observer: GeodeticLocation, positionOfDate: Vector3, time: Instant): SkyPosition {
        val rho = Frames.temeToEcef(positionOfDate, time) - observer.ecef
        val (az, el) = Topocentric.lookAnglesEcef(observer, rho)
        return SkyPosition(az, el, rho.magnitude)
    }

    /** Angle between two directions, degrees. */
    fun separationDeg(a: Vector3, b: Vector3): Double {
        val c = (a dot b) / (a.magnitude * b.magnitude)
        val s = (a cross b).magnitude / (a.magnitude * b.magnitude)
        return atan2(s, c) * RAD
    }

    /** asin clamped to [-1, 1], in degrees. */
    fun asinDeg(x: Double): Double = asin(x.coerceIn(-1.0, 1.0)) * RAD
}
