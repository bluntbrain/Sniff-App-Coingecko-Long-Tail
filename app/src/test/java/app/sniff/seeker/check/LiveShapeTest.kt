package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures in the shape of real responses from the live proxy (fetched by hand for
 * Wrapped SOL in December 2026, values shortened). They pin down the things that
 * differ from a tidy example: every number is a string, some are very long, many can
 * be null, and a token's pool list includes pools where it is only the quote coin.
 */
class LiveShapeTest {
    private val wsol = "So11111111111111111111111111111111111111112"
    private val other = "MoNeRoAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA1"
    private val usdc = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val now = Instant.parse("2026-12-09T18:00:00Z")

    private val token = """
        {"data":{"id":"solana_$wsol","type":"token","attributes":{
          "address":"$wsol","name":"Wrapped SOL","symbol":"SOL","decimals":9,
          "image_url":"https://example.com/sol.png","coingecko_coin_id":"wrapped-solana",
          "total_supply":"13943821009263072.0","normalized_total_supply":"13943821.0092631",
          "price_usd":"61.8850661328","fdv_usd":"862914285.301858",
          "total_reserve_in_usd":"16059750041.0848433720406728790134578901234567890123456789",
          "volume_usd":{"h24":"2180649920.45314"},"market_cap_usd":"857620083.226296"}}}
    """.trimIndent()

    private val info = """
        {"data":{"id":"solana_$wsol","type":"token","attributes":{
          "address":"$wsol","name":"Wrapped SOL","symbol":"SOL","decimals":9,
          "image_url":"https://example.com/sol.png",
          "image":{"thumb":"https://example.com/t.png","small":"https://example.com/s.png","large":"https://example.com/l.png"},
          "banner_image_url":null,"coingecko_coin_id":"wrapped-solana",
          "websites":["https://solana.com/"],"discord_url":null}}}
    """.trimIndent()

    private fun pool(
        name: String,
        base: String,
        quote: String,
        created: String?,
        reserve: String?,
        volume24h: String?,
        change24h: String?,
    ): String {
        fun q(v: String?) = if (v == null) "null" else "\"$v\""
        return """
            {"id":"solana_pool_$name","type":"pool","attributes":{
              "base_token_price_usd":"1.0","quote_token_price_usd":"61.88","address":"pool$name","name":"$name",
              "pool_created_at":${q(created)},"token_price_usd":"61.88","fdv_usd":"862914285.3","market_cap_usd":null,
              "price_change_percentage":{"m5":"0.1","m15":"0.2","m30":"0.1","h1":"0.4","h6":"-1.2","h24":${q(change24h)}},
              "transactions":{"m5":{"buys":12,"sells":9,"buyers":10,"sellers":8,"unique_traders":15},
                              "h24":{"buys":5200,"sells":4900,"buyers":2100,"sellers":2000,"unique_traders":3500}},
              "volume_usd":{"m5":"1200.5","h1":"88000.1","h24":${q(volume24h)}},
              "reserve_in_usd":${q(reserve)}},
             "relationships":{"base_token":{"data":{"id":"solana_$base","type":"token"}},
                              "quote_token":{"data":{"id":"solana_$quote","type":"token"}},
                              "dex":{"data":{"id":"raydium-clmm","type":"dex"}}}}
        """.trimIndent()
    }

    /** MONERO / SOL comes first and is one day old, but SOL is only its quote coin. */
    private val pools = """{"data":[
        ${pool("MONERO / SOL", other, wsol, "2026-12-08T21:16:06Z", "1968784671.5519", "900000.5", "-93.4")},
        ${pool("SOL / USDC", wsol, usdc, "2022-09-14T03:12:44Z", "52000000.25", "310000000.75", "-2.1")},
        ${pool("SOL / USDT", wsol, usdc, "2023-02-01T00:00:00Z", "8000000", "40000000", "-2.4")}
    ]}"""

    @Test
    fun `token totals parse, including a very long decimal string`() {
        val part = TokenParser.parseToken(token)!!
        assertEquals("Wrapped SOL", part.name)
        assertEquals("SOL", part.symbol)
        assertEquals(true, part.listedOnCoinGecko)
        assertEquals(16_059_750_041.08, part.liquidityUsd!!, 0.01)
        assertEquals(2_180_649_920.45, part.volume24hUsd!!, 0.01)
    }

    @Test
    fun `info with nested image and null links parses`() {
        val part = TokenParser.parseToken(info)!!
        assertEquals("Wrapped SOL", part.name)
        assertEquals(true, part.listedOnCoinGecko)
        assertNull(part.liquidityUsd)
    }

