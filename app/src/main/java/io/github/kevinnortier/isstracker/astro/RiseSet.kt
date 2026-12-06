package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import java.time.Duration
import java.time.Instant

/** A rising or setting, or the highest point (culmination) of an object in the sky. */
data class SkyEvent(val type: Type, val time: Instant, val azimuthDeg: Double, val elevationDeg: Double) {
    enum class Type { RISE, SET, HIGHEST }
}

/** Rise, highest point and set times for any [CelestialObject], and Moon phases. */
object RiseSet {

    private val STEP: Duration = Duration.ofMinutes(5)
    private const val PRECISION_MS = 1000L

    /**
     * All risings, settings and highest points of [obj] seen from [observer] between [start] and [end],
     * in time order. Elevations are for the object's centre, without refraction; rising and setting use
     * [CelestialObject.risingElevationDeg].
     */
    fun events(obj: CelestialObject, observer: GeodeticLocation, start: Instant, end: Instant): List<SkyEvent> =
        events(obj, observer, start, end, horizonDeg = null)

    /**
     * Like [events], but with a fixed [horizonDeg] for the centre instead of the object's usual one, e.g.
     * −6° for the Sun to get civil twilight.
     */
    fun events(
        obj: CelestialObject,
        observer: GeodeticLocation,
        start: Instant,
        end: Instant,
        horizonDeg: Double?,
    ): List<SkyEvent> {
        fun pos(t: Instant) = obj.position(observer, t)
        fun aboveHorizon(t: Instant): Double {
            val p = pos(t)
            return p.elevationDeg - (horizonDeg ?: obj.risingElevationDeg(p))
        }

        val times = generateSequence(start) { it.plus(STEP) }.takeWhile { !it.isAfter(end) }.toMutableList()
        if (times.last() != end) times += end
        val g = times.map(::aboveHorizon)
        val el = times.map { pos(it).elevationDeg }

        val out = mutableListOf<SkyEvent>()
        for (k in 1 until times.size) {
            if ((g[k - 1] < 0.0) != (g[k] < 0.0)) {
                val t = bisect(times[k - 1], times[k], g[k - 1] < 0.0, ::aboveHorizon)
                val p = pos(t)
                val type = if (g[k - 1] < 0.0) SkyEvent.Type.RISE else SkyEvent.Type.SET
                out += SkyEvent(type, t, p.azimuthDeg, p.elevationDeg)
            }
            if (k < times.size - 1 && el[k] > el[k - 1] && el[k] >= el[k + 1]) {
                val t = maximum(times[k - 1], times[k + 1]) { pos(it).elevationDeg }
                val p = pos(t)
                out += SkyEvent(SkyEvent.Type.HIGHEST, t, p.azimuthDeg, p.elevationDeg)
            }
        }
        return out.sortedBy { it.time }
    }

    /** Finds where [f] changes sign between [a] and [b]; [risingThroughZero] says f(a) < 0 < f(b). */
    private fun bisect(a: Instant, b: Instant, risingThroughZero: Boolean, f: (Instant) -> Double): Instant {
        var lo = a
        var hi = b
        while (Duration.between(lo, hi).toMillis() > PRECISION_MS) {
            val mid = lo.plusMillis(Duration.between(lo, hi).toMillis() / 2)
            if ((f(mid) < 0.0) == risingThroughZero) lo = mid else hi = mid
        }
        return lo.plusMillis(Duration.between(lo, hi).toMillis() / 2)
    }

    /** Golden-section search for the maximum of [f] between [a] and [b]. */
    private fun maximum(a: Instant, b: Instant, f: (Instant) -> Double): Instant {
        val r = 0.6180339887498949
        var lo = a.toEpochMilli().toDouble()
        var hi = b.toEpochMilli().toDouble()
        fun at(ms: Double) = f(Instant.ofEpochMilli(ms.toLong()))
        var x1 = hi - r * (hi - lo)
        var x2 = lo + r * (hi - lo)
        var f1 = at(x1)
        var f2 = at(x2)
        while (hi - lo > PRECISION_MS) {
            if (f1 < f2) {
                lo = x1; x1 = x2; f1 = f2; x2 = lo + r * (hi - lo); f2 = at(x2)
            } else {
                hi = x2; x2 = x1; f2 = f1; x1 = hi - r * (hi - lo); f1 = at(x1)
            }
        }
        return Instant.ofEpochMilli(((lo + hi) / 2).toLong())
    }

    /** The four main Moon phases. */
    enum class MoonPhase(val displayName: String, val elongationDeg: Double) {
        NEW("New Moon", 0.0),
        FIRST_QUARTER("First quarter", 90.0),
        FULL("Full Moon", 180.0),
        LAST_QUARTER("Last quarter", 270.0),
    }

    data class MoonPhaseEvent(val phase: MoonPhase, val time: Instant)

    /** New Moon, first quarter, full Moon and last quarter between [start] and [end], in time order. */
    fun moonPhases(start: Instant, end: Instant): List<MoonPhaseEvent> {
        val step = Duration.ofHours(12)
        val out = mutableListOf<MoonPhaseEvent>()
        for (phase in MoonPhase.entries) {
            // Moon minus Sun longitude, relative to the phase, in (−180, 180]; it grows ~12° a day.
            fun offset(t: Instant): Double {
                val d = Coordinates.normalizeDeg(Moon.phase(t).elongationDeg - phase.elongationDeg)
                return if (d > 180.0) d - 360.0 else d
            }
            var t0 = start
            var f0 = offset(t0)
            while (t0.isBefore(end)) {
                val t1 = minOf(t0.plus(step), end)
                val f1 = offset(t1)
                // Only the − → + crossing near zero (the jump at ±180° is the other side of the cycle).
                if (f0 < 0.0 && f1 >= 0.0 && f1 - f0 < 90.0) {
                    out += MoonPhaseEvent(phase, bisect(t0, t1, risingThroughZero = true, ::offset))
                }
                t0 = t1
                f0 = f1
            }
        }
        return out.sortedBy { it.time }
    }
}
