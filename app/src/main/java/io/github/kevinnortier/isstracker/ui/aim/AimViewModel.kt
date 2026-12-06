package io.github.kevinnortier.isstracker.ui.aim

import android.hardware.GeomagneticField
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kevinnortier.isstracker.AppContainer
import io.github.kevinnortier.isstracker.IssTrackerApp
import io.github.kevinnortier.isstracker.Satellite
import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.astro.CelestialObject
import io.github.kevinnortier.isstracker.astro.Moon
import io.github.kevinnortier.isstracker.astro.RiseSet
import io.github.kevinnortier.isstracker.astro.SkyEvent
import io.github.kevinnortier.isstracker.astro.SkyPosition
import io.github.kevinnortier.isstracker.astro.Star
import io.github.kevinnortier.isstracker.data.settings.resolveObserver
import io.github.kevinnortier.isstracker.orbit.GeodeticLocation
import io.github.kevinnortier.isstracker.orbit.LookAngles
import io.github.kevinnortier.isstracker.orbit.Pass
import io.github.kevinnortier.isstracker.orbit.PassPredictor
import io.github.kevinnortier.isstracker.orbit.Sun
import io.github.kevinnortier.isstracker.orbit.Tle
import io.github.kevinnortier.isstracker.sensors.AimSolution
import io.github.kevinnortier.isstracker.sensors.AzEl
import io.github.kevinnortier.isstracker.sensors.CompassAccuracy
import io.github.kevinnortier.isstracker.sensors.HeadingSource
import io.github.kevinnortier.isstracker.sensors.OrientationReading
import io.github.kevinnortier.isstracker.sensors.Pointing
import io.github.kevinnortier.isstracker.sensors.PointingAxis
import io.github.kevinnortier.isstracker.ui.secondTicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/** What the aiming screen points at. */
sealed interface AimTarget {
    val direction: AzEl

    /** The satellite is above the horizon: aim at it. */
    data class Live(override val direction: AzEl, val look: LookAngles, val pass: Pass?) : AimTarget

    /** Below the horizon: aim at where the next pass rises, so the antenna is ready. */
    data class NextRise(override val direction: AzEl, val pass: Pass) : AimTarget

    /** The Moon, a planet, a star or a constellation above the horizon (as seen, with refraction). */
    data class SkyAbove(override val direction: AzEl, val distanceKm: Double, val set: SkyEvent?) : AimTarget

    /** The Moon, a planet, a star or a constellation below the horizon: aim at where it rises. */
    data class SkyRise(override val direction: AzEl, val rise: SkyEvent) : AimTarget
}

/**
 * Picks the target: the satellite itself while it is above the horizon, otherwise the rise point
 * of the next pass. Null if it is below the horizon and no pass is known.
 */
fun chooseTarget(look: LookAngles, passes: List<Pass>, now: Instant): AimTarget? {
    val inProgress = passes.firstOrNull { it.isInProgress(now) }
    if (look.elevationDeg > 0.0 || inProgress != null) {
        return AimTarget.Live(AzEl(look.azimuthDeg, look.elevationDeg), look, inProgress)
    }
    val next = passes.firstOrNull { it.rise.time.isAfter(now) } ?: return null
    return AimTarget.NextRise(AzEl(next.rise.azimuthDeg, next.rise.elevationDeg), next)
}

/**
 * Like [chooseTarget] for an object outside the solar system's satellites: itself while it's up (its centre
 * above its rising elevation, as rise and set times count it), otherwise its next rise point on the horizon.
 * [events] are its rise/set events from before [now] onwards. Null if it's down and doesn't rise in them.
 */
fun chooseSkyTarget(obj: CelestialObject, position: SkyPosition, events: List<SkyEvent>, now: Instant): AimTarget? {
    if (position.elevationDeg >= obj.risingElevationDeg(position)) {
        return AimTarget.SkyAbove(
            AzEl(position.azimuthDeg, position.apparentElevationDeg),
            position.distanceKm,
            events.firstOrNull { it.type == SkyEvent.Type.SET && it.time.isAfter(now) },
        )
    }
    val rise = events.firstOrNull { it.type == SkyEvent.Type.RISE && it.time.isAfter(now) } ?: return null
    return AimTarget.SkyRise(AzEl(rise.azimuthDeg, 0.0), rise)
}