    @Test
    fun `pools where the token is only the quote coin are left out`() {
        val part = TokenParser.parsePools(pools, wsol)!!
        assertEquals(3, part.poolCount)
        assertFalse(part.quoteSideOnly)
        // Only SOL / USDC and SOL / USDT count. MONERO / SOL does not.
        assertEquals(60_000_000.25, part.liquidityUsd!!, 0.01)
        assertEquals(350_000_000.75, part.volume24hUsd!!, 0.01)
        assertEquals(Instant.parse("2022-09-14T03:12:44Z"), part.oldestPoolCreatedAt)
        assertEquals(-2.1, part.topPoolPriceChange24hPct!!, 0.001)
    }

    @Test
    fun `the other coin's crash and young pool do not make this token dangerous`() {
        val facts = TokenParser.facts(
            wsol,
            TokenParser.parseToken(info),
            TokenParser.parseToken(token),
            TokenParser.parsePools(pools, wsol),
        )
        val report = VerdictRules.judge(facts, now)
        // No holder list was given here, so it cannot pass. Nothing about the other coin makes it a red flag.
        assertEquals(Verdict.CAUTION, report.verdict)
        assertTrue(report.reasons.none { it.tone == ReasonTone.BAD })
        assertFalse(report.notes.contains(VerdictRules.QUOTE_SIDE_NOTE))
        assertFalse(report.reasons.any { it.text.contains("fell") })
        assertTrue(report.reasons.any { it.text.contains("$16.1B") })
    }

    @Test
    fun `quote side only pools are used as a fallback, with a note and no price change`() {
        val onlyQuote = """{"data":[${pool("MONERO / SOL", other, wsol, "2026-12-08T21:16:06Z", "1968784671.5519", "900000.5", "-93.4")}]}"""
        val part = TokenParser.parsePools(onlyQuote, wsol)!!
        assertTrue(part.quoteSideOnly)
        assertEquals(1, part.poolCount)
        assertNotNull(part.liquidityUsd)
        assertNotNull(part.oldestPoolCreatedAt)
        assertNull(part.topPoolPriceChange24hPct)

        val report = VerdictRules.judge(TokenParser.facts(wsol, null, TokenParser.parseToken(token), part), now)
        assertTrue(report.notes.contains(VerdictRules.QUOTE_SIDE_NOTE))
        assertFalse(report.reasons.any { it.text.contains("fell") })
    }

    @Test
    fun `an unknown token with null pool fields gives not enough data, not a crash or a pass`() {
        val bare = """{"data":{"id":"solana_$other","type":"token","attributes":{
            "address":"$other","name":null,"symbol":null,"decimals":6,"image_url":null,"coingecko_coin_id":null,
            "total_supply":null,"price_usd":null,"fdv_usd":null,"total_reserve_in_usd":null,
            "volume_usd":{"h24":null},"market_cap_usd":null}}}"""
        val nullPools = """{"data":[${pool("??? / SOL", other, wsol, null, null, null, null)}]}"""

        val part = TokenParser.parsePools(nullPools, other)!!
        assertFalse(part.quoteSideOnly)
        assertNull(part.liquidityUsd)
        assertNull(part.volume24hUsd)
        assertNull(part.oldestPoolCreatedAt)
        assertNull(part.topPoolPriceChange24hPct)

        val facts = TokenParser.facts(other, null, TokenParser.parseToken(bare), part)
        assertNull(facts.name)
        assertEquals(false, facts.listedOnCoinGecko)
        val report = VerdictRules.judge(facts, now)
        assertEquals(Verdict.CAUTION, report.verdict)
        assertFalse(report.enoughData)
        assertTrue(report.reasons.none { it.tone == ReasonTone.GOOD })
        assertTrue(report.headline.contains("Not run: top 10 wallets, biggest wallet,"))
    }

    @Test
    fun `a brand new token as base of its own pool is still caught`() {
        val fresh = """{"data":[${pool("MONERO / SOL", other, wsol, "2026-12-08T21:16:06Z", "3100.5", "45000", "-62.0")}]}"""
        val facts = TokenParser.facts(other, null, null, TokenParser.parsePools(fresh, other))
        val report = VerdictRules.judge(facts, now)
        assertEquals(Verdict.DANGER, report.verdict)
        assertTrue(Duration.between(facts.oldestPoolCreatedAt, now) < Duration.ofDays(1))
        assertTrue(report.reasons.any { it.text.contains("fell about 62%") })
    }
}
