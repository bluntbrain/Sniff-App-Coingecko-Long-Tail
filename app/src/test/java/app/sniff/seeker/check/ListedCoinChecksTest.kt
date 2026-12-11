package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every branch of the three checks that need a CoinGecko coin, and the community reports row. */
class ListedCoinChecksTest {
    private val now = Instant.parse("2026-12-11T02:00:00Z")

    private fun markets(exchange: Double? = 1_000_000.0, low: Double? = 100_000.0, top: TopTicker? = TopTicker("Binance", false, false)) =
        TickerMarkets(tickerCount = 10, top = top, exchangeVolumeUsd = exchange, lowRankVolumeUsd = low)

    /** A listed coin where all three checks run and come back clear. */
    private fun listed() = TokenFacts(
        address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU",
        symbol = "GDOG",
        coinId = "good-dog",
        listedOnCoinGecko = true,
        liquidityUsd = 500_000.0,
        volume24hUsd = 100_000.0,
        poolCount = 3,
        top10HolderPct = 20.0,
        topHolders = (1..10).map { Holder(it, "Wallet$it", null, 2.0) },
        honeypot = Honeypot.NO,
        mintAuthority = "no",
        freezeAuthority = "no",
        lockedLiquidityPct = 99.0,
        mainPoolAddress = "Pool1",
        priceChange24hPct = 1.0,
        marketCapUsd = 5_000_000.0,
        fdvUsd = 5_000_000.0,
        developerHoldingPct = 0.0,
        oldestPoolCreatedAt = now.minus(Duration.ofDays(90)),
        biggestPoolSharePct = 60.0,
        coinDelisted = false,
        supplyTrend = SupplyTrend(1_000.0, 1_000.0, 30),
        markets = markets(),
    )

    private fun unlisted() = listed().copy(
        coinId = null, listedOnCoinGecko = false, tickerSearch = TickerSearch(null),
        coinDelisted = null, supplyTrend = null, markets = null,
    )

    private fun judge(facts: TokenFacts) = VerdictRules.judge(facts, now)
    private fun TokenReport.of(check: Check) = reasons.single { it.check == check }

    // Delisted while still trading.

    @Test
    fun `a delisted coin that still trades is a red flag in its own row`() {
        val report = judge(listed().copy(coinDelisted = true, volume24hUsd = 42_000.0))
        assertEquals(ReasonTone.BAD, report.of(Check.DELISTED).tone)
        assertEquals("CoinGecko has delisted this coin, but about $42K of it still traded in the last day.", report.of(Check.DELISTED).text)
        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals("1 red flag in 15 of 15 checks. One is enough. No source: community reports.", report.headline)
        // It is not folded into the listing check: that row is still there and is not the red one.
        assertEquals(ReasonTone.GOOD, report.of(Check.TICKER).tone)
        assertFalse(report.of(Check.TICKER).text.contains("lists this contract"))
        // Any volume above zero counts.
        assertEquals(ReasonTone.BAD, judge(listed().copy(coinDelisted = true, volume24hUsd = 0.5)).of(Check.DELISTED).tone)
    }

    @Test
    fun `a coin that is not on the delisted list is clear`() {
        val row = judge(listed()).of(Check.DELISTED)
        assertEquals(ReasonTone.GOOD, row.tone)
        assertEquals("CoinGecko still lists this coin. It isn't on its list of delisted coins.", row.text)
    }

    @Test
    fun `delisted is not run, with the reason, when there is no coin or the list could not be read`() {
        val noCoin = judge(unlisted()).of(Check.DELISTED)
        assertEquals(ReasonTone.UNKNOWN, noCoin.tone)
        assertEquals("There's no CoinGecko coin behind this token, so it can't have been delisted.", noCoin.text)
        // Never listed and delisted are two facts: the ticker row answers the first one on its own.
        assertEquals("CoinGecko doesn't list this token, and no ranked coin uses its ticker.", judge(unlisted()).of(Check.TICKER).text)

        val noList = judge(listed().copy(coinDelisted = null)).of(Check.DELISTED)
        assertEquals(ReasonTone.UNKNOWN, noList.tone)
        assertEquals("Sniff couldn't read CoinGecko's list of delisted coins, so this check did not run.", noList.text)
    }

