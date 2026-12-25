package app.tandem.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import app.tandem.data.Companion
import app.tandem.data.Settings
import app.tandem.ui.components.CompanionArt
import kotlinx.coroutines.delay
import app.tandem.ui.components.FitText
import app.tandem.ui.components.LineIcons
import app.tandem.ui.components.wideText
import app.tandem.ui.theme.LocalHighlight
import app.tandem.ui.theme.Palette

/**
 * Home: the logo, a greeting and one big Start circle. Nothing else.
 * The check-in and "How long today?" come after Start, on the Before we begin screen.
 * The circle is still: no breathing, no pulse, no glow animation.
 */
@Composable
fun HomeScreen(
    settings: Settings,
    onStart: () -> Unit,
    /** The app has just come to the front, so a chosen character may say hello, once. */
    greet: Boolean = false,
    onGreeted: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val wide = wideText()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(40.dp, Alignment.CenterVertically),
        ) {
            // With very large words the greeting would push Start off the screen, so Start comes first.
            val startFirst = wide && this@BoxWithConstraints.maxHeight < 720.dp
            if (startFirst) {
                HomeFace(settings, greet, onGreeted)
                StartCircle(sub = settings.game.title, onClick = onStart)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!startFirst) HomeFace(settings, greet, onGreeted)
                Text(
                    "MOVE & REMEMBER",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
                    color = LocalHighlight.current.smallText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                )
                Text(
                    homeGreeting(settings.name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "Take a calm breath. Ready when you are.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (!startFirst) StartCircle(sub = settings.game.title, onClick = onStart)
        }
    }
}

/**
 * The logo, or the character someone chose. The character waves once when the app opens: one slow
 * blend to a waving picture and one back, then it is still. With the phone's animations off it
 * never moves at all.
 */
@Composable
private fun HomeFace(settings: Settings, greet: Boolean, onGreeted: () -> Unit) {
    val who = settings.homeCompanion
    if (who == Companion.NONE) {
        app.tandem.ui.components.LogoTile()
        return
    }
    val context = LocalContext.current
    var waving by remember { mutableStateOf(false) }
    LaunchedEffect(greet) {
        if (!greet) return@LaunchedEffect
        val still = android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!still) {
            delay(500)
            waving = true
            delay(2_400)
            waving = false
        }
        onGreeted()
    }
    CompanionArt(who, Modifier.size(132.dp), waving)
}

/** One big, still, round Start button: charcoal, with its ring, play shape and word in the highlight color. */
@Composable
internal fun StartCircle(sub: String, onClick: () -> Unit) {
    val highlight = LocalHighlight.current.color
    Box(
        Modifier
            .size(244.dp)
            .background(highlight.copy(alpha = 0.2f), CircleShape)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Palette.Charcoal)
                .border(2.dp, highlight.copy(alpha = 0.7f), CircleShape)
                // Read as one button: "Start", then the game name.
                .clickable(role = Role.Button, onClickLabel = "Start", onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = highlight, modifier = Modifier.size(44.dp))
                FitText("Start", style = MaterialTheme.typography.headlineMedium.copy(color = highlight))
                FitText(
                    sub,
                    style = MaterialTheme.typography.bodySmall.copy(color = Palette.Moon.copy(alpha = 0.85f)),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private fun partOfDay(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

/** The Home heading: "Good morning", with the person's name if they gave one. */
fun homeGreeting(name: String, hour: Int = java.time.LocalTime.now().hour): String {
    val who = name.trim().takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""
    return partOfDay(hour) + who
}

/** What a companion says when the app opens, if spoken lines are on. Warm, short, never about missed days. */
fun greetingLine(name: String, hour: Int = java.time.LocalTime.now().hour): String = homeGreeting(name, hour) + "! Good to see you."
