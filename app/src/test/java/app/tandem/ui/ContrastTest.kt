package app.tandem.ui

import app.tandem.audio.VoiceListener
import app.tandem.core.a11y.Contrast
import app.tandem.ui.session.cheerLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text pairs used by the themes, checked against WCAG AA (4.5:1). */
class ContrastTest {

    private val paper = 0xFFF3ECE1
    private val card = 0xFFFAF6F0
    private val paperAlt = 0xFFEBE2D4
    private val ink = 0xFF24282C
    private val inkSoft = 0xFF61666B
    private val charcoal = 0xFF24282C
    private val gold = 0xFFE8BA4C
    private val goldText = 0xFF80611A
    private val goldTint = 0xFFF8ECD0
    private val goldNight = 0xFF403C30
    private val night = 0xFF1B1E22
    private val nightCard = 0xFF24282C
    private val nightAlt = 0xFF2E3338
    private val moon = 0xFFF3ECE1
    private val moonSoft = 0xFFB0AAA0
    private val stage = 0xFF232B38
    private val cueInk = 0xFFF2F4F7
    private val accents = listOf(0xFF8DBA8F, 0xFF6CB8AE, 0xFF7F9FD6, 0xFFA894CC, 0xFFE8A98A, 0xFFEDD67F)

    private fun aa(fg: Long, bg: Long) =
        assertTrue("%x on %x = %.2f".format(fg, bg, Contrast.ratio(fg, bg)), Contrast.ratio(fg, bg) >= Contrast.AA_TEXT)

    @Test fun lightTheme() { aa(ink, paper); aa(inkSoft, paper); aa(inkSoft, card); aa(inkSoft, paperAlt); aa(ink, paperAlt); aa(gold, charcoal); aa(charcoal, paper); aa(charcoal, card); aa(ink, goldTint); aa(goldText, paper); aa(goldText, card) }
    @Test fun darkTheme() { aa(moon, night); aa(moonSoft, night); aa(moonSoft, nightCard); aa(moonSoft, nightAlt); aa(moon, nightAlt); aa(night, gold); aa(gold, night); aa(gold, nightCard); aa(moon, goldNight) }
    @Test fun sessionStage() { aa(cueInk, stage); aa(moonSoft, stage); listOf(0xFF2C3544, 0xFF364052).forEach { aa(cueInk, it); aa(moonSoft, it) }; aa(night, gold) }
    @Test fun customAccentsCarryDarkText() { accents.forEach { aa(ink, it); aa(night, it) } }

    @Test fun customAccentsReadAsTextOnLightBase() {
        accents.forEach { a ->
            val bg = Contrast.mix(paper, a, 0.08)
            val tint = Contrast.mix(card, a, 0.25)
            val deep = Contrast.deepenForText(a, ink, listOf(card, bg, tint))
            aa(deep, card); aa(deep, bg); aa(deep, tint)
            // Charcoal buttons with the color as their text, on the custom page and tints.
            aa(charcoal, bg); aa(charcoal, tint); aa(ink, tint)
        }
    }

    @Test fun customAccentsReadWhereTheGoldWould() {
        // On the logo tile, the Start circle and charcoal buttons; and under dark text on a session's Start.
        accents.forEach { aa(it, charcoal); aa(night, it) }
    }

    @Test fun theHighlightIsGoldUnlessACustomColorIsPicked() {
        val base = app.tandem.data.Settings()
        for (t in listOf(app.tandem.data.ThemeChoice.LIGHT, app.tandem.data.ThemeChoice.DARK)) {
            assertEquals(app.tandem.ui.theme.Palette.Gold, app.tandem.ui.theme.highlightFor(base.copy(theme = t)).color)
        }
        for (a in app.tandem.data.Accent.entries) for (dark in listOf(false, true)) {
            val h = app.tandem.ui.theme.highlightFor(base.copy(theme = app.tandem.data.ThemeChoice.CUSTOM, customAccent = a, customDark = dark))
            assertEquals(app.tandem.ui.theme.accentColor(a), h.color)
        }
    }

    @Test fun customAccentsReadAsTextOnDarkBase() { accents.forEach { aa(it, night); aa(it, nightCard) } }
}

class TextSizeTest {

