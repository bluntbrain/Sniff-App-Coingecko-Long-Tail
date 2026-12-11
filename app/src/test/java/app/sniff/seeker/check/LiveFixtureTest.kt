package app.sniff.seeker.check

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real responses saved from the live proxy on 9 December 2026 (src/test/resources/live).
 * Lists were cut short to keep the files small. Nothing else was changed.
 */
class LiveFixtureTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val now = Instant.parse("2026-12-09T18:30:00Z")

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")) { "missing fixture $name" }
            .bufferedReader().use { it.readText() }

    @Test
    fun `real top holders response parses`() {
        val part = TokenParser.parseHolders(live("bonk-top-holders.json"))!!
        assertEquals(10, part.holders.size)
        assertEquals(1, part.holders.first().rank)
        assertEquals("51yZyDSnec4xnUv7XLRVYcDyV4x3wUtzrDcRaYbmQU5j", part.holders.first().address)
        assertEquals(10.6207, part.holders.first().percentage, 0.0001)
        assertNull(part.holders.first().label)
        assertEquals("Wallet 3", part.holders[1].label)
        assertEquals(40.96, part.top10Pct!!, 0.01)
    }

    @Test
    fun `real info response gives holder count and the same top 10 share`() {
        val info = TokenParser.parseToken(live("bonk-info.json"))!!
        assertEquals("Bonk", info.name)
        assertEquals(true, info.listedOnCoinGecko)
        assertEquals(1_015_392L, info.holderCount)
        assertEquals(40.9634, info.top10HolderPct!!, 0.0001)
    }

    @Test
    fun `real token and pools responses parse`() {
        val token = TokenParser.parseToken(live("bonk-token.json"))!!
        assertNotNull(token.liquidityUsd)
        assertNotNull(token.volume24hUsd)
        val pools = TokenParser.parsePools(live("bonk-pools.json"), bonk)!!
        assertFalse(pools.quoteSideOnly)
        assertNotNull(pools.oldestPoolCreatedAt)
        assertNotNull(pools.liquidityUsd)
    }

    @Test
    fun `the real Bonk data gives a full report with a holders reason`() {
        val facts = TokenParser.facts(
            bonk,
            TokenParser.parseToken(live("bonk-info.json")),
            TokenParser.parseToken(live("bonk-token.json")),
            TokenParser.parsePools(live("bonk-pools.json"), bonk),
            TokenParser.parseHolders(live("bonk-top-holders.json")),
            // The coin page was saved from the live proxy a day later, on 10 December 2026.
            coin = TokenParser.parseCoinPage(live("verdict/bonk-coin.json")),
        )
        assertEquals(161, facts.marketCapRank)
        assertEquals(40.96, facts.top10HolderPct!!, 0.01)
        assertEquals(10, facts.topHolders.size)
        val report = VerdictRules.judge(facts, now)
        // CoinGecko ranks Bonk #161, inside the top 200, so its pools being under 2% of its market cap is waived.
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals("2 cautions and no red flags in 11 of 15 checks. Waived: pool money against market cap. Not run: honeypot, delisted while trading, supply growth and trading venues. No source: community reports.", report.headline)
        assertEquals(ReasonTone.WAIVED, report.reasons.single { it.check == Check.LIQUIDITY_VS_CAP }.tone)
        // The same data without the coin page: no rank, so nothing is waived and the red flag fires.
        val unranked = VerdictRules.judge(facts.copy(coinPage = null), now)
        assertEquals(ReasonTone.BAD, unranked.reasons.single { it.check == Check.LIQUIDITY_VS_CAP }.tone)
        assertEquals(Verdict.DANGER, unranked.verdict)
        assertTrue(report.reasons.any { it.text == "Top 10 wallets excluding identified pools: 41%. That's a lot in few hands." })
        assertTrue(report.reasons.any { it.text == "The biggest wallet that isn't an identified pool holds 10.6%." })
    }

    @Test
    fun `holder list problems become not available, never a guess`() {
        assertNull(TokenParser.parseHolders("""{"error":"upstream_error","upstream_status":404}"""))
        assertNull(TokenParser.parseHolders("""{"data":{"attributes":{"holders":[]}}}"""))
        assertNull(TokenParser.parseHolders("not json"))
        // Fewer than 10 wallets listed: what they hold is a floor, so it can raise a red flag but never clear one.
        val few = TokenParser.parseHolders(
            """{"data":{"attributes":{"holders":[
                {"rank":1,"address":"A","label":null,"percentage":"60.5"},
                {"rank":2,"address":"B","label":null,"percentage":"bad"},
                {"rank":3,"address":"C","label":null,"percentage":"140"}]}}}""",
        )!!
        assertEquals(1, few.holders.size)
        assertNull(few.top10Pct)
        val facts = TokenParser.facts(bonk, null, null, null, few)
        assertNull(facts.top10HolderPct)
        val report = VerdictRules.judge(facts, now)
        assertEquals(
            "One wallet that isn't an identified pool holds 60.5%. It could crash the price alone.",
            report.reasons.single { it.check == Check.BIGGEST_WALLET }.text,
        )
        val small = VerdictRules.judge(facts.copy(topHolders = listOf(Holder(1, "A", null, 12.0))), now)
        assertEquals(ReasonTone.UNKNOWN, small.reasons.single { it.check == Check.TOP10 }.tone)
        assertEquals("CoinGecko listed only 1 wallet, so Sniff couldn't add up the top 10.", small.reasons.single { it.check == Check.TOP10 }.text)
    }
}
