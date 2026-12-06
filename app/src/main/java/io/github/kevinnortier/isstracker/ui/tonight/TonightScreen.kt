package io.github.kevinnortier.isstracker.ui.tonight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kevinnortier.isstracker.SkyTarget
import io.github.kevinnortier.isstracker.astro.MoonTonight
import io.github.kevinnortier.isstracker.astro.SkyEvent
import io.github.kevinnortier.isstracker.astro.SunTonight
import io.github.kevinnortier.isstracker.astro.TonightObject
import io.github.kevinnortier.isstracker.astro.TonightReport
import io.github.kevinnortier.isstracker.astro.Visibility
import io.github.kevinnortier.isstracker.ui.DetailRow
import io.github.kevinnortier.isstracker.ui.Format
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonightRoute(
    onBack: () -> Unit,
    onOpenAim: (SkyTarget) -> Unit,
    viewModel: TonightViewModel = viewModel(factory = TonightViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Which rows are open, by target code; survives rotation.
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    val toggle: (SkyTarget) -> Unit = { t -> expanded = if (t.code in expanded) expanded - t.code else expanded + t.code }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Tonight") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val report = state.report
        when {
            state.loading -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            report == null -> Text(state.problem ?: "", modifier = Modifier.padding(padding).padding(16.dp))
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "sun") { SunCard(report) }
                item(key = "moon") { MoonCard(report.moon, state.southernHemisphere) { onOpenAim(SkyTarget.TheMoon) } }
                item(key = "planets") {
                    ObjectsCard("Planets", report.planets, expanded, toggle, onOpenAim) { TonightText.planet(it) }
                }
                if (report.constellations.isNotEmpty()) {
                    item(key = "constellations") {
                        ObjectsCard(
                            "Constellations high tonight",
                            report.constellations,
                            expanded,
                            toggle,
                            onOpenAim,
                            footnote = "High in the sky around ${Format.time(report.middle)}.",
                        ) { TonightText.visibility(it.visibility) }
                    }
                }
                if (report.stars.isNotEmpty()) {
                    item(key = "stars") {
                        ObjectsCard("Bright stars", report.stars, expanded, toggle, onOpenAim) {
                            TonightText.visibility(it.visibility)
                        }
                    }
                }
                item(key = "hint") {
                    Text(
                        "Tap anything for its times and Find in sky. In Find in sky, \"Change\" searches all " +
                            "satellites, planets, stars and constellations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SunCard(report: TonightReport) {
    val sun = report.sun
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Sun", style = MaterialTheme.typography.titleMedium)
            when (sun.kind) {
                SunTonight.Kind.MIDNIGHT_SUN -> Text("Midnight sun: the Sun doesn't set today.")
                SunTonight.Kind.POLAR_NIGHT -> Text("Polar night: the Sun doesn't rise in the next 24 hours.")
                SunTonight.Kind.NIGHT -> Unit
            }
            if (sun.kind != SunTonight.Kind.MIDNIGHT_SUN) {
                sun.sunset?.let { DetailRow("Sunset", Format.time(it)) }
                DetailRow("Dark", TonightText.darkness(sun, report.start))
                sun.sunrise?.let { DetailRow("Sunrise", Format.time(it)) }
            }
        }
    }
}

@Composable
private fun MoonCard(moon: MoonTonight, southern: Boolean, onFind: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MoonPhaseIcon(moon.phase.illuminatedFraction, moon.phase.waxing, southern, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text("Moon", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${moon.phaseName} · ${Format.percent(moon.phase.illuminatedFraction)} lit",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Text(TonightText.visibility(moon.visibility), style = MaterialTheme.typography.bodyMedium)
            Column {
                EventRows(moon.visibility)
                moon.nextFull?.let { DetailRow("Next full Moon", Format.shortDayTime(it)) }
                moon.nextNew?.let { DetailRow("Next new Moon", Format.shortDayTime(it)) }
            }
            if (moon.visibility.upAtAll) FilledTonalButton(onClick = onFind) { Text("Find in sky") }
        }
    }
}

/** A card with a list of objects; tapping one shows its times and a Find in sky button. */
@Composable
private fun ObjectsCard(
    title: String,
    objects: List<TonightObject>,
    expanded: Set<String>,
    onToggle: (SkyTarget) -> Unit,
    onOpenAim: (SkyTarget) -> Unit,
    footnote: String? = null,
    status: (TonightObject) -> String,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            footnote?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            }
            objects.forEachIndexed { i, obj ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ObjectRow(obj, obj.target.code in expanded, status(obj), { onToggle(obj.target) }, { onOpenAim(obj.target) })
            }
        }
    }
}

@Composable
private fun ObjectRow(obj: TonightObject, open: Boolean, status: String, onToggle: () -> Unit, onFind: () -> Unit) {
    val dim = !obj.visibility.upAtAll || obj.tooCloseToSun
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                obj.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            obj.magnitude?.let {
                Text("mag ${Format.magnitude(it)}", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (obj.description != "Planet") {
            Text(obj.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            status,
            style = MaterialTheme.typography.bodyMedium,
            color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (open) {
            Column(Modifier.padding(top = 8.dp)) {
                EventRows(obj.visibility)
                if (obj.visibility.upAtAll) {
                    FilledTonalButton(onClick = onFind, modifier = Modifier.padding(top = 8.dp)) { Text("Find in sky") }
                }
            }
        }
    }
}

/** Rise, highest point and set tonight, each with its direction. */
@Composable
private fun EventRows(v: Visibility) {
    fun where(e: SkyEvent) = "${Format.time(e.time)} in the ${Format.compassPoint(e.azimuthDeg)}"
    v.rise?.let { DetailRow("Rises", where(it)) }
    if (v.upAtAll && v.highest.elevationDeg > 0.0) {
        DetailRow("Highest", "${Format.degrees0(v.highest.elevationDeg)} at ${where(v.highest)}")
    }
    v.set?.let { DetailRow("Sets", where(it)) }
}

/**
 * The Moon's phase as seen: lit part bright, the rest faint. Waxing is lit on the right from the northern
 * hemisphere; it's the other way round from the southern one.
 */
@Composable
fun MoonPhaseIcon(illuminated: Double, waxing: Boolean, southern: Boolean, size: Dp) {
    val lit = MaterialTheme.colorScheme.onSurface
    val dark = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    val outline = MaterialTheme.colorScheme.outline
    Canvas(
        Modifier
            .size(size)
            .semantics { contentDescription = "Moon ${(illuminated * 100).toInt()}% lit" },
    ) {
        val r = this.size.minDimension / 2f
        val c = center
        drawCircle(dark, r, c)
        // Lit area: the right half-disc, bounded on the other side by the terminator, a half-ellipse whose
        // middle is at x = r(1 − 2k): right of centre for a crescent, left of it for a gibbous Moon.
        val k = illuminated.coerceIn(0.0, 1.0).toFloat()
        val w = abs(1f - 2f * k) * r
        val path = Path().apply {
            moveTo(c.x, c.y - r)
            arcTo(Rect(c, r), -90f, 180f, false)
            arcTo(Rect(Offset(c.x - w, c.y - r), Size(2 * w, 2 * r)), 90f, if (k < 0.5f) -180f else 180f, false)
            close()
        }
        val mirror = waxing == southern // waning from the north, or waxing from the south: lit on the left
        scale(if (mirror) -1f else 1f, 1f, c) { drawPath(path, lit) }
        drawCircle(outline, r, c, style = Stroke(width = 1.dp.toPx()))
    }
}
