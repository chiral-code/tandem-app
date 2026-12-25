package app.tandem.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

/** A plain scrolling page: optional back arrow, title, subtitle, content, fixed buttons at the bottom. */
@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Puts the back arrow on the title's own line, for pages that need the room. */
    backBesideTitle: Boolean = false,
    scroll: ScrollState = rememberScrollState(),
    /** A thin line over the fixed buttons, for pages that scroll under them. */
    bottomLine: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val back: @Composable () -> Unit = {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                }
            }
            val heading: @Composable () -> Unit = {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
            }
            if (backBesideTitle) {
                Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) { back(); heading() }
            } else {
                back()
                heading()
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
            Spacer(Modifier.heightIn(min = 8.dp))
        }
        if (bottom != null) {
            if (bottomLine) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = bottom,
            )
        }
    }
}

/**
 * One line of text that shrinks just enough to fit its width, never breaking a word.
 * It is measured before it is drawn, so the size never changes on screen.
 */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, minScale: Float = 0.35f) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        Text(text, style = fittedStyle(listOf(text), style, constraints.maxWidth, minScale), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** Text that wraps between words, and shrinks only when a single word is too wide for its line. */
@Composable
fun WholeWords(text: String, style: TextStyle, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    BoxWithConstraints(modifier) {
        Text(text, style = fittedStyle(remember(text) { text.split(' ') }, style, constraints.maxWidth), color = color)
    }
}

/** [style], shrunk just enough for the widest of [texts] to fit [maxPx], so they can all share one size. */
@Composable
fun fittedStyle(texts: List<String>, style: TextStyle, maxPx: Int, minScale: Float = 0.35f): TextStyle {
    val measurer = rememberTextMeasurer()
    return remember(measurer, texts, style, maxPx, minScale) {
        // Tried in small steps rather than worked out in one go: the phone's largest text sizes
        // don't grow evenly, and the space between letters has to shrink along with them.
        fun at(scale: Float) = style.copy(
            fontSize = style.fontSize * scale,
            letterSpacing = if (style.letterSpacing.isSp) style.letterSpacing * scale else style.letterSpacing,
        )
        fun fits(s: TextStyle) = maxPx == Constraints.Infinity || texts.all { measurer.measure(it, s, softWrap = false, maxLines = 1).size.width <= maxPx }
        generateSequence(1f) { it - 0.05f }.takeWhile { it > minScale }.map(::at).firstOrNull(::fits) ?: at(minScale)
    }
}

/**
 * True when the font and text size make words so wide that things side by side should go one under
 * the other. It measures real words, so it covers the font, the text size and the phone's own scale.
 */
@Composable
fun wideText(): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(style, density) { with(density) { measurer.measure("Marching in", style, softWrap = false).size.width.toDp() } > WIDE_TEXT }
}

private val WIDE_TEXT = 122.dp

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = color,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/**
 * A single-choice card. Selection shows as a check mark and a thicker border,
 * and is announced in words, never by color alone.
 */
@Composable
fun ChoiceCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    detailStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    leading: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" },
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer else scheme.surface,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) scheme.primary else scheme.outline),
    ) {
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                )
                if (detail != null) {
                    Text(detail, style = detailStyle, color = scheme.onSurfaceVariant)
                }
            }
            SelectMark(selected)
        }
    }
}

@Composable
fun SelectMark(selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(28.dp)
            .border(2.dp, if (selected) scheme.primary else scheme.onSurfaceVariant, CircleShape)
            .background(if (selected) scheme.primary else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
    }
}

/** A pick-any card: a square box with a check, so it reads differently from the round pick-one marks. */
@Composable
fun CheckCard(title: String, checked: Boolean, onToggle: () -> Unit, detail: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { stateDescription = if (checked) "Checked" else "Not checked" },
        shape = MaterialTheme.shapes.large,
        color = if (checked) scheme.primaryContainer else scheme.surface,
        border = BorderStroke(if (checked) 3.dp else 1.dp, if (checked) scheme.primary else scheme.outline),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp).heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            val box = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
            Box(
                Modifier
                    .size(28.dp)
                    .border(2.dp, if (checked) scheme.primary else scheme.onSurfaceVariant, box)
                    .background(if (checked) scheme.primary else androidx.compose.ui.graphics.Color.Transparent, box),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** A labelled on/off row. The switch state is also written out as On or Off. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    detail: String? = null,
    /** False inside something that is already a card. */
    card: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        shape = if (card) MaterialTheme.shapes.large else RectangleShape,
        color = scheme.surface,
        border = if (card) BorderStroke(1.dp, scheme.outline) else null,
    ) {
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        val switch: @Composable () -> Unit = {
            // Seen, not read: the switch itself already says On or Off.
            Text(
                if (checked) "On" else "Off",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Spacer(Modifier.width(8.dp))
            // Off keeps a clear outline and knob; on adds a tick, so it never rests on color alone.
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = if (checked) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else null,
                colors = SwitchDefaults.colors(
                    checkedIconColor = scheme.primary,
                    uncheckedThumbColor = scheme.onSurfaceVariant,
                    uncheckedBorderColor = scheme.onSurfaceVariant,
                    uncheckedTrackColor = scheme.surface,
                ),
            )
        }
        val room = if (card) Modifier.padding(horizontal = 16.dp, vertical = 12.dp) else Modifier.heightIn(min = 52.dp)
        // Wide words get the whole width, with the switch on its own line under them.
        if (wideText()) Column(room, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words(Modifier.fillMaxWidth())
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) { switch() }
        } else Row(room, verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            switch()
        }
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

val PagePadding = PaddingValues(horizontal = 20.dp)
