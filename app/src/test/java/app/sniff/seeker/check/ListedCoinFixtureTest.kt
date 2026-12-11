package app.sniff.seeker.check

import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three listed-coin checks, run by the app's own checker on whole responses saved from the live
 * proxy on 11 December 2026 at about 01:44 UTC (USDC on Solana at 01:49). Nothing under src/test/resources/live/checks was edited.
 */
class ListedCoinFixtureTest {
    private val now = Instant.parse("2026-12-11T01:45:00Z")

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/checks/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    /** [pool] is the token's main pool, the one whose page was saved. */
    private class Token(val prefix: String, val network: String, val address: String, val coinId: String, val pool: String)

    private val usdcEth = Token("usdc-eth", "eth", "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48", "usd-coin", "0x667701e51b4d1ca244f17c78f7ab8744b4c99f9b")
    private val usdcSolana = Token("usdc-solana", "solana", "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "usd-coin", "GCiMqrBydhwQgWq2G7JN1nXSqz71A3keEJmXyVmadS6h")
    private val bonk = Token("bonk", "solana", "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263", "bonk", "5zpyutJu9ee6jFymDGoK7F6S5Kczqtc9FomP3ueKuyA9")
    private val claudia = Token("claudia", "solana", "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM", "claudia-2", "Fe7bpDYCs74GqiCUF14HwgUMToPKV1d9mDYVX5BTohFr")

    /** Serves the saved files for every token, and the two reference lists, and records what was asked. */
    private inner class Saved(vararg val tokens: Token) : ProxyClient {
        val asked = mutableListOf<String>()

        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            synchronized(asked) { asked += path + if (query.isEmpty()) "" else "?" + query.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" } }
            val file = when (path) {
                "/api/coins/list" -> "inactive-coins.json".takeIf { query == mapOf("status" to "inactive") }
                "/api/exchanges" -> query["page"]?.toIntOrNull()?.takeIf { it in 1..4 }?.let { "exchanges-$it.json" }
                else -> tokens.firstNotNullOfOrNull { token -> fileFor(token, path) }
            }
            // Past the saved pages the live proxy answers with an empty list, as it did when these were saved.
            if (file == null && path == "/api/exchanges") return ProxyResponse(200, """{"exchanges":[]}""")
            return if (file == null) ProxyResponse(404, "{}") else ProxyResponse(200, live(file))
        }

        private fun fileFor(token: Token, path: String): String? {
            val base = "/api/onchain/networks/${token.network}/tokens/${token.address}"
            val coin = "/api/coins/${token.coinId}"
            return when {
                path == base -> "token"
                path == "$base/info" -> "info"
                path == "$base/pools" -> "pools"
                path == "$base/top_holders" -> "top_holders"
                path == "/api/onchain/networks/${token.network}/pools/${token.pool}" -> "pool"
                path == coin -> "coin"
                path == "$coin/tickers" -> "tickers"
                path == "$coin/market_chart" -> "chart"
                else -> null
            }?.let { "${token.prefix}-$it.json" }
        }
    }

    private fun check(checker: TokenChecker, token: Token): TokenReport =
        (runBlocking { checker.checkOn(token.network, token.address) } as CheckOutcome.Found).report

    private fun TokenReport.row(check: Check) = reasons.single { it.check == check }.let { "${it.tone}: ${it.text}" }

    private val implied = "That's implied from CoinGecko's market cap and price, not its official circulating supply."

    @Test
    fun `USDC on Ethereum runs 13 of 15 checks, and a broken DEX pool does not give it a venue caution`() {
        val report = check(TokenChecker(Saved(usdcEth), now = { now }), usdcEth)
        assertEquals("GOOD: CoinGecko still lists this coin. It isn't on its list of delisted coins.", report.row(Check.DELISTED))
        // 69.657B tokens at the first point, 69.650B at the last: down 0.01%.
        assertEquals(-0.011, report.facts.supplyTrend!!.changePct, 0.001)
        assertEquals(29, report.facts.supplyTrend!!.days)
        assertEquals("GOOD: Its supply is about the same as it was at the start of the last 29 days. $implied", report.row(Check.SUPPLY_GROWTH))
        // The ticker CoinGecko reports the most volume for is a DEX pool on AllBlue V3 that it marks both stale
        // and anomalous. This check used to take that as the top ticker and gave USDC a caution for it.
        // It is a pool, so it is skipped: the top exchange ticker is USDC/USDT on Binance, which is not marked.
        val first = org.json.JSONObject(live("usdc-eth-tickers.json")).getJSONArray("tickers").getJSONObject(0)
        assertEquals("AllBlue V3", first.getJSONObject("market").getString("name"))
        assertTrue(first.getBoolean("is_stale") && first.getBoolean("is_anomaly") && TokenParser.isContractAddress(first.getString("base")))
        val markets = report.facts.markets!!
        assertEquals(100, markets.tickerCount)
        assertEquals(TopTicker("Binance", stale = false, anomaly = false), markets.top)
        assertEquals(33.5, markets.lowRankVolumeUsd!! / markets.exchangeVolumeUsd!! * 100, 0.05)
        assertEquals(
            "GOOD: Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous. " +
                "66.5% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            report.row(Check.VENUES),
        )
        assertEquals(
            "NO_SOURCE: Sniff has no source for community reports. CoinGecko removed its community data in August 2026 and nothing replaced it, so this was not checked.",
            report.row(Check.COMMUNITY),
        )
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals(
            "1 caution and no red flags in 13 of 15 checks. Waived: pool money against market cap. " +
                "Not run: mint and freeze control and developer wallet. No source: community reports.",
            report.headline,
        )
    }

    @Test
    fun `USDC on Solana moves from 9 of 12 checks to 12 of 15, with what did not run still named`() {
        val report = check(TokenChecker(Saved(usdcSolana), now = { now }), usdcSolana)
        assertEquals(
            "2 cautions and no red flags in 12 of 15 checks. Waived: mint and freeze control, pool money against market cap and locked liquidity. " +
                "Not run: honeypot, price crash and developer wallet. No source: community reports.",
            report.headline,
        )
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals("GOOD: CoinGecko still lists this coin. It isn't on its list of delisted coins.", report.row(Check.DELISTED))
        assertEquals("GOOD: Its supply is about the same as it was at the start of the last 29 days. $implied", report.row(Check.SUPPLY_GROWTH))
        // No venue caution here either: the two cautions left are about who holds it.
        assertEquals(
            "GOOD: Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous. " +
                "66.5% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            report.row(Check.VENUES),
        )
        assertEquals(listOf(Check.TOP10, Check.BIGGEST_WALLET), report.reasons.filter { it.tone == ReasonTone.WARN }.map { it.check })
        // 15 checks and the one row that is not a check.
        assertEquals(16, report.reasons.size)
        assertEquals(1, report.reasons.count { it.tone == ReasonTone.NO_SOURCE })
        assertEquals(3, report.reasons.count { it.tone == ReasonTone.UNKNOWN })
    }

    @Test
    fun `Bonk on Solana has all three new checks run and come back clear`() {
        val report = check(TokenChecker(Saved(bonk), now = { now }), bonk)
        assertEquals("GOOD: CoinGecko still lists this coin. It isn't on its list of delisted coins.", report.row(Check.DELISTED))
        assertEquals("GOOD: Its supply is about the same as it was at the start of the last 29 days. $implied", report.row(Check.SUPPLY_GROWTH))
        assertEquals(
            "GOOD: Its biggest exchange ticker by volume, on BloFin, isn't marked stale or anomalous. 63% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            report.row(Check.VENUES),
        )
        // $14.5M on ranked exchanges, $5.4M of it outside the top 50. Bonk's own DEX pools are not in either number.
        assertEquals(14_490_514.0, report.facts.markets!!.exchangeVolumeUsd!!, 1.0)
        assertEquals(5_355_676.0, report.facts.markets!!.lowRankVolumeUsd!!, 1.0)
        assertTrue(report.headline, report.headline.contains("in 14 of 15 checks.") && report.headline.endsWith("Not run: honeypot. No source: community reports."))
        // The one red flag on this capture is the older locked-liquidity rule, not one of the new checks.
        assertEquals(listOf(Check.LOCKED), report.reasons.filter { it.tone == ReasonTone.BAD }.map { it.check })
    }

    @Test
    fun `Claudia on Solana, a small launchpad coin, has all three new checks run and come back clear`() {
        val report = check(TokenChecker(Saved(claudia), now = { now }), claudia)
        assertEquals("GOOD: CoinGecko still lists this coin. It isn't on its list of delisted coins.", report.row(Check.DELISTED))
        assertEquals("GOOD: Its supply shrank about 0.2% in the last 29 days. $implied", report.row(Check.SUPPLY_GROWTH))
        // 21 tickers. The pump and Meteora pools are DEX tickers and stay out of the venue ratio.
        assertEquals(21, report.facts.markets!!.tickerCount)
        assertEquals(
            "GOOD: Its biggest exchange ticker by volume, on LBank, isn't marked stale or anomalous. 72% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            report.row(Check.VENUES),
        )
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 15 of 16 checks. Not run: honeypot. No source: community reports.", report.headline)
    }

    @Test
    fun `the real exchange list ranks DEXes too, so a DEX ticker is told apart by its contract address pair`() {
        val ranks = (1..4).map { TokenParser.parseExchanges(live("exchanges-$it.json"))!! }.reduce { a, b -> a + b }
        assertEquals(897, ranks.size)
        // Raydium is a DEX and CoinGecko's exchange list gives it a trust rank all the same.
        assertTrue(ranks.containsKey("raydium2"))
        assertEquals(1, ranks["gdax"])
        // With every pair counted as an exchange pair, Claudia's ratio would swing on its own pools. They are left out:
        val all = org.json.JSONObject(live("claudia-tickers.json")).getJSONArray("tickers")
        val pairs = (0 until all.length()).map { all.getJSONObject(it) }
        val dex = pairs.filter { TokenParser.isContractAddress(it.optString("base")) || TokenParser.isContractAddress(it.optString("target")) }
        assertEquals(16, dex.size)
        assertEquals(21, pairs.size)
        assertTrue(dex.all { it.getJSONObject("market").getString("identifier") in ranks })
        val exchangeVolume = (pairs - dex.toSet()).sumOf { it.getJSONObject("converted_volume").getDouble("usd") }
        assertEquals(exchangeVolume, TokenParser.parseTickers(live("claudia-tickers.json"), ranks, 50)!!.exchangeVolumeUsd!!, 0.5)
    }

    @Test
    fun `three checks in a row fetch the two reference lists once, not once per check`() {
        val client = Saved(usdcEth, bonk, claudia)
        val checker = TokenChecker(client, now = { now })
        listOf(usdcEth, bonk, claudia, usdcEth).forEach { check(checker, it) }
        assertEquals(1, client.asked.count { it.startsWith("/api/coins/list") })
        // Four pages make the whole exchange list: the fourth is short, so no fifth is asked for.
        assertEquals((1..4).map { "/api/exchanges?page=$it" }, client.asked.filter { it.startsWith("/api/exchanges") })
        // Eight calls per check and nothing else.
        assertEquals(4 * 8 + 5, client.asked.size)
        assertEquals(38_690, TokenParser.parseCoinIds(live("inactive-coins.json"))!!.size)
    }
}
