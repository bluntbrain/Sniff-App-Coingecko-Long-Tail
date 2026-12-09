package app.sniff.seeker.check

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DipCheckTest {
    private val address = Fixtures.ADDRESS

    private fun facts(day: Double?, hour: Double? = null, v1: Double? = null, v24: Double? = null) =
        TokenFacts(address, priceChange24hPct = day, priceChange1hPct = hour, poolVolume1hUsd = v1, poolVolume24hUsd = v24)

    @Test
    fun `levels follow the 24 hour change`() {
        assertEquals(DipLevel.CRASH, DipCheck.of(facts(-50.0)).level)
        assertEquals(DipLevel.BIG_DIP, DipCheck.of(facts(-49.9)).level)
        assertEquals(DipLevel.BIG_DIP, DipCheck.of(facts(-20.0)).level)
        assertEquals(DipLevel.DIP, DipCheck.of(facts(-5.0)).level)
        assertEquals(DipLevel.STEADY, DipCheck.of(facts(-4.9)).level)
        assertEquals(DipLevel.STEADY, DipCheck.of(facts(4.9)).level)
        assertEquals(DipLevel.UP, DipCheck.of(facts(5.0)).level)
    }

    @Test
    fun `a dip says how much, and warns that it can keep falling`() {
        val dip = DipCheck.of(facts(day = -23.4, hour = -3.26, v1 = 10_000.0, v24 = 60_000.0))
        assertEquals("Big dip", dip.title)
        assertEquals(
            listOf(
                "Down about 23.4% in the last day.",
                "Down about 3.3% in the last hour.",
                "About $10K traded in the last hour. That's much busier than its usual hour.",
                DipCheck.CAUTION,
            ),
            dip.lines,
        )
    }

    @Test
    fun `a rising or flat token is not called a dip`() {
        val up = DipCheck.of(facts(day = 12.0, hour = 0.4, v1 = 100.0, v24 = 24_000.0))
        assertEquals("Not dipping", up.title)
        assertEquals("Up about 12% in the last day.", up.lines[0])
        assertEquals("About flat in the last hour.", up.lines[1])
        assertTrue(up.lines[2].endsWith("That's quieter than its usual hour."))
        assertFalse(up.lines.contains(DipCheck.CAUTION))
        assertEquals("Holding steady", DipCheck.of(facts(day = -0.2)).title)
    }

    @Test
    fun `missing numbers are left out, never guessed`() {
        val none = DipCheck.of(facts(day = null, hour = -30.0, v1 = 5.0))
        assertEquals(DipLevel.UNKNOWN, none.level)
        assertEquals(listOf(DipCheck.NO_DATA), none.lines)

        val dayOnly = DipCheck.of(facts(day = -8.0))
        assertEquals(listOf("Down about 8% in the last day.", DipCheck.CAUTION), dayOnly.lines)

        val noDayVolume = DipCheck.of(facts(day = 1.0, v1 = 2_500.0, v24 = 0.0))
        assertEquals("About $2.5K traded in the last hour.", noDayVolume.lines.last())
    }

    @Test
    fun `the parser reads hour and day numbers from the token's own top pool`() {
        val pools = """{"data":[{"attributes":{"reserve_in_usd":"90000","pool_created_at":"2024-01-01T00:00:00Z",
            "price_change_percentage":{"h1":"-1.5","h24":"-22"},"volume_usd":{"h1":"1200.5","h24":"30000"}},
            "relationships":{"base_token":{"data":{"id":"solana_$address"}}}}]}"""
        val part = TokenParser.parsePools(pools, address)!!
        assertEquals(-1.5, part.topPoolPriceChange1hPct!!, 0.001)
        assertEquals(1200.5, part.topPoolVolume1hUsd!!, 0.001)
        assertEquals(30_000.0, part.topPoolVolume24hUsd!!, 0.001)
        val facts = TokenParser.facts(address, null, null, part)
        assertEquals(DipLevel.BIG_DIP, DipCheck.of(facts).level)

        // Pools where the token is only the quote coin describe the other coin's price.
        val other = TokenParser.parsePools(pools, "So11111111111111111111111111111111111111112")!!
        assertNull(other.topPoolPriceChange1hPct)
        assertNull(other.topPoolVolume1hUsd)
        assertEquals(DipLevel.UNKNOWN, DipCheck.of(TokenParser.facts(address, null, null, other)).level)
    }

    @Test
    fun `real Bonk pools give a dip report and it does not change the verdict`() {
        val body = checkNotNull(javaClass.getResourceAsStream("/live/bonk-pools.json")).bufferedReader().use { it.readText() }
        val facts = TokenParser.facts(address, null, null, TokenParser.parsePools(body, address))
        val dip = DipCheck.of(facts)
        assertTrue(dip.level != DipLevel.UNKNOWN)
        assertTrue(dip.lines.size >= 2)
        val now = Instant.parse("2026-12-09T18:30:00Z")
        assertEquals(VerdictRules.judge(facts, now), VerdictRules.judge(facts.copy(priceChange1hPct = null, poolVolume1hUsd = null, poolVolume24hUsd = null), now).copy(facts = facts))
    }
}