    @Test
    fun `delisted fails closed, a delisted coin is never clear whatever the volume says`() {
        val silent = judge(listed().copy(coinDelisted = true, volume24hUsd = 0.0)).of(Check.DELISTED)
        assertEquals(ReasonTone.WARN, silent.tone)
        assertEquals("CoinGecko has delisted this coin. Sniff saw no trading in it in the last day.", silent.text)
        val blind = judge(listed().copy(coinDelisted = true, volume24hUsd = null)).of(Check.DELISTED)
        assertEquals(ReasonTone.WARN, blind.tone)
        assertEquals("CoinGecko has delisted this coin. Sniff couldn't see whether it still trades.", blind.text)
        // And a list that was not read is not read as "still listed".
        assertTrue(judge(listed().copy(coinDelisted = null)).headline.contains("Not run: delisted while trading."))
    }

    // Supply up more than 10% in 30 days.

    private val implied = "That's implied from CoinGecko's market cap and price, not its official circulating supply."

    @Test
    fun `supply that grew more than 10 percent is a caution that says the number is implied`() {
        val report = judge(listed().copy(supplyTrend = SupplyTrend(1_000.0, 1_250.0, 30)))
        assertEquals(ReasonTone.WARN, report.of(Check.SUPPLY_GROWTH).tone)
        assertEquals(
            "Its supply grew about 25% in the last 30 days. New tokens water down everyone who holds it. $implied",
            report.of(Check.SUPPLY_GROWTH).text,
        )
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals("1 caution and no red flags in 15 of 15 checks. No source: community reports.", report.headline)
        assertEquals(ReasonTone.WARN, judge(listed().copy(supplyTrend = SupplyTrend(1_000.0, 1_100.1, 30))).of(Check.SUPPLY_GROWTH).tone)
    }

    @Test
    fun `supply that grew 10 percent or less, held or shrank is clear`() {
        fun row(last: Double, days: Long = 30) = judge(listed().copy(supplyTrend = SupplyTrend(1_000.0, last, days))).of(Check.SUPPLY_GROWTH)
        assertEquals(ReasonTone.GOOD, row(1_100.0).tone)
        assertEquals("Its supply grew about 10% in the last 30 days. $implied", row(1_100.0).text)
        assertEquals("Its supply shrank about 4% in the last 30 days. $implied", row(960.0).text)
        assertEquals("Its supply is about the same as it was at the start of the last 30 days. $implied", row(1_000.2).text)
        // A young coin's chart is shorter than 30 days, and the row says how long it really is.
        assertEquals("Its supply grew about 2% in the last 6 days. $implied", row(1_020.0, days = 6).text)
        assertTrue(listOf(1_100.0, 960.0, 1_000.2).all { row(it).tone == ReasonTone.GOOD })
    }

    @Test
    fun `supply growth is not run without a coin, without two usable points, or when the chart call fails`() {
        val noCoin = judge(unlisted()).of(Check.SUPPLY_GROWTH)
        assertEquals(ReasonTone.UNKNOWN, noCoin.tone)
        assertEquals("There's no CoinGecko coin behind this token, so there is no supply history to check.", noCoin.text)

        val thin = judge(listed().copy(supplyTrend = null)).of(Check.SUPPLY_GROWTH)
        assertEquals(ReasonTone.UNKNOWN, thin.tone)
        assertEquals(
            "CoinGecko's 30 day chart has fewer than two points with both a price and a market cap for this coin, so Sniff couldn't tell how its supply moved.",
            thin.text,
        )
        val failed = judge(listed().copy(supplyTrend = null, supplyChartUnreadable = true)).of(Check.SUPPLY_GROWTH)
        assertEquals(ReasonTone.UNKNOWN, failed.tone)
        assertEquals("Sniff couldn't read CoinGecko's 30 day chart for this coin, so this check did not run.", failed.text)
    }

