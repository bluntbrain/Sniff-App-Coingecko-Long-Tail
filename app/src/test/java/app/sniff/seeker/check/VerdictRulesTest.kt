package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictRulesTest {
    private val holdersNow = Instant.parse("2026-12-09T18:30:00Z")

    private fun held(top10: Double, listed: Boolean?, liquidity: Double) = TokenFacts(
        address = "So11111111111111111111111111111111111111112",
        listedOnCoinGecko = listed,
        liquidityUsd = liquidity,
        volume24hUsd = 500_000.0,
        poolCount = 3,
        oldestPoolCreatedAt = holdersNow.minusSeconds(400L * 86_400),
        top10HolderPct = top10,
    )

    @Test
    fun `a big listed token is not marked down for top 10 concentration`() {
        // Wrapped SOL's real numbers on 9 December 2026: about 60% in the top 10 wallets.
        val sol = VerdictRules.judge(held(60.0, listed = true, liquidity = 16_100_000_000.0), holdersNow)
        assertEquals(Verdict.SAFE, sol.verdict)
        val reason = sol.reasons.first { it.text.contains("10 biggest wallets") }
        assertEquals(ReasonTone.NEUTRAL, reason.tone)
        assertTrue(reason.text.contains("pool and exchange wallets"))
        // Even above the danger line, and right at the liquidity threshold.
        assertEquals(Verdict.SAFE, VerdictRules.judge(held(92.0, true, VerdictRules.BIG_LISTED_LIQUIDITY_USD), holdersNow).verdict)
        assertEquals(250_000.0, VerdictRules.BIG_LISTED_LIQUIDITY_USD, 0.0)
    }

    @Test
    fun `the holders rule stays strict for unlisted or small tokens`() {
        // A small unlisted token with 60% in the top 10.
        val small = VerdictRules.judge(held(60.0, listed = false, liquidity = 80_000.0), holdersNow)
        assertEquals(Verdict.CAREFUL, small.verdict)
        assertEquals(ReasonTone.WARN, small.reasons.first { it.text.contains("10 biggest wallets") }.tone)
        // Unlisted but liquid, listing unknown, and listed but just under the threshold.
        assertEquals(Verdict.CAREFUL, VerdictRules.judge(held(60.0, false, 5_000_000.0), holdersNow).verdict)
        assertEquals(Verdict.CAREFUL, VerdictRules.judge(held(60.0, null, 5_000_000.0), holdersNow).verdict)
        assertEquals(Verdict.CAREFUL, VerdictRules.judge(held(60.0, true, 249_999.0), holdersNow).verdict)
        assertEquals(Verdict.DANGER, VerdictRules.judge(held(85.0, false, 5_000_000.0), holdersNow).verdict)
        assertEquals(Verdict.DANGER, VerdictRules.judge(held(85.0, true, 100_000.0), holdersNow).verdict)
    }

    @Test
    fun `being big and listed never hides other warnings`() {
        val falling = held(60.0, true, 5_000_000.0).copy(priceChange24hPct = -85.0)
        assertEquals(Verdict.DANGER, VerdictRules.judge(falling, holdersNow).verdict)
        val spread = VerdictRules.judge(held(30.0, true, 5_000_000.0), holdersNow)
        assertEquals(ReasonTone.GOOD, spread.reasons.first { it.text.contains("10 biggest wallets") }.tone)
    }

    private val now = Instant.parse("2026-12-09T12:00:00Z")
    private fun daysAgo(days: Long) = now.minus(Duration.ofDays(days))

    private val healthy = TokenFacts(
        address = Fixtures.ADDRESS,
        name = "Bonk",
        symbol = "BONK",
        listedOnCoinGecko = true,
        liquidityUsd = 4_200_000.0,
        volume24hUsd = 8_900_000.0,
        poolCount = 2,
        oldestPoolCreatedAt = daysAgo(900),
        priceChange24hPct = -3.0,
        top10HolderPct = 41.0,
    )

    private fun judge(facts: TokenFacts) = VerdictRules.judge(facts, now)
    private fun TokenReport.tones() = reasons.map { it.tone }
    private fun TokenReport.text() = reasons.joinToString("\n") { it.text }

    @Test
    fun `healthy token is safe with only good reasons`() {
        val report = judge(healthy)
        assertEquals(Verdict.SAFE, report.verdict)
        assertTrue(report.enoughData)
        assertEquals(4, report.reasons.size)
        assertTrue(report.tones().all { it == ReasonTone.GOOD })
        assertTrue(report.text().contains("$4.2M"))
        assertTrue(report.text().contains("The 10 biggest wallets hold about 41% of it."))
    }

    @Test
    fun `holder concentration thresholds`() {
        // Unlisted, so the strict rule applies.
        val unlisted = healthy.copy(listedOnCoinGecko = false)
        assertEquals(Verdict.SAFE, judge(unlisted.copy(top10HolderPct = 49.9)).verdict)
        assertEquals(Verdict.CAREFUL, judge(unlisted.copy(top10HolderPct = 50.0)).verdict)
        assertEquals(Verdict.CAREFUL, judge(unlisted.copy(top10HolderPct = 79.9)).verdict)
        val whale = judge(unlisted.copy(top10HolderPct = 92.4))
        assertEquals(Verdict.DANGER, whale.verdict)
        assertTrue(whale.reasons.first().text.contains("about 92%"))
    }

    @Test
    fun `missing holder data is shown but does not block a safe verdict`() {
        val report = judge(healthy.copy(top10HolderPct = null))
        assertEquals(Verdict.SAFE, report.verdict)
        assertEquals("Not enough data on who holds it.", report.reasons.first().text)
    }

    @Test
    fun `tiny liquidity is danger and comes first`() {
        val report = judge(healthy.copy(liquidityUsd = 2_100.0))
        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals(ReasonTone.BAD, report.reasons.first().tone)
        assertTrue(report.reasons.first().text.contains("$2.1K"))
    }

    @Test
    fun `liquidity thresholds`() {
        assertEquals(Verdict.DANGER, judge(healthy.copy(liquidityUsd = 4_999.0)).verdict)
        assertEquals(Verdict.CAREFUL, judge(healthy.copy(liquidityUsd = 5_000.0)).verdict)
        assertEquals(Verdict.CAREFUL, judge(healthy.copy(liquidityUsd = 49_999.0)).verdict)
        assertEquals(Verdict.SAFE, judge(healthy.copy(liquidityUsd = 50_000.0)).verdict)
    }

    @Test
    fun `age thresholds`() {
        assertEquals(Verdict.DANGER, judge(healthy.copy(oldestPoolCreatedAt = now.minus(Duration.ofHours(5)))).verdict)
        assertEquals(Verdict.CAREFUL, judge(healthy.copy(oldestPoolCreatedAt = daysAgo(1))).verdict)
        assertEquals(Verdict.CAREFUL, judge(healthy.copy(oldestPoolCreatedAt = daysAgo(29))).verdict)
        assertEquals(Verdict.SAFE, judge(healthy.copy(oldestPoolCreatedAt = daysAgo(30))).verdict)
    }

    @Test
    fun `a pool dated in the future counts as brand new`() {
        val report = judge(healthy.copy(oldestPoolCreatedAt = now.plusSeconds(600)))
        assertEquals(Verdict.DANGER, report.verdict)
        assertTrue(report.text().contains("less than an hour ago"))
    }

    @Test
    fun `low volume is careful`() {
        val report = judge(healthy.copy(volume24hUsd = 120.0))
        assertEquals(Verdict.CAREFUL, report.verdict)
        assertTrue(report.text().contains("Only about $120 traded"))
    }

    @Test
    fun `big price drops warn, small moves say nothing`() {
        assertEquals(Verdict.CAREFUL, judge(healthy.copy(priceChange24hPct = -55.0)).verdict)
        val crash = judge(healthy.copy(priceChange24hPct = -91.4))
        assertEquals(Verdict.DANGER, crash.verdict)
        assertTrue(crash.text().contains("fell about 91%"))
        assertFalse(judge(healthy.copy(priceChange24hPct = 40.0)).text().contains("price"))
        assertFalse(judge(healthy.copy(priceChange24hPct = -10.0)).text().contains("price"))
    }

    @Test
    fun `not being listed is a note and does not change the verdict`() {
        val report = judge(healthy.copy(listedOnCoinGecko = false, top10HolderPct = null, volume24hUsd = null))
        assertEquals(Verdict.SAFE, report.verdict)
        assertTrue(report.tones().contains(ReasonTone.NEUTRAL))
        assertTrue(report.text().contains("doesn't list"))
    }

    @Test
    fun `unknown listing is never mentioned`() {
        assertFalse(judge(healthy.copy(listedOnCoinGecko = null)).text().contains("CoinGecko"))
        assertEquals(4, judge(healthy.copy(listedOnCoinGecko = null)).reasons.size)
    }

    @Test
    fun `missing data is never safe and says not enough data`() {
        val nothing = judge(TokenFacts(address = Fixtures.ADDRESS, name = "Mystery"))
        assertEquals(Verdict.CAREFUL, nothing.verdict)
        assertFalse(nothing.enoughData)
        assertEquals(4, nothing.reasons.size)
        assertTrue(nothing.tones().all { it == ReasonTone.UNKNOWN })
        assertTrue(nothing.reasons.all { it.text.startsWith("Not enough data") })

        val noAge = judge(healthy.copy(oldestPoolCreatedAt = null))
        assertEquals(Verdict.CAREFUL, noAge.verdict)
        assertTrue(noAge.enoughData)
        assertTrue(noAge.text().contains("Not enough data on how long it has been trading."))

        assertEquals(Verdict.CAREFUL, judge(healthy.copy(liquidityUsd = null)).verdict)
    }

    @Test
    fun `missing volume alone does not block a safe verdict but is shown`() {
        val report = judge(healthy.copy(volume24hUsd = null))
        assertEquals(Verdict.SAFE, report.verdict)
        assertEquals(ReasonTone.UNKNOWN, report.reasons.first().tone)
    }

    @Test
    fun `no pools found is careful`() {
        val report = judge(healthy.copy(poolCount = 0, liquidityUsd = null, oldestPoolCreatedAt = null))
        assertEquals(Verdict.CAREFUL, report.verdict)
        assertTrue(report.text().contains("no trading pool"))
    }

    @Test
    fun `danger wins over everything and reasons stay between two and four`() {
        val report = judge(
            healthy.copy(
                liquidityUsd = 900.0,
                volume24hUsd = 50.0,
                oldestPoolCreatedAt = now.minus(Duration.ofHours(2)),
                priceChange24hPct = -85.0,
                listedOnCoinGecko = false,
            ),
        )
        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals(4, report.reasons.size)
        assertEquals(listOf(ReasonTone.BAD, ReasonTone.BAD, ReasonTone.BAD, ReasonTone.WARN), report.tones())
        assertFalse(report.text().contains("biggest wallets"))
        for (facts in listOf(healthy, TokenFacts(Fixtures.ADDRESS), healthy.copy(listedOnCoinGecko = null))) {
            assertTrue(judge(facts).reasons.size in VerdictRules.MIN_REASONS..VerdictRules.MAX_REASONS)
        }
    }

    @Test
    fun `same facts always give the same report`() {
        assertEquals(judge(healthy), judge(healthy))
    }

    @Test
    fun `money and age wording`() {
        assertEquals("under $1", VerdictRules.usd(0.4))
        assertEquals("$950", VerdictRules.usd(950.2))
        assertEquals("$12.3K", VerdictRules.usd(12_345.0))
        assertEquals("$50K", VerdictRules.usd(50_000.0))
        assertEquals("$4.1M", VerdictRules.usd(4_100_000.0))
        assertEquals("$2B", VerdictRules.usd(2_000_000_000.0))
        assertEquals("less than an hour ago", VerdictRules.ago(Duration.ofMinutes(20)))
        assertEquals("about 1 hour ago", VerdictRules.ago(Duration.ofMinutes(80)))
        assertEquals("about 5 hours ago", VerdictRules.ago(Duration.ofHours(5)))
        assertEquals("about 12 days ago", VerdictRules.ago(Duration.ofDays(12)))
        assertEquals("about 3 months ago", VerdictRules.ago(Duration.ofDays(95)))
        assertEquals("about 2 years ago", VerdictRules.ago(Duration.ofDays(800)))
    }
}
