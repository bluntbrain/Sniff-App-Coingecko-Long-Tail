package app.sniff.seeker

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import app.sniff.seeker.check.Example
import app.sniff.seeker.check.TokenFacts
import app.sniff.seeker.check.TokenReport
import app.sniff.seeker.check.Verdict
import app.sniff.seeker.ui.ConnectScreen
import app.sniff.seeker.ui.theme.SniffTheme
import app.sniff.seeker.wallet.Holding
import app.sniff.seeker.wallet.WalletScan
import app.sniff.seeker.wallet.WalletToken
import app.sniff.seeker.wallet.WalletUiState
import java.math.BigDecimal
import org.junit.Rule
import org.junit.Test

class WalletScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun unsignedWalletOpensTheSameReportAndReturnsToTheList() {
        val address = "4kg8oh3jdNtn7j2wcS7TrUua31AgbLzDVkBZgTAe44aF"
        val facts = TokenFacts(Example.ADDRESS, symbol = Example.SYMBOL, name = Example.NAME)
        val report = TokenReport(facts, Verdict.CAUTION, emptyList(), true, "Wallet report test")
        val row = WalletToken(Holding(Example.ADDRESS, BigDecimal("1234.5")), report)
        val scan = WalletScan(address, loading = false, tokens = listOf(row), sol = BigDecimal("2.1"))
        compose.setContent {
            SniffTheme(darkTheme = false) {
                ConnectScreen(WalletUiState(address = address), {}, { error("unexpected signature") }, {}, {}, {}, scan = scan)
            }
        }
        compose.onNodeWithText("2.1 SOL").assertIsDisplayed()
        compose.onNodeWithText("Caution").performClick()
        compose.onNodeWithText("Show all").assertIsDisplayed()
        compose.onNodeWithTag("wallet-list").performScrollToNode(hasText("1,234.5"))
        compose.onNodeWithText("1,234.5").performScrollTo().performClick()
        compose.waitUntil(5000) {
            runCatching { compose.onNodeWithText("Wallet report test").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText(Example.SYMBOL).assertIsDisplayed()
    }
}