    @Test
    fun `the chart reader fails closed, a point with no price or no market cap is never read as zero supply`() {
        fun chart(prices: String, caps: String) = TokenParser.parseSupplyTrend("""{"prices":[$prices],"market_caps":[$caps]}""")
        val day = 86_400_000L
        // Supply is market cap over price: 1000 / 2 = 500, then 1800 / 3 = 600.
        val trend = chart("[0,2],[${30 * day},3]", "[0,1000],[${30 * day},1800]")!!
        assertEquals(500.0, trend.firstSupply, 0.0)
        assertEquals(600.0, trend.lastSupply, 0.0)
        assertEquals(30, trend.days)
        assertEquals(20.0, trend.changePct, 1e-9)
        // A first point with a market cap of -1 or 0, as CoinGecko sends for a coin it has no supply for yet,
        // is skipped. The first usable point is used, not a made-up one.
        val skipped = chart("[0,2],[$day,2],[${2 * day},2]", "[0,-1],[$day,1000],[${2 * day},1100]")!!
        assertEquals(500.0, skipped.firstSupply, 0.0)
        assertEquals(1, skipped.days)
        assertEquals(10.0, skipped.changePct, 1e-6)
        // Fewer than two usable points: nothing to compare.
        assertNull(chart("[0,2],[$day,0]", "[0,1000],[$day,1000]"))
        assertNull(chart("[0,2],[$day,2]", "[0,0],[$day,1000]"))
        assertNull(chart("[0,null],[$day,2]", "[0,1000],[$day,1000]"))
        assertNull(chart("[0,2]", "[0,1000]"))
        assertNull(chart("", ""))
        // Points that do not line up in time are not paired.
        assertNull(chart("[0,2],[$day,2]", "[5,1000],[${day + 5},1000]"))
        assertNull(TokenParser.parseSupplyTrend("""{"prices":[[0,2]]}"""))
        assertNull(TokenParser.parseSupplyTrend("not json"))
        // And with no trend the row is not run, never clear.
        assertEquals(ReasonTone.UNKNOWN, judge(listed().copy(supplyTrend = null)).of(Check.SUPPLY_GROWTH).tone)
    }

    // Low trust-rank venues, or a stale or anomalous top ticker.

    @Test
    fun `more than half the exchange volume on low-rank venues is a caution`() {
        val report = judge(listed().copy(markets = markets(exchange = 1_000_000.0, low = 600_000.0)))
        assertEquals(ReasonTone.WARN, report.of(Check.VENUES).tone)
        assertEquals(
            "60% of its exchange volume is on venues outside CoinGecko's top 50 by trust rank. " +
                "Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous.",
            report.of(Check.VENUES).text,
        )
        assertEquals(Verdict.CAUTION, report.verdict)
    }

    @Test
    fun `a stale or anomalous top ticker is a caution on its own`() {
        fun row(stale: Boolean, anomaly: Boolean) = judge(listed().copy(markets = markets(top = TopTicker("Shady DEX", stale, anomaly)))).of(Check.VENUES)
        assertEquals(ReasonTone.WARN, row(true, false).tone)
        assertEquals(
            "CoinGecko marks its biggest exchange ticker by volume, on Shady DEX, as stale, so that volume may not be real. " +
                "90% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            row(true, false).text,
        )
        assertTrue(row(false, true).text.contains("as anomalous, so"))
        assertTrue(row(true, true).text.contains("as stale and anomalous, so"))
        assertEquals(ReasonTone.WARN, row(false, true).tone)
        // Both halves at once is still one caution, with both said.
        val both = judge(listed().copy(markets = markets(low = 900_000.0, top = TopTicker("Shady DEX", true, false)))).of(Check.VENUES)
        assertEquals(ReasonTone.WARN, both.tone)
        assertTrue(both.text.contains("as stale") && both.text.contains("90% of its exchange volume is on venues outside"))
    }

