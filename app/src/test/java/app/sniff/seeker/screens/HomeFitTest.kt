package app.sniff.seeker.screens

import android.provider.Settings
import android.view.TextureView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.sniff.seeker.ui.screenInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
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
    val compose = createAndroidComposeRule<ComponentActivity>()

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
    fun tappingWithReducedMotionShowsAStillThenReturnsToIdle() {
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        compose.setContent {
            SniffTheme(darkTheme = true) {
                HomeScreen(CheckUiState(), null, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
        val dog = compose.onNodeWithTag(HomeTags.MASCOT)
        val bounds = dog.getUnclippedBoundsInRoot()
        compose.mainClock.autoAdvance = false
        dog.performClick()
        // Let the mascot inside BoxWithConstraints compose before timing the still.
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        assertEquals("Waving a paw", dog.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals(bounds, dog.getUnclippedBoundsInRoot())
        compose.runOnIdle {
            assertTrue(compose.activity.window.decorView.allViews.none { it is TextureView })
        }
        compose.mainClock.advanceTimeBy(800)
        assertEquals("Sitting", dog.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        compose.mainClock.autoAdvance = true
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneWithAddressTyped() = measure(CheckUiState(input = Example.ADDRESS), dark = false, minMascot = 120)

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi")
    fun fitsSmallPhoneWithProblem() =
        measure(CheckUiState(input = "abc", problem = CheckMessages.badAddress()), dark = false, minMascot = 0)

    /**
     * The keyboard is up and Sniff has just answered on the phone, as it does for a Bitcoin
     * address. The note must be on screen, above the address card, with Check still in view.
     * The 300dp height is a 360x640 phone with a keyboard taking the lower half.
     */
    @Test @Config(qualifiers = "w360dp-h300dp-xhdpi")
    fun aProblemShowsWhileTheKeyboardIsUp() {
        val problem = CheckMessages.bitcoinAddress()
        compose.setContent {
            SniffTheme(darkTheme = false) {
                HomeScreen(
                    CheckUiState(input = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh", problem = problem),
                    null, {}, {}, {}, {}, {}, {}, {}, {}, {}, keyboardUp = true,
                )
            }
        }
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val note = compose.onNodeWithTag(HomeTags.PROBLEM, useUnmergedTree = true)
        note.assertIsDisplayed()
        compose.onNodeWithText(problem.title).assertIsDisplayed()
        val check = compose.onNodeWithTag(HomeTags.CHECK, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val field = compose.onNodeWithTag(HomeTags.FIELD, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Check is cut off", check.bottom <= screen.bottom)
        assertTrue("the note sits above the address field", note.getUnclippedBoundsInRoot().top < field.top)
    }

    /** Pressing Check hands the keyboard back first, so the answer is not left behind it. */
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun checkIsStillCalledOnce() {
        var checks = 0
        compose.setContent {
            SniffTheme(darkTheme = false) {
                HomeScreen(CheckUiState(input = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh"), null, {}, {}, {}, {}, {}, {}, { checks++ }, {}, {})
            }
        }
        compose.onNodeWithTag(HomeTags.CHECK).performClick()
        assertEquals(1, checks)
    }

    @Test @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun fits360Light() = measure(CheckUiState(), dark = false, minMascot = 200)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun fits412Light() = measure(CheckUiState(), dark = false, minMascot = 200)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun fits412Dark() = measure(CheckUiState(), dark = true, minMascot = 200)

    /** Large font setting on the small phone: still no scroll and nothing cut off. */
    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi", fontScale = 1.3f)
    fun fitsSmallPhoneWithLargeText() = measure(CheckUiState(), dark = false, minMascot = 0)

    /**
     * A phone with a 28dp status bar and a 44dp camera cutout: the header must start below
     * both, and everything must still fit. The sizes are given to the real screen as window
     * insets, the way Android does.
     */
    @Test @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun headerSitsBelowTheStatusBarAndCutout() {
        compose.setContent {
            SniffTheme(darkTheme = false) {
                HomeScreen(CheckUiState(), null, {}, {}, {}, {}, {}, {}, {}, {}, {}, Modifier.screenInsets())
            }
        }
        compose.activityRule.scenario.onActivity { activity ->
            val density = activity.resources.displayMetrics.density
            FakeBars.apply(activity.window.decorView, statusDp = 28, cutoutDp = 44, navigationDp = 24, density = density)
        }
        compose.waitForIdle()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val wallet = compose.onNodeWithTag(HomeTags.WALLET, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val credit = compose.onNodeWithTag(HomeTags.ATTRIBUTION, useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("INSETS header top ${wallet.top}, last control ends ${credit.bottom} of ${screen.bottom}")
        assertTrue("header starts at ${wallet.top}, under the 44dp cutout", wallet.top >= 44.dp)
        assertTrue("last control ends at ${credit.bottom}, under the navigation bar", credit.bottom <= screen.bottom - 24.dp)
    }
}
