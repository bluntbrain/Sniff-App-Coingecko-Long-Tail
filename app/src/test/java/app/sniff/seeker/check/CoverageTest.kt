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
    private class Captured(val base: String, val files: Map<String, String>, val coinPages: Map<String, String>) : ProxyClient {
        val asked = mutableListOf<String>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            synchronized(asked) { asked += path }
            val body = files[path.removePrefix(base)]?.takeIf { path.startsWith(base) } ?: coinPages[path]
            return if (body == null) ProxyResponse(404, "{}") else ProxyResponse(200, body)
        }
    }

    /** [coin] is the captured coin page to serve, as "coin id" to "file". Without one the coin page is a 404. */
    private fun check(
        network: String,
        address: String,
        prefix: String,
        holders: Boolean,
        coin: Pair<String, String>? = null,
    ): Pair<TokenReport, Captured> = runBlocking {
        val files = buildMap {
            put("/info", live("$prefix-info.json"))
            put("", live("$prefix-token.json"))
            put("/pools", live("$prefix-pools.json"))
            if (holders) put("/top_holders", live("$prefix-top-holders.json"))
        }
        val coinPages = coin?.let { mapOf("/api/coins/${it.first}" to live(it.second)) }.orEmpty()
        val client = Captured("/api/onchain/networks/$network/tokens/$address", files, coinPages)
        val outcome = TokenChecker(client, now = { now }).checkOn(network, address)
        (outcome as CheckOutcome.Found).report to client
    }

    @Test
    fun `an Ethereum token gets the full check, holders included`() {
        // The coin page was saved from the live proxy later the same day, at about 15:15 UTC.
        val (report, client) = check("eth", pepe, "eth-pepe", holders = true, coin = "pepe" to "coin-pepe.json")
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
        // Info, token, pools, holders, the main pool's page, the coin page, its tickers and its 30 day chart:
        // eight for this token. Then one try at each of the two daily lists, which are not per-check calls.
        assertEquals(10, client.asked.size)
        assertEquals(1, client.asked.count { it == "/api/coins/list" })
        assertEquals(1, client.asked.count { it == "/api/exchanges" })
        assertTrue("/api/coins/pepe" in client.asked)
        assertNull(Coverage.holdersGap(facts))
        assertNull(Coverage.dipGap(facts))
        // CoinGecko ranks Pepe #49, so its pools being small next to its market cap is waived, and shown as waived.
        assertEquals(49, facts.marketCapRank)
        assertFalse(facts.isStablecoin)
        assertTrue(VerdictRules.isBigListed(facts))
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals(
            "2 cautions and no red flags in 10 of 15 checks. Waived: pool money against market cap. Not run: mint and freeze control, delisted while trading, developer wallet, supply growth and trading venues. No source: community reports.",
            report.headline,
        )
        val ratio = report.reasons.single { it.check == Check.LIQUIDITY_VS_CAP }
        assertEquals(ReasonTone.WAIVED, ratio.tone)
        assertEquals(
            "Its pools hold about \$11.9M, 0.8% of its \$1.5B market cap. CoinGecko ranks this coin #49 by market cap. " +
                "A coin that big trades mostly on exchanges, so this isn't counted as a red flag.",
            ratio.text,
        )
        assertTrue(report.reasons.any { it.text == "Top 10 wallets excluding identified pools: 37.6%. That's a lot in few hands." })
        assertTrue(DipCheck.of(facts).level != DipLevel.UNKNOWN)
    }

    @Test
    fun `a Bitcoin-backed token on Ethereum is checked like any Ethereum token`() {
        val (report, _) = check("eth", wbtc, "eth-wbtc", holders = true)
        assertEquals("Wrapped BTC", report.facts.name)
        assertEquals("eth", report.facts.network)
        // Over half sits in ten wallets that are not pools CoinGecko identifies. Being big and listed no longer excuses that.
        assertTrue(report.facts.top10HolderPct!! >= VerdictRules.TOP10_RED_PCT)
        assertEquals(Verdict.DANGER, report.verdict)
        val texts = report.reasons.filter { it.tone == ReasonTone.BAD }.map { it.text }
        assertEquals(
            listOf(
                "Top 10 wallets excluding identified pools: 54.4%. A few wallets could crash the price by selling.",
                "One wallet that isn't an identified pool holds 31%. It could crash the price alone.",
            ),
            texts,
        )
    }

    @Test
    fun `on a chain without holder data the holder list is not asked for and the card says why`() {
        val (report, client) = check("tron", tronUsdt, "tron-usdt", holders = false, coin = "tether" to "verdict/usdt-eth-coin.json")
        val facts = report.facts
        assertEquals("tron", facts.network)
        assertFalse(Coverage.of("tron").holders)
        // No top_holders request on this chain: info, token, pools, the main pool's page, the coin page, its tickers
        // and its 30 day chart. Then one try at each of the two daily lists.
        assertEquals(9, client.asked.size)
        assertTrue(client.asked.none { it.endsWith("/top_holders") })
        assertNull(facts.top10HolderPct)
        assertEquals("Top holders aren't in CoinGecko's data for this chain.", Coverage.holdersGap(facts))
        // The missing part is named as not run. It is never read as a pass or as zero.
        assertTrue(report.enoughData)
        assertEquals(
            "2 cautions and no red flags in 8 of 15 checks. Waived: pool money against market cap. Not run: top 10 wallets, biggest wallet, mint and freeze control, delisted while trading, developer wallet, supply growth and trading venues. No source: community reports.",
            report.headline,
        )
        assertEquals("Top holders aren't in CoinGecko's data for this chain.", report.reasons.single { it.check == Check.TOP10 }.text)
        assertEquals(ReasonTone.UNKNOWN, report.reasons.single { it.check == Check.BIGGEST_WALLET }.tone)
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
        assertTrue(judged.headline, judged.headline.startsWith("1 red flag in 2 of 15 checks. One is enough. Not run: top 10 wallets, biggest wallet,"))

        val nothing = VerdictRules.judge(TokenFacts("x", network = "eth"), now)
        assertFalse(nothing.enoughData)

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