    @Test
    fun `half or less on low-rank venues and a clean top ticker is clear`() {
        val row = judge(listed()).of(Check.VENUES)
        assertEquals(ReasonTone.GOOD, row.tone)
        assertEquals(
            "Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous. 90% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            row.text,
        )
        // Exactly half is not "more than half".
        assertEquals(ReasonTone.GOOD, judge(listed().copy(markets = markets(low = 500_000.0))).of(Check.VENUES).tone)
        assertEquals(ReasonTone.WARN, judge(listed().copy(markets = markets(low = 500_001.0))).of(Check.VENUES).tone)
    }

    @Test
    fun `with no exchange volume the venue half is not run and the row says only the ticker half ran`() {
        val dexOnly = judge(listed().copy(markets = markets(exchange = 0.0, low = 0.0))).of(Check.VENUES)
        assertEquals(
            "Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous. " +
                "Only the ticker half of this check ran: CoinGecko shows no volume for it on an exchange it ranks, only DEX pools or unlisted venues.",
            dexOnly.text,
        )
        // The exchange list could not be read: same thing, with that reason.
        val noList = judge(listed().copy(markets = markets(exchange = null, low = null))).of(Check.VENUES)
        assertEquals(
            "Its biggest exchange ticker by volume, on Binance, isn't marked stale or anomalous. " +
                "Only the ticker half of this check ran: Sniff couldn't read CoinGecko's exchange list.",
            noList.text,
        )
        // The ticker half still fires when the venue half could not run.
        val stale = judge(listed().copy(markets = markets(exchange = 0.0, low = 0.0, top = TopTicker("Small Exchange", true, false)))).of(Check.VENUES)
        assertEquals(ReasonTone.WARN, stale.tone)
        assertTrue(stale.text.endsWith("only DEX pools or unlisted venues."))
    }

    @Test
    fun `the whole venue row is not run without a coin, without tickers, or with no ticker that has volume`() {
        val noCoin = judge(unlisted()).of(Check.VENUES)
        assertEquals(ReasonTone.UNKNOWN, noCoin.tone)
        assertEquals("There's no CoinGecko coin behind this token, so it has no exchange tickers to check.", noCoin.text)
        val failed = judge(listed().copy(markets = null)).of(Check.VENUES)
        assertEquals(ReasonTone.UNKNOWN, failed.tone)
        assertEquals("Sniff couldn't read CoinGecko's tickers for this coin, so this check did not run.", failed.text)
        val empty = judge(listed().copy(markets = TickerMarkets(0, null, 0.0, 0.0))).of(Check.VENUES)
        assertEquals(ReasonTone.UNKNOWN, empty.tone)
        assertEquals("CoinGecko shows no ticker with any volume for this coin, so there was nothing to check.", empty.text)
        // Every ticker is a DEX pool: there is no exchange ticker to look at, so the row is not run, never clear.
        val dexOnly = judge(listed().copy(markets = TickerMarkets(7, null, 0.0, 0.0))).of(Check.VENUES)
        assertEquals(ReasonTone.UNKNOWN, dexOnly.tone)
        assertEquals(
            "CoinGecko shows no exchange ticker with any volume for this coin, only DEX pools, so there was nothing to check here. The pool checks cover those.",
            dexOnly.text,
        )
    }

    private fun ticker(
        market: String?,
        usd: Any?,
        base: String = "GDOG",
        target: String = "USDT",
        stale: Any? = false,
        anomaly: Any? = false,
    ) = """{"base":"$base","target":"$target","market":${if (market == null) "null" else """{"identifier":"$market","name":"${market.uppercase()}"}"""},""" +
        """"converted_volume":{"usd":$usd},"trust_score":null,"is_stale":$stale,"is_anomaly":$anomaly}"""

