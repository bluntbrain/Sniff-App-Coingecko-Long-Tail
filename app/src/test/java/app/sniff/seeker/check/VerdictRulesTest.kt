package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictRulesTest {
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private val pool = "Pool1111111111111111111111111111111111111111"
    private val dev = "Dev11111111111111111111111111111111111111111"

    /** Nine ordinary wallets and one trading pool in the top 10. */
    private fun holders(
        poolPct: Double = 6.0,
        walletPct: Double = 2.0,
        poolLabel: String? = "LP",
        /** The share and address of the wallet ranked second, when it should stand out. */
        secondPct: Double = walletPct,
        second: String = "Wallet2",
    ) = listOf(Holder(1, pool, poolLabel, poolPct), Holder(2, second, null, secondPct)) +
        (3..10).map { Holder(it, "Wallet$it", null, walletPct) }

    /** A token where every check runs and comes back clear. */
    private fun healthy() = TokenFacts(
        address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU",
        name = "Good Dog",
        symbol = "GDOG",
        listedOnCoinGecko = true,
        coinId = "good-dog",
        liquidityUsd = 500_000.0,
        volume24hUsd = 100_000.0,
        poolCount = 3,
        oldestPoolCreatedAt = now.minus(Duration.ofDays(60)),
        priceChange24hPct = -3.0,
        poolVolume24hUsd = 80_000.0,
        top10HolderPct = 24.0,
        topHolders = holders(),
        marketCapUsd = 5_000_000.0,
        fdvUsd = 5_000_000.0,
        honeypot = Honeypot.NO,
        mintAuthority = "no",
        freezeAuthority = "no",
        developerAddress = dev,
        developerHoldingPct = 0.0,
        poolAddresses = setOf(pool),
        mainPoolAddress = pool,
        biggestPoolSharePct = 60.0,
        lockedLiquidityPct = 99.0,
        coinDelisted = false,
        supplyTrend = SupplyTrend(firstSupply = 1_000_000_000.0, lastSupply = 1_000_000_000.0, days = 30),
        markets = TickerMarkets(tickerCount = 12, top = TopTicker("Binance", stale = false, anomaly = false), exchangeVolumeUsd = 1_000_000.0, lowRankVolumeUsd = 100_000.0),
    )

    /** The rows that are checks. The community reports row has no source and is not one. */
    private val TokenReport.checks get() = reasons.filter { it.tone != ReasonTone.NO_SOURCE }

    private fun judge(facts: TokenFacts) = VerdictRules.judge(facts, now)
    private fun TokenReport.of(check: Check) = reasons.single { it.check == check }

    @Test
    fun `everything clear is a pass that says how many checks ran`() {
        val report = judge(healthy())
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 15 of 15 checks. No source: community reports.", report.headline)
        assertEquals(15, report.checks.size)
        assertTrue(report.checks.all { it.tone == ReasonTone.GOOD })
    }

    @Test
    fun `no wording anywhere says looks normal or safe`() {
        val texts = listOf(healthy(), healthy().copy(honeypot = Honeypot.YES), healthy().copy(lockedLiquidityPct = null))
            .map(::judge).flatMap { r -> r.reasons.map { it.text } + r.headline + r.notes }
        assertTrue(texts.none { it.contains("looks normal", ignoreCase = true) || Regex("\\bsafe\\b").containsMatchIn(it) })
    }

    @Test
    fun `a pass names the checks that did not run`() {
        val report = judge(healthy().copy(honeypot = Honeypot.UNKNOWN, marketCapUsd = null))
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals(
            "No red flags in 12 of 15 checks. Not run: honeypot, pool money against market cap and supply in circulation. No source: community reports.",
            report.headline,
        )
    }

    @Test
    fun `honeypot unknown is not a no`() {
        val report = judge(healthy().copy(honeypot = Honeypot.UNKNOWN))
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.HONEYPOT).tone)
        assertEquals("CoinGecko has no honeypot result for this token.", report.of(Check.HONEYPOT).text)
        // The same when the field is missing altogether.
        assertEquals(ReasonTone.UNKNOWN, judge(healthy().copy(honeypot = null)).of(Check.HONEYPOT).tone)
    }

    @Test
    fun `honeypot unknown with no mint or freeze data is a caution`() {
        val report = judge(healthy().copy(honeypot = Honeypot.UNKNOWN, mintAuthority = null, freezeAuthority = null))
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals(ReasonTone.WARN, report.of(Check.HONEYPOT).tone)
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.AUTHORITIES).tone)
    }

    @Test
    fun `any single red flag is danger with everything else clear`() {
        val reds = listOf(
            healthy().copy(honeypot = Honeypot.YES),
            healthy().copy(mintAuthority = "yes"),
            healthy().copy(freezeAuthority = "9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM"),
            healthy().copy(topHolders = holders(walletPct = 5.7)),
            healthy().copy(topHolders = holders(secondPct = 31.0)),
            healthy().copy(liquidityUsd = 9_999.0, marketCapUsd = 100_000.0, fdvUsd = 100_000.0),
            healthy().copy(liquidityUsd = 200_000.0, marketCapUsd = 30_000_000.0, fdvUsd = 30_000_000.0),
            healthy().copy(lockedLiquidityPct = 0.0),
            healthy().copy(priceChange24hPct = -55.0),
            healthy().copy(coinDelisted = true),
        )
        reds.forEach { facts ->
            val report = judge(facts)
            assertEquals(Verdict.DANGER, report.verdict)
            assertEquals(1, report.reasons.count { it.tone == ReasonTone.BAD })
            assertTrue(report.reasons.none { it.tone == ReasonTone.UNKNOWN })
            assertEquals(ReasonTone.BAD, report.reasons.first().tone)
            assertTrue(report.headline, report.headline.startsWith("1 red flag in 15 of 15 checks. One is enough."))
        }
        // A copied ticker is a red flag too. That token has no CoinGecko coin, so the three listed-coin checks do not run on it.
        val copied = judge(healthy().copy(coinId = null, listedOnCoinGecko = false, tickerSearch = TickerSearch(ListedCoin("good-dog", "Good Dog", 80))))
        assertEquals(Verdict.DANGER, copied.verdict)
        assertEquals(listOf(Check.TICKER), copied.reasons.filter { it.tone == ReasonTone.BAD }.map { it.check })
        assertTrue(copied.headline, copied.headline.startsWith("1 red flag in 12 of 15 checks. One is enough."))
    }

    @Test
    fun `pools are taken out before the top 10 is added up`() {
        // A pool with 40% and nine wallets with 2% each: 58% raw, 18% once the pool is out.
        val facts = healthy().copy(top10HolderPct = 58.0, topHolders = holders(poolPct = 40.0))
        val report = judge(facts)
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("Top 10 wallets excluding identified pools: 18%. It's fairly spread out.", report.of(Check.TOP10).text)
        assertEquals("The biggest wallet that isn't an identified pool holds 2%.", report.of(Check.BIGGEST_WALLET).text)

        // The pool is found by its address in the pool list too, without CoinGecko's label.
        assertEquals(Verdict.PASS, judge(facts.copy(topHolders = holders(poolPct = 40.0, poolLabel = null))).verdict)

        // The same wallet when nothing says it is a pool counts in full.
        val unknownWallet = judge(facts.copy(topHolders = holders(poolPct = 40.0, poolLabel = null), poolAddresses = emptySet()))
        assertEquals(Verdict.DANGER, unknownWallet.verdict)
        assertEquals(
            "Top 10 wallets excluding identified pools: 58%. A few wallets could crash the price by selling.",
            unknownWallet.of(Check.TOP10).text,
        )
        assertEquals(
            "One wallet that isn't an identified pool holds 40%. It could crash the price alone.",
            unknownWallet.of(Check.BIGGEST_WALLET).text,
        )
    }

    @Test
    fun `concentration bands`() {
        fun top10(walletPct: Double) = judge(healthy().copy(topHolders = holders(walletPct = walletPct))).of(Check.TOP10).tone
        assertEquals(ReasonTone.GOOD, top10(2.7)) // 24.3
        assertEquals(ReasonTone.WARN, top10(2.8)) // 25.2
        assertEquals(ReasonTone.WARN, top10(5.5)) // 49.5
        assertEquals(ReasonTone.BAD, top10(5.6)) // 50.4

        fun biggest(pct: Double) =
            judge(healthy().copy(topHolders = holders(walletPct = 1.0, secondPct = pct))).of(Check.BIGGEST_WALLET).tone
        assertEquals(ReasonTone.GOOD, biggest(14.9))
        assertEquals(ReasonTone.WARN, biggest(15.0))
        assertEquals(ReasonTone.WARN, biggest(30.0))
        assertEquals(ReasonTone.BAD, biggest(30.1))
    }

    @Test
    fun `the caveat about exchange and team wallets is always given with a concentration number`() {
        assertTrue(judge(healthy()).notes.contains("Exchange and team wallets can't be excluded on Solana, so they are still counted."))
        assertTrue(judge(healthy().copy(network = "eth")).notes.contains("Exchange and team wallets can't be excluded, so they are still counted."))
    }

    @Test
    fun `no holders object at all is never a pass and never a zero`() {
        val report = judge(healthy().copy(top10HolderPct = null, topHolders = emptyList(), holderCount = null))
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.TOP10).tone)
        assertEquals("CoinGecko has no holder data for this token.", report.of(Check.TOP10).text)
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.BIGGEST_WALLET).tone)
        assertEquals(
            "Not a pass: a main check could not run. 13 of 15 checks ran. Not run: top 10 wallets and biggest wallet. No source: community reports.",
            report.headline,
        )
        assertFalse(report.of(Check.TOP10).text.any { it.isDigit() })
        assertFalse(report.of(Check.BIGGEST_WALLET).text.any { it.isDigit() })
    }

    @Test
    fun `a top 10 number with no wallet list cannot have its pools taken out`() {
        val big = judge(healthy().copy(top10HolderPct = 60.0, topHolders = emptyList()))
        assertEquals(Verdict.CAUTION, big.verdict)
        assertEquals(
            "The 10 biggest wallets hold 60%, pools included. Sniff couldn't tell the pools apart, so this check did not run.",
            big.of(Check.TOP10).text,
        )
        // Pools only add to the number, so a small one is small either way. The biggest wallet is still unknown.
        val small = judge(healthy().copy(top10HolderPct = 20.0, topHolders = emptyList()))
        assertEquals(ReasonTone.GOOD, small.of(Check.TOP10).tone)
        assertEquals(Verdict.CAUTION, small.verdict)
    }

    @Test
    fun `pool money under 10k is a red flag and no pool at all is too`() {
        val thin = judge(healthy().copy(liquidityUsd = 9_999.0, marketCapUsd = null))
        assertEquals("Only about $10K sits in its trading pools. Selling could be hard.", thin.of(Check.LIQUIDITY).text)
        assertEquals(Verdict.DANGER, thin.verdict)
        val none = judge(healthy().copy(liquidityUsd = null, poolCount = 0, marketCapUsd = null))
        assertEquals(ReasonTone.BAD, none.of(Check.LIQUIDITY).tone)
        val unknown = judge(healthy().copy(liquidityUsd = null, poolCount = null))
        assertEquals(ReasonTone.UNKNOWN, unknown.of(Check.LIQUIDITY).tone)
        assertEquals(Verdict.CAUTION, unknown.verdict)
    }

    @Test
    fun `pool money under 2 percent of market cap is a red flag`() {
        val report = judge(healthy().copy(liquidityUsd = 200_000.0, marketCapUsd = 30_000_000.0, fdvUsd = 30_000_000.0))
        assertEquals(
            "Its pools hold about $200K, only 0.7% of its $30M market cap. Holders couldn't sell much without moving the price.",
            report.of(Check.LIQUIDITY_VS_CAP).text,
        )
        assertEquals(ReasonTone.GOOD, judge(healthy().copy(marketCapUsd = 25_000_000.0)).of(Check.LIQUIDITY_VS_CAP).tone)
    }

    @Test
    fun `a big listed token is not marked down for small pools next to its market cap`() {
        val big = healthy().copy(
            liquidityUsd = 300_000_000.0,
            marketCapUsd = 170_000_000_000.0,
            fdvUsd = 170_000_000_000.0,
            coinPage = CoinPage(rank = 3, categories = listOf("Meme")),
        )
        val report = judge(big)
        assertEquals(Verdict.PASS, report.verdict)
        // Waived is its own state: not a red flag, and not one of the clear checks either.
        assertEquals(ReasonTone.WAIVED, report.of(Check.LIQUIDITY_VS_CAP).tone)
        assertEquals(
            "Its pools hold about \$300M, 0.2% of its \$170B market cap. CoinGecko ranks this coin #3 by market cap. " +
                "A coin that big trades mostly on exchanges, so this isn't counted as a red flag.",
            report.of(Check.LIQUIDITY_VS_CAP).text,
        )
        assertEquals("No red flags in 15 of 15 checks. Waived: pool money against market cap. No source: community reports.", report.headline)
        assertEquals(14, report.reasons.count { it.tone == ReasonTone.GOOD })

        // The line is CoinGecko's top 200 by market cap. Rank 200 is in, 201 is out.
        fun ranked(rank: Int?) = judge(big.copy(coinPage = CoinPage(rank, emptyList()))).of(Check.LIQUIDITY_VS_CAP).tone
        assertEquals(ReasonTone.WAIVED, ranked(1))
        assertEquals(ReasonTone.WAIVED, ranked(200))
        assertEquals(ReasonTone.BAD, ranked(201))
        assertEquals(ReasonTone.BAD, ranked(2024))
        // No rank, or no coin page at all, is not a rank inside the line. The red flag fires.
        assertEquals(ReasonTone.BAD, ranked(null))
        assertEquals(ReasonTone.BAD, judge(big.copy(coinPage = null)).of(Check.LIQUIDITY_VS_CAP).tone)
        assertFalse(VerdictRules.isBigListed(big.copy(coinPage = null)))
        assertEquals(Verdict.DANGER, judge(big.copy(coinPage = null)).verdict)

        // Every part of the signal must be known to be true. Without them the red flag fires as for any token.
        val unlisted = big.copy(coinId = null, listedOnCoinGecko = false, tickerSearch = TickerSearch(null))
        assertEquals(ReasonTone.BAD, judge(unlisted).of(Check.LIQUIDITY_VS_CAP).tone)
        val listingUnknown = big.copy(coinId = null, listedOnCoinGecko = null)
        assertFalse(VerdictRules.isBigListed(listingUnknown))
        assertEquals(ReasonTone.BAD, judge(listingUnknown).of(Check.LIQUIDITY_VS_CAP).tone)
        assertEquals(ReasonTone.BAD, judge(big.copy(liquidityUsd = 249_999.0)).of(Check.LIQUIDITY_VS_CAP).tone)

        // With no pool money figure or no market cap there is no ratio: the check is named as not run.
        // That is neither a red flag nor an exemption, and missing pool money alone stops a pass.
        val noLiquidity = judge(big.copy(liquidityUsd = null))
        assertFalse(VerdictRules.isBigListed(big.copy(liquidityUsd = null)))
        assertEquals(ReasonTone.UNKNOWN, noLiquidity.of(Check.LIQUIDITY_VS_CAP).tone)
        assertEquals(Verdict.CAUTION, noLiquidity.verdict)
        val noCap = judge(big.copy(marketCapUsd = null))
        assertEquals(ReasonTone.UNKNOWN, noCap.of(Check.LIQUIDITY_VS_CAP).tone)
        assertTrue(noCap.headline.contains("pool money against market cap"))

        // It excuses that one comparison and nothing else.
        assertEquals(Verdict.DANGER, judge(big.copy(topHolders = holders(secondPct = 31.0))).verdict)
        assertEquals(Verdict.DANGER, judge(big.copy(honeypot = Honeypot.YES)).verdict)
        assertEquals(Verdict.DANGER, judge(big.copy(mintAuthority = "yes")).verdict)
        assertEquals(Verdict.DANGER, judge(big.copy(lockedLiquidityPct = 0.0)).verdict)
        assertEquals(Verdict.CAUTION, judge(big.copy(oldestPoolCreatedAt = now.minus(Duration.ofHours(5)))).verdict)
    }

    @Test
    fun `mint and freeze control on a coin CoinGecko classes as a stablecoin is waived, and on anything else is a red flag`() {
        val stable = CoinPage(rank = 4, categories = listOf("Stablecoins", "USD Stablecoin"))
        val both = judge(healthy().copy(mintAuthority = "Issuer1", freezeAuthority = "Issuer1", coinPage = stable))
        assertEquals(ReasonTone.WAIVED, both.of(Check.AUTHORITIES).tone)
        assertEquals(
            "Its issuer can mint new tokens and freeze holders' tokens. CoinGecko classes this coin as a stablecoin, " +
                "where that is by design, so it isn't counted as a red flag.",
            both.of(Check.AUTHORITIES).text,
        )
        assertEquals(Verdict.PASS, both.verdict)
        assertEquals("No red flags in 15 of 15 checks. Waived: mint and freeze control. No source: community reports.", both.headline)
        assertTrue(judge(healthy().copy(mintAuthority = "Issuer1", coinPage = stable)).of(Check.AUTHORITIES).text.startsWith("Its issuer can mint new tokens."))
        assertTrue(judge(healthy().copy(freezeAuthority = "Issuer1", coinPage = stable)).of(Check.AUTHORITIES).text.startsWith("Its issuer can freeze holders' tokens."))

        // Only CoinGecko's own "Stablecoins" category counts. A name, a ticker or a near-miss category does not.
        val named = healthy().copy(name = "USD Stable Coin", symbol = "USDC", mintAuthority = "Issuer1", freezeAuthority = "Issuer1")
        for (page in listOf(null, CoinPage(4, emptyList()), CoinPage(4, listOf("USD Stablecoin")), CoinPage(4, listOf("stablecoins")), CoinPage(4, listOf("Meme")))) {
            val report = judge(named.copy(coinPage = page))
            assertEquals(ReasonTone.BAD, report.of(Check.AUTHORITIES).tone)
            assertEquals(Verdict.DANGER, report.verdict)
        }

        // A stablecoin nobody can mint or freeze is simply clear, and the waiver excuses nothing else.
        assertEquals(ReasonTone.GOOD, judge(healthy().copy(coinPage = stable)).of(Check.AUTHORITIES).tone)
        val risky = healthy().copy(mintAuthority = "Issuer1", coinPage = stable)
        assertEquals(Verdict.DANGER, judge(risky.copy(honeypot = Honeypot.YES)).verdict)
        assertEquals(Verdict.DANGER, judge(risky.copy(liquidityUsd = 5_000.0)).verdict)
        // Rank 4 with $500K in pools is a top-ranked stablecoin, so unlocked liquidity is waived for it too.
        assertEquals(ReasonTone.WAIVED, judge(risky.copy(lockedLiquidityPct = 0.0)).of(Check.LOCKED).tone)
        assertEquals(Verdict.DANGER, judge(risky.copy(topHolders = holders(secondPct = 31.0))).verdict)
    }

    @Test
    fun `unlocked liquidity is waived only for a stablecoin in CoinGecko's top 200, and is a red flag for everything else`() {
        val stable = listOf("Stablecoins")
        val usd = healthy().copy(liquidityUsd = 300_000_000.0, lockedLiquidityPct = 0.0, coinPage = CoinPage(4, stable))
        val report = judge(usd)
        assertEquals(ReasonTone.WAIVED, report.of(Check.LOCKED).tone)
        assertEquals(
            "None of the liquidity in its main pool is locked. CoinGecko classes this coin as a stablecoin and ranks it #4 by market cap. " +
                "A stablecoin that big is traded by many market makers who don't lock their liquidity, so this isn't counted as a red flag.",
            report.of(Check.LOCKED).text,
        )
        assertEquals(Verdict.PASS, report.verdict)
        assertEquals("No red flags in 15 of 15 checks. Waived: locked liquidity. No source: community reports.", report.headline)

        fun locked(facts: TokenFacts) = judge(facts).of(Check.LOCKED).tone
        // The same top 200 line as the market cap ratio.
        assertEquals(ReasonTone.WAIVED, locked(usd.copy(coinPage = CoinPage(200, stable))))
        assertEquals(ReasonTone.BAD, locked(usd.copy(coinPage = CoinPage(201, stable))))
        // A top 200 coin that is not a stablecoin, a stablecoin with no rank, and no coin page at all.
        assertEquals(ReasonTone.BAD, locked(usd.copy(coinPage = CoinPage(4, listOf("Meme")))))
        assertEquals(ReasonTone.BAD, locked(usd.copy(coinPage = CoinPage(null, stable))))
        assertEquals(ReasonTone.BAD, locked(usd.copy(coinPage = null)))
        assertEquals(Verdict.DANGER, judge(usd.copy(coinPage = null)).verdict)
        // Not listed, pools under the floor, or no pool money figure: not big, so nothing is waived.
        assertEquals(ReasonTone.BAD, locked(usd.copy(coinId = null)))
        assertEquals(ReasonTone.BAD, locked(usd.copy(liquidityUsd = 249_999.0)))
        assertEquals(ReasonTone.BAD, locked(usd.copy(liquidityUsd = null)))
        // The cautions are not waived: partly locked or unknown stays a caution.
        assertEquals(ReasonTone.WARN, locked(usd.copy(lockedLiquidityPct = 40.0)))
        assertEquals(ReasonTone.WARN, locked(usd.copy(lockedLiquidityPct = null)))
        // And it excuses nothing else.
        assertEquals(Verdict.DANGER, judge(usd.copy(honeypot = Honeypot.YES)).verdict)
        assertEquals(Verdict.DANGER, judge(usd.copy(topHolders = holders(secondPct = 31.0))).verdict)
    }

    @Test
    fun `a missing market cap is not zero`() {
        val report = judge(healthy().copy(marketCapUsd = null))
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.LIQUIDITY_VS_CAP).tone)
        assertEquals(ReasonTone.UNKNOWN, report.of(Check.SUPPLY).tone)
        assertEquals(Verdict.PASS, report.verdict)
        assertTrue(report.headline, report.headline.contains("Not run: pool money against market cap and supply in circulation."))
    }

    @Test
    fun `locked liquidity`() {
        fun locked(pct: Double?, unreadable: Boolean = false) =
            judge(healthy().copy(lockedLiquidityPct = pct, mainPoolUnreadable = unreadable)).of(Check.LOCKED)
        assertEquals(ReasonTone.BAD, locked(0.0).tone)
        assertEquals("None of the liquidity in its main pool is locked. Whoever added it can take it out.", locked(0.0).text)
        assertEquals(ReasonTone.WARN, locked(null).tone)
        assertEquals("CoinGecko doesn't say whether the liquidity in its main pool is locked.", locked(null).text)
        // A pool page that came back 404 is the same caution, said plainly.
        assertEquals("Sniff couldn't read its main pool, so it doesn't know if the liquidity is locked.", locked(null, unreadable = true).text)
        assertEquals(ReasonTone.WARN, locked(70.0).tone)
        assertEquals(ReasonTone.WARN, locked(20.0).tone)
        assertEquals(ReasonTone.GOOD, locked(90.0).tone)
    }

    @Test
    fun `a 50 percent fall is a red flag only on real volume`() {
        val real = judge(healthy().copy(priceChange24hPct = -62.0)).of(Check.PRICE)
        assertEquals(ReasonTone.BAD, real.tone)
        assertEquals("Its price fell about 62% in the last day, on about $80K of trading.", real.text)
        val thin = judge(healthy().copy(priceChange24hPct = -62.0, poolVolume24hUsd = 900.0)).of(Check.PRICE)
        assertEquals(ReasonTone.WARN, thin.tone)
        assertEquals(ReasonTone.GOOD, judge(healthy().copy(priceChange24hPct = -49.0)).of(Check.PRICE).tone)
        assertEquals(ReasonTone.UNKNOWN, judge(healthy().copy(priceChange24hPct = null)).of(Check.PRICE).tone)
    }

    @Test
    fun `an unlisted token whose ticker belongs to a listed coin is a red flag`() {
        val unlisted = healthy().copy(coinId = null, listedOnCoinGecko = false, symbol = "BONK")
        val copy = judge(unlisted.copy(tickerSearch = TickerSearch(ListedCoin("bonk", "Bonk", 160)))).of(Check.TICKER)
        assertEquals(ReasonTone.BAD, copy.tone)
        assertEquals("CoinGecko lists a different coin as BONK (Bonk, rank #160). This contract isn't it.", copy.text)
        assertEquals(ReasonTone.GOOD, judge(unlisted.copy(tickerSearch = TickerSearch(null))).of(Check.TICKER).tone)
        // The search did not run: not a pass for this check, and not a red flag either.
        assertEquals(ReasonTone.UNKNOWN, judge(unlisted).of(Check.TICKER).tone)
        assertEquals("CoinGecko lists this contract.", judge(healthy()).of(Check.TICKER).text)
    }

    @Test
    fun `cautions each name their reason`() {
        fun only(facts: TokenFacts, check: Check): String {
            val report = judge(facts)
            assertEquals(Verdict.CAUTION, report.verdict)
            assertEquals("1 caution and no red flags in ${report.checks.count { it.tone != ReasonTone.UNKNOWN }} of ${report.checks.size} checks. No source: community reports.", report.headline)
            assertEquals(ReasonTone.WARN, report.of(check).tone)
            return report.of(check).text
        }
        assertEquals("The developer's wallet holds 6% of it.", only(healthy().copy(developerHoldingPct = 6.0), Check.DEVELOPER))
        assertEquals(
            "The developer's wallet is one of its biggest holders.",
            only(healthy().copy(topHolders = holders(second = dev)), Check.DEVELOPER),
        )
        assertEquals("One pool holds 97% of its liquidity.", only(healthy().copy(biggestPoolSharePct = 97.0), Check.POOLS))
        assertEquals("All of its liquidity sits in one pool.", only(healthy().copy(biggestPoolSharePct = 100.0), Check.POOLS))
        assertEquals(
            "The oldest pool we can see opened about 5 hours ago. Brand-new tokens are the riskiest.",
            only(healthy().copy(oldestPoolCreatedAt = now.minus(Duration.ofHours(5))), Check.POOLS),
        )
        assertEquals(
            "Only about 30% of its supply is in circulation. The rest could be sold later.",
            only(healthy().copy(fdvUsd = 5_000_000.0 / 0.3), Check.SUPPLY),
        )
        assertEquals(
            "It hasn't graduated from its launchpad yet (42% of the way).",
            only(healthy().copy(launchpadGraduated = false, launchpadProgressPct = 42.0), Check.LAUNCHPAD),
        )
        assertEquals("Only 70% of the liquidity in its main pool is locked.", only(healthy().copy(lockedLiquidityPct = 70.0), Check.LOCKED))
    }

    @Test
    fun `the launchpad check only exists for launchpad tokens`() {
        assertTrue(judge(healthy()).reasons.none { it.check == Check.LAUNCHPAD })
        val graduated = judge(healthy().copy(launchpadGraduated = true))
        assertEquals(Verdict.PASS, graduated.verdict)
        assertEquals("No red flags in 16 of 16 checks. No source: community reports.", graduated.headline)
    }

    @Test
    fun `nothing known at all is a caution with not enough data`() {
        val report = judge(TokenFacts(address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"))
        assertEquals(Verdict.CAUTION, report.verdict)
        assertFalse(report.enoughData)
        assertTrue(report.reasons.none { it.tone == ReasonTone.GOOD })
    }

    @Test
    fun `notes say what was not checked and when CoinGecko was busy`() {
        assertTrue(judge(healthy()).notes.contains(VerdictRules.NOT_CHECKED_NOTE))
        assertTrue(judge(healthy().copy(rateLimited = true)).notes.contains(VerdictRules.RATE_LIMITED_NOTE))
        assertTrue(judge(healthy().copy(poolsAreQuoteSideOnly = true)).notes.contains(VerdictRules.QUOTE_SIDE_NOTE))
    }

    @Test
    fun `money counts ages and prices read plainly`() {
        assertEquals("under $1", VerdictRules.usd(0.4))
        assertEquals("$950", VerdictRules.usd(950.0))
        assertEquals("$12.3K", VerdictRules.usd(12_300.0))
        assertEquals("$4.1M", VerdictRules.usd(4_100_000.0))
        assertEquals("$2B", VerdictRules.usd(2_000_000_000.0))
        assertEquals("15.4K", VerdictRules.count(15_400))
        assertEquals("about 5 hours ago", VerdictRules.ago(Duration.ofHours(5)))
        assertEquals("about 3 months ago", VerdictRules.ago(Duration.ofDays(95)))
        assertEquals("$0.0000123", VerdictRules.price(0.0000123))
        assertEquals("$0.424", VerdictRules.price(0.4239))
        assertEquals("$3.10", VerdictRules.price(3.1))
        assertEquals("$96.2K", VerdictRules.price(96_200.0))
        assertNull(null)
    }
}
