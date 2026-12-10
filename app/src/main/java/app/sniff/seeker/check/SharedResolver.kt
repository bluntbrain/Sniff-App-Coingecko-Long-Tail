package app.sniff.seeker.check

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Why the proxy found no token in a shared post. */
enum class SharedNone { NO_TOKEN, LINK_ONLY, MODEL_UNAVAILABLE }

/** What the proxy made of shared text that holds no address. */
sealed interface SharedResult {
    /** One token, named clearly in the post and found on CoinGecko. Safe to check straight away. */
    data class Resolved(val network: String, val address: String, val symbol: String?) : SharedResult

    /** More than one token fits, or the match is not certain. The person picks. */
    data class Choose(val hits: List<NetworkHit>) : SharedResult

    data class None(val reason: SharedNone) : SharedResult

    /** The proxy could not be reached, timed out, or sent something that is not an answer. */
    data object Failed : SharedResult
}

/** What to do with text shared from another app. */
sealed interface SharedLook {
    /** The text holds an address. It is checked as it is and nothing else is asked. */
    data class Address(val address: String) : SharedLook

    /** No address in the text, so the proxy was asked which token the post is about. */
    data class Asked(val result: SharedResult) : SharedLook
}

/**
 * Works out which token a shared post is about.
 *
 * A post from X usually has a cashtag or a name and no address. For those the proxy asks
 * a model to read the words, then confirms every candidate on CoinGecko before it answers.
 * The model only helps find the token. It never sees or changes the verdict: once a token
 * is found it is checked by [TokenChecker] and judged by [VerdictRules], like any other.
 *
 * Text that already holds an address never goes to the proxy's /api/resolve at all.
 */
class SharedResolver(
    private val client: ProxyClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * [onAsk] runs just before the proxy is asked, so the screen can say it is looking.
     * It does not run when the text holds an address or is empty.
     */
    suspend fun look(text: String?, onAsk: () -> Unit = {}): SharedLook {
        val address = text?.let(AddressFinder::find)
        if (address != null) return SharedLook.Address(address)
        if (text.isNullOrBlank()) return SharedLook.Asked(SharedResult.None(SharedNone.NO_TOKEN))
        onAsk()
        return SharedLook.Asked(resolve(text))
    }

    private suspend fun resolve(text: String): SharedResult = withContext(io) {
        try {
            val response = client.post(PATH, requestBody(text), TIMEOUT_MS)
            if (response.status != 200) return@withContext SharedResult.Failed
            parse(response.body)
        } catch (e: IOException) {
            SharedResult.Failed
        }
    }

    companion object {
        const val PATH = "/api/resolve"
        const val TIMEOUT_MS = 8_000
        const val MAX_CHARS = 2_000
        /** The proxy refuses a body over 4 KB. Emoji take several bytes each, so characters alone are not enough. */
        const val MAX_BODY_BYTES = 4_000
        const val MAX_CHOICES = 3

        private val NETWORK_ID = Regex("^[a-z0-9][a-z0-9_-]{0,49}$")

        fun requestBody(text: String): String {
            var cut = text.trim().take(MAX_CHARS)
            while (true) {
                val body = JSONObject().put("text", cut).toString()
                if (body.toByteArray(Charsets.UTF_8).size <= MAX_BODY_BYTES || cut.isEmpty()) return body
                cut = cut.dropLast(100)
            }
        }

        /** Reads the proxy's answer. Anything that is not a clean answer is [SharedResult.Failed]. */
        fun parse(body: String): SharedResult {
            val json = try {
                JSONObject(body)
            } catch (e: JSONException) {
                return SharedResult.Failed
            }
            return when (json.optString("status")) {
                "resolved" -> {
                    val token = json.optJSONObject("token")?.let(::hit) ?: return SharedResult.Failed
                    SharedResult.Resolved(token.network, token.address, token.symbol)
                }
                "choose" -> {
                    val list = json.optJSONArray("candidates") ?: return SharedResult.Failed
                    val hits = (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.let(::hit) }
                        .distinctBy { it.network to it.address }
                        .take(MAX_CHOICES)
                    if (hits.isEmpty()) SharedResult.Failed else SharedResult.Choose(hits)
                }
                "none" -> SharedResult.None(
                    when (json.optString("reason")) {
                        "link_only" -> SharedNone.LINK_ONLY
                        "model_unavailable" -> SharedNone.MODEL_UNAVAILABLE
                        else -> SharedNone.NO_TOKEN
                    },
                )
                else -> SharedResult.Failed
            }
        }

        /** One token from the answer, or null if its network or address is not a shape the app would check. */
        private fun hit(token: JSONObject): NetworkHit? {
            val network = token.optString("network")
            val address = token.optString("address")
            if (!NETWORK_ID.matches(network)) return null
            val valid = if (network == Networks.SOLANA) SolanaAddress.isValid(address) else ChainDetector.detect(address) != AddressKind.Invalid
            if (!valid) return null
            val symbol = token.optString("symbol").trim().take(20).takeIf { it.isNotEmpty() && token.opt("symbol") is String }
            val liquidity = token.opt("liquidity_usd")?.toString()?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 0.0
            return NetworkHit(network, address, symbol, liquidity)
        }
    }
}
