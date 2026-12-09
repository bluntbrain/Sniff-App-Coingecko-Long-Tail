package app.sniff.seeker.check

import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlternativesTest {
    private val now = Instant.parse("2026-12-09T18:30:00Z")
    private val a = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val b = "So11111111111111111111111111111111111111112"
    private val c = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val d = "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    private fun pool(
        base: String,
        name: String,
        reserve: String? = "900000",
        created: String? = "2025-01-05T10:00:00Z",
        volume: String? = "50000",
        change: String? = "-3",
    ): String {
        fun q(v: String?) = if (v == null) "null" else "\"$v\""
        return """{"id":"solana_p_$name","type":"pool","attributes":{"name":"$name / SOL",
            "pool_created_at":${q(created)},"reserve_in_usd":${q(reserve)},
            "volume_usd":{"h24":${q(volume)}},"price_change_percentage":{"h24":${q(change)}}},
            "relationships":{"base_token":{"data":{"id":"solana_$base","type":"token"}}}}"""
    }

    private fun body(vararg pools: String) = """{"data":[${pools.joinToString(",")}]}"""

    @Test
    fun `only tokens that pass the rules are picked, biggest pool first`() {
        val picked = Alternatives.pick(
            body(
                pool(a, "SMALL", reserve = "60000"),
                pool(b, "BIG", reserve = "5000000"),
                pool(c, "THIN", reserve = "20000"),
                pool(d, "NEW", created = "2026-12-01T00:00:00Z"),
            ),
            exclude = "none",
            now = now,
        )
        assertEquals(listOf("BIG", "SMALL"), picked.map { it.name })
        assertEquals(b, picked.first().address)
    }

    @Test
    fun `missing numbers, big falls and the checked token are left out`() {
        val picked = Alternatives.pick(
            body(
                pool(a, "SELF"),
                pool(b, "NOVOLUME", volume = null),
                pool(c, "CRASH", change = "-70"),
                pool(d, "NOAGE", created = null),
            ),
            exclude = a,
            now = now,
        )
        assertTrue(picked.isEmpty())
    }

    @Test
    fun `at most three, and one card per token`() {
        val extra = "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
        val picked = Alternatives.pick(
            body(
                pool(a, "A", reserve = "100000"),
                pool(a, "A", reserve = "400000"),
                pool(b, "B", reserve = "300000"),
                pool(c, "C", reserve = "200000"),
                pool(d, "D", reserve = "150000"),
                pool(extra, "E", reserve = "90000"),
            ),
            exclude = "none",
            now = now,
        )
        assertEquals(listOf("A", "B", "C"), picked.map { it.name })
        assertEquals(400_000.0, picked.first().liquidityUsd, 0.01)
    }

    @Test
    fun `bad bodies give nothing`() {
        assertTrue(Alternatives.pick("not json", a, now).isEmpty())
        assertTrue(Alternatives.pick("""{"error":"rate_limited"}""", a, now).isEmpty())
        assertTrue(Alternatives.pick("""{"data":[{"attributes":{"name":"X / SOL"}}]}""", a, now).isEmpty())
    }

    @Test
    fun `the real trending response gives a few established tokens`() {
        val picked = Alternatives.pick(live("trending-pools.json"), exclude = a, now = now)
        assertTrue(picked.size in 1..Alternatives.MAX)
        picked.forEach {
            assertTrue(it.liquidityUsd >= VerdictRules.LIQUIDITY_CAREFUL_USD)
            assertTrue(Duration.between(it.poolCreatedAt, now) >= VerdictRules.AGE_CAREFUL)
            assertTrue(SolanaAddress.isValid(it.address))
            assertFalse(it.name.contains("/"))
        }
    }

    @Test
    fun `the finder uses the megafilter first, with the rules' own minimums`() = runBlocking {
        val asked = mutableListOf<Pair<String, Map<String, String>>>()
        val ok = AlternativesFinder(
            ProxyClient { path, query -> asked += path to query; ProxyResponse(200, body(pool(b, "BIG"))) },
            now = { now },
        )
        assertEquals(listOf("BIG"), ok.find(a).map { it.name })
        val (path, query) = asked.single()
        assertEquals("/api/onchain/pools/megafilter", path)
        assertEquals("50000", query["reserve_in_usd_min"])
        assertEquals("1000", query["h24_volume_usd_min"])
        assertEquals("720", query["pool_created_hour_min"])
        assertEquals("-50", query["price_change_percentage_min"])
        assertEquals("50", query["top_10_holders_percentage_max"])
        // The proxy pins the network to Solana, and the app never sends a key.
        assertFalse(query.keys.any { it.contains("key") || it == "networks" })
    }

    @Test
    fun `the real megafilter response gives three tokens that pass the rules`() {
        // Saved from the live proxy on 9 December 2026 with MEGAFILTER_QUERY, first 8 pools kept.
        val picked = Alternatives.pick(live("megafilter.json"), exclude = a, now = now)
        assertEquals(Alternatives.MAX, picked.size)
        assertEquals(picked.sortedByDescending { it.liquidityUsd }, picked)
        assertEquals(picked.size, picked.map { it.address }.toSet().size)
        picked.forEach {
            assertTrue(it.liquidityUsd >= VerdictRules.LIQUIDITY_CAREFUL_USD)
            assertTrue(Duration.between(it.poolCreatedAt, now) >= VerdictRules.AGE_CAREFUL)
            assertTrue(it.volume24hUsd!! >= VerdictRules.VOLUME_CAREFUL_USD)
            assertTrue(SolanaAddress.isValid(it.address))
        }
    }

    @Test
    fun `megafilter results still have to pass the rules`() = runBlocking {
        val finder = AlternativesFinder(
            ProxyClient { path, _ ->
                if (path.endsWith("megafilter")) ProxyResponse(200, body(pool(c, "THIN", reserve = "900"), pool(b, "BIG")))
                else error("trending not expected")
            },
            now = { now },
        )
        assertEquals(listOf("BIG"), finder.find(a).map { it.name })
    }

    @Test
    fun `falls back to trending when the megafilter fails or has nothing`() = runBlocking {
        for (megafilter in listOf(
            ProxyResponse(404, "{\"error\":\"not_found\"}"),
            ProxyResponse(200, "{\"data\":[]}"),
            ProxyResponse(200, body(pool(c, "THIN", reserve = "900"))),
            null,
        )) {
            val asked = mutableListOf<String>()
            val finder = AlternativesFinder(
                ProxyClient { path, _ ->
                    asked += path
                    if (path.endsWith("megafilter")) megafilter ?: throw IOException("down")
                    else ProxyResponse(200, body(pool(d, "TREND")))
                },
                now = { now },
            )
            assertEquals(listOf("TREND"), finder.find(a).map { it.name })
            assertEquals(listOf("/api/onchain/pools/megafilter", "/api/onchain/networks/solana/trending_pools"), asked)
        }
    }

    @Test
    fun `every failure gives an empty list`() = runBlocking {

        val limited = AlternativesFinder(ProxyClient { _, _ -> ProxyResponse(429, "{}") }, now = { now })
        assertTrue(limited.find(a).isEmpty())
        val down = AlternativesFinder(ProxyClient { _, _ -> throw IOException("down") }, now = { now })
        assertTrue(down.find(a).isEmpty())
    }
}
