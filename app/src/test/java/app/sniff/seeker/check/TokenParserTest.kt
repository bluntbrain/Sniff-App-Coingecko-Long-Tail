package app.sniff.seeker.check

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TokenParserTest {

    @Test
    fun `reads token info`() {
        val info = TokenParser.parseToken(Fixtures.INFO)!!
        assertEquals("Bonk", info.name)
        assertEquals("Bonk", info.symbol)
        assertEquals(true, info.listedOnCoinGecko)
        assertNull(info.liquidityUsd)
        assertNull(info.volume24hUsd)
    }

    @Test
    fun `null coin id means not listed, a missing key means unknown`() {
        assertEquals(false, TokenParser.parseToken(Fixtures.INFO_UNLISTED)!!.listedOnCoinGecko)
        val noKey = """{"data":{"attributes":{"name":"X","symbol":"X"}}}"""
        assertNull(TokenParser.parseToken(noKey)!!.listedOnCoinGecko)
    }

    @Test
    fun `reads token totals from strings`() {
        val token = TokenParser.parseToken(Fixtures.TOKEN)!!
        assertEquals(4_200_000.55, token.liquidityUsd!!, 0.001)
        assertEquals(8_900_000.1, token.volume24hUsd!!, 0.001)
    }

    @Test
    fun `reads pools, sums them and finds the oldest`() {
        val pools = TokenParser.parsePools(Fixtures.POOLS, Fixtures.ADDRESS)!!
        assertEquals(2, pools.poolCount)
        assertEquals(4_200_000.5, pools.liquidityUsd!!, 0.001)
        assertEquals(8_900_000.1, pools.volume24hUsd!!, 0.001)
        assertEquals(Instant.parse("2022-12-25T08:30:00Z"), pools.oldestPoolCreatedAt)
        assertEquals(-3.2, pools.topPoolPriceChange24hPct!!, 0.001)
    }

    @Test
    fun `an empty pool list is zero pools with unknown numbers`() {
        val pools = TokenParser.parsePools(Fixtures.POOLS_EMPTY, Fixtures.ADDRESS)!!
        assertEquals(0, pools.poolCount)
        assertNull(pools.liquidityUsd)
        assertNull(pools.oldestPoolCreatedAt)
    }

    @Test
    fun `odd values become unknown instead of zero`() {
        val token = TokenParser.parseToken(
            """{"data":{"attributes":{"name":"  ","symbol":7,"total_reserve_in_usd":"abc","volume_usd":{"h24":null}}}}""",
        )!!
        assertNull(token.name)
        assertNull(token.symbol)
        assertNull(token.liquidityUsd)
        assertNull(token.volume24hUsd)

        val negative = TokenParser.parseToken("""{"data":{"attributes":{"total_reserve_in_usd":"-5"}}}""")!!
        assertNull(negative.liquidityUsd)

        val pools = TokenParser.parsePools(
            """{"data":[{"attributes":{"pool_created_at":"yesterday","reserve_in_usd":null}},{"nope":1}]}""",
            Fixtures.ADDRESS,
        )!!
        assertEquals(2, pools.poolCount)
        assertNull(pools.liquidityUsd)
        assertNull(pools.oldestPoolCreatedAt)
        assertNull(pools.topPoolPriceChange24hPct)
    }

    @Test
    fun `broken bodies are rejected`() {
        assertNull(TokenParser.parseToken("<html>oops</html>"))
        assertNull(TokenParser.parseToken(""))
        assertNull(TokenParser.parseToken("""{"error":"upstream_error"}"""))
        assertNull(TokenParser.parseToken("""{"data":[]}"""))
        assertNull(TokenParser.parsePools("""{"data":{}}""", Fixtures.ADDRESS))
        assertNull(TokenParser.parsePools("nope", Fixtures.ADDRESS))
    }

    @Test
    fun `facts prefer token totals and fall back to pool sums`() {
        val info = TokenParser.parseToken(Fixtures.INFO)
        val token = TokenParser.parseToken(Fixtures.TOKEN)
        val pools = TokenParser.parsePools(Fixtures.POOLS, Fixtures.ADDRESS)

        val full = TokenParser.facts(Fixtures.ADDRESS, info, token, pools)
        assertEquals("Bonk", full.name)
        assertEquals(true, full.listedOnCoinGecko)
        assertEquals(4_200_000.55, full.liquidityUsd!!, 0.001)
        assertEquals(2, full.poolCount)
        assertNotNull(full.oldestPoolCreatedAt)

        val noToken = TokenParser.facts(Fixtures.ADDRESS, info, null, pools)
        assertEquals(4_200_000.5, noToken.liquidityUsd!!, 0.001)

        val infoOnly = TokenParser.facts(Fixtures.ADDRESS, info, null, null)
        assertNull(infoOnly.liquidityUsd)
        assertNull(infoOnly.poolCount)
        assertNull(infoOnly.oldestPoolCreatedAt)
    }
}
