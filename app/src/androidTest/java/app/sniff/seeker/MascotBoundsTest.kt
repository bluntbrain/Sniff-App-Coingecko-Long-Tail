package app.sniff.seeker

import android.provider.Settings
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import app.sniff.seeker.check.Example
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.feel.MascotState
import app.sniff.seeker.ui.HomeScreen
import app.sniff.seeker.ui.HomeTags
import app.sniff.seeker.ui.MascotLoop
import app.sniff.seeker.ui.theme.SniffTheme
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class MascotBoundsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeTapsCycleOnceQueueAtMostOneAndYieldToTokenChecks() {
        val resolver = compose.activity.contentResolver
        assumeTrue(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
        val state = mutableStateOf(CheckUiState())
        compose.setContent {
            SniffTheme(darkTheme = false) {
                HomeScreen(state.value, null, {}, {}, {}, {}, {}, {}, {}, {}, {}, keyboardUp = false)
            }
        }
        val dog = compose.onNodeWithTag(HomeTags.MASCOT)
        fun waitFor(description: String) {
            compose.waitUntil(timeoutMillis = 6_000) {
                dog.fetchSemanticsNode().config.getOrElse(SemanticsProperties.StateDescription) { "" } == description
            }
        }
        dog.assertHasClickAction()
        repeat(4) { dog.performClick() }
        waitFor("Waving a paw")
        waitFor("Tumbling forward")
        waitFor("Sitting")
        for (reaction in MascotAssets.tapReactions.drop(2) + MascotState.WAVE) {
            dog.performClick()
            waitFor(requireNotNull(reaction.tapDescription))
            if (reaction != MascotState.WAVE) waitFor("Sitting")
        }
        dog.performClick()
        compose.runOnIdle { state.value = CheckUiState(input = Example.ADDRESS, pasteId = 1) }
        dog.assertHasNoClickAction()
        compose.runOnIdle { state.value = state.value.copy(loading = true) }
        dog.assertHasNoClickAction()
        compose.runOnIdle { state.value = CheckUiState() }
        waitFor("Sitting")
        dog.performClick()
        waitFor("Tumbling forward")
    }

    @Test
    fun everyReactionRendersOnceAndReleasesTheVideoInBothThemes() {
        val resolver = compose.activity.contentResolver
        assumeTrue(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
        val shot = mutableStateOf<Pair<MascotState, Boolean>?>(null)
        val started = AtomicInteger()
        val finished = AtomicInteger()
        compose.setContent {
            shot.value?.let { (state, dark) ->
                SniffTheme(darkTheme = dark) {
                    MascotLoop(
                        state,
                        R.drawable.sniff_nose_up,
                        onStarted = { started.incrementAndGet() },
                        onFinished = { finished.incrementAndGet() },
                    )
                }
            }
        }
        var expected = 0
        for (dark in listOf(false, true)) {
            for (state in MascotState.entries.filter { it.playOnce }) {
                expected++
                compose.runOnIdle { shot.value = state to dark }
                compose.waitUntil(timeoutMillis = 8_000) { finished.get() >= expected }
                assertEquals("first frame for $state, dark=$dark", expected, started.get())
                assertEquals("completion for $state, dark=$dark", expected, finished.get())
                compose.runOnIdle {
                    assertEquals(0, compose.activity.window.decorView.allViews.filterIsInstance<TextureView>().count())
                }
            }
        }
    }

    @Test
    fun playingVideoCannotPaintOverNeighbors() {
        val resolver = compose.activity.contentResolver
        assumeTrue(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
        compose.setContent {
            SniffTheme(darkTheme = false) {
                // The colored strips stand in for the wallet button and the text below the puppy.
                Box(Modifier.testTag("frame").background(Color.Magenta).padding(vertical = 12.dp)) {
                    MascotLoop(MascotState.IDLE, R.drawable.sniff_nose_up, height = 144.dp)
                }
            }
        }

        // Measuring the layout alone misses overflow from the native video transform.
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.runOnUiThread {
                compose.activity.window.decorView.allViews.filterIsInstance<TextureView>()
                    .any { it.isAvailable && it.alpha == 1f }
            }
        }
        val pixels = compose.onNodeWithTag("frame").captureToImage().toPixelMap()
        val x = pixels.width / 2
        assertEquals("above mascot", Color.Magenta, pixels[x, 1])
        assertEquals("below mascot", Color.Magenta, pixels[x, pixels.height - 2])
    }
}
