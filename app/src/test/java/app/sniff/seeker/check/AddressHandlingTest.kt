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

    private val solana = "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"
    private val evm = "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"

    /** Not addresses. The second is base58 but far too short to be a Solana address. */
    private val junk = listOf(
        "hello123", "2j5SaS7xy776qCBpyPQb", "", "   ", "bonk", "notanaddress", "0xnothex99", "abc123XYZ",
        "what is this token", "hello123!", "héllo12345",
    )

    @Test
    fun `junk is caught on the phone and no request is made`() {
        for (text in junk) {
            assertEquals(text, false, ChainDetector.looksLikeAddress(text))
            assertEquals(text, CheckMessages.badAddress(), problem(text))
        }
        assertEquals("junk must not reach the proxy", 0, client.paths.size)
    }

    @Test
    fun `a valid Solana address goes straight to Solana`() {
        assertEquals(AddressKind.Solana(solana), ChainDetector.detect(solana))
        assertTrue(ChainDetector.looksLikeAddress(solana))
        runBlocking { checker.check(solana) }
        assertEquals(4, client.paths.size)
        assertTrue(client.paths.all { it.startsWith("/api/onchain/networks/solana/tokens/$solana") })
    }

    @Test
    fun `a valid EVM address is looked up`() {
        assertEquals(AddressKind.Evm(evm.lowercase()), ChainDetector.detect(evm))
        assertTrue(ChainDetector.looksLikeAddress(evm))
        runBlocking { checker.check(evm) }
        assertEquals(listOf("/api/onchain/search/pools"), client.paths)
    }

    @Test
    fun `the junk message says what a token address looks like`() {
        val message = CheckMessages.badAddress()
        assertEquals(CheckProblemKind.BAD_ADDRESS, message.kind)
        assertEquals("That doesn't look like a token address", message.title)
        assertEquals(
            "A Solana token address is 32 to 44 letters and digits. An Ethereum-style one is 0x followed by 40 letters " +
                "and digits. Addresses from the other chains CoinGecko covers work too. Copy the address again and paste " +
                "the whole thing.",
            message.body,
        )
    }

    /**
     * Real token ids, taken unedited from the live proxy's trending pools answers for the
     * non-EVM networks on 11 December 2026 (src/test/resources/live/addresses). Whatever the
     * detector accepted before, the first look must let through, so no real address is lost.
     * The few the detector already refused (ids under six characters, ids with a slash)
     * were refused before this check existed and still are.
     */
    @Test
    fun `the first look never turns away a real address the detector accepts`() {
        val rows = checkNotNull(javaClass.getResourceAsStream("/live/addresses/other-chain-token-ids.tsv"))
            .bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split('\t') }
        assertTrue("expected a few hundred real ids, got ${rows.size}", rows.size > 300)
        assertTrue(rows.map { it[0] }.toSet().size >= 25)
        var accepted = 0
        for ((network, id) in rows) {
            if (ChainDetector.detect(id) == AddressKind.Invalid) continue
            accepted++
            assertTrue("$network $id", ChainDetector.looksLikeAddress(id))
        }
        assertEquals(262, accepted)
    }

    /** The first look sits in front of the detector and changes nothing it already refused or accepted. */
    @Test
    fun `whatever the detector refuses, the first look refuses too`() {
        for (text in junk + listOf("hello", "ab", "x".repeat(129), "has space in it 123456789012345678901234567890")) {
            if (ChainDetector.detect(text) == AddressKind.Invalid) assertEquals(text, false, ChainDetector.looksLikeAddress(text))
        }
        for (ok in bitcoin.values + solana + evm) assertTrue(ok, ChainDetector.looksLikeAddress(ok))
    }
}
