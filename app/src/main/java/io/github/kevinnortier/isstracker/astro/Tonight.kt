package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import java.time.Duration
import java.time.Instant

/** When an object is up between two moments (a night), and its highest point then. */
data class Visibility(
    val upAtStart: Boolean,
    val upAtEnd: Boolean,
    /** First rising and setting inside the period, if any. */
    val rise: SkyEvent?,
    val set: SkyEvent?,
    /** Highest point inside the period (may be its start or end); apparent elevation. */
    val highest: SkyEvent,
) {
    /** Above the horizon at some time in the period. */
    val upAtAll: Boolean get() = upAtStart || upAtEnd || rise != null || set != null
    val upAllPeriod: Boolean get() = upAtStart && upAtEnd && rise == null && set == null
}

/** Something in the sky with its visibility tonight. */
data class TonightObject(
    val target: SkyTarget,
    val name: String,
    /** Short description, e.g. "Planet · magnitude −2.3" or "Constellation · Rigel, Betelgeuse". */
    val description: String,
    val visibility: Visibility,
    /** Brightness (lower is brighter), if it has one. */
    val magnitude: Double? = null,
    /** Planets only: too close to the Sun to see. */
    val tooCloseToSun: Boolean = false,
)

/** The Moon tonight. */
data class MoonTonight(
    val visibility: Visibility,
    val phase: Moon.Phase,
    val phaseName: String,
    val nextFull: Instant?,
    val nextNew: Instant?,
)

/** The Sun's part of tonight: sunset, darkness and sunrise. */
data class SunTonight(
    val kind: Kind,
    /** Sunset starting the night (null if the night started earlier or the Sun doesn't set). */
    val sunset: Instant?,
    /** Sunrise ending the night (null if it doesn't rise in the next day). */
    val sunrise: Instant?,
    /** Astronomical darkness (Sun below −18°): from and until, inside the night. */
    val darkFrom: Instant?,
    val darkUntil: Instant?,
    /** How far below the horizon the Sun gets during the night (degrees, positive = below). */
    val lowestBelowHorizonDeg: Double,
) {
    enum class Kind { NIGHT, MIDNIGHT_SUN, POLAR_NIGHT }

    val fullyDark: Boolean get() = lowestBelowHorizonDeg >= -DARK_SUN_ELEVATION_DEG
}

/** Everything the Tonight screen shows. */
data class TonightReport(
    /** The night: from now or tonight's sunset, to the next sunrise (a day at most). */
    val start: Instant,
    val end: Instant,
    val sun: SunTonight,
    val moon: MoonTonight,
    val planets: List<TonightObject>,
    /** Constellations high in the sky around the middle of the night, those with the brightest stars first. */
    val constellations: List<TonightObject>,
    /** The brightest stars up around the middle of the night, brightest first. */
    val stars: List<TonightObject>,
) {
    val middle: Instant get() = start.plus(Duration.between(start, end).dividedBy(2))
}

/** Sun below this elevation (degrees): astronomical darkness, the sky as dark as it gets. */
const val DARK_SUN_ELEVATION_DEG = -18.0

object Tonight {

    /** Planets closer to the Sun than this (degrees) are lost in its glare. */
    const val SUN_GLARE_DEG = 12.0

    /** Constellations whose centre is at least this high (degrees) in the middle of the night are listed. */
    const val HIGH_CONSTELLATION_DEG = 40.0

    /** Stars at least this bright (magnitude) are listed when up in the middle of the night. */
    const val BRIGHT_STAR_MAGNITUDE = 1.5

    private val MAX_NIGHT: Duration = Duration.ofHours(24)
    private val SUN_SEARCH: Duration = Duration.ofHours(30)

    fun report(observer: GeodeticLocation, now: Instant): TonightReport {
        val (start, end, sun) = night(observer, now)
        val middle = start.plus(Duration.between(start, end).dividedBy(2))
        val planets = Planet.entries.map { planet ->
            val obj = CelestialObject.OfPlanet(planet)
            val state = planet.state(middle)
            TonightObject(
                SkyTarget.OfPlanet(planet),
                planet.displayName,
                "Planet",
                visibility(obj, observer, start, end),
                magnitude = state.magnitude,
                tooCloseToSun = state.elongationDeg < SUN_GLARE_DEG,
            )
        }
        val constellations = SkyCatalog.constellations
            .map { c -> c to c.position(observer, middle).apparentElevationDeg }
            .filter { (_, el) -> el >= HIGH_CONSTELLATION_DEG }
            .map { (c, _) -> c }
            .sortedBy { c -> c.stars.firstOrNull()?.magnitude ?: Double.MAX_VALUE } // the best known ones first
            .map { c ->
                TonightObject(
                    SkyTarget.OfConstellation(c.abbreviation),
                    c.name,
                    c.stars.take(3).joinToString(", ") { it.displayName },
                    visibility(CelestialObject.OfConstellation(c), observer, start, end),
                )
            }
        val stars = SkyCatalog.stars
            .filter { it.magnitude <= BRIGHT_STAR_MAGNITUDE && it.position(observer, middle).apparentElevationDeg > 0.0 }
            .map { star ->
                TonightObject(
                    SkyTarget.OfStar(star.hip),
                    star.displayName,
                    SkyCatalog.constellation(star.constellation)?.name ?: star.constellation,
                    visibility(CelestialObject.OfStar(star), observer, start, end),
                    magnitude = star.magnitude,
                )
            }
        return TonightReport(start, end, sun, moon(observer, start, end, now), planets, constellations, stars)
    }

