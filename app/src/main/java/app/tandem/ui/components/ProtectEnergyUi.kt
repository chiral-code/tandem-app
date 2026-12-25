package app.tandem.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.data.Settings
import java.time.LocalDate

/** The switch and what comes with it: the same in setup and in Settings. */
@Composable
fun ProtectEnergyContent(settings: Settings, moreNote: String?, onChange: ((Settings) -> Settings) -> Unit) {
    PlainSwitchRow(
        "Protect my energy",
        settings.protectEnergy,
        { on -> onChange { it.withProtect(on, LocalDate.now().toString()) } },
        detail = "Very short, seated sessions with rests planned in. Tandem asks how you feel for three days after, and never pushes you to do more.",
    )
    if (settings.protectEnergy) {
        PanelHeading("How long a session lasts")
        ProtectMinutes(settings.protectMinutes, onChange)
        if (moreNote != null) Note(moreNote)
        Note("You're seated and your pace is slower to start. You can change both when you set up a game.")
    }
    Note("Tandem can't tell when you've done too much, and it isn't medical advice. If you have long COVID or ME/CFS, check with a clinician who knows it first.")
}

/** One minute at a time. The session ends by itself once this is reached. */
@Composable
fun ProtectMinutes(minutes: Int, onChange: ((Settings) -> Settings) -> Unit) {
    fun step(by: Int) = onChange { it.copy(protectMinutes = (it.protectMinutes + by).coerceIn(ProtectEnergy.MINUTES)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedIconButton({ step(-1) }, enabled = minutes > ProtectEnergy.MINUTES.first, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Remove, contentDescription = "One minute shorter")
        }
        Text(
            ProtectEnergy.minuteWords(minutes),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedIconButton({ step(1) }, enabled = minutes < ProtectEnergy.MINUTES.last, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = "One minute longer")
        }
    }
}