/** How the gyro heading was aligned to north. */
enum class AlignMethod { COMPASS_AUTO, COMPASS, SUN, TARGET }

/** Gyro-mode heading alignment: true azimuth = gyro azimuth + [offsetDeg]. */
data class HeadingAlignment(
    val offsetDeg: Double,
    val method: AlignMethod,
    val time: Instant,
    /** What was pointed at, for [AlignMethod.TARGET]. */
    val targetName: String? = null,
)

/** What is being aimed at, for display. */
data class TargetInfo(
    val target: SkyTarget,
    val name: String,
    /** What kind of object, e.g. "Planet" or "Star in Orion". */
    val kind: String,
    /** Easy to see, so it can be used to align the gyro heading. */
    val alignable: Boolean = false,
    /** Brightness (lower is brighter), if known. */
    val magnitude: Double? = null,
    /** The Moon's lit fraction, 0–1. */
    val moonLitFraction: Double? = null,
    /** A constellation's brightest stars, brightest first. */
    val stars: List<Star> = emptyList(),
    /** A star or constellation that is never above the horizon from here. */
    val neverRises: Boolean = false,
)

data class AimUiState(
    val info: TargetInfo,
    /** Tracked satellites, for the target picker. */
    val tracked: List<Satellite> = emptyList(),
    val sensorAvailable: Boolean = true,
    val axis: PointingAxis = PointingAxis.BACK,
    val headingSource: HeadingSource = HeadingSource.COMPASS,
    /** True when gyro mode was chosen but this phone has no gyro-only rotation sensor. */
    val gyroUnavailable: Boolean = false,
    /** Gyro mode only: how and when the heading was aligned (null while waiting for the first alignment). */
    val alignment: HeadingAlignment? = null,
    /** Result of the last "align" tap that couldn't be done, e.g. pointing straight up. */
    val alignMessage: String? = null,
    /** Where the sun is, and whether it's a good alignment target right now. */
    val sun: AzEl? = null,
    val canAlignToSun: Boolean = false,
    val canAlignToTarget: Boolean = false,
    /** Why aiming isn't possible (no location / orbit data), if so. */
    val problem: String? = null,
    val target: AimTarget? = null,
    /** Null until the first sensor reading arrives (and, in gyro mode, the heading is aligned). */
    val aim: AimSolution? = null,
    val needsCalibration: Boolean = false,
    val compassAccuracy: CompassAccuracy = CompassAccuracy.UNKNOWN,
    val magneticFieldMicroTesla: Double? = null,
    val magneticInterference: Boolean = false,
    val declinationDeg: Double = 0.0,
    val now: Instant = Instant.EPOCH,
) {
    val onTarget: Boolean get() = aim != null && target != null && aim.separationDeg <= ON_TARGET_DEG
    val targetName: String get() = info.name

    companion object {
        /** Within this many degrees counts as "on target". */
        const val ON_TARGET_DEG = 5.0

        /** Aligning to the sun or a target needs it clearly above the horizon but not overhead. */
        val ALIGN_ELEVATION_RANGE = 2.0..75.0
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AimViewModel(
    private val container: AppContainer,
    initialTarget: SkyTarget,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {

    private data class Geometry(
        val target: SkyTarget,
        val predictor: PassPredictor? = null,
        val passes: List<Pass> = emptyList(),
        /** For the Moon, planets, stars and constellations. */
        val sky: CelestialObject? = null,
        val skyEvents: List<SkyEvent> = emptyList(),
        val skyInfo: TargetInfo? = null,
        val location: GeodeticLocation? = null,
        val declinationDeg: Double = 0.0,
        val problem: String? = null,
    )

    private val settings = container.settingsRepository.settings
    private val sensor = container.orientationSensor

    /** What is being aimed at; can be switched on the screen. */
    private val selected = MutableStateFlow(initialTarget)
    private val tracked = container.settingsRepository.trackedSatellites

    /** The target with its orbit data (null for anything but satellites), always as a matching pair. */
    private val targetWithTle: Flow<Pair<SkyTarget, Tle?>> = selected.flatMapLatest { target ->
        if (target is SkyTarget.OfSatellite) {
            container.tleRepository.latest(target.noradId).map { target to it?.tle }
        } else {
            flowOf(target to null)
        }
    }.distinctUntilChanged()

    private val inputs = combine(
        targetWithTle,
        settings.map { it.resolveObserver()?.location to it.minElevationDeg }.distinctUntilChanged(),
    ) { target, observer -> target to observer }

    /** Predictor or rise/set times for the next days, and the magnetic declination; recalculated when inputs change. */
    private val geometry: Flow<Geometry> = inputs.mapLatest { (targetAndTle, observer) ->
        val (target, tle) = targetAndTle
        val (location, minElevation) = observer
        val now = clock.instant()
        if (location == null) return@mapLatest Geometry(target, problem = "Choose a location first (Settings).")
        val declination = declination(location, now)
        val sky = target.celestial()
        when {
            target is SkyTarget.OfSatellite && tle == null ->
                Geometry(target, location = location, problem = "Waiting for orbit data…")
            target is SkyTarget.OfSatellite -> try {
                val predictor = PassPredictor(tle!!, location, minElevation)
                val passes = predictor.passes(now, now.plus(LOOKAHEAD))
                Geometry(target, predictor, passes, location = location, declinationDeg = declination)
            } catch (e: RuntimeException) {
                Geometry(target, location = location, problem = "Could not calculate the position: ${e.message}")
            }
            sky == null -> Geometry(target, location = location, problem = "Unknown target.")
            else -> {
                val events = RiseSet.events(sky, location, now.minus(Duration.ofMinutes(10)), now.plus(LOOKAHEAD))
                Geometry(
                    target,
                    sky = sky,
                    skyEvents = events,
                    skyInfo = skyInfo(target, sky, location, events, now),
                    location = location,
                    declinationDeg = declination,
                )
            }
        }
    }.flowOn(Dispatchers.Default)

    /** Gyro alignment for the current sensor session. The gyro's "north" resets whenever the sensor restarts. */
    private val alignment = MutableStateFlow<HeadingAlignment?>(null)
    private val alignMessage = MutableStateFlow<String?>(null)

    private val headingSource = settings.map { it.headingSource }.distinctUntilChanged()

    private val readings: Flow<OrientationReading?> = headingSource.flatMapLatest { source ->
        sensor.readings(source)
            .map<OrientationReading, OrientationReading?> { it }
            .onStart {
                alignment.value = null // a new sensor session: the old alignment no longer applies
                alignMessage.value = null
                emit(null)
            }
    }

    // The latest values, for the align actions and the picker.
    private var lastReading: OrientationReading? = null
    private var lastState: AimUiState? = null
    private var lastLocation: GeodeticLocation? = null

    private data class Setup(val axis: PointingAxis, val source: HeadingSource, val tracked: List<Satellite>)

    private val setup: Flow<Setup> = combine(
        settings.map { it.pointingAxis }.distinctUntilChanged(),
        headingSource,
        tracked,
        ::Setup,
    )

    val uiState: StateFlow<AimUiState> = combine(
        setup,
        geometry,
        readings,
        combine(alignment, alignMessage, ::Pair),
        secondTicker(clock), // keeps the target moving even without sensor readings
    ) { (axis, source, trackedList), geo, reading, (align, message), _ ->
        val now = clock.instant()
        lastReading = reading
        lastLocation = geo.location
        val target = when {
            geo.predictor != null -> runCatching {
                chooseTarget(geo.predictor.lookAngles(now), geo.passes, now)
            }.getOrNull()
            geo.sky != null && geo.location != null ->
                chooseSkyTarget(geo.sky, geo.sky.position(geo.location, now), geo.skyEvents, now)
            else -> null
        }
        val info = geo.skyInfo ?: satelliteInfo(geo.target, trackedList)

        // Gyro mode starts aligned from the compass as soon as both readings are there.
        var currentAlignment = align
        if (reading?.source == HeadingSource.GYRO && currentAlignment == null && reading.compassMatrix != null) {
            currentAlignment = HeadingAlignment(
                Pointing.gyroOffsetFromCompass(reading.compassMatrix, reading.rotationMatrix, geo.declinationDeg),
                AlignMethod.COMPASS_AUTO,
                now,
            )
            alignment.value = currentAlignment
        }

        val aim = when {
            reading == null || target == null -> null
            reading.source == HeadingSource.COMPASS ->
                Pointing.solve(reading.rotationMatrix, axis, target.direction, geo.declinationDeg)
            currentAlignment != null -> Pointing.solve(
                Pointing.rotateAboutVertical(reading.rotationMatrix, currentAlignment.offsetDeg),
                axis,
                target.direction,
                declinationDeg = 0.0, // the aligned gyro frame already uses true north
            )
            else -> null
        }

        val sun = geo.location?.let { location ->
            val (az, el) = Sun.lookAngles(location, now)
            AzEl(az, el)
        }
        val targetUp = target is AimTarget.Live || target is AimTarget.SkyAbove
        AimUiState(
            info = info,
            tracked = trackedList,
            sensorAvailable = sensor.isAvailable,
            axis = axis,
            headingSource = source,
            gyroUnavailable = source == HeadingSource.GYRO && !sensor.isGyroAvailable,
            alignment = if (reading?.source == HeadingSource.GYRO) currentAlignment else null,
            alignMessage = message,
            sun = sun,
            canAlignToSun = sun != null && sun.elevationDeg in AimUiState.ALIGN_ELEVATION_RANGE,
            canAlignToTarget = info.alignable && targetUp &&
                target!!.direction.elevationDeg in AimUiState.ALIGN_ELEVATION_RANGE,
            problem = geo.problem,
            target = target,
            aim = aim,
            needsCalibration = reading?.needsCalibration ?: false,
            compassAccuracy = reading?.compassAccuracy ?: CompassAccuracy.UNKNOWN,
            magneticFieldMicroTesla = reading?.magneticFieldMicroTesla,
            magneticInterference = reading?.magneticInterference ?: false,
            declinationDeg = geo.declinationDeg,
            now = now,
        ).also { lastState = it }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(2_000), // stops the sensors shortly after leaving the screen
        AimUiState(info = TargetInfo(initialTarget, "", "")),
    )

    /** Everything that can be picked, with where it is now; null until [loadPicker] has run. */
    private val pickerState = MutableStateFlow<List<PickerSection>?>(null)
    val picker: StateFlow<List<PickerSection>?> = pickerState

    init {
        // Make sure the cached orbit data is loaded (and downloaded if missing) for a selected satellite.
        viewModelScope.launch {
            selected.collect { target ->
                if (target is SkyTarget.OfSatellite) runCatching { container.tleRepository.getTle(target.noradId) }
            }
        }
    }

    /** Aims at something else. The gyro alignment stays valid (it's about the phone, not the target). */
    fun selectTarget(target: SkyTarget) {
        selected.value = target
    }

    /** Builds the picker's lists with current positions (call when the picker opens). */
    fun loadPicker() {
        viewModelScope.launch {
            val satellites = tracked.first()
            pickerState.value = withContext(Dispatchers.Default) {
                TargetPicker.sections(satellites, lastLocation, clock.instant())
            }
        }
    }

    fun setAxis(axis: PointingAxis) {
        viewModelScope.launch { container.settingsRepository.setPointingAxis(axis) }
    }

    fun setHeadingSource(source: HeadingSource) {
        viewModelScope.launch { container.settingsRepository.setHeadingSource(source) }
    }

    /** Gyro mode: take north from the compass again (e.g. away from magnets). */
    fun alignFromCompass() {
        val reading = lastReading ?: return
        val compass = reading.compassMatrix ?: return
        val declination = lastState?.declinationDeg ?: 0.0
        setAlignment(Pointing.gyroOffsetFromCompass(compass, reading.rotationMatrix, declination), AlignMethod.COMPASS)
    }

    /** Gyro mode: the user points the phone at the sun; its known azimuth sets north. */
    fun alignToSun() {
        val sun = lastState?.sun ?: return
        alignToDirection(sun, AlignMethod.SUN)
    }

    /** Gyro mode: the user points the phone at the (easily seen) target; its known azimuth sets north. */
    fun alignToTarget() {
        val state = lastState ?: return
        if (!state.canAlignToTarget) return
        val target = state.target ?: return
        alignToDirection(target.direction, AlignMethod.TARGET, state.targetName)
    }

    private fun alignToDirection(direction: AzEl, method: AlignMethod, targetName: String? = null) {
        val reading = lastReading ?: return
        val axis = lastState?.axis ?: PointingAxis.BACK
        val offset = Pointing.gyroOffsetFromTarget(reading.rotationMatrix, axis, direction.azimuthDeg)
        if (offset == null) {
            alignMessage.value = "Can't align while pointing almost straight up or down."
        } else {
            setAlignment(offset, method, targetName)
        }
    }

    private fun setAlignment(offset: Double, method: AlignMethod, targetName: String? = null) {
        alignment.value = HeadingAlignment(offset, method, clock.instant(), targetName)
        alignMessage.value = null
    }

    private fun declination(location: GeodeticLocation, now: Instant): Double = GeomagneticField(
        location.latitudeDeg.toFloat(),
        location.longitudeDeg.toFloat(),
        location.altitudeMeters.toFloat(),
        now.toEpochMilli(),
    ).declination.toDouble()

    companion object {
        /** How far ahead passes and rise times are looked for. */
        private val LOOKAHEAD: Duration = Duration.ofDays(2)

        /** Planets and stars at least this bright (magnitude) are easy to point at for aligning the gyro. */
        private const val ALIGNABLE_MAGNITUDE = 1.5

        private fun satelliteInfo(target: SkyTarget, tracked: List<Satellite>): TargetInfo {
            val id = (target as? SkyTarget.OfSatellite)?.noradId ?: 0
            val satellite = tracked.firstOrNull { it.noradId == id } ?: Satellite(id, "#$id")
            return TargetInfo(target, satellite.displayName, "Satellite", alignable = satellite.bright)
        }

        private fun skyInfo(
            target: SkyTarget,
            sky: CelestialObject,
            location: GeodeticLocation,
            events: List<SkyEvent>,
            now: Instant,
        ): TargetInfo {
            val position = sky.position(location, now)
            val down = position.elevationDeg < sky.risingElevationDeg(position)
            // Stars keep their place on the sky: no rising in two days means never.
            val neverRises = down && events.none { it.type == SkyEvent.Type.RISE }
            return when (sky) {
                CelestialObject.TheSun -> TargetInfo(target, sky.name, "Star")
                CelestialObject.TheMoon -> {
                    val lit = Moon.phase(now).illuminatedFraction
                    TargetInfo(target, sky.name, "${(lit * 100).roundToInt()}% lit", alignable = true, moonLitFraction = lit)
                }
                is CelestialObject.OfPlanet -> {
                    val magnitude = sky.planet.state(now).magnitude
                    TargetInfo(target, sky.name, "Planet", magnitude <= ALIGNABLE_MAGNITUDE, magnitude)
                }
                is CelestialObject.OfStar -> TargetInfo(
                    target,
                    sky.name,
                    "Star in " + TargetPicker.constellationName(sky.star.constellation),
                    alignable = sky.star.magnitude <= ALIGNABLE_MAGNITUDE,
                    magnitude = sky.star.magnitude,
                    neverRises = neverRises,
                )
                is CelestialObject.OfConstellation -> TargetInfo(
                    target,
                    sky.name,
                    "Constellation",
                    stars = sky.constellation.stars.take(6),
                    neverRises = neverRises,
                )
            }
        }

        fun factory(target: SkyTarget): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as IssTrackerApp
                AimViewModel(app.container, target)
            }
        }
    }
}
