package io.github.kevinnortier.isstracker.astro

import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.Sun
import java.time.Instant

/** Anything in the sky other than a satellite: the Sun, the Moon, a planet, a star or a constellation. */
sealed interface CelestialObject {
    val name: String

    fun position(observer: GeodeticLocation, time: Instant): SkyPosition

    /**
     * Geometric elevation of the object's centre at the moment it rises or sets, given where it is.
     * The usual conventions (as in the almanacs and Skyfield): 34′ of refraction, plus the radius
     * for the Sun and the Moon.
     */
    fun risingElevationDeg(position: SkyPosition): Double = -REFRACTION_AT_HORIZON_DEG

    data object TheSun : CelestialObject {
        override val name = "Sun"
        override fun position(observer: GeodeticLocation, time: Instant) =
            Sky.look(observer, Sun.positionTeme(time), time)
        override fun risingElevationDeg(position: SkyPosition) = -50.0 / 60.0
    }

    data object TheMoon : CelestialObject {
        override val name = "Moon"
        override fun position(observer: GeodeticLocation, time: Instant) = Moon.position(observer, time)
        override fun risingElevationDeg(position: SkyPosition) =
            -REFRACTION_AT_HORIZON_DEG - Moon.RADIUS_KM / position.distanceKm * RAD
    }

    data class OfPlanet(val planet: Planet) : CelestialObject {
        override val name get() = planet.displayName
        override fun position(observer: GeodeticLocation, time: Instant) = planet.position(observer, time)
    }

    data class OfStar(val star: Star) : CelestialObject {
        override val name get() = star.displayName
        override fun position(observer: GeodeticLocation, time: Instant) = star.position(observer, time)
    }

    data class OfConstellation(val constellation: Constellation) : CelestialObject {
        override val name get() = constellation.name
        override fun position(observer: GeodeticLocation, time: Instant) = constellation.position(observer, time)
    }

    companion object {
        const val REFRACTION_AT_HORIZON_DEG = 34.0 / 60.0
    }
}
