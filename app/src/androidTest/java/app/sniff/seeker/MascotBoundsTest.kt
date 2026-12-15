package app.sniff.seeker

import android.provider.Settings
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.view.allViews
import app.sniff.seeker.feel.MascotState
import app.sniff.seeker.ui.MascotLoop
import app.sniff.seeker.ui.theme.SniffTheme
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class MascotBoundsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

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
