package app.sniff.seeker.check

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainerTest {
    private val now = Instant.parse("2026-12-09T18:30:00Z")
    private val danger = VerdictRules.judge(
        TokenFacts(Fixtures.ADDRESS, liquidityUsd = 2_100.0, volume24hUsd = 40_000.0, poolCount = 1,
            oldestPoolCreatedAt = now.minusSeconds(5 * 3600)),
        now,
    )
    private val safe = TokenReport(
        TokenFacts(Fixtures.ADDRESS),
        Verdict.PASS,
        listOf(Reason(ReasonTone.GOOD, "About \$4M sits in its trading pools.", Check.LIQUIDITY)),
        enoughData = true,
        headline = "No red flags in 12 of 12 checks.",
    )

    private class Fake(val answer: (String) -> ProxyResponse) : ProxyClient {
        val posts = mutableListOf<Pair<String, String>>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse = error("no GET expected")
        override fun post(path: String, jsonBody: String): ProxyResponse {
            posts += path to jsonBody
            return answer(jsonBody)
        }
    }

    private fun reply(verdict: String, sentence: String) =
        ProxyResponse(200, JSONObject().put("verdict", verdict).put("sentence", sentence).toString())

    @Test
    fun `sends the verdict word and the reasons, nothing else`() = runBlocking {
        val fake = Fake { reply("danger", "This token looks dangerous because very little money backs it.") }
        val sentence = Explainer(fake).explain(danger)
        assertEquals("This token looks dangerous because very little money backs it.", sentence)

        val (path, body) = fake.posts.single()
        assertEquals("/api/explain", path)
        val json = JSONObject(body)
        assertEquals(setOf("verdict", "reasons"), json.keys().asSequence().toSet())
        assertEquals("danger", json.getString("verdict"))
        val reasons = json.getJSONArray("reasons")
        assertEquals(minOf(danger.reasons.size, Explainer.MAX_REASONS), reasons.length())
        assertEquals(danger.reasons.first().text, reasons.getString(0))
        assertTrue(body.toByteArray().size < 2_000)
        assertTrue(Fixtures.ADDRESS !in body)
    }

    @Test
    fun `a pass is sent as pass`() = runBlocking {
        val fake = Fake { reply("pass", "No red flags showed up in the checks that ran for this token.") }
        assertEquals("No red flags showed up in the checks that ran for this token.", Explainer(fake).explain(safe))
        assertEquals("pass", JSONObject(fake.posts.single().second).getString("verdict"))
    }

    @Test
    fun `any failure falls back to null`() = runBlocking {
        fun explain(response: ProxyResponse) = runBlocking { Explainer(Fake { response }).explain(danger) }
        assertNull(explain(ProxyResponse(503, """{"error":"explain_unavailable"}""")))
        assertNull(explain(ProxyResponse(429, """{"error":"rate_limited"}""")))
        assertNull(explain(ProxyResponse(402, "{}")))
        assertNull(explain(ProxyResponse(200, "not json")))
        assertNull(explain(ProxyResponse(200, """{"verdict":"danger"}""")))
        assertNull(explain(ProxyResponse(200, """{"verdict":"danger","sentence":""}""")))
        assertNull(Explainer(Fake { throw IOException("down") }).explain(danger))
        // A client that cannot post at all behaves like a network failure.
        assertNull(Explainer(ProxyClient { _, _ -> ProxyResponse(200, "{}") }).explain(danger))
    }

    @Test
    fun `a sentence that argues with the verdict is dropped`() = runBlocking {
        fun explain(report: TokenReport, verdict: String, sentence: String) =
            runBlocking { Explainer(Fake { reply(verdict, sentence) }).explain(report) }
        // The proxy answered for a different verdict.
        assertNull(explain(danger, "normal", "This token looks dangerous because the pool is tiny."))
        assertNull(explain(danger, "danger", "This token looks safe and is a great buy right now."))
        assertNull(explain(danger, "danger", "Honestly it is totally fine, go ahead and buy."))
        assertNull(explain(safe, "pass", "This token is a scam and you should stay away."))
        // A pass is never called safe.
        assertNull(explain(safe, "pass", "This token passed every check and is safe to buy."))
        assertNull(explain(safe, "pass", "Guaranteed profit, this token cannot fail you."))
        assertNull(explain(danger, "danger", "Dangerous token, read more at https://example.com now."))
        assertNull(explain(danger, "danger", "Bad."))
        assertNull(explain(danger, "danger", "x".repeat(300)))
    }

    @Test
    fun `the sentence never changes the report`() = runBlocking {
        val before = danger.copy()
        Explainer(Fake { reply("danger", "This token looks dangerous because very little money backs it.") }).explain(danger)
        assertEquals(before, danger)
        assertEquals(Verdict.DANGER, danger.verdict)
    }

    @Test
    fun `clean tidies spacing, quotes and extra lines`() {
        assertEquals(
            "Be careful: this token is new and thinly traded.",
            Explainer.clean("  \"Be careful:   this token is new\tand thinly traded.\"\nSecond line.", Verdict.CAUTION),
        )
        assertEquals("It is not safe to assume this will hold.", Explainer.clean("It is not safe to assume this will hold.", Verdict.DANGER))
        assertNull(Explainer.clean(null, Verdict.PASS))
    }

    @Test
    fun `the real client posts JSON to the explain route`() {
        var method = ""
        var type = ""
        var sent = ""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/explain") { exchange ->
            method = exchange.requestMethod
            type = exchange.requestHeaders.getFirst("Content-Type").orEmpty()
            sent = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            val out = """{"verdict":"danger","sentence":"This token looks dangerous because very little money backs it."}""".toByteArray()
            exchange.sendResponseHeaders(200, out.size.toLong())
            exchange.responseBody.use { it.write(out) }
        }
        server.start()
        try {
            val client = HttpProxyClient("http://127.0.0.1:${server.address.port}", timeoutMs = 3_000)
            val sentence = runBlocking { Explainer(client).explain(danger) }
            assertEquals("This token looks dangerous because very little money backs it.", sentence)
            assertEquals("POST", method)
            assertEquals("application/json", type)
            assertEquals(Explainer.requestBody(danger), sent)
        } finally {
            server.stop(0)
        }
    }
}
