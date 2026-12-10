package app.sniff.seeker.check

import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedResolverTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val wif = "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm"
    private val pepe = "0x6982508145454ce325ddbe47a25d4ec3d2311933"

    /** A proxy that only knows /api/resolve. It writes down every call it gets. */
    private class Fake(val answer: (String) -> ProxyResponse) : ProxyClient {
        val posts = mutableListOf<Triple<String, String, Int>>()
        override fun get(path: String, query: Map<String, String>): ProxyResponse = error("no GET expected")
        override fun post(path: String, jsonBody: String): ProxyResponse = error("the resolve call must set its own timeout")
        override fun post(path: String, jsonBody: String, timeoutMs: Int): ProxyResponse {
            posts += Triple(path, jsonBody, timeoutMs)
            return answer(jsonBody)
        }
    }

    private fun token(network: String, address: String, symbol: String, liquidity: Double, confidence: String = "high") =
        JSONObject().put("network", network).put("address", address).put("symbol", symbol).put("name", "$symbol coin")
            .put("liquidity_usd", liquidity).put("confidence", confidence)

    private fun answer(status: String, token: JSONObject? = null, candidates: List<JSONObject> = emptyList(), reason: String? = null) =
        ProxyResponse(
            200,
            JSONObject().put("status", status).put("token", token ?: JSONObject.NULL)
                .put("candidates", JSONArray(candidates)).put("reason", reason ?: JSONObject.NULL).toString(),
        )

    private fun ask(fake: Fake, text: String?): SharedResult = runBlocking {
        when (val look = SharedResolver(fake).look(text)) {
            is SharedLook.Asked -> look.result
            is SharedLook.Address -> error("expected the proxy to be asked")
        }
    }

    @Test
    fun `an address in the text never reaches the proxy`() = runBlocking {
        val fake = Fake { error("the proxy must not be called") }
        var asked = false
        for (text in listOf(
            bonk,
            "aping \$BONK https://dexscreener.com/solana/$bonk",
            "\$PEPE ca: 0x6982508145454Ce325dDbE47a25d4ec3d2311933 lfg",
            "solana:$wif?amount=1",
        )) {
            val look = SharedResolver(fake).look(text) { asked = true }
            assertTrue(text, look is SharedLook.Address)
        }
        assertEquals(SharedLook.Address(bonk), SharedResolver(fake).look("gm $bonk"))
        assertEquals(false, asked)
        assertTrue(fake.posts.isEmpty())
    }

    @Test
    fun `empty text asks nobody`() = runBlocking {
        val fake = Fake { error("the proxy must not be called") }
        for (text in listOf(null, "", "   \n")) {
            assertEquals(SharedLook.Asked(SharedResult.None(SharedNone.NO_TOKEN)), SharedResolver(fake).look(text))
        }
        assertTrue(fake.posts.isEmpty())
    }

    @Test
    fun `a post with a cashtag is sent once, with an 8 second timeout, and resolved`() = runBlocking {
        val text = "\$WIF just flipped everything, dog wif hat szn https://x.com/someone/status/1234567890"
        val fake = Fake { answer("resolved", token("solana", wif, "WIF", 9_000_000.0), listOf(token("solana", wif, "WIF", 9_000_000.0))) }
        var asked = 0
        val look = SharedResolver(fake).look(text) { asked++ }
        assertEquals(SharedLook.Asked(SharedResult.Resolved("solana", wif, "WIF")), look)
        assertEquals(1, asked)
        assertEquals(1, fake.posts.size)
        val (path, body, timeout) = fake.posts[0]
        assertEquals("/api/resolve", path)
        assertEquals(8_000, timeout)
        // Only the text is sent.
        val sent = JSONObject(body)
        assertEquals(listOf("text"), sent.keys().asSequence().toList())
        assertEquals(text, sent.getString("text"))
    }

    @Test
    fun `several candidates are offered as choices, most pool money first as the proxy sent them`() {
        val a = "A".repeat(43) + "1"
        val fake = Fake {
            answer("choose", candidates = listOf(token("solana", wif, "WIF", 500.0), token("base", pepe, "WIF", 150.0), token("solana", bonk, "WIF", 0.0, "medium")))
        }
        assertEquals(
            SharedResult.Choose(listOf(NetworkHit("solana", wif, "WIF", 500.0), NetworkHit("base", pepe, "WIF", 150.0), NetworkHit("solana", bonk, "WIF", 0.0))),
            ask(fake, "WIF looks interesting"),
        )
        // A candidate whose address is not one the app would check is left out, not shown.
        val odd = Fake { answer("choose", candidates = listOf(token("solana", "not an address", "WIF", 9.0), token("Bad Network", a, "WIF", 9.0), token("solana", wif, "WIF", 1.0))) }
        assertEquals(SharedResult.Choose(listOf(NetworkHit("solana", wif, "WIF", 1.0))), ask(odd, "WIF"))
        // Nothing usable left: no choice is made up.
        val empty = Fake { answer("choose", candidates = listOf(token("solana", "nope", "WIF", 9.0))) }
        assertEquals(SharedResult.Failed, ask(empty, "WIF"))
    }

    @Test
    fun `a resolved answer with a bad token is not trusted`() {
        assertEquals(SharedResult.Failed, ask(Fake { answer("resolved", token("solana", "0xnothex", "WIF", 1.0)) }, "WIF"))
        assertEquals(SharedResult.Failed, ask(Fake { answer("resolved") }, "WIF"))
    }

    @Test
    fun `none carries the reason`() {
        assertEquals(SharedResult.None(SharedNone.LINK_ONLY), ask(Fake { answer("none", reason = "link_only") }, "https://x.com/someone/status/1234567890?s=20"))
        assertEquals(SharedResult.None(SharedNone.NO_TOKEN), ask(Fake { answer("none", reason = "no_token") }, "good morning"))
        assertEquals(SharedResult.None(SharedNone.MODEL_UNAVAILABLE), ask(Fake { answer("none", reason = "model_unavailable") }, "is WIF good"))
        assertEquals(SharedResult.None(SharedNone.NO_TOKEN), ask(Fake { answer("none") }, "hello"))
    }

    @Test
    fun `a timeout, a dead network or an error status is Failed`() {
        assertEquals(SharedResult.Failed, ask(Fake { throw SocketTimeoutException("timeout") }, "is WIF good"))
        assertEquals(SharedResult.Failed, ask(Fake { throw IOException("no route") }, "is WIF good"))
        for (status in listOf(400, 429, 502, 503)) {
            assertEquals(SharedResult.Failed, ask(Fake { ProxyResponse(status, """{"error":"x"}""") }, "is WIF good"))
        }
        for (body in listOf("", "<html>", """{"status":"maybe"}""", """{"status":"choose"}""")) {
            assertEquals(body, SharedResult.Failed, ask(Fake { ProxyResponse(200, body) }, "is WIF good"))
        }
    }

    @Test
    fun `long text and emoji are cut so the body fits the proxy's 4 KB limit`() {
        val long = "WIF ".repeat(2_000)
        assertEquals(2_000, JSONObject(SharedResolver.requestBody(long)).getString("text").length)
        val emoji = "🚀".repeat(1_500) + " \$WIF"
        val body = SharedResolver.requestBody(emoji)
        assertTrue(body.toByteArray(Charsets.UTF_8).size <= 4_000)
        assertTrue(JSONObject(body).getString("text").isNotEmpty())
    }

    @Test
    fun `a link-only share gets its own message and the rest keep the old one`() {
        assertEquals(CheckProblemKind.NOTHING_SHARED, CheckMessages.linkOnly().kind)
        assertTrue(CheckMessages.linkOnly().body.contains("paste"))
        assertTrue(CheckMessages.linkOnly().title != CheckMessages.nothingShared().title)
    }

    @Test
    fun `choices from a post show part of the address, so copies can be told apart`() {
        assertEquals("WIF · Solana · EKpQ…zcjm · about \$500 in pools", NetworkChoice.postLabel(NetworkHit("solana", wif, "WIF", 500.0)))
    }
}
