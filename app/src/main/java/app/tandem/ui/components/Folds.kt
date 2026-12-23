package app.tandem.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandem.ui.theme.LocalHighlight

private val PillShape = RoundedCornerShape(24.dp)
private val RowShape = RoundedCornerShape(18.dp)

/** Pills side by side, wrapping onto as many lines as the text size needs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Pills(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** One choice of several. Picked shows as a tick, bold text and a tint, and is read out. */
@Composable
fun Pill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    /** What screen readers say, when the words on the pill need more around them. */
    spoken: String? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = PillShape,
        color = if (selected) scheme.primaryContainer else scheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) LocalHighlight.current.color else scheme.onSurfaceVariant),
        modifier = Modifier
            .clip(PillShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics {
                stateDescription = if (selected) "Selected" else "Not selected"
                spoken?.let { contentDescription = it }
            },
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
            leading?.invoke(this)
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
            )
        }
    }
}

/** A small heading inside an open row, in the highlight color. */
@Composable
fun PanelHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = LocalHighlight.current.smallText,
        modifier = Modifier.semantics { heading() },
    )
}

/**
 * Which row of a page is open: one at a time, or none. When a row above the tapped one folds away,
 * the page scrolls by the same amount in the same frame, so the tapped row stays where it is.
 * [keys] are the rows from top to bottom.
 */
class FoldGroup(private val keys: List<String>, private val scroll: ScrollState, private val openKey: MutableState<String?>) {
    private val heights = mutableMapOf<String, Int>()
    private val folded = mutableMapOf<String, Int>()

    fun isOpen(key: String): Boolean = openKey.value == key

    fun toggle(key: String) {
        val closing = openKey.value
        if (closing != null && keys.indexOf(closing) < keys.indexOf(key)) {
            val shrink = (heights[closing] ?: 0) - (folded[closing] ?: 0)
            if (shrink > 0) scroll.dispatchRawDelta(-shrink.toFloat())
        }
        openKey.value = if (closing == key) null else key
    }

    /** Goes on each row, to know how tall it is open and folded. */
    fun track(key: String): Modifier = Modifier.onSizeChanged {
        heights[key] = it.height
        if (!isOpen(key)) folded[key] = it.height
    }
}

@Composable
fun rememberFoldGroup(keys: List<String>, scroll: ScrollState): FoldGroup {
    val open = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(keys, scroll) { FoldGroup(keys, scroll, open) }
}

/**
 * A row that folds. Folded, it shows its title and what is picked now. Open, it shows [content].
 * The content fades in where it is: nothing slides or bounces, and with the phone's animations
 * off it is simply there.
 */
@Composable
fun FoldRow(
    title: String,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** Small pictures beside the summary, seen but not read. */
    picture: (@Composable RowScope.() -> Unit)? = null,
    /** What the row is about, shown folded and open. [summary] then says what is picked, or is left empty. */
    about: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RowShape,
        color = scheme.surface,
        contentColor = scheme.onSurface,
        border = BorderStroke(if (open) 1.5.dp else 1.dp, if (open) scheme.onSurfaceVariant else scheme.outline),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (open) "close" else "open", onClick = onToggle)
                    .semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = if (open) "Expanded" else "Collapsed"
                    }
                    .heightIn(min = 62.dp)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    about?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                    if (!open && summary.isNotEmpty()) {
                        if (about == null) Text(summary, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        else Row(
                            Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // A tick as well as bold, so picked never relies on how it looks alone.
                            Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
                            Text(summary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (!open) picture?.let { Row(horizontalArrangement = Arrangement.spacedBy(5.dp), content = it) }
                Icon(
                    if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (open) {
                val fade = remember { Animatable(0f) }
                LaunchedEffect(Unit) { fade.animateTo(1f, tween(250)) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = fade.value }
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}