    /** The night's start and end, and the Sun's events in it. */
    internal fun night(observer: GeodeticLocation, now: Instant): Triple<Instant, Instant, SunTonight> {
        val sunObj = CelestialObject.TheSun
        val sunNow = sunObj.position(observer, now)
        val events = RiseSet.events(sunObj, observer, now, now.plus(SUN_SEARCH))
        val sunUp = sunNow.elevationDeg >= sunObj.risingElevationDeg(sunNow)

        val sunset = if (sunUp) {
            events.firstOrNull { it.type == SkyEvent.Type.SET }?.time?.takeIf { it.isBefore(now.plus(MAX_NIGHT)) }
        } else {
            null
        }
        if (sunUp && sunset == null) {
            // Midnight sun: no night; show the next half day.
            val end = now.plus(Duration.ofHours(12))
            val sun = SunTonight(SunTonight.Kind.MIDNIGHT_SUN, null, null, null, null, lowestBelowHorizon(observer, now, end))
            return Triple(now, end, sun)
        }
        val start = sunset ?: now
        val sunrise = events.firstOrNull { it.type == SkyEvent.Type.RISE && it.time.isAfter(start) }
            ?.time?.takeIf { it.isBefore(start.plus(MAX_NIGHT)) }
        val end = sunrise ?: start.plus(MAX_NIGHT)
        val kind = if (sunrise == null) SunTonight.Kind.POLAR_NIGHT else SunTonight.Kind.NIGHT

        val dark = RiseSet.events(sunObj, observer, start, end, horizonDeg = DARK_SUN_ELEVATION_DEG)
        val darkAtStart = sunObj.position(observer, start).elevationDeg < DARK_SUN_ELEVATION_DEG
        val darkFrom = if (darkAtStart) start else dark.firstOrNull { it.type == SkyEvent.Type.SET }?.time
        val darkUntil = darkFrom?.let { from ->
            dark.firstOrNull { it.type == SkyEvent.Type.RISE && it.time.isAfter(from) }?.time ?: end
        }
        val lowest = lowestBelowHorizon(observer, start, end)
        return Triple(start, end, SunTonight(kind, sunset, sunrise, darkFrom, darkUntil, lowest))
    }

    /** How far below the horizon the Sun gets between [start] and [end] (degrees, positive = below). */
    private fun lowestBelowHorizon(observer: GeodeticLocation, start: Instant, end: Instant): Double {
        var lowest = Double.MAX_VALUE
        var t = start
        while (!t.isAfter(end)) {
            lowest = minOf(lowest, CelestialObject.TheSun.position(observer, t).elevationDeg)
            t = t.plus(Duration.ofMinutes(10))
        }
        return -lowest
    }

    private fun moon(observer: GeodeticLocation, start: Instant, end: Instant, now: Instant): MoonTonight {
        val middle = start.plus(Duration.between(start, end).dividedBy(2))
        val phase = Moon.phase(middle)
        val phases = RiseSet.moonPhases(now, now.plus(Duration.ofDays(35)))
        return MoonTonight(
            visibility(CelestialObject.TheMoon, observer, start, end),
            phase,
            phaseName(phase),
            phases.firstOrNull { it.phase == RiseSet.MoonPhase.FULL }?.time,
            phases.firstOrNull { it.phase == RiseSet.MoonPhase.NEW }?.time,
        )
    }

    /** "New Moon", "Waxing crescent", …, by the Moon's elongation (main phases within ±7°, about half a day). */
    fun phaseName(phase: Moon.Phase): String {
        val e = phase.elongationDeg
        return when {
            e < 7.0 || e >= 353.0 -> "New Moon"
            e < 83.0 -> "Waxing crescent"
            e < 97.0 -> "First quarter"
            e < 173.0 -> "Waxing gibbous"
            e < 187.0 -> "Full Moon"
            e < 263.0 -> "Waning gibbous"
            e < 277.0 -> "Last quarter"
            else -> "Waning crescent"
        }
    }

    /** When [obj] is up between [start] and [end], and its highest point then. */
    fun visibility(obj: CelestialObject, observer: GeodeticLocation, start: Instant, end: Instant): Visibility {
        fun up(t: Instant): Pair<Boolean, SkyPosition> {
            val p = obj.position(observer, t)
            return (p.elevationDeg >= obj.risingElevationDeg(p)) to p
        }
        val events = RiseSet.events(obj, observer, start, end)
        val (upStart, pStart) = up(start)
        val (upEnd, pEnd) = up(end)
        val candidates = events.filter { it.type == SkyEvent.Type.HIGHEST } +
            SkyEvent(SkyEvent.Type.HIGHEST, start, pStart.azimuthDeg, pStart.elevationDeg) +
            SkyEvent(SkyEvent.Type.HIGHEST, end, pEnd.azimuthDeg, pEnd.elevationDeg)
        val highest = candidates.maxBy { it.elevationDeg }
        return Visibility(
            upAtStart = upStart,
            upAtEnd = upEnd,
            rise = events.firstOrNull { it.type == SkyEvent.Type.RISE },
            set = events.firstOrNull { it.type == SkyEvent.Type.SET },
            highest = highest.copy(elevationDeg = highest.elevationDeg + Refraction.correctionDeg(highest.elevationDeg)),
        )
    }
}