    private fun parse(vararg tickers: String, ranks: Map<String, Int?>? = mapOf("big" to 1, "edge" to 50, "small" to 51, "unranked" to null, "dex" to 30)) =
        TokenParser.parseTickers("""{"tickers":[${tickers.joinToString(",")}]}""", ranks, VerdictRules.LOW_RANK_ABOVE)!!

    @Test
    fun `the ticker reader ranks venues at the line, counts an unranked exchange as low, and leaves DEX and unknown venues out`() {
        val solana = "7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump"
        val evm = "0XA0B86991C6218B36C1D19D4A2E9EB0CE3606EB48"
        val read = parse(
            ticker("big", 100),
            ticker("edge", 50),                               // rank 50 is inside the top 50
            ticker("small", 30),                              // rank 51 is outside
            ticker("unranked", 20),                           // no rank counts as outside
            ticker("dex", 5_000, base = solana, target = "SO11111111111111111111111111111111111111112"),
            ticker("dex", 4_000, base = evm, target = "USDT"),
            ticker("nowhere", 900),                           // not in CoinGecko's exchange list at all
            ticker(null, 800),
        )
        assertEquals(8, read.tickerCount)
        assertEquals(200.0, read.exchangeVolumeUsd!!, 0.0)
        assertEquals(50.0, read.lowRankVolumeUsd!!, 0.0)
        // The top ticker is the biggest exchange pair. The DEX pools are far bigger and are not it.
        assertEquals(TopTicker("NOWHERE", stale = false, anomaly = false), read.top)
        assertTrue(TokenParser.isContractAddress(solana) && TokenParser.isContractAddress(evm))
        assertFalse(TokenParser.isContractAddress("1000000MOGCOIN") || TokenParser.isContractAddress(null))
    }

    private val pool = "7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump"

    @Test
    fun `an exchange ticker that is stale or anomalous still fires the caution`() {
        for ((stale, anomaly) in listOf(true to false, false to true, true to true)) {
            val read = parse(ticker("big", 900, stale = stale, anomaly = anomaly), ticker("edge", 100), ticker("dex", 50, base = pool))
            assertEquals(TopTicker("BIG", stale, anomaly), read.top)
            val row = judge(listed().copy(markets = read)).of(Check.VENUES)
            assertEquals(ReasonTone.WARN, row.tone)
            assertTrue(row.text, row.text.startsWith("CoinGecko marks its biggest exchange ticker by volume, on BIG, as "))
        }
    }

    @Test
    fun `the same token reads clear when its only stale or anomalous ticker is a DEX pool`() {
        // The broken pool reports far more volume than every exchange put together, as USDC's did.
        val read = parse(
            ticker("dex", 409_848_839_778_353L, base = pool, target = "0XB97EF9EF8734C71904D8002F8B6BC66DD9C48A6E", stale = true, anomaly = true),
            ticker("big", 900),
            ticker("edge", 100),
        )
        assertEquals(TopTicker("BIG", stale = false, anomaly = false), read.top)
        assertEquals(1_000.0, read.exchangeVolumeUsd!!, 0.0)
        val report = judge(listed().copy(markets = read))
        assertEquals(ReasonTone.GOOD, report.of(Check.VENUES).tone)
        assertEquals(
            "Its biggest exchange ticker by volume, on BIG, isn't marked stale or anomalous. 100% of its exchange volume is on venues in CoinGecko's top 50 by trust rank.",
            report.of(Check.VENUES).text,
        )
        assertEquals(Verdict.PASS, report.verdict)
        // A contract address on either side of the pair is enough to make it a pool.
        assertEquals("BIG", parse(ticker("dex", 5_000, target = pool, stale = true), ticker("big", 900)).top!!.market)
        // With nothing but pools there is no exchange ticker at all, and the row is not run.
        val onlyPools = parse(ticker("dex", 5_000, base = pool, stale = true))
        assertNull(onlyPools.top)
        assertEquals(1, onlyPools.tickerCount)
        assertEquals(ReasonTone.UNKNOWN, judge(listed().copy(markets = onlyPools)).of(Check.VENUES).tone)
    }

