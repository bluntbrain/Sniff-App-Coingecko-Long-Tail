package app.sniff.seeker.check

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What Sniff says about an address it can judge on the phone, before anything is asked of
 * the proxy. The fake client counts every call, so "no request" is measured, not assumed.
 */
class AddressHandlingTest {
    private class CountingClient : ProxyClient {
        val paths = mutableListOf<String>()

        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            synchronized(paths) { paths += path }
            return ProxyResponse(404, """{"error":"not_found"}""")
        }
    }

    private val client = CountingClient()
    private val checker = TokenChecker(client)

    private fun problem(input: String): CheckProblem =
        (runBlocking { checker.check(input) } as CheckOutcome.Failed).problem

    private val bitcoin = mapOf(
        "bc1q, bech32" to "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh",
        "bc1p, taproot" to "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0",
        "1..., pay to key" to "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
        "3..., pay to script" to "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy",
    )

    @Test
    fun `every form of Bitcoin address is named as one`() {
        for ((form, address) in bitcoin) {
            assertEquals(form, AddressKind.Bitcoin(address), ChainDetector.detect(address))
            assertEquals(form, CheckMessages.bitcoinAddress(), problem(address))
        }
    }

    @Test
    fun `a Bitcoin address is answered on the phone with no request`() {
        for (address in bitcoin.values) problem("  $address ")
        assertEquals(emptyList<String>(), client.paths)
    }

    @Test
    fun `the Bitcoin message says what it is, why it cannot be checked and what can be`() {
        val message = CheckMessages.bitcoinAddress()
        assertEquals(CheckProblemKind.NOT_A_TOKEN, message.kind)
        assertEquals("That's a Bitcoin wallet address", message.title)
        assertEquals(
            "Sniff can't check it. CoinGecko's on-chain data has no Bitcoin network, and Bitcoin has no token contracts " +
                "or trading pools to read. A Bitcoin-backed token such as WBTC on Ethereum is checked like any other " +
                "token: paste its contract address.",
            message.body,
        )
        assertTrue(message.body.contains("no Bitcoin network"))
        assertTrue(message.body.contains("WBTC on Ethereum"))
    }
}
