package app.tandem.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.tandem.data.Accent
import app.tandem.data.Settings
import app.tandem.data.ThemeChoice

/**
 * The icon on the phone's home screen, in the same color as the logo inside the app. An app can't
 * recolor its icon, so the manifest holds one launcher entry per color and only one is switched on.
 */
object AppIcon {
    private const val PREFIX = "app.tandem.Icon"

    /** Every launcher entry in the manifest: gold, then one for each accent. */
    val all: List<String> = listOf(PREFIX + "Gold") + Accent.entries.map(::entryFor)

    fun entryFor(accent: Accent): String = PREFIX + accent.title

    /** Gold, unless the Custom theme is on. */
    fun nameFor(settings: Settings): String =
        if (settings.theme == ThemeChoice.CUSTOM) entryFor(settings.customAccent) else all.first()

    /** Switches to the icon for [settings]. Does nothing when it is already the one in use. */
    fun apply(context: Context, settings: Settings) {
        val pm = context.packageManager
        val wanted = nameFor(settings)
        fun component(name: String) = ComponentName(context.packageName, name)
        fun isOn(name: String) = when (pm.getComponentEnabledSetting(component(name))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            // Never switched: as the manifest says, which is gold on and the rest off.
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> name == all.first()
            else -> false
        }
        // The new one goes on before the old one goes off, so there is never a moment without an icon.
        val changes = (listOf(wanted) + (all - wanted)).filter { isOn(it) != (it == wanted) }
        if (changes.isEmpty()) return
        fun state(name: String) =
            if (name == wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.setComponentEnabledSettings(
                changes.map { PackageManager.ComponentEnabledSetting(component(it), state(it), PackageManager.DONT_KILL_APP) },
            )
        } else {
            changes.forEach { pm.setComponentEnabledSetting(component(it), state(it), PackageManager.DONT_KILL_APP) }
        }
    }
}

/**
 * Brings the icon up to date when the person leaves the app, not while they are choosing a color:
 * some phones close an app when its icon changes. [busy] holds it back during a session, so
 * stepping out for a moment can never end one.
 */
@Composable
fun AppIconFollowsColor(settings: Settings, busy: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    val owner = LocalLifecycleOwner.current
    val now by rememberUpdatedState(settings)
    val hold by rememberUpdatedState(busy)
    DisposableEffect(owner) {
        val watcher = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !hold && !activity.isChangingConfigurations) {
                runCatching { AppIcon.apply(activity.applicationContext, now) }
            }
        }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }
}
