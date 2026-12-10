package app.sniff.seeker.check

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val sol = "So11111111111111111111111111111111111111112"

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    private fun pool(base: String, name: String, price: String? = "0.5", change: String? = "-3") =
        """{"type":"pool","attributes":{"name":"$name / SOL","base_token_price_usd":${price?.let { "\"$it\"" }},
            "price_change_percentage":{"h24":${change?.let { "\"$it\"" }}}},
            "relationships":{"base_token":{"data":{"id":"$base","type":"token"}}}}"""

    @Test
    fun `a real trending answer becomes rows with name, symbol, price, change and chain`() {
        val rows = Explore.parse(live("trending-pools-with-tokens.json"))
        assertEquals(8, rows.size)
        val first = rows.first()
        assertEquals("7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump", first.address)
        assertEquals("TwoStrangers", first.name)
        assertEquals("TWO", first.symbol)
        assertEquals("Solana", first.chain)
        assertEquals(0.000664366, first.priceUsd!!, 1e-9)
        assertEquals(2319.57, first.change24hPct!!, 1e-9)
        // Every row can be handed straight to the normal check.
        assertTrue(rows.all { SolanaAddress.isValid(it.address) })
        assertEquals(rows.size, rows.map { it.address }.distinct().size)
    }

    @Test
    fun `the older trending answer without token names still works, from the pool name`() {
        val rows = Explore.parse(live("trending-pools.json"))
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all { it.symbol.isNotBlank() && it.name == it.symbol })
    }

    @Test
    fun `repeats, other chains, SOL itself and broken rows are left out`() {
        val body = """{"data":[
            ${pool("solana_$bonk", "BONK")},
            ${pool("solana_$bonk", "BONK", price = "0.6")},
            ${pool("eth_0xdac17f958d2ee523a2206206994597c13d831ec7", "USDT")},
            ${pool("solana_$sol", "SOL")},
            ${pool("solana_not-an-address", "BAD")},
            {"type":"pool"}
        ]}"""
        val rows = Explore.parse(body)
        assertEquals(listOf(bonk), rows.map { it.address })
        assertEquals(0.5, rows.single().priceUsd!!, 0.0)
    }

    @Test
    fun `missing numbers stay missing and junk gives an empty list`() {
        val row = Explore.parse("""{"data":[${pool("solana_$bonk", "BONK", price = null, change = null)}]}""").single()
        assertNull(row.priceUsd)
        assertNull(row.change24hPct)
        assertEquals("No price", Explore.price(row.priceUsd))
        assertEquals("No 24h change", Explore.change(row.change24hPct))
        assertEquals(emptyList<TrendingToken>(), Explore.parse("not json"))
        assertEquals(emptyList<TrendingToken>(), Explore.parse("""{"error":"x"}"""))
    }

    @Test
    fun `another chain's trending answer gives rows labelled with that chain`() {
        val rows = Explore.parse(live("eth-trending-pools.json"), "eth")
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all { it.network == "eth" && it.chain == "Ethereum" })
        assertTrue(rows.all { ChainDetector.detect(it.address) is AddressKind.Evm })
        assertTrue(rows.all { it.name.isNotBlank() && it.symbol.isNotBlank() })
        // Read as the wrong chain, nothing matches: rows are never mislabelled.
        assertEquals(emptyList<TrendingToken>(), Explore.parse(live("eth-trending-pools.json"), "solana"))
        assertEquals(emptyList<TrendingToken>(), Explore.parse(live("trending-pools-with-tokens.json"), "eth"))
    }

    @Test
    fun `the filter opens with the well-known chains, then the rest by name, from the real list`() {
        val listed = Networks.learn(live("networks.json"))
        assertTrue(listed.size > 100)
        val ordered = Explore.orderNetworks(listed)
        // CoinGecko lists no Bitcoin network, so the filter cannot offer one.
        assertFalse("bitcoin" in listed)
        assertEquals(listOf("solana", "eth", "base", "bsc", "polygon_pos", "arbitrum"), ordered.take(6))
        assertEquals(listed.toSet(), ordered.toSet())
        assertEquals(ordered.size, ordered.distinct().size)
        val rest = ordered.drop(6).map { Networks.name(it).lowercase() }
        assertEquals(rest.sorted(), rest)
        // If CoinGecko ever lists Bitcoin, it takes its place after Arbitrum.
        assertEquals("bitcoin", Explore.orderNetworks(listed + "bitcoin")[6])
        // With no list at all, Solana is still offered.
        assertEquals(listOf("solana"), Explore.orderNetworks(emptyList()))
    }

    @Test
    fun `prices and changes are written plainly`() {
        assertEquals("$61,234", Explore.price(61234.4))
        assertEquals("$12.35", Explore.price(12.349))
        assertEquals("$0.4512", Explore.price(0.45119))
        assertEquals("$0.00002891", Explore.price(0.0000289149))
        assertEquals("$0.0006643", Explore.price(0.000664366))
        assertEquals("under $0.00000001", Explore.price(0.000000000002))
        assertEquals("+12.4%", Explore.change(12.42))
        assertEquals("-3%", Explore.change(-3.0))
        assertEquals("0%", Explore.change(0.01))
        assertEquals("+2,320%", Explore.change(2319.57))
    }

    @Test
    fun `loading asks the proxy's trending route and maps failures to plain problems`() = runBlocking {
        val asked = mutableListOf<Pair<String, Map<String, String>>>()
        val ok = ExploreFinder(ProxyClient { path, query ->
            asked += path to query
            ProxyResponse(200, live("trending-pools-with-tokens.json"))
        }).load()
        assertEquals(8, (ok as ExploreOutcome.Found).tokens.size)
        assertEquals("/api/onchain/networks/solana/trending_pools", asked.single().first)
        assertEquals(mapOf("include" to "base_token", "duration" to "24h"), asked.single().second)

        asked.clear()
        val finder = ExploreFinder(ProxyClient { path, query ->
            asked += path to query
            ProxyResponse(200, if (path == "/api/networks") live("networks.json") else live("eth-trending-pools.json"))
        })
        val eth = finder.load("eth") as ExploreOutcome.Found
        assertEquals("/api/onchain/networks/eth/trending_pools", asked.single().first)
        assertTrue(eth.tokens.all { it.network == "eth" })
        assertEquals(listOf("solana", "eth", "base", "bsc", "polygon_pos", "arbitrum"), finder.networks().take(6))
        // The list failing still leaves a usable filter.
        assertEquals(
            listOf("solana", "eth", "base", "bsc", "polygon_pos", "arbitrum"),
            ExploreFinder(ProxyClient { _, _ -> ProxyResponse(503, "{}") }).networks(),
        )

        suspend fun kind(client: ProxyClient) = (ExploreFinder(client).load() as ExploreOutcome.Failed).problem.kind
        assertEquals(CheckProblemKind.RATE_LIMITED, kind(ProxyClient { _, _ -> ProxyResponse(429, "{}") }))
        assertEquals(CheckProblemKind.SERVER, kind(ProxyClient { _, _ -> ProxyResponse(502, "{}") }))
        assertEquals(CheckProblemKind.OFFLINE, kind(ProxyClient { _, _ -> throw IOException("down") }))
    }
}
