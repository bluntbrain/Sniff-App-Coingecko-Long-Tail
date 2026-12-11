package app.sniff.seeker.check

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Runs the real HTTP client and checker against a fake proxy on localhost.
 * The fake answers like proxy/netlify/functions/api.js does. The live proxy is not called.
 */
class TokenCheckerTest {
    private lateinit var server: HttpServer
    private val requests = mutableListOf<String>()
    private val headers = mutableListOf<Map<String, List<String>>>()
    private val queries = mutableListOf<String>()
    private val poolPage = "/api/onchain/networks/solana/pools/${Fixtures.POOL_1}"

    /** path suffix after the address ("", "/info", "/pools") -> status and body */
    private val answers = mutableMapOf<String, Pair<Int, String>>()

    private val base = "/api/onchain/networks/solana/tokens/${Fixtures.ADDRESS}"
    private val now = Instant.parse("2026-12-09T12:00:00Z")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            synchronized(requests) {
                requests += "${exchange.requestMethod} $path"
                headers += exchange.requestHeaders.toMap()
            }
            val (status, body) = answers[path.removePrefix(base)]
                ?.takeIf { path.startsWith(base) }
                ?: answers[path]
                ?: (404 to """{"error":"not_found"}""")
            synchronized(requests) { queries += exchange.requestURI.rawQuery.orEmpty() }
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        healthy()
    }

    @After
    fun stop() = server.stop(0)

    private fun healthy() {
        answers["/info"] = 200 to Fixtures.INFO
        answers[""] = 200 to Fixtures.TOKEN
        answers["/pools"] = 200 to Fixtures.POOLS
    }

    /** Every call answers, holders and the main pool's page included. */
    private fun fullyChecked() {
        answers["/info"] = 200 to Fixtures.INFO_CHECKED
        answers["/top_holders"] = 200 to Fixtures.HOLDERS
        answers[poolPage] = 200 to Fixtures.POOL_PAGE
    }

    private fun all(status: Int, body: String) {
        for (key in listOf("/info", "", "/pools")) answers[key] = status to body
    }

    private fun checker(url: String = "http://127.0.0.1:${server.address.port}") =
        TokenChecker(HttpProxyClient(url, timeoutMs = 3_000), now = { now })

    private fun check(input: String = Fixtures.ADDRESS, checker: TokenChecker = checker()) =
        runBlocking { checker.check(input) }

    private fun problem(outcome: CheckOutcome) = (outcome as CheckOutcome.Failed).problem.kind
    private fun report(outcome: CheckOutcome) = (outcome as CheckOutcome.Found).report

    @Test
    fun `a token with every answer passes, using six proxy routes and no coin search`() {
        fullyChecked()
        val report = report(check("  ${Fixtures.ADDRESS}\n"))
        assertEquals(Verdict.PASS, report.verdict)
        // The sample token answer has no market cap, so the two checks that need one are named as not run.
        assertEquals(
            "No red flags in 9 of 15 checks. Not run: honeypot, pool money against market cap, delisted while trading, supply in circulation, supply growth and trading venues. No source: community reports.",
            report.headline,
        )
        assertEquals("Bonk", report.facts.name)
        assertEquals(99.5, report.facts.lockedLiquidityPct!!, 0.0)
        assertEquals(18.0, VerdictRules.concentration(report.facts)!!.top10ExPoolsPct, 0.0001)
        assertEquals(
            setOf(
                "GET $base", "GET $base/info", "GET $base/pools", "GET $base/top_holders", "GET $poolPage",
                "GET /api/coins/bonk", "GET /api/coins/bonk/tickers", "GET /api/coins/bonk/market_chart",
                // The two daily lists. One try each: they failed here, so nothing was kept.
                "GET /api/coins/list", "GET /api/exchanges",
            ),
            requests.toSet(),
        )
        assertEquals(10, requests.size)
        // The coin page was a 404 here. A listed token with no coin page has no rank and is no stablecoin.
        assertEquals(null, report.facts.coinPage)
        assertEquals(false, report.facts.isStablecoin)
    }

    @Test
    fun `a listed token's coin page is read for CoinGecko's rank and categories, and a refused one counts as rate limited`() {
        fullyChecked()
        // The real coin page for Bonk, saved from the live proxy on 10 December 2026.
        val page = checkNotNull(javaClass.getResourceAsStream("/live/verdict/bonk-coin.json")).bufferedReader().use { it.readText() }
        answers["/api/coins/bonk"] = 200 to page
        val facts = report(check()).facts
        assertEquals(161, facts.marketCapRank)
        assertEquals(false, facts.isStablecoin)
        assertTrue("Meme" in facts.coinPage!!.categories)

        answers["/api/coins/bonk"] = 429 to """{"error":"rate_limited"}"""
        val refused = report(check()).facts
        assertEquals(null, refused.coinPage)
        assertTrue(refused.rateLimited)
    }

    @Test
    fun `no holders object and no holder list is a caution, not a pass and not a crash`() {
        fullyChecked()
        answers["/info"] = 200 to Fixtures.INFO
        answers.remove("/top_holders")
        val report = report(check())
        assertEquals(Verdict.CAUTION, report.verdict)
        assertNull(report.facts.top10HolderPct)
        assertNull(report.facts.holderCount)
        assertEquals("CoinGecko has no holder data for this token.", report.reasons.single { it.check == Check.TOP10 }.text)
    }

    @Test
    fun `a main pool page that is a 404 is a caution about locked liquidity`() {
        fullyChecked()
        answers[poolPage] = 404 to """{"error":"upstream_error","upstream_status":404}"""
        val report = report(check())
        assertEquals(Verdict.CAUTION, report.verdict)
        assertNull(report.facts.lockedLiquidityPct)
        assertEquals(
            "Sniff couldn't read its main pool, so it doesn't know if the liquidity is locked.",
            report.reasons.single { it.check == Check.LOCKED }.text,
        )
        // A pool page that answers but has no lock figure says so in other words.
        answers[poolPage] = 200 to Fixtures.POOL_PAGE_LOCK_UNKNOWN
        assertEquals(
            "CoinGecko doesn't say whether the liquidity in its main pool is locked.",
            report(check()).reasons.single { it.check == Check.LOCKED }.text,
        )
    }

    @Test
    fun `a rate limit on the optional calls still gives a report that says so`() {
        fullyChecked()
        answers["/top_holders"] = 429 to """{"error":"rate_limited"}"""
        answers[poolPage] = 429 to """{"error":"rate_limited"}"""
        val report = report(check())
        assertEquals(Verdict.CAUTION, report.verdict)
        assertTrue(report.facts.rateLimited)
        assertTrue(report.notes.contains(VerdictRules.RATE_LIMITED_NOTE))
        // The info answer still carries a top 10 figure, pools included. No number is made up from it.
        assertEquals(ReasonTone.GOOD, report.reasons.single { it.check == Check.TOP10 }.tone)
        assertEquals(ReasonTone.UNKNOWN, report.reasons.single { it.check == Check.BIGGEST_WALLET }.tone)
    }

    @Test
    fun `an unlisted token is looked up by ticker and a listed coin with that ticker is a red flag`() {
        fullyChecked()
        answers["/info"] = 200 to Fixtures.INFO_UNLISTED_BONK
        answers[""] = 200 to """{"data":{"attributes":{"name":"Bonk Inu","symbol":"BONK","coingecko_coin_id":null,"total_reserve_in_usd":"90000"}}}"""
        // The real answer the live proxy gave for this search on 10 December 2026.
        answers["/api/search"] = 200 to javaClass.getResourceAsStream("/live/verdict/search-bonk.json")!!.bufferedReader().use { it.readText() }
        val report = report(check())
        assertTrue(requests.contains("GET /api/search"))
        assertTrue(queries.contains("query=BONK"))
        assertEquals(Verdict.DANGER, report.verdict)
        val ticker = report.reasons.single { it.check == Check.TICKER }
        assertEquals(ReasonTone.BAD, ticker.tone)
        assertTrue(ticker.text, Regex("CoinGecko lists a different coin as BONK \\(Bonk, rank #\\d+\\)\\. This contract isn't it\\.").matches(ticker.text))

        // If the search fails, the check is named as not run. It is not a red flag and not a clear.
        answers["/api/search"] = 502 to """{"error":"upstream_error"}"""
        assertEquals(ReasonTone.UNKNOWN, report(check()).reasons.single { it.check == Check.TICKER }.tone)
    }

    @Test
    fun `no key or secret header is ever sent`() {
        check()
        val names = headers.flatMap { it.keys }.map { it.lowercase() }.toSet()
        assertFalse(names.any { it.contains("key") || it.contains("authorization") || it.contains("secret") })
    }

    @Test
    fun `a bad address is caught before any request`() {
        for (bad in listOf("", "hello", "two words here", "abc/def/ghi", "0x12/../key", "a".repeat(129))) {
            assertEquals(bad, CheckProblemKind.BAD_ADDRESS, problem(check(bad)))
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `proxy 400 is a bad address`() {
        all(400, """{"error":"invalid_address"}""")
        assertEquals(CheckProblemKind.BAD_ADDRESS, problem(check()))
    }

    @Test
    fun `proxy 404 is token not found`() {
        all(404, """{"error":"upstream_error","upstream_status":404}""")
        assertEquals(CheckProblemKind.NOT_FOUND, problem(check()))
    }

    @Test
    fun `proxy 429 is rate limited`() {
        all(429, """{"error":"rate_limited"}""")
        assertEquals(CheckProblemKind.RATE_LIMITED, problem(check()))
    }

    @Test
    fun `proxy 5xx, 401 and junk bodies are a server problem`() {
        all(502, """{"error":"upstream_error","upstream_status":500}""")
        assertEquals(CheckProblemKind.SERVER, problem(check()))
        all(503, """{"error":"not_configured"}""")
        assertEquals(CheckProblemKind.SERVER, problem(check()))
        all(401, """{"error":"unauthorized"}""")
        assertEquals(CheckProblemKind.SERVER, problem(check()))
        all(200, "<html>not json</html>")
        assertEquals(CheckProblemKind.SERVER, problem(check()))
    }

    @Test
    fun `no connection is an offline problem`() {
        server.stop(0)
        assertEquals(CheckProblemKind.OFFLINE, problem(check()))
    }

    @Test
    fun `missing pool data gives caution with not enough data, never a pass`() {
        answers["/pools"] = 502 to """{"error":"upstream_error"}"""
        answers[""] = 404 to """{"error":"upstream_error"}"""
        val report = report(check())
        assertEquals(Verdict.CAUTION, report.verdict)
        assertEquals("Bonk", report.facts.name)
        assertEquals(ReasonTone.UNKNOWN, report.reasons.single { it.check == Check.LIQUIDITY }.tone)
        assertTrue(report.reasons.any { it.text.startsWith("Not enough data") })
    }

    @Test
    fun `a token with no pools is danger, because there is nowhere to sell it`() {
        answers["/info"] = 200 to Fixtures.INFO_UNLISTED
        answers[""] = 200 to """{"data":{"attributes":{"name":"Moon Pup","symbol":"MPUP","coingecko_coin_id":null}}}"""
        answers["/pools"] = 200 to Fixtures.POOLS_EMPTY
        val report = report(check())
        assertEquals(Verdict.DANGER, report.verdict)
        assertEquals("We found no trading pool for this token, so there may be no way to sell it.", report.reasons.first().text)
    }

    @Test
    fun `the client refuses paths outside the proxy api`() {
        val client = HttpProxyClient("http://127.0.0.1:${server.address.port}")
        assertThrows(IllegalArgumentException::class.java) { client.get("/v3/coins", emptyMap()) }
        assertEquals("https://sniff-api.netlify.app", HttpProxyClient.BASE_URL)
    }

    @Test
    fun `a failing fake client maps to offline too`() {
        val failing = TokenChecker(ProxyClient { _, _ -> throw IOException("down") }, now = { now })
        assertEquals(CheckProblemKind.OFFLINE, problem(check(checker = failing)))
    }

    @Test
    fun `every problem has friendly copy`() {
        val all = listOf(
            CheckMessages.badAddress(), CheckMessages.notFound(), CheckMessages.rateLimited(),
            CheckMessages.offline(), CheckMessages.server(), CheckMessages.nothingShared(),
            CheckMessages.notFound("Ethereum"), CheckMessages.notFoundAnywhere(), CheckMessages.bitcoinAddress(),
        )
        assertEquals(CheckProblemKind.entries.toSet(), all.map { it.kind }.toSet())
        for (p in all) {
            assertTrue(p.title.isNotBlank() && p.body.isNotBlank())
            assertFalse(Regex("\\b\\d{3}\\b").containsMatchIn(p.title + p.body))
        }
    }
}