    @Test
    fun `the ticker reader fails closed on missing data`() {
        // No exchange list: nothing is ranked, and the totals are unknown, not zero.
        val noList = parse(ticker("big", 100), ranks = null)
        assertNull(noList.exchangeVolumeUsd)
        assertNull(noList.lowRankVolumeUsd)
        assertEquals("BIG", noList.top!!.market)
        // A ticker with no usable volume is counted but adds nothing and cannot be the top one.
        val odd = parse(ticker("big", "null", stale = true), ticker("big", "\"lots\"", stale = true), ticker("small", -5, stale = true), ticker("edge", 10))
        assertEquals(4, odd.tickerCount)
        assertEquals(TopTicker("EDGE", stale = false, anomaly = false), odd.top)
        assertEquals(10.0, odd.exchangeVolumeUsd!!, 0.0)
        // Only a real true is a flag. Null or a word is not read as stale, and not as fresh either: it is just not a flag.
        assertEquals(TopTicker("BIG", stale = false, anomaly = true), parse(ticker("big", 10, stale = "null", anomaly = true)).top)
        assertEquals(TopTicker("BIG", stale = false, anomaly = false), parse(ticker("big", 10, stale = "\"yes\"")).top)
        // Tickers with no volume at all: no top ticker, so the rule does not run.
        assertNull(parse(ticker("big", 0)).top)
        assertNull(parse().top)
        assertNull(TokenParser.parseTickers("""{"name":"x"}""", emptyMap(), 50))
        assertNull(TokenParser.parseTickers("nope", emptyMap(), 50))
        // An empty exchange list is a list: every venue is unknown to it, so there is no exchange volume.
        assertEquals(0.0, parse(ticker("big", 100), ranks = emptyMap()).exchangeVolumeUsd!!, 0.0)
    }

    @Test
    fun `the reference readers take only well-formed entries`() {
        assertEquals(setOf("a-coin", "b"), TokenParser.parseCoinIds("""{"ids":["a-coin","b","",7,null]}"""))
        assertNull(TokenParser.parseCoinIds("""{"coins":[]}"""))
        assertNull(TokenParser.parseCoinIds("oops"))
        assertEquals(
            mapOf("binance" to 4, "tiny" to null, "zero" to null),
            TokenParser.parseExchanges("""{"exchanges":[{"id":"binance","trust_score_rank":4},{"id":"tiny","trust_score_rank":null},{"id":"zero","trust_score_rank":0},{"name":"no id"}]}"""),
        )
        assertNull(TokenParser.parseExchanges("""{"data":[]}"""))
    }

    // Community reports.

    @Test
    fun `community reports is always there as no source, and is never counted as a check`() {
        for (facts in listOf(listed(), unlisted(), listed().copy(coinDelisted = true), TokenFacts(address = "x"))) {
            val report = judge(facts)
            val row = report.of(Check.COMMUNITY)
            assertEquals(ReasonTone.NO_SOURCE, row.tone)
            assertEquals(VerdictRules.NO_COMMUNITY_SOURCE, row.text)
            assertTrue(report.headline, report.headline.endsWith(" No source: community reports."))
            // The count in the headline is the other rows only.
            val checks = report.reasons.filter { it.tone != ReasonTone.NO_SOURCE }
            val ran = checks.count { it.tone != ReasonTone.UNKNOWN }
            assertTrue(report.headline, report.headline.contains("$ran of ${checks.size} checks"))
            assertFalse(report.headline.substringBefore(" No source:").contains("community"))
        }
        assertEquals("No red flags in 15 of 15 checks. No source: community reports.", judge(listed()).headline)
        // A token with no coin behind it: the three listed-coin checks are named as not run, 12 of 15.
        assertEquals(
            "No red flags in 12 of 15 checks. Not run: delisted while trading, supply growth and trading venues. No source: community reports.",
            judge(unlisted()).headline,
        )
        assertTrue(VerdictRules.NO_COMMUNITY_SOURCE.contains("removed its community data in August 2026"))
    }
}
