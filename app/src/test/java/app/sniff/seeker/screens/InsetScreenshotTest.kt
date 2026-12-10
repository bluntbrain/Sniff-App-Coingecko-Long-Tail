package app.sniff.seeker.screens

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sniff.seeker.CheckUiState
import app.sniff.seeker.ui.HomeScreen
import app.sniff.seeker.ui.screenInsets
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the entry screen as it sits on a phone with a status bar, a camera cutout and a
 * navigation bar. The bars' sizes are given to the real screen as window insets, the way
 * Android does, so the screen's own inset code places the header. The bars themselves
 * (clock, icons, camera hole, gesture line) are painted by this test so the picture shows
 * where they are: they are stand-ins, not Android's real status bar.
 *
 * Runs only when asked:  ./gradlew testDebugUnitTest -Pscreenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class InsetScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        assumeTrue("Run with -Pscreenshots to draw screenshots", System.getProperty("sniff.screenshots") == "true")
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun shot(name: String, dark: Boolean) {
        compose.setContent {
            SniffTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(Biscuit.colors.bg)) {
                    HomeScreen(CheckUiState(), null, {}, {}, {}, {}, {}, {}, {}, {}, {}, Modifier.screenInsets())
                    StandInBars(dark)
                }
            }
        }
        compose.activityRule.scenario.onActivity { activity ->
            FakeBars.apply(
                activity.window.decorView,
                statusDp = STATUS_DP,
                cutoutDp = CUTOUT_DP,
                navigationDp = NAVIGATION_DP,
                density = activity.resources.displayMetrics.density,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Composable
    private fun StandInBars(dark: Boolean) {
        val ink = if (dark) Color.White else Color(0xFF2B1D14)
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(STATUS_DP.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("9:41", color = ink, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(14.dp).clip(CircleShape).background(ink))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(width = 22.dp, height = 12.dp).clip(RoundedCornerShape(3.dp)).background(ink))
            }
            // The camera hole, reaching as far down as the cutout inset.
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = (CUTOUT_DP - 28).dp).size(24.dp).clip(CircleShape).background(Color.Black),
            )
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(width = 120.dp, height = 5.dp)
                    .clip(RoundedCornerShape(3.dp)).background(ink.copy(alpha = 0.7f)),
            )
        }
    }

    @Test @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun home360Light() = shot("inset-home-360-light", dark = false)

    @Test @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun home360Dark() = shot("inset-home-360-dark", dark = true)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun home412Light() = shot("inset-home-412-light", dark = false)

    @Test @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun home412Dark() = shot("inset-home-412-dark", dark = true)
}

private const val STATUS_DP = 36
private const val CUTOUT_DP = 44
private const val NAVIGATION_DP = 24
