package app.sniff.seeker.wallet

import app.sniff.seeker.check.AddressFinder
import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Holding(val mint: String, val amount: BigDecimal)

data class WalletHoldings(
    val tokens: List<Holding>,
    val sol: BigDecimal?,
    val missingPrograms: Int = 0,
)

/** Only the Solana RPC sees the public owner. The market-data proxy only receives mints. */
class WalletReader(private val request: (JSONObject) -> JSONObject = ::mainnet) {
    suspend fun read(owner: String): WalletHoldings = coroutineScope {
        require(AddressFinder.isAddress(owner))
        val programs = listOf(TOKEN_PROGRAM, TOKEN_2022).map { program ->
            async {
                attempt {
                    val config = JSONObject().put("encoding", "jsonParsed").put("commitment", "confirmed")
                    val params = JSONArray().put(owner).put(JSONObject().put("programId", program)).put(config)
                    parseAccounts(call("getTokenAccountsByOwner", params).getJSONArray("value"), owner, program)
                }
            }
        }
        val native = async {
            attempt {
                val params = JSONArray().put(owner).put(JSONObject().put("commitment", "confirmed"))
                val lamports = call("getBalance", params).get("value").toString()
                require(lamports.matches(RAW_AMOUNT))
                BigDecimal(lamports).movePointLeft(9)
            }
        }
        val results = programs.map { it.await() }
        // A mint can have several token accounts. Sum raw units exactly, including frozen accounts.
        val merged = mutableMapOf<String, BigDecimal>()
        results.filterNotNull().flatten().forEach { (mint, balance) ->
            merged[mint] = (merged[mint] ?: BigDecimal.ZERO) + balance
        }
        WalletHoldings(
            // Check divisible tokens before zero-decimal assets, which often include collectibles.
            tokens = merged.map { Holding(it.key, it.value) }
                .sortedWith(compareBy({ it.amount.scale() == 0 }, { it.mint })),
            sol = native.await(),
            missingPrograms = results.count { it == null },
        )
    }

    private fun call(method: String, params: JSONArray): JSONObject {
        val body = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params)
        val response = request(body)
        if (response.has("error")) throw IOException("Solana RPC unavailable")
        return response.getJSONObject("result")
    }

    private fun parseAccounts(array: JSONArray, owner: String, program: String): List<Holding> = buildList {
        for (i in 0 until array.length()) {
            val account = array.getJSONObject(i).getJSONObject("account")
            require(account.getString("owner") == program)
            val info = account.getJSONObject("data").getJSONObject("parsed").getJSONObject("info")
            require(info.getString("owner") == owner)
            val mint = info.getString("mint")
            require(AddressFinder.isAddress(mint))
            val amount = info.getJSONObject("tokenAmount")
            val raw = amount.getString("amount")
            val decimals = amount.getInt("decimals")
            require(raw.matches(RAW_AMOUNT) && decimals in 0..255)
            val units = BigDecimal(raw).movePointLeft(decimals)
            if (units.signum() > 0) add(Holding(mint, units))
        }
    }

    // A failed program lookup must never turn into a claim that the wallet is empty.
    private suspend fun <T> attempt(block: () -> T): T? = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    companion object {
        const val TOKEN_PROGRAM = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
        const val TOKEN_2022 = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
        private val RAW_AMOUNT = Regex("[0-9]{1,20}")
    }
}

private fun mainnet(body: JSONObject): JSONObject {
    val http = URL("https://api.mainnet-beta.solana.com").openConnection() as HttpURLConnection
    try {
        http.requestMethod = "POST"
        http.connectTimeout = 10_000
        http.readTimeout = 15_000
        http.instanceFollowRedirects = false
        http.doOutput = true
        http.setRequestProperty("Content-Type", "application/json")
        http.outputStream.use { it.write(body.toString().toByteArray()) }
        if (http.responseCode != 200) throw IOException("Solana RPC returned ${http.responseCode}")
        return http.inputStream.bufferedReader().use { reader ->
            val json = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                if (json.length + count > 8 * 1024 * 1024) throw IOException("Token response too large")
                json.append(buffer, 0, count)
            }
            JSONObject(json.toString())
        }
    } finally {
        http.disconnect()
    }
}
