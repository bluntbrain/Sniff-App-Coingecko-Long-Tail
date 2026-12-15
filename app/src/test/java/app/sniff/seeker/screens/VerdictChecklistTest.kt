package app.sniff.seeker.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.sniff.seeker.check.Example
import app.sniff.seeker.check.Reason
import app.sniff.seeker.check.ReasonTone
import app.sniff.seeker.check.TokenFacts
import app.sniff.seeker.ui.TokenActions
import app.sniff.seeker.ui.VerdictChecklist
import app.sniff.seeker.ui.emphasizeEvidence
import app.sniff.seeker.ui.theme.SniffTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class VerdictChecklistTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `highlights intact values and counts without changing evidence`() {
        val text = "2 red flags in 10 of 15 checks. One wallet holds 94.8%. About $363.4K was traded."
        val rich = emphasizeEvidence(text, Color.Black)
        assertEquals(text, rich.text)
        assertEquals(
            listOf("2 red flags", "10 of 15 checks", "94.8%", "$363.4K"),
            rich.spanStyles.map { text.substring(it.start, it.end) },
        )
    }

    @Test
    fun `bold text retains qualifiers that change the meaning of a check`() {
        val text = "Spread over more than one pool. Opened less than an hour ago. Holds under 0.1%."
        val rich = emphasizeEvidence(text, Color.Black)
        assertEquals(
            listOf("more than one pool", "less than an hour ago", "under 0.1%"),
            rich.spanStyles.map { text.substring(it.start, it.end) },
        )
    }

    @Test
    fun `numbering continues across groups and missing sources stay outside the checklist`() {
        val reasons = listOf(
            Reason(ReasonTone.BAD, "Flagged"),
            Reason(ReasonTone.WAIVED, "Waiver applies"),
            Reason(ReasonTone.UNKNOWN, "Missing"),
            Reason(ReasonTone.NO_SOURCE, "Community reports unavailable"),
            Reason(ReasonTone.GOOD, "Passed check"),
        )
        compose.setContent {
            SniffTheme(darkTheme = true) { Column(Modifier.width(280.dp)) { VerdictChecklist(reasons) } }
        }
        (1..4).forEach { compose.onNodeWithText("$it.", useUnmergedTree = true).assertIsDisplayed() }
        compose.onNodeWithText("5.", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("CLEAR", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Community reports unavailable").assertIsDisplayed()
        compose.onNodeWithText("Not run", substring = true).assertIsDisplayed()
    }

    @Test
    fun `both actions and copied state fit one row on a 360dp phone`() =
        checkActions(280, 1f, "claudia-2", "View on CoinGecko", "Copy address")

    @Test
    fun `unlisted tokens use GeckoTerminal on compact screens`() =
        checkActions(240, 1f, null, "GeckoTerminal", "Copy address")

    @Test
    fun `large type retains two accessible actions`() =
        checkActions(280, 1.5f, "claudia-2", "CoinGecko", "Copy")

    private fun checkActions(width: Int, scale: Float, coin: String?, link: String, copy: String) {
        val facts = TokenFacts(Example.ADDRESS, coinId = coin)
        var opened = ""
        compose.setContent {
            val density = Density(LocalDensity.current.density, scale)
            CompositionLocalProvider(LocalDensity provides density) {
                SniffTheme(darkTheme = false) {
                    Column(Modifier.width(width.dp)) { TokenActions(facts) { opened = it } }
                }
            }
        }
        val site = if (coin == null) "GeckoTerminal" else "CoinGecko"
        val view = compose.onNodeWithContentDescription("View on $site").assertIsDisplayed()
        val button = compose.onNodeWithContentDescription("Copy the token address").assertIsDisplayed()
        val a = view.getUnclippedBoundsInRoot()
        val b = button.getUnclippedBoundsInRoot()
        assertEquals(a.top, b.top)
        assertEquals(a.bottom, b.bottom)
        assertTrue(a.right < b.left && b.right <= width.dp)
        assertTrue(a.bottom - a.top >= 48.dp)
        fun singleLine(label: String) {
            val layout = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
            assertEquals(label, 1, layout.single().lineCount)
        }
        singleLine(link)
        singleLine(copy)
        view.performClick()
        assertEquals(
            if (coin == null) "https://www.geckoterminal.com/solana/tokens/${facts.address}" else "https://www.coingecko.com/en/coins/$coin",
            opened,
        )
        button.performClick()
        singleLine("Copied")
        compose.onNodeWithContentDescription("Token address copied").assertIsDisplayed()
    }
}
