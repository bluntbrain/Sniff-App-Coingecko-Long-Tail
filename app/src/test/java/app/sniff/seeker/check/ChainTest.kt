package app.sniff.seeker.check

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChainTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val zro = "0x6985884C4392D348587B19cb9eAAf157F13271cd"
    private val btcKey = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"
    private val btcScript = "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy"
    private val btcSegwit = "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh"
    private val btcTaproot = "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0"
    private val tron = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"

    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    @Test
    fun `each kind of address is recognised from its shape`() {
        assertEquals(AddressKind.Solana(bonk), ChainDetector.detect(" $bonk\n"))
        assertEquals(AddressKind.Solana("So11111111111111111111111111111111111111112"), ChainDetector.detect("So11111111111111111111111111111111111111112"))
        // 0x addresses are the same in any capitals, so they are kept in lower case.
        assertEquals(AddressKind.Evm(zro.lowercase()), ChainDetector.detect(zro))
        for (btc in listOf(btcKey, btcScript, btcSegwit, btcTaproot, btcSegwit.uppercase())) {
            assertEquals(btc, AddressKind.Bitcoin(btc), ChainDetector.detect(btc))
        }
        // Other chains are not guessed at: CoinGecko is asked.
        assertEquals(AddressKind.Other(tron), ChainDetector.detect(tron))
        assertEquals(AddressKind.Other("EQCxE6mUtQJKFnGfaROTKOt1lZbDiiX1kCixRv7Nw2Id_sDs"), ChainDetector.detect("EQCxE6mUtQJKFnGfaROTKOt1lZbDiiX1kCixRv7Nw2Id_sDs"))
        assertEquals(AddressKind.Other("0x2::sui::SUI"), ChainDetector.detect("0x2::sui::SUI"))
        for (bad in listOf("", "hello", "two words", "a/b/c/d/e/f", "0x12?x=1&y=2", "x".repeat(129))) {
            assertEquals(bad, AddressKind.Invalid, ChainDetector.detect(bad))
        }
    }

    @Test
    fun `a Bitcoin address and a Solana address of the same length are told apart by what they decode to`() {
        // Both are base58 and 34 characters. One decodes to 25 bytes with a checksum, the other to 32 bytes.
        assertEquals(34, btcKey.length)
        assertTrue(ChainDetector.isBitcoinLegacy(btcKey))
        assertEquals(25, ChainDetector.decodeBase58(btcKey)!!.size)
        assertEquals(32, ChainDetector.decodeBase58(bonk)!!.size)
        assertFalse(ChainDetector.isBitcoinLegacy(bonk))
        // One wrong character breaks the Bitcoin checksum, so it is no longer called Bitcoin.
        val typo = btcKey.dropLast(1) + "b"
        assertFalse(ChainDetector.isBitcoinLegacy(typo))
        assertEquals(AddressKind.Other(typo), ChainDetector.detect(typo))
        assertFalse(ChainDetector.isBitcoinSegwit(btcSegwit.dropLast(1) + "q"))
        // Tron is base58 with a checksum too, but its version byte is not Bitcoin's.
        assertFalse(ChainDetector.isBitcoinLegacy(tron))
    }

    @Test
    fun `one address on many chains is resolved from one real search, biggest pools first`() {
        val hits = NetworkResolver.parse(live("search-all-zro-evm.json"), zro.lowercase())!!
        assertEquals(listOf("base", "eth", "arbitrum", "optimism", "bsc", "polygon_pos", "avax"), hits.map { it.network })
        assertTrue(hits.all { it.address == zro.lowercase() })
        assertTrue(hits.zipWithNext().all { (a, b) -> a.liquidityUsd >= b.liquidityUsd })
        assertEquals("ZRO", hits.first().symbol)
        // Capitals in the pasted address make no difference.
        assertEquals(hits, NetworkResolver.parse(live("search-all-zro-evm.json"), zro.lowercase().replace("ab", "AB")))
    }

    @Test
    fun `a search hit that only matches by name is not counted`() {
        // CoinGecko answered a Bitcoin address with an unrelated pool. Its tokens are not that address.
        assertEquals(emptyList<NetworkHit>(), NetworkResolver.parse(live("search-all-bitcoin-address.json"), btcKey))
        assertEquals(emptyList<NetworkHit>(), NetworkResolver.parse(live("search-all-bitcoin-segwit.json"), btcSegwit))
        assertNull(NetworkResolver.parse("not json", zro))
        assertNull(NetworkResolver.parse("""{"error":"upstream_error"}""", zro))
    }

    private class Recorder(val answer: (String, Map<String, String>) -> ProxyResponse) : ProxyClient {
        val asked = mutableListOf<Pair<String, Map<String, String>>>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse {
            synchronized(asked) { asked += path to query }
            return answer(path, query)
        }
    }

    @Test
    fun `the lookup is one call per address and is remembered`() = runBlocking {
        val client = Recorder { _, _ -> ProxyResponse(200, live("search-all-zro-evm.json")) }
        val resolver = NetworkResolver(client)
        val first = resolver.resolve(zro.lowercase()) as Resolution.Found
        val again = resolver.resolve(zro) as Resolution.Found
        assertEquals(first.hits, again.hits)
        assertEquals(1, client.asked.size)
        assertEquals("/api/onchain/search/pools" to mapOf("query" to zro.lowercase(), "network" to "all"), client.asked.single())
    }

    @Test
    fun `lookup failures are plain problems and are not remembered`() = runBlocking {
        var status = 429
        val client = Recorder { _, _ -> if (status == 0) throw IOException("down") else ProxyResponse(status, "{}") }
        val resolver = NetworkResolver(client)
        assertEquals(CheckProblemKind.RATE_LIMITED, (resolver.resolve(zro) as Resolution.Failed).problem.kind)
        status = 502
        assertEquals(CheckProblemKind.SERVER, (resolver.resolve(zro) as Resolution.Failed).problem.kind)
        status = 0
        assertEquals(CheckProblemKind.OFFLINE, (resolver.resolve(zro) as Resolution.Failed).problem.kind)
        assertEquals(3, client.asked.size)
    }

    @Test
    fun `a Solana address is checked on Solana with the four token calls, the main pool's page, the coin page and no lookup`() = runBlocking {
        val client = Recorder { path, _ ->
            when {
                path.endsWith("/info") -> ProxyResponse(200, Fixtures.INFO)
                path.endsWith("/pools") -> ProxyResponse(200, Fixtures.POOLS)
                path.endsWith("/top_holders") -> ProxyResponse(404, "{}")
                path.startsWith("/api/coins/") -> ProxyResponse(404, "{}")
                else -> ProxyResponse(200, Fixtures.TOKEN)
            }
        }
        val outcome = TokenChecker(client, now = { Instant.parse("2026-12-09T12:00:00Z") }).check(Fixtures.ADDRESS)
        assertEquals("solana", (outcome as CheckOutcome.Found).report.facts.network)
        val base = "/api/onchain/networks/solana/tokens/${Fixtures.ADDRESS}"
        val poolPage = "/api/onchain/networks/solana/pools/${Fixtures.POOL_1}"
        val coin = "/api/coins/bonk"
        assertEquals(
            setOf("$base/info", base, "$base/pools", "$base/top_holders", poolPage, coin, "$coin/tickers", "$coin/market_chart", "/api/coins/list", "/api/exchanges"),
            client.asked.map { it.first }.toSet(),
        )
        assertEquals(10, client.asked.size)
        // No network is ever sent as a parameter: the token calls carry no query at all.
        assertTrue(client.asked.filter { it.first.startsWith("/api/onchain/") }.all { it.second.isEmpty() })
        assertEquals(mapOf("days" to "30"), client.asked.single { it.first == "$coin/market_chart" }.second)
        assertEquals(mapOf("order" to "volume_desc", "include_exchange_logo" to "false"), client.asked.single { it.first == "$coin/tickers" }.second)
        assertEquals(mapOf("status" to "inactive"), client.asked.single { it.first == "/api/coins/list" }.second)
    }

    @Test
    fun `a Bitcoin address is explained without any call, and nothing is judged`() = runBlocking {
        val client = Recorder { _, _ -> error("no call expected") }
        for (btc in listOf(btcKey, btcScript, btcSegwit, btcTaproot)) {
            val problem = (TokenChecker(client).check(btc) as CheckOutcome.Failed).problem
            assertEquals(CheckProblemKind.NOT_A_TOKEN, problem.kind)
            assertTrue(problem.title.contains("Bitcoin"))
        }
        assertTrue(client.asked.isEmpty())
    }

    @Test
    fun `an address on several chains asks the person, one chain goes straight through, none says not enough data`() = runBlocking {
        val many = Recorder { _, _ -> ProxyResponse(200, live("search-all-zro-evm.json")) }
        val choose = TokenChecker(many).check(zro) as CheckOutcome.Choose
        assertEquals(7, choose.hits.size)
        assertEquals(1, many.asked.size)
        assertEquals("Base · ZRO · about ${VerdictRules.usd(choose.hits[0].liquidityUsd)} in pools", NetworkChoice.label(choose.hits[0]))

        // The same real answer, cut down to its Ethereum pools: one chain, so no question.
        val onlyEth = org.json.JSONObject(live("search-all-zro-evm.json")).let { root ->
            val data = root.getJSONArray("data")
            val kept = org.json.JSONArray()
            for (i in 0 until data.length()) if (data.getJSONObject(i).getString("id").startsWith("eth_")) kept.put(data.getJSONObject(i))
            org.json.JSONObject().put("data", kept).toString()
        }
        val one = Recorder { path, _ -> if (path == NetworkResolver.PATH) ProxyResponse(200, onlyEth) else ProxyResponse(404, "{}") }
        val problem = (TokenChecker(one).check(zro) as CheckOutcome.Failed).problem
        assertEquals(CheckProblemKind.NOT_FOUND, problem.kind)
        assertTrue(problem.body.contains("on Ethereum"))
        assertTrue(one.asked.drop(1).all { it.first.startsWith("/api/onchain/networks/eth/tokens/${zro.lowercase()}") })
        assertEquals(5, one.asked.size)

        val none = Recorder { _, _ -> ProxyResponse(200, live("search-all-bitcoin-segwit.json")) }
        val missing = (TokenChecker(none).check(zro) as CheckOutcome.Failed).problem
        assertEquals("Not enough data to check this", missing.title)
        assertEquals(1, none.asked.size)
    }

    @Test
    fun `network names are plain, and unknown ids are tidied`() {
        assertEquals("Ethereum", Networks.name("eth"))
        assertEquals("BNB Chain", Networks.name("bsc"))
        assertEquals("Polygon", Networks.name("polygon_pos"))
        assertEquals("Some new chain", Networks.name("some_new-chain"))
        val ids = Networks.learn("""{"data":[{"id":"zora-network","name":"Zora"},{"id":"../x","name":"bad"},{"id":"eth","name":"Ethereum"}]}""")
        assertEquals(listOf("zora-network", "eth"), ids)
        assertEquals("Zora", Networks.name("zora-network"))
        assertEquals(emptyList<String>(), Networks.learn("nope"))
    }
}
