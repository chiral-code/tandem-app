package app.tandem.ui

import androidx.compose.ui.graphics.toArgb
import app.tandem.data.Accent
import app.tandem.data.Settings
import app.tandem.data.ThemeChoice
import app.tandem.ui.theme.accentColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The manifest, the icon files and the app's colors have to agree, or a color would lose its icon. */
class AppIconTest {

    private val main = File("src/main")

    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(main, path)).documentElement

    private fun aliases(): List<Element> {
        val nodes = xml("AndroidManifest.xml").getElementsByTagName("activity-alias")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun theIconIsGoldUnlessACustomColorIsPicked() {
        val s = Settings(customAccent = Accent.TEAL)
        assertEquals("app.tandem.IconGold", AppIcon.nameFor(s.copy(theme = ThemeChoice.LIGHT)))
        assertEquals("app.tandem.IconGold", AppIcon.nameFor(s.copy(theme = ThemeChoice.DARK)))
        assertEquals("app.tandem.IconTeal", AppIcon.nameFor(s.copy(theme = ThemeChoice.CUSTOM)))
    }

    @Test
    fun everyColorHasOneLauncherEntryAndOnlyGoldStartsOn() {
        val found = aliases()
        assertEquals(AppIcon.all, found.map { "app.tandem" + it.getAttribute("android:name") })
        assertEquals(listOf("true") + Accent.entries.map { "false" }, found.map { it.getAttribute("android:enabled") })
        found.forEach {
            assertEquals(".MainActivity", it.getAttribute("android:targetActivity"))
            assertTrue(it.getElementsByTagName("category").length == 1)
        }
        // The activity itself is not a launcher entry, or there would be two icons.
        val activity = xml("AndroidManifest.xml").getElementsByTagName("activity").item(0) as Element
        val opens = activity.getElementsByTagName("category").let { n -> (0 until n.length).map { (n.item(it) as Element).getAttribute("android:name") } }
        assertTrue(opens.none { it == "android.intent.category.LAUNCHER" })
    }

    @Test
    fun eachIconIsDrawnInItsOwnColor() {
        val colors = xml("res/values/colors.xml").getElementsByTagName("color").let { n -> (0 until n.length).map { n.item(it) as Element } }
            .associate { it.getAttribute("name") to it.textContent.trim() }
        for (a in Accent.entries) {
            val key = a.title.lowercase()
            assertEquals(a.title, "#%06X".format(accentColor(a).toArgb() and 0xFFFFFF), colors["icon_$key"])
            assertTrue(File(main, "res/mipmap-anydpi-v26/ic_launcher_$key.xml").readText().contains("@drawable/ic_launcher_foreground_$key"))
            assertTrue(File(main, "res/drawable/ic_launcher_foreground_$key.xml").readText().contains("@color/icon_$key"))
        }
    }
}
