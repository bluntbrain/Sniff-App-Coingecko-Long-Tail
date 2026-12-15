package app.sniff.seeker.wallet

import app.sniff.seeker.check.CheckMessages
import app.sniff.seeker.check.CheckOutcome
import app.sniff.seeker.check.Example
import app.sniff.seeker.check.ProxyClient
import app.sniff.seeker.check.ProxyResponse
import app.sniff.seeker.check.TokenFacts
import app.sniff.seeker.check.TokenReport
import app.sniff.seeker.check.Verdict
import app.sniff.seeker.ui.formatBalance
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletScanTest {
    private val owner = "4kg8oh3jdNtn7j2wcS7TrUua31AgbLzDVkBZgTAe44aF"
    private val first = Example.ADDRESS
    private val second = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val third = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"

    private fun account(mint: String, raw: String, program: String, address: String = owner): String =
        """{"account":{"owner":"$program","data":{"parsed":{"info":{
           "owner":"$address","mint":"$mint","state":"frozen",
           "tokenAmount":{"amount":"$raw","decimals":6,"uiAmount":0}
        }}}}}"""

    private fun result(json: String) = JSONObject("""{"result":{"value":$json}}""")

    @Test
    fun `reads both programs, sums identical mints exactly, ignores zero and separates SOL`() = runBlocking {
        val reader = WalletReader { body ->
            val params = body.getJSONArray("params")
            assertEquals(owner, params.getString(0))
            when (body.getString("method")) {
                "getBalance" -> result("1234567890")
                "getTokenAccountsByOwner" -> {
                    val program = params.getJSONObject(1).getString("programId")
                    assertEquals("jsonParsed", params.getJSONObject(2).getString("encoding"))
                    when (program) {
                        WalletReader.TOKEN_PROGRAM -> result(
                            "[${account(first, "9007199254740993", program)},${account(first, "2", program)},${account(third, "0", program)}]",
                        )
                        WalletReader.TOKEN_2022 -> result("[${account(second, "1000000", program)}]")
                        else -> error("unexpected program")
                    }
                }
                else -> error("unexpected wallet call")
            }
        }
        val data = reader.read(owner)
        assertEquals(BigDecimal("1.234567890"), data.sol)
        assertEquals(0, data.missingPrograms)
        assertEquals(mapOf(first to BigDecimal("9007199254.740995"), second to BigDecimal("1.000000")),
            data.tokens.associate { it.mint to it.amount })
    }

    @Test
    fun `a wrong owner never appears, healthy program survives, RPC errors never become zero`() = runBlocking {
        val partial = WalletReader { body ->
            if (body.getString("method") == "getBalance") JSONObject("""{"error":{"code":429}}""")
            else {
                val program = body.getJSONArray("params").getJSONObject(1).getString("programId")
                val address = if (program == WalletReader.TOKEN_2022) second else owner
                result("[${account(first, "7", program, address)}]")
            }
        }.read(owner)
        assertEquals(1, partial.missingPrograms)
        assertNull(partial.sol)
        assertEquals(BigDecimal("0.000007"), partial.tokens.single().amount)
        val unavailable = WalletReader { throw java.io.IOException() }.read(owner)
        assertEquals(2, unavailable.missingPrograms)
        assertNull(unavailable.sol)
    }

    @Test
    fun `a tapped queued token runs next and a failed token can retry alone`() = runBlocking {
        val calls = mutableListOf<String>()
        val holdings = WalletHoldings(listOf(first, second, third).map { Holding(it, BigDecimal.ONE) }, null)
        val wait = CompletableDeferred<Unit>()
        val scanner = WalletScanner(this, { holdings }, { mint ->
            calls.add(mint)
            if (mint == first) wait.await()
            if (mint == second && calls.size == 3) CheckOutcome.Failed(CheckMessages.offline())
            else CheckOutcome.Found(TokenReport(TokenFacts(mint), Verdict.CAUTION, emptyList(), true))
        })
        scanner.start(owner)
        yield()
        assertEquals(first, scanner.state.value.active)
        scanner.prioritize(third)
        wait.complete(Unit)
        withTimeout(2_000) { scanner.state.first { it.finished == 3 } }
        assertEquals(listOf(first, third, second), calls)
        scanner.prioritize(second)
        withTimeout(2_000) { scanner.state.first { it.finished == 3 } }
        assertEquals(listOf(first, third, second, second), calls)
        assertTrue(scanner.state.value.tokens.all { it.report?.facts?.address == it.mint })
    }

    @Test
    fun `switching accounts and disconnecting clear previous holdings even mid scan`() = runBlocking {
        val scanner = WalletScanner(this,
            { WalletHoldings(listOf(Holding(it, BigDecimal.ONE)), null) },
            { CompletableDeferred<CheckOutcome>().await() },
        )
        scanner.start(owner)
        yield()
        scanner.start(second)
        yield()
        assertEquals(second, scanner.state.value.tokens.single().mint)
        scanner.clear()
        assertTrue(scanner.state.value.tokens.isEmpty())
        assertNull(scanner.state.value.owner)
    }

    @Test
    fun `scanner waits for the proxy budget and honors rate limit responses`() {
        var time = 100L
        var status = 200
        val client = ScanClient(ProxyClient { _, _ -> ProxyResponse(status, "") }) { time }
        repeat(21) { client.get("/api/token", emptyMap()) }
        assertEquals(61_000L, client.waitMs())
        time += 61_000
        assertEquals(0L, client.waitMs())
        status = 429
        client.get("/api/token", emptyMap())
        assertEquals(61_000L, client.waitMs())
    }

    @Test
    fun `even tiny positive holdings stay visible`() {
        assertFalse(formatBalance(BigDecimal("0.000000001")) == "0")
        assertEquals("1,250.45", formatBalance(BigDecimal("1250.450000")))
    }
}
