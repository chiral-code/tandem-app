package app.tandem.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.tandem.core.game.KeyShape
import app.tandem.core.moves.MoveAbility
import app.tandem.core.moves.MoveFit
import app.tandem.core.moves.MoveLevel
import app.tandem.data.FontChoice
import app.tandem.data.Settings
import app.tandem.data.TextSize
import app.tandem.ui.components.CheckCard
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.ColorCheck
import app.tandem.ui.components.CueGlyph
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.ProtectEnergyContent
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard
import app.tandem.ui.theme.Palette
import app.tandem.ui.theme.familyFor

@Composable
fun WelcomeScreen(onSetUp: () -> Unit, onBringBack: () -> Unit = {}) {
    Page(
        title = "Move and remember, at your own pace",
        subtitle = "Short games pair a calm cue with a gentle movement. Rest waits until you are ready.",
        bottom = { PrimaryButton("Set up", onSetUp) },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            app.tandem.ui.components.LogoTile(96.dp)
        }
        Promise(KeyShape.CIRCLE, Palette.Teal, "No flashing, ever", "Cues fade slowly from one to the next")
        Promise(KeyShape.SQUARE, Palette.Periwinkle, "Sound is off to start", "Turn on a soft chime or a spoken word if you want")
        Promise(KeyShape.TRIANGLE, Palette.Lavender, "Your data stays here", "Saved on this phone. No account, nothing sent anywhere")
        SecondaryButton("I have a saved copy", onBringBack)
        Note("Tandem is practice for moving and thinking together. It is not medical advice: set your limits with your own clinician.")
    }
}

@Composable
private fun Promise(shape: KeyShape, color: androidx.compose.ui.graphics.Color, title: String, detail: String) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CueGlyph(shape, color, MaterialTheme.colorScheme.onSurfaceVariant, size = 28.dp)
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** What stays on the phone and what never leaves it. Shown once: at setup, or on first open after an update. */
@Composable
fun PrivacyScreen(onContinue: () -> Unit) {
    Page(
        title = "Your privacy",
        subtitle = "One page on where your information lives.",
        bottom = { PrimaryButton("Got it", onContinue) },
    ) {
        Promise(KeyShape.CIRCLE, Palette.Teal, "It stays on this phone", "Check-ins, sessions, saved games, your own moves and your settings are kept here and nowhere else, unless you save a copy.")
        Promise(KeyShape.SQUARE, Palette.Periwinkle, "It is encrypted", "Everything is kept in an encrypted database that only Tandem on this phone can open.")
        Promise(KeyShape.TRIANGLE, Palette.Lavender, "Nothing is sent anywhere", "No account, no internet access, no ads and no analytics.")
        Promise(KeyShape.CIRCLE, Palette.Sage, "No cloud backup", "Delete the app, or use Delete all my data in Settings, and it is gone for good. To keep it, first save a copy in Settings. It is locked with your password and goes only where you put it.")
        Promise(KeyShape.SQUARE, Palette.Peach, "The microphone only if you choose", "Saying \"done\", answering out loud and voice to text all happen on the phone itself. It never listens unless you turn it on or tap a microphone.")
        Promise(KeyShape.CIRCLE, Palette.Butter, "Bluetooth only if you choose", "A heart-rate strap or arm band can connect straight to this phone. Tandem never uses it to work out where you are.")
        Note("You can read this again any time in Settings, under Privacy.")
    }
}

@Composable
fun FontPickerContent(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    FontChoice.entries.forEach { f ->
        ChoiceCard(
            title = f.title,
            selected = settings.font == f,
            onClick = { onChange { it.copy(font = f) } },
            // The sample sits inside its own card, in its own font.
            detail = "Purple circle, march two times",
            detailStyle = TextStyle(fontFamily = familyFor(f), fontSize = MaterialTheme.typography.bodyLarge.fontSize),
        )
    }
    SectionTitle("Text size")
    if (settings.font == FontChoice.OPEN_DYSLEXIC) Note("OpenDyslexic is a wide font, so Large is its biggest size.")
    // Only sizes that change something are offered.
    TextSize.entries.filter { TextSize.forFont(settings.font, it) == it }.forEach { size ->
        ChoiceCard(title = size.title, selected = TextSize.forFont(settings.font, settings.textSize) == size, onClick = { onChange { it.copy(textSize = size) } })
    }
}

