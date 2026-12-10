package app.sniff.seeker.check

import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Other chains, checked with real answers captured from the live proxy on 10 Dec 2026. */
class CoverageTest {
    private val now = Instant.parse("2026-12-10T02:00:00Z")
    private val pepe = "0x6982508145454ce325ddbe47a25d4ec3d2311933"
    private val wbtc = "0x2260fac5e5542a773aa44fbcfedf7c193bc2c599"
    private val tronUsdt = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    /** Serves the captured files for one token and records what was asked. */
    private class Captured(val base: String, val files: Map<String, String>) : ProxyClient {
        val asked = mutableListOf<String>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            synchronized(asked) { asked += path }
            val body = files[path.removePrefix(base)]?.takeIf { path.startsWith(base) }
            return if (body == null) ProxyResponse(404, "{}") else ProxyResponse(200, body)
        }
    }

    private fun check(network: String, address: String, prefix: String, holders: Boolean): Pair<TokenReport, Captured> = runBlocking {
        val files = buildMap {
            put("/info", live("$prefix-info.json"))
            put("", live("$prefix-token.json"))
            put("/pools", live("$prefix-pools.json"))
            if (holders) put("/top_holders", live("$prefix-top-holders.json"))
        }
        val client = Captured("/api/onchain/networks/$network/tokens/$address", files)
        val outcome = TokenChecker(client, now = { now }).checkOn(network, address)
        (outcome as CheckOutcome.Found).report to client
    }

    @Test
    fun `an Ethereum token gets the full check, holders included`() {
        val (report, client) = check("eth", pepe, "eth-pepe", holders = true)
        val facts = report.facts
        assertEquals("eth", facts.network)
        assertEquals("Pepe", facts.name)
        assertEquals(true, facts.listedOnCoinGecko)
        assertTrue(facts.liquidityUsd!! > 1_000_000)
        assertEquals(20, facts.poolCount)
        assertFalse(facts.poolsAreQuoteSideOnly)
        assertEquals(37.5537, facts.top10HolderPct!!, 0.5)
        assertTrue(facts.topHolders.isNotEmpty())
        assertTrue(facts.priceChange24hPct != null)
        assertEquals(Verdict.SAFE, report.verdict)
        assertEquals(4, client.asked.size)
        assertNull(Coverage.holdersGap(facts))
        assertNull(Coverage.dipGap(facts))
        assertEquals("Checked on Ethereum: pool money, age, trading and top holders.", Coverage.summary(report))
        assertTrue(DipCheck.of(facts).level != DipLevel.UNKNOWN)
    }

    @Test
    fun `a Bitcoin-backed token on Ethereum is checked like any Ethereum token`() {
        val (report, _) = check("eth", wbtc, "eth-wbtc", holders = true)
        assertEquals("Wrapped BTC", report.facts.name)
        assertEquals("eth", report.facts.network)
        // Over half sits in the top 10 wallets, but it is a big listed token, so that is a note and not a mark against it.
        assertTrue(report.facts.top10HolderPct!! >= VerdictRules.TOP10_CAREFUL_PCT)
        assertTrue(VerdictRules.isBigListed(report.facts))
        assertEquals(Verdict.SAFE, report.verdict)
    }

    @Test
    fun `on a chain without holder data the holder list is not asked for and the card says why`() {
        val (report, client) = check("tron", tronUsdt, "tron-usdt", holders = false)
        val facts = report.facts
        assertEquals("tron", facts.network)
        assertFalse(Coverage.of("tron").holders)
        // Three calls, not four: no top_holders request on this chain.
        assertEquals(3, client.asked.size)
        assertTrue(client.asked.none { it.endsWith("/top_holders") })
        assertNull(facts.top10HolderPct)
        assertEquals("Top holders aren't in CoinGecko's data for this chain.", Coverage.holdersGap(facts))
        // The verdict is not marked down for the missing part, and it says the part did not run.
        assertEquals(Verdict.SAFE, report.verdict)
        assertTrue(report.enoughData)
        assertEquals("Checked on Tron: pool money, age and trading. Not checked, no data: top holders.", Coverage.summary(report))
        assertTrue(report.reasons.none { it.tone == ReasonTone.BAD || it.tone == ReasonTone.WARN })
        // What CoinGecko really sends for holders on Tron: an empty answer, which reads as no data.
        assertNull(TokenParser.parseHolders(live("tron-usdt-top-holders.json")))
    }

    @Test
    fun `the capability map follows CoinGecko's list of holder networks`() {
        for (id in listOf("solana", "eth", "base", "bsc", "polygon_pos", "arbitrum", "ton", "sui-network")) {
            assertEquals(id, Capabilities(pools = true, holders = true, ohlcv = true), Coverage.of(id))
        }
        for (id in listOf("tron", "aptos", "near", "ftm", "some-new-chain")) {
            assertEquals(id, Capabilities(pools = true, holders = false, ohlcv = true), Coverage.of(id))
        }
    }

    @Test
    fun `missing sections say why in plain words, never an empty card or a raw error`() {
        val supportedButEmpty = TokenFacts("x", network = "eth", liquidityUsd = 90_000.0, poolCount = 2)
        assertEquals("CoinGecko has no holder data for this token.", Coverage.holdersGap(supportedButEmpty))
        assertEquals(DipCheck.NO_DATA, Coverage.dipGap(supportedButEmpty))

        val noPools = TokenFacts("x", network = "base", poolCount = 0)
        assertEquals("CoinGecko shows no trading pool for this token, so there are no price moves to read.", Coverage.dipGap(noPools))
        val judged = VerdictRules.judge(noPools, now)
        assertEquals("Checked on Base: pool money. Not checked, no data: age, trading and top holders.", Coverage.summary(judged))

        val nothing = VerdictRules.judge(TokenFacts("x", network = "eth"), now)
        assertFalse(nothing.enoughData)
        assertEquals("Not enough data: CoinGecko had none of the numbers Sniff checks for this token on Ethereum.", Coverage.summary(nothing))

        for (text in listOf(Coverage.HOLDERS_NOT_ON_CHAIN, Coverage.HOLDERS_NOT_FOR_TOKEN, Coverage.HOLDERS_NOT_CHECKED, Coverage.NO_POOLS)) {
            assertFalse(Regex("\\b\\d{3}\\b|null|error|exception", RegexOption.IGNORE_CASE).containsMatchIn(text))
        }
    }

    @Test
    fun `suggestions come from the token's own chain`() = runBlocking {
        val asked = mutableListOf<Pair<String, Map<String, String>>>()
        val client = ProxyClient { path, query ->
            asked += path to query
            if (path == Alternatives.MEGAFILTER_PATH) ProxyResponse(200, """{"data":[]}""") else ProxyResponse(200, live("eth-trending-pools.json"))
        }
        val found = AlternativesFinder(client, now = { now }).find(exclude = pepe, network = "eth")
        assertEquals("eth", asked[0].second["networks"])
        assertEquals("/api/onchain/networks/eth/trending_pools", asked[1].first)
        assertTrue(found.size <= Alternatives.MAX)
        assertTrue(found.all { it.address.startsWith("0x") && it.address != pepe })

        // Solana asks exactly what it always did: no networks param.
        asked.clear()
        AlternativesFinder(ProxyClient { path, query -> asked += path to query; ProxyResponse(200, """{"data":[]}""") }).find(exclude = "x")
        assertEquals(Alternatives.MEGAFILTER_QUERY, asked[0].second)
        assertEquals(Alternatives.TRENDING_PATH, asked[1].first)
    }
}
