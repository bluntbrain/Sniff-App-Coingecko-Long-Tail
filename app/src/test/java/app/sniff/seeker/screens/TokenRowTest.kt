package app.sniff.seeker.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.sniff.seeker.check.TokenFacts
import app.sniff.seeker.check.TokenParser
import app.sniff.seeker.ui.ResultTags
import app.sniff.seeker.ui.TokenRow
import app.sniff.seeker.ui.theme.SniffTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The row on the result screen that says which token this is. The picture box leads, the
 * name and the ticker sit beside it, and the box keeps its place whether or not there is a
 * picture. Pictures cannot be fetched in a test, so with a link the box is the fallback
 * here too, exactly what a phone shows when CoinGecko's image host cannot be reached.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class TokenRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val address = "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    private fun lay(facts: TokenFacts) {
        compose.setContent { SniffTheme(darkTheme = false) { TokenRow(facts) } }
        val image = compose.onNodeWithTag(ResultTags.TOKEN_IMAGE, useUnmergedTree = true)
        image.assertIsDisplayed()
        val box = image.getUnclippedBoundsInRoot()
        assertEquals(52.dp, box.right - box.left)
        assertEquals(52.dp, box.bottom - box.top)
        val name = compose.onNodeWithText(facts.name ?: facts.symbol ?: "Unnamed token", useUnmergedTree = true)
        name.assertIsDisplayed()
        assertTrue("the picture leads the row", box.right <= name.getUnclippedBoundsInRoot().left)
    }

    @Test
    fun `the picture box leads, with the name and ticker beside it`() {
        lay(TokenFacts(address, name = "Claudia", symbol = "CLAUDIA", imageUrl = "https://coin-images.coingecko.com/x.png"))
        compose.onNodeWithText("CLAUDIA", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `without a picture the same box is still there`() = lay(TokenFacts(address, name = "Claudia", symbol = "CLAUDIA"))

    @Test
    fun `a token with no name and no ticker still gets a row`() = lay(TokenFacts(address))

    @Test
    fun `the picture link comes from CoinGecko's real answer`() {
        val info = TokenParser.parseToken(live("checks/claudia-info.json"))!!
        assertEquals("https://coin-images.coingecko.com/coins/images/102179377/large/claudia.png?1795766808", info.imageUrl)
        assertEquals(info.imageUrl, TokenParser.facts(address, info, null, null, null).imageUrl)
    }

    @Test
    fun `a missing or unsafe picture link is dropped, so the fallback shows`() {
        fun body(link: String) = """{"data":{"attributes":{"name":"X","symbol":"X","image_url":$link}}}"""
        for (link in listOf("null", "\"missing.png\"", "\"http://example.com/a.png\"", "\"javascript:alert(1)\"")) {
            assertNull(link, TokenParser.parseToken(body(link))!!.imageUrl)
        }
    }
}
