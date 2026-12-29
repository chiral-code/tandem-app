package app.tandem.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tandem.core.heart.HeartGate
import app.tandem.core.program.ProgramLimits
import app.tandem.data.HeartSensor
import app.tandem.data.SensorLink
import app.tandem.data.Settings
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.clinic.SetByProgram

/** Settings, "Heart rate": a ceiling to rest down to, and finding a strap or arm band. All optional. */
@Composable
fun HeartPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val sensor by HeartSensor.state.collectAsStateWithLifecycle()
    val supported = HeartSensor.supported(context)
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        refused = got.values.any { !it }
        if (!refused) HeartSensor.look(context)
    }

    Note("With a chest strap or arm band, the rest screen shows your heart rate and tells you when it has settled. Without one, nothing changes.")

    val program = LocalLimits.current.heartCeiling
    PlainSwitchRow(
        "Rest down to a heart rate",
        settings.heartCeiling != null,
        { on -> onChange { it.copy(heartCeiling = if (on) program ?: START else null) } },
        detail = "Choose this number with your clinician. Tandem doesn't suggest one.",
    )
    settings.heartCeiling?.let { own ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(
                { onChange { it.copy(heartCeiling = ((it.heartCeiling ?: own) - STEP).coerceIn(ProgramLimits.HEART)) } },
                enabled = own > ProgramLimits.HEART.first, modifier = Modifier.size(52.dp),
            ) { Icon(Icons.Outlined.Remove, contentDescription = "$STEP beats lower") }
            Text(
                "$own beats a minute",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            OutlinedIconButton(
                { onChange { it.copy(heartCeiling = ((it.heartCeiling ?: own) + STEP).coerceIn(ProgramLimits.HEART)) } },
                enabled = own < minOf(ProgramLimits.HEART.last, program ?: Int.MAX_VALUE), modifier = Modifier.size(52.dp),
            ) { Icon(Icons.Outlined.Add, contentDescription = "$STEP beats higher") }
        }
    }
    program?.let { SetByProgram("Set by your program: $it beats a minute at most.") }

    PanelHeading("Your sensor")
    if (!supported) {
        Note("This needs Android 12 or newer and Bluetooth. Older versions ask for your location before an app may look for sensors, and Tandem never asks for that.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (sensor.link) {
            SensorLink.NONE -> Note("None connected. Works with sensors that send the standard Bluetooth heart-rate signal. Put it on first, since most only wake up on skin.")
            SensorLink.LOOKING -> Note("Looking for sensors nearby.")
            SensorLink.CONNECTING -> Note("Connecting to ${sensor.found.firstOrNull()?.name ?: "your sensor"}.")
            SensorLink.CONNECTED -> Text("Connected to ${sensor.found.firstOrNull()?.name ?: "your sensor"}", style = MaterialTheme.typography.titleMedium)
            SensorLink.LOST -> Note("Lost the signal. It comes back by itself when the sensor is in reach.")
        }
        sensor.problem?.let { Note(it) }
        if (refused) Note("Without the Nearby devices permission, Tandem can't look for a sensor. You can allow it in your phone's settings for Tandem.")
    }
    if (sensor.link == SensorLink.LOOKING || (sensor.link == SensorLink.NONE && sensor.found.isNotEmpty())) {
        sensor.found.forEach { s -> SecondaryButton("Use ${s.name}", { HeartSensor.connect(context, s) }) }
    }
    if (sensor.link == SensorLink.NONE || sensor.link == SensorLink.LOOKING) {
        SecondaryButton(if (sensor.found.isEmpty()) "Find my sensor" else "Look again", {
            if (HeartSensor.allowed(context)) HeartSensor.look(context) else ask.launch(HeartSensor.PERMISSIONS)
        }, enabled = sensor.link != SensorLink.LOOKING)
    } else {
        SecondaryButton("Disconnect", { HeartSensor.disconnect() })
    }
    Note("The connection is straight from the sensor to this phone. The log keeps the highest reading before each rest, and nothing about the sensor.")
}

/** What the folded Settings row says. */
fun heartSummary(s: Settings, limits: ProgramLimits): String =
    HeartGate.ceiling(s.heartCeiling, limits.heartCeiling)?.let { "Rest down to $it beats a minute" } ?: "Off"

private const val START = 110
private const val STEP = 5