    @Test
    fun sizesAreOrderedAndSmallStaysReadable() {
        val sizes = app.tandem.data.TextSize.entries
        assertEquals(listOf("Small", "Standard", "Large", "Extra large"), sizes.map { it.title })
        assertTrue(sizes.zipWithNext().all { (a, b) -> a.scale < b.scale })
        // The smallest style in the type scale is 13sp at Standard.
        assertTrue(13 * app.tandem.data.TextSize.SMALL.scale >= 11f)
        assertEquals(app.tandem.data.TextSize.STANDARD, app.tandem.data.Settings().textSize)
    }
}

class CopyTest {

    @Test
    fun cheerIsWarmAndNeverShaming() {
        val lines = listOf(
            cheerLine(5, 40, stoppedEarly = false, feltWorse = false, name = ""),
            cheerLine(1, 8, stoppedEarly = false, feltWorse = false, name = "Sam"),
            cheerLine(0, 3, stoppedEarly = true, feltWorse = false, name = ""),
            cheerLine(0, 0, stoppedEarly = true, feltWorse = true, name = ""),
            cheerLine(1, 0, stoppedEarly = false, feltWorse = false, name = ""),
            cheerLine(0, 0, stoppedEarly = true, feltWorse = false, name = "Sam"),
            cheerLine(0, 3, stoppedEarly = false, feltWorse = false, name = "Sam", goalMet = true),
        )
        assertEquals("You showed up today. That counts.", lines[4])
        assertEquals("You showed up today, Sam. That counts.", lines[5])
        assertEquals("Nice work, that's five rounds done.", lines[0])
        assertEquals("Nice work, Sam. You did what you picked for today.", lines[6])
        assertEquals("Nice work, Sam, that's one round done.", lines[1])
        val banned = listOf("streak", "missed", "fail", "only", "should", "lazy", "again tomorrow")
        lines.forEach { line -> banned.forEach { assertFalse("$line has $it", line.contains(it, ignoreCase = true)) } }
    }

    @Test
    fun greetingIsWarmAndFitsTheTimeOfDay() {
        assertEquals("Good morning! Good to see you.", app.tandem.ui.screens.greetingLine("", hour = 8))
        assertEquals("Good afternoon, Sam! Good to see you.", app.tandem.ui.screens.greetingLine(" Sam ", hour = 14))
        assertEquals("Good evening! Good to see you.", app.tandem.ui.screens.greetingLine("", hour = 2))
        assertEquals("Good evening, Sam", app.tandem.ui.screens.homeGreeting("Sam", hour = 20))
        assertEquals(app.tandem.data.Companion.NONE, app.tandem.data.Settings().homeCompanion)
    }

    @Test
    fun theMovingRowSaysWhatIsPicked() {
        val a = app.tandem.core.moves.MoveAbility.entries.associateBy { it.name }
        assertEquals("Not set yet, so every move shows", app.tandem.ui.screens.abilitiesSummary(emptySet()))
        assertEquals("Wheelchair, limited arm or hand movement", app.tandem.ui.screens.abilitiesSummary(setOf(a.getValue("LIMITED_ARMS"), a.getValue("WHEELCHAIR"))))
        assertEquals("You pick moves yourself", app.tandem.ui.screens.abilitiesSummary(setOf(a.getValue("PICK_MYSELF"))))
    }

    @Test
    fun theExtrasRowSaysWhatIsOn() {
        val s = app.tandem.data.Settings()
        assertEquals("Pair hints on", app.tandem.ui.screens.extrasSummary(s))
        assertEquals("Pair hints and shuffle on", app.tandem.ui.screens.extrasSummary(s.copy(shufflePairs = true)))
        assertEquals("Pair hints, shuffle and reps challenge on", app.tandem.ui.screens.extrasSummary(s.copy(shufflePairs = true, repsChallenge = true)))
        assertEquals("All off", app.tandem.ui.screens.extrasSummary(s.copy(pairHints = false)))
    }

    @Test
    fun voiceMatchesDone() {
        assertTrue(VoiceListener.matchesDone("done"))
        assertTrue(VoiceListener.matchesDone("I'm Done!"))
        assertFalse(VoiceListener.matchesDone("down the hall"))
        assertFalse(VoiceListener.matchesDone("london"))
    }
}
