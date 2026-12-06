package io.github.kevinnortier.isstracker.ui.tonight

import io.github.kevinnortier.isstracker.astro.SkyEvent
import io.github.kevinnortier.isstracker.astro.SunTonight
import io.github.kevinnortier.isstracker.astro.TonightObject
import io.github.kevinnortier.isstracker.astro.Visibility
import io.github.kevinnortier.isstracker.ui.Format
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** The Tonight screen's sentences. */
object TonightText {

    /** Planets fainter than this (magnitude) can't be seen with the naked eye. */
    const val NAKED_EYE_MAGNITUDE = 6.0

    /** A planet's line: too close to the Sun, or when it's up (and whether binoculars are needed). */
    fun planet(p: TonightObject, zone: ZoneId = ZoneId.systemDefault()): String = when {
        p.tooCloseToSun -> "Too close to the Sun to see"
        (p.magnitude ?: 0.0) > NAKED_EYE_MAGNITUDE && p.visibility.upAtAll ->
            visibility(p.visibility, zone) + " · needs binoculars"
        else -> visibility(p.visibility, zone)
    }

    /** When it's up tonight, e.g. "Up 21:14–05:02 · highest 45° in the S at 01:10". */
    fun visibility(v: Visibility, zone: ZoneId = ZoneId.systemDefault()): String {
        fun t(e: SkyEvent) = Format.time(e.time, zone)
        val rise = v.rise
        val set = v.set
        val period = when {
            !v.upAtAll -> return "Not up tonight"
            v.upAllPeriod -> "Up all night"
            v.upAtStart && set != null && rise != null && rise.time.isAfter(set.time) ->
                "Up until ${t(set)}, rises again ${t(rise)}"
            v.upAtStart && set != null -> "Up until ${t(set)}"
            rise != null && set != null && set.time.isAfter(rise.time) -> "Up ${t(rise)}–${t(set)}"
            rise != null -> "Rises ${t(rise)}"
            else -> "Up"
        }
        val h = v.highest
        return if (h.elevationDeg > 0.0) {
            "$period · highest ${Format.degrees0(h.elevationDeg)} in the ${Format.compassPoint(h.azimuthDeg)} " +
                "at ${Format.time(h.time, zone)}"
        } else {
            period
        }
    }

    /**
     * When it is fully dark, e.g. "17:45–06:20", "now–06:20" if the night (starting at [nightStart]) is already
     * dark, or "Not fully dark (Sun at most 14° below)".
     */
    fun darkness(sun: SunTonight, nightStart: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val from = sun.darkFrom
        val until = sun.darkUntil
        return if (from != null && until != null) {
            val fromText = if (sun.sunset == null && from == nightStart) "now" else Format.time(from, zone)
            "$fromText–${Format.time(until, zone)}"
        } else {
            "Not fully dark (Sun at most ${sun.lowestBelowHorizonDeg.coerceAtLeast(0.0).roundToInt()}° below)"
        }
    }
}
