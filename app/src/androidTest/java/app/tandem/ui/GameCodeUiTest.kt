package app.tandem.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.program.ProgramCode
import app.tandem.core.program.ProgramLimits
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameCodeUiTest : UiTestBase() {

    /** Made on the game designer webpage: Sequence, 4 at a time, on a beat. The page's own code, not the app's. */
    private val fromThePage = "TANDEMG1-7P7B-TKP4-6088-8QR5-9QPY-490E-19VM-ES49-09S1-R1SM-112W-DPE4-26Z7-BW2F-K99X-W7ES-J4M7-FSMV-V6WR-5XC5-42GH-DRM9-RYDM-HFWS-V080-88N5-7H1N-WCBE-S1CS-VQJN-VCM8-HAGW-WWT7-K3G5-K3TH-88Q4-DQ4P-SW97-W8RN-KJ7X-59RF-22T5-S17N-HMKX-JXSE-0MKE-FNV3-V19E-VA84-E254-J3WT-EWX4-35FT-4DHY-9TE2-4S0A-K459-Z1Y1-T75Z-CTEG-5T94-181S-6SB3-PHSW-TAZP-MCKX-Z34X-9JED-ND92-TJMZ-M4SH-KJ3X-YQHV-6QWA-FXPB-PGZQ-M076-Y47R-4TEJ-MWH7-21YE-DFGY-YYXQ-BZ83-ZDMY-RB8"

    private fun type(text: String) {
        rule.onNode(hasSetTextAction() and hasText("Game code")).performTextReplacement(text)
        rule.waitForIdle()
    }

    @Test
    fun aGameFromTheWebpageIsReadThenSavedThenPlayedAndSharedAgain() {
        launch { ready(it).copy(askToSaveGames = false) }
        tap("Start"); tap("Skip all")
        tap("Add a game code")
        type(fromThePage.dropLast(4))
        waitFor("Not a whole code yet", substring = true)
        type(ProgramCode.encode(ProgramLimits(maxPairs = 2)))
        waitFor("That's a program code", substring = true)
        type(fromThePage.lowercase())
        // Its name and every choice, before anything is kept.
        waitFor("Evening sequence")
        assertTrue(exists("You remember 4 cues at a time."))
        assertTrue(exists("A new cue comes every 5 seconds, with a rest after 60 seconds."))
        assertTrue(exists("Purple circle means Head turn."))
        tap("Save this game")
        waitFor("Your saved games")
        // Shared again, as a picture and as text.
        tap("Edit")
        rule.onNodeWithContentDescription("Share Evening sequence as a code").performClick()
        waitFor("TANDEMG1", substring = true)
        assertTrue(rule.onAllNodesWithContentDescription("QR picture of the game code", substring = true).fetchSemanticsNodes().isNotEmpty())
        tap("Close"); tap("Done")
        rule.onNodeWithContentDescription("Play Evening sequence", substring = true).performClick()
        waitFor("Here are your pairs", timeoutMs = 30_000)
        assertTrue(exists("Head turn", substring = true))
        assertTrue(exists("A new cue every 5 seconds. No need to tap."))
    }
}
