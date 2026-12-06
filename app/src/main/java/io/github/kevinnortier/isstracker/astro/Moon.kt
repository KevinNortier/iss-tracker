package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.Sun
import io.github.kevinnortier.isstracker.orbit.Vector3
import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Moon's position from the main terms of the ELP-2000/82 lunar theory, as truncated in Jean Meeus,
 * "Astronomical Algorithms" (2nd ed., ch. 47): about 10″ in longitude, 4″ in latitude and 50 km in distance.
 */
object Moon {

    /** The Moon's radius (km), for its apparent size at rising and setting. */
    const val RADIUS_KM = 1737.4

    /** Geocentric ecliptic longitude and latitude, mean equinox of date (degrees), and distance (km). */
    data class Ecliptic(val longitudeDeg: Double, val latitudeDeg: Double, val distanceKm: Double)

    fun ecliptic(time: Instant): Ecliptic {
        val t = AstroTime.centuriesSinceJ2000(time)
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t

        // Mean longitude, mean elongation, Sun's and Moon's mean anomaly, argument of latitude (degrees).
        val meanLongitude = 218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841.0 - t4 / 65194000.0
        val d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868.0 - t4 / 113065000.0) * DEG
        val m = (357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000.0) * DEG
        val mm = (134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699.0 - t4 / 14712000.0) * DEG
        val f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000.0 + t4 / 863310000.0) * DEG
        val a1 = (119.75 + 131.849 * t) * DEG
        val a2 = (53.09 + 479264.290 * t) * DEG
        val a3 = (313.45 + 481266.484 * t) * DEG
        val e = 1.0 - 0.002516 * t - 0.0000074 * t2 // Earth's orbit's shrinking eccentricity
        val lm = meanLongitude * DEG

        fun argument(table: IntArray, k: Int) =
            table[k] * d + table[k + 1] * m + table[k + 2] * mm + table[k + 3] * f
        fun eccentricityFactor(multipleOfM: Int) = when (abs(multipleOfM)) {
            0 -> 1.0
            1 -> e
            else -> e * e
        }

        var sumL = 0.0
        var sumR = 0.0
        for (k in LONGITUDE_DISTANCE.indices step 6) {
            val arg = argument(LONGITUDE_DISTANCE, k)
            val factor = eccentricityFactor(LONGITUDE_DISTANCE[k + 1])
            sumL += LONGITUDE_DISTANCE[k + 4] * factor * sin(arg)
            sumR += LONGITUDE_DISTANCE[k + 5] * factor * cos(arg)
        }
        var sumB = 0.0
        for (k in LATITUDE.indices step 5) {
            sumB += LATITUDE[k + 4] * eccentricityFactor(LATITUDE[k + 1]) * sin(argument(LATITUDE, k))
        }
        // Venus, Jupiter and the Earth's flattening.
        sumL += 3958 * sin(a1) + 1962 * sin(lm - f) + 318 * sin(a2)
        sumB += -2235 * sin(lm) + 382 * sin(a3) + 175 * sin(a1 - f) + 175 * sin(a1 + f) +
            127 * sin(lm - mm) - 115 * sin(lm + mm)

        return Ecliptic(
            longitudeDeg = Coordinates.normalizeDeg(meanLongitude + sumL / 1e6),
            latitudeDeg = sumB / 1e6,
            distanceKm = 385000.56 + sumR / 1000.0,
        )
    }

    /** Geocentric position (km), mean equator and equinox of date. */
    fun positionOfDate(time: Instant): Vector3 {
        val ecl = ecliptic(time)
        val t = AstroTime.centuriesSinceJ2000(time)
        return Coordinates.eclipticToEquatorial(
            Coordinates.unitVector(ecl.longitudeDeg, ecl.latitudeDeg) * ecl.distanceKm,
            Coordinates.meanObliquityDeg(t),
        )
    }

    fun position(observer: GeodeticLocation, time: Instant): SkyPosition =
        Sky.look(observer, positionOfDate(time), time)

    /** The Moon's phase: how much of it is lit and whether it's growing. */
    data class Phase(
        /** Lit fraction of the disc, 0 (new) to 1 (full). */
        val illuminatedFraction: Double,
        /** True from new Moon to full Moon. */
        val waxing: Boolean,
        /** Moon's ecliptic longitude minus the Sun's, [0, 360): 0 new, 90 first quarter, 180 full, 270 last quarter. */
        val elongationDeg: Double,
    )

    fun phase(time: Instant): Phase {
        val moon = positionOfDate(time)
        val sun = Sun.positionTeme(time)
        // Phase angle: Sun–Moon–Earth.
        val phaseAngle = Sky.separationDeg(sun - moon, moon * -1.0)
        val elongation = Coordinates.normalizeDeg(ecliptic(time).longitudeDeg - sunLongitudeDeg(sun, time))
        return Phase(
            illuminatedFraction = (1.0 + cos(phaseAngle * DEG)) / 2.0,
            waxing = elongation < 180.0,
            elongationDeg = elongation,
        )
    }

    /** The Sun's ecliptic longitude of date from its equatorial position. */
    internal fun sunLongitudeDeg(sunOfDate: Vector3, time: Instant): Double {
        val obliquity = Coordinates.meanObliquityDeg(AstroTime.centuriesSinceJ2000(time))
        val ecl = Coordinates.eclipticToEquatorial(sunOfDate, -obliquity)
        return Coordinates.angles(ecl).first
    }

    // The two coefficient tables below were taken from astropy 5.3 (astropy/coordinates/orbital_elements.py),
    // Copyright (c) 2011-2022, Astropy Developers, under the 3-clause BSD license:
    // https://github.com/astropy/astropy/blob/v5.3.4/LICENSE.rst

    /** Meeus table 47.A: multiples of D, M, M′, F; longitude (1e-6°) and distance (1e-3 km) coefficients. */
    private val LONGITUDE_DISTANCE = intArrayOf(
        0, 0, 1, 0, 6288774, -20905355,
        2, 0, -1, 0, 1274027, -3699111,
        2, 0, 0, 0, 658314, -2955968,
        0, 0, 2, 0, 213618, -569925,
        0, 1, 0, 0, -185116, 48888,
        0, 0, 0, 2, -114332, -3149,
        2, 0, -2, 0, 58793, 246158,
        2, -1, -1, 0, 57066, -152138,
        2, 0, 1, 0, 53322, -170733,
        2, -1, 0, 0, 45758, -204586,
        0, 1, -1, 0, -40923, -129620,
        1, 0, 0, 0, -34720, 108743,
        0, 1, 1, 0, -30383, 104755,
        2, 0, 0, -2, 15327, 10321,
        0, 0, 1, 2, -12528, 0,
        0, 0, 1, -2, 10980, 79661,
        4, 0, -1, 0, 10675, -34782,
        0, 0, 3, 0, 10034, -23210,
        4, 0, -2, 0, 8548, -21636,
        2, 1, -1, 0, -7888, 24208,
        2, 1, 0, 0, -6766, 30824,
        1, 0, -1, 0, -5163, -8379,
        1, 1, 0, 0, 4987, -16675,
        2, -1, 1, 0, 4036, -12831,
        2, 0, 2, 0, 3994, -10445,
        4, 0, 0, 0, 3861, -11650,
        2, 0, -3, 0, 3665, 14403,
        0, 1, -2, 0, -2689, -7003,
        2, 0, -1, 2, -2602, 0,
        2, -1, -2, 0, 2390, 10056,
        1, 0, 1, 0, -2348, 6322,
        2, -2, 0, 0, 2236, -9884,
        0, 1, 2, 0, -2120, 5751,
        0, 2, 0, 0, -2069, 0,
        2, -2, -1, 0, 2048, -4950,
        2, 0, 1, -2, -1773, 4130,
        2, 0, 0, 2, -1595, 0,
        4, -1, -1, 0, 1215, -3958,
        0, 0, 2, 2, -1110, 0,
        3, 0, -1, 0, -892, 3258,
        2, 1, 1, 0, -810, 2616,
        4, -1, -2, 0, 759, -1897,
        0, 2, -1, 0, -713, -2117,
        2, 2, -1, 0, -700, 2354,
        2, 1, -2, 0, 691, 0,
        2, -1, 0, -2, 596, 0,
        4, 0, 1, 0, 549, -1423,
        0, 0, 4, 0, 537, -1117,
        4, -1, 0, 0, 520, -1571,
        1, 0, -2, 0, -487, -1739,
        2, 1, 0, -2, -399, 0,
        0, 0, 2, -2, -381, -4421,
        1, 1, 1, 0, 351, 0,
        3, 0, -2, 0, -340, 0,
        4, 0, -3, 0, 330, 0,
        2, -1, 2, 0, 327, 0,
        0, 2, 1, 0, -323, 1165,
        1, 1, -1, 0, 299, 0,
        2, 0, 3, 0, 294, 0,
        2, 0, -1, -2, 0, 8752,
    )

    /** Meeus table 47.B: multiples of D, M, M′, F; latitude coefficient (1e-6°). */
    private val LATITUDE = intArrayOf(
        0, 0, 0, 1, 5128122,
        0, 0, 1, 1, 280602,
        0, 0, 1, -1, 277693,
        2, 0, 0, -1, 173237,
        2, 0, -1, 1, 55413,
        2, 0, -1, -1, 46271,
        2, 0, 0, 1, 32573,
        0, 0, 2, 1, 17198,
        2, 0, 1, -1, 9266,
        0, 0, 2, -1, 8822,
        2, -1, 0, -1, 8216,
        2, 0, -2, -1, 4324,
        2, 0, 1, 1, 4200,
        2, 1, 0, -1, -3359,
        2, -1, -1, 1, 2463,
        2, -1, 0, 1, 2211,
        2, -1, -1, -1, 2065,
        0, 1, -1, -1, -1870,
        4, 0, -1, -1, 1828,
        0, 1, 0, 1, -1794,
        0, 0, 0, 3, -1749,
        0, 1, -1, 1, -1565,
        1, 0, 0, 1, -1491,
        0, 1, 1, 1, -1475,
        0, 1, 1, -1, -1410,
        0, 1, 0, -1, -1344,
        1, 0, 0, -1, -1335,
        0, 0, 3, 1, 1107,
        4, 0, 0, -1, 1021,
        4, 0, -1, 1, 833,
        0, 0, 1, -3, 777,
        4, 0, -2, 1, 671,
        2, 0, 0, -3, 607,
        2, 0, 2, -1, 596,
        2, -1, 1, -1, 491,
        2, 0, -2, 1, -451,
        0, 0, 3, -1, 439,
        2, 0, 2, 1, 422,
        2, 0, -3, -1, 421,
        2, 1, -1, 1, -366,
        2, 1, 0, 1, -351,
        4, 0, 0, 1, 331,
        2, -1, 1, 1, 315,
        2, -2, 0, -1, 302,
        0, 0, 1, 3, -283,
        2, 1, 1, -1, -229,
        1, 1, 0, -1, 223,
        1, 1, 0, 1, 223,
        0, 1, -2, -1, -220,
        2, 1, -1, -1, -220,
        1, 0, 1, 1, -185,
        2, -1, -2, -1, 181,
        0, 1, 2, 1, -177,
        4, 0, -2, -1, 176,
        4, -1, -1, -1, 166,
        1, 0, 1, -1, -164,
        4, 0, 1, -1, 132,
        1, 0, -1, -1, -119,
        4, -1, 0, -1, 115,
        2, -2, 0, 1, 107,
    )
}
