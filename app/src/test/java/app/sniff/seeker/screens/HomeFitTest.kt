package app.sniff.seeker.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.sniff.seeker.CheckUiState
import app.sniff.seeker.check.CheckMessages
import app.sniff.seeker.check.Example
import app.sniff.seeker.ui.HomeScreen
import app.sniff.seeker.ui.HomeTags
import app.sniff.seeker.ui.theme.SniffTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Lays out the real entry screen at phone sizes and measures it: nothing on it can scroll,
 * every control sits fully inside the screen, the mascot is still a decent size, and every
 * tap target is at least 48dp tall.
 *
 * The 568dp height is a small 360x640 phone with its status and navigation bars taken off.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeFitTest {
    @get:Rule
    val compose = createComposeRule()

    private val controls = listOf(
        HomeTags.WALLET, HomeTags.FIELD, HomeTags.PASTE, HomeTags.SCAN, HomeTags.CHECK,
        HomeTags.EXAMPLE, HomeTags.EXPLORE, HomeTags.ATTRIBUTION,
    )

    private fun measure(state: CheckUiState, dark: Boolean, minMascot: Int) {
        compose.setContent {
            SniffTheme(darkTheme = dark) {
                HomeScreen(state, null, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val scrollable = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))
            .fetchSemanticsNodes().size
        assertEquals("nothing on the entry screen may scroll", 0, scrollable)

        var lowest = 0.dp
        for (tag in controls) {
            val box = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$tag is cut off: ${box.bottom} of ${screen.bottom}", box.top >= 0.dp && box.bottom <= screen.bottom)
            assertTrue("$tag is only ${box.bottom - box.top} tall", box.bottom - box.top >= 48.dp)
            if (box.bottom > lowest) lowest = box.bottom
        }
        // With very large text or an error note on the smallest phone the mascot steps aside; everywhere else it must show.
        val mascotHeight = if (minMascot == 0) {
            0.dp
        } else {
            val mascot = compose.onNodeWithTag(HomeTags.MASCOT, useUnmergedTree = true).getUnclippedBoundsInRoot()
            mascot.bottom - mascot.top
        }
        assertTrue("mascot is only $mascotHeight tall", mascotHeight >= minMascot.dp)
        println("FIT ${screen.right}x${screen.bottom} dark=$dark problem=${state.problem != null}: content ends at $lowest, mascot $mascotHeight")
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneLight() = measure(CheckUiState(), dark = false, minMascot = 120)

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneDark() = measure(CheckUiState(), dark = true, minMascot = 120)

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneWithAddressTyped() = measure(CheckUiState(input = Example.ADDRESS), dark = false, minMascot = 120)

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneWithProblem() =
        measure(CheckUiState(input = "abc", problem = CheckMessages.badAddress()), dark = false, minMascot = 0)

    @Test @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun fits360Light() = measure(CheckUiState(), dark = false, minMascot = 200)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun fits412Light() = measure(CheckUiState(), dark = false, minMascot = 200)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun fits412Dark() = measure(CheckUiState(), dark = true, minMascot = 200)

    /** Large font setting on the small phone: still no scroll and nothing cut off. */
    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi", fontScale = 1.3f)
    fun fitsSmallPhoneWithLargeText() = measure(CheckUiState(), dark = false, minMascot = 0)
}