@Composable
fun SetupFontScreen(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    Page(
        title = "Font and text size",
        subtitle = "Step 1 of 5. Pick what reads best. You can change this any time in Settings.",
        onBack = onBack,
        bottom = { PrimaryButton("Continue", onNext) },
    ) {
        FontPickerContent(settings, onChange)
    }
}

/** Some games go by color, so this is asked once up front, with the fix right there. */
@Composable
fun SetupColorsScreen(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    Page(
        title = "Telling colors apart",
        subtitle = "Step 2 of 5. Some games use these colors. You can change this any time in Settings.",
        onBack = onBack,
        bottom = { PrimaryButton("Continue", onNext) },
    ) {
        SoftCard { ColorCheck(settings.colorBlindPalette) { on -> onChange { it.copy(colorBlindPalette = on) } } }
        Note("Most games also put a shape, letter or picture inside the color, so you never have to rely on color alone.")
    }
}

/** Pick any. Ways of moving first, then limits, then "I'll pick moves myself". */
@Composable
fun MoveAbilityContent(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val picked = settings.moveAbilities
    MoveAbility.entries.forEach { a ->
        if (a == MoveAbility.LIMITED_ARMS) SectionTitle("Anything to keep in mind?")
        if (a == MoveAbility.PICK_MYSELF) SectionTitle("Or")
        CheckCard(
            title = a.title,
            checked = a in picked,
            onToggle = { onChange { s -> s.withAbilities(MoveFit.toggle(s.moveAbilities, a)) } },
            detail = a.detail,
        )
    }
    Note("Moves that fit show first, and your keys start with moves that fit. Every move still has a seated way to do it.")
}

@Composable
fun SetupMoveScreen(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    Page(
        title = "How do you move best?",
        subtitle = "Step 3 of 5. Pick any that fit. You can skip this or change it any time in Settings.",
        onBack = onBack,
        bottom = { PrimaryButton(if (settings.moveAbilities.isEmpty()) "Skip for now" else "Continue", onNext) },
    ) {
        MoveAbilityContent(settings, onChange)
    }
}

@Composable
fun SetupLevelScreen(
    settings: Settings,
    moves: List<app.tandem.core.moves.Move>,
    onChange: ((Settings) -> Settings) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    Page(
        title = "Choose a starting level",
        subtitle = "Step 4 of 5. Gentle is the default. Open More options to fine-tune any level. You can change it all any time in Settings.",
        onBack = onBack,
        bottom = { PrimaryButton("Continue", onNext) },
    ) {
        MoveLevelChoices(settings, moves, onChange)
    }
}

/** One question, asked once. The answer isn't kept; only the switch is. */
@Composable
fun SetupEnergyScreen(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onFinish: () -> Unit, onBack: () -> Unit) {
    var yes by rememberSaveable { mutableStateOf(if (settings.protectEnergy) true else null) }
    Page(
        title = "Feeling worse afterwards",
        subtitle = "Step 5 of 5. You can skip this or change it any time in Settings.",
        onBack = onBack,
        // Going through setup again from Settings ends where it began.
        bottom = { PrimaryButton(if (settings.onboarded) "Done" else "Start using Tandem", onFinish) },
    ) {
        Text(
            "Do you sometimes feel much worse a day or more after doing too much?",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Note("It can follow moving, thinking or both. It is common with long COVID and ME/CFS.")
        ChoiceCard(title = "Yes", selected = yes == true, onClick = { yes = true })
        ChoiceCard(title = "No, or not that I know of", selected = yes == false, onClick = {
            yes = false
            onChange { it.withProtect(false, java.time.LocalDate.now().toString()) }
        })
        if (yes == true) SoftCard { ProtectEnergyContent(settings, moreNote = null, onChange) }
    }
}

@Composable
fun SpacerSmall() = androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))

@Composable
fun BackAndContinue(onBack: () -> Unit, onContinue: () -> Unit, continueText: String = "Continue") {
    PrimaryButton(continueText, onContinue)
    SecondaryButton("Back", onBack)
}
