package app.sniff.seeker.check

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                ?: (404 to """{"error":"not_found"}""")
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
    fun `a healthy token comes back safe, using only the four proxy routes`() {
        val report = report(check("  ${Fixtures.ADDRESS}\n"))
        assertEquals(Verdict.SAFE, report.verdict)
        assertEquals("Bonk", report.facts.name)
        assertEquals(
            setOf("GET $base", "GET $base/info", "GET $base/pools", "GET $base/top_holders"),
            requests.toSet(),
        )
        assertEquals(4, requests.size)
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
    fun `missing pool data gives careful with not enough data, never safe`() {
        answers["/pools"] = 502 to """{"error":"upstream_error"}"""
        answers[""] = 404 to """{"error":"upstream_error"}"""
        val report = report(check())
        assertEquals(Verdict.CAREFUL, report.verdict)
        assertFalse(report.enoughData)
        assertEquals("Bonk", report.facts.name)
        assertTrue(report.reasons.any { it.text.startsWith("Not enough data") })
    }

    @Test
    fun `a token with no pools is careful`() {
        answers["/info"] = 200 to Fixtures.INFO_UNLISTED
        answers[""] = 200 to """{"data":{"attributes":{"name":"Moon Pup","symbol":"MPUP","coingecko_coin_id":null}}}"""
        answers["/pools"] = 200 to Fixtures.POOLS_EMPTY
        val report = report(check())
        assertEquals(Verdict.CAREFUL, report.verdict)
        assertTrue(report.reasons.any { it.text.contains("no trading pool") })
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
