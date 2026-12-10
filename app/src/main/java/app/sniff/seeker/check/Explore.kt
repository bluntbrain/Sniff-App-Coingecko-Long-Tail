package app.sniff.seeker.check

import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** One row on the Explore page: the base token of a trending pool. */
data class TrendingToken(
    val address: String,
    val name: String,
    val symbol: String,
    val priceUsd: Double?,
    val change24hPct: Double?,
    /** The chain's name as shown to people. Sniff only checks Solana tokens today. */
    val chain: String = Explore.CHAIN,
)

sealed interface ExploreOutcome {
    data class Found(val tokens: List<TrendingToken>) : ExploreOutcome
    data class Failed(val problem: CheckProblem) : ExploreOutcome
}

/**
 * The Explore list: tokens from CoinGecko's trending Solana pools, in CoinGecko's order.
 * Being on this list says nothing about a token. Tapping a row runs the normal check.
 */
object Explore {
    const val PATH = Alternatives.TRENDING_PATH
    const val CHAIN = "Solana"
    const val MAX = 20

    /** Asks for each pool's base token too, which carries the full name and symbol. */
    val QUERY: Map<String, String> = mapOf("include" to "base_token", "duration" to "24h")

    /** Tokens people did not come to browse: the pools' usual other half. */
    private val SKIPPED = setOf(
        "So11111111111111111111111111111111111111112", // Wrapped SOL
        "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", // USDC
        "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB", // USDT
    )

    fun parse(body: String): List<TrendingToken> {
        val root = try {
            JSONObject(body)
        } catch (e: JSONException) {
            return emptyList()
        }
        val data = root.optJSONArray("data") ?: return emptyList()

        // "included" holds the tokens, keyed by ids like "solana_<address>".
        val named = HashMap<String, Pair<String?, String?>>()
        val included = root.optJSONArray("included")
        for (i in 0 until (included?.length() ?: 0)) {
            val item = included?.optJSONObject(i) ?: continue
            val attrs = item.optJSONObject("attributes") ?: continue
            named[item.optString("id")] = text(attrs, "name") to text(attrs, "symbol")
        }

        val out = ArrayList<TrendingToken>()
        val seen = HashSet<String>()
        for (i in 0 until data.length()) {
            val pool = data.optJSONObject(i) ?: continue
            val id = pool.optJSONObject("relationships")?.optJSONObject("base_token")
                ?.optJSONObject("data")?.optString("id").orEmpty()
            if (!id.startsWith("solana_")) continue
            val address = id.removePrefix("solana_")
            if (!SolanaAddress.isValid(address) || address in SKIPPED || !seen.add(address)) continue
            val attrs = pool.optJSONObject("attributes") ?: continue
            // A pool is named like "BONK / SOL", so its first half is the symbol.
            val poolSymbol = text(attrs, "name")?.substringBefore(" / ")?.trim()?.takeIf { it.isNotEmpty() }
            val symbol = named[id]?.second ?: poolSymbol ?: continue
            out += TrendingToken(
                address = address,
                name = clip(named[id]?.first ?: symbol, 40),
                symbol = clip(symbol, 12),
                priceUsd = number(attrs, "base_token_price_usd")?.takeIf { it > 0 },
                change24hPct = attrs.optJSONObject("price_change_percentage")?.let { number(it, "h24") },
            )
            if (out.size == MAX) break
        }
        return out
    }

    /** "$1,234", "$12.35", "$0.4512", "$0.00002891", or "No price". */
    fun price(usd: Double?): String = when {
        usd == null -> "No price"
        usd >= 1_000 -> "$" + String.format(Locale.US, "%,.0f", usd)
        usd >= 1 -> "$" + String.format(Locale.US, "%.2f", usd)
        usd >= 0.01 -> "$" + String.format(Locale.US, "%.4f", usd)
        usd >= 0.000_000_01 -> "$" + String.format(Locale.US, "%.10f", usd).trimEnd('0').let(::fourDigits)
        else -> "under $0.00000001"
    }

    /** Keeps four digits after the leading zeros of a small price. */
    private fun fourDigits(text: String): String {
        val firstDigit = text.indexOfFirst { it in '1'..'9' }
        return if (firstDigit < 0) text else text.take(firstDigit + 4)
    }

    /** "+12.4%", "-3%", "0%", or "No 24h change". Very big moves are shown whole: "+2,320%". */
    fun change(pct: Double?): String = when {
        pct == null -> "No 24h change"
        Math.abs(pct) < 0.05 -> "0%"
        Math.abs(pct) >= 1_000 -> (if (pct > 0) "+" else "-") + String.format(Locale.US, "%,.0f", Math.abs(pct)) + "%"
        else -> (if (pct > 0) "+" else "-") + VerdictRules.percent(Math.abs(pct)) + "%"
    }

    private fun clip(text: String, max: Int): String = if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"

    private fun text(obj: JSONObject, key: String): String? {
        if (obj.isNull(key)) return null
        return (obj.opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun number(obj: JSONObject, key: String): Double? {
        if (obj.isNull(key)) return null
        return obj.opt(key).toString().toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}

/** Loads the Explore list through the proxy. */
class ExploreFinder(
    private val client: ProxyClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun load(): ExploreOutcome = withContext(io) {
        try {
            val response = client.get(Explore.PATH, Explore.QUERY)
            when (response.status) {
                200 -> ExploreOutcome.Found(Explore.parse(response.body))
                429 -> ExploreOutcome.Failed(CheckMessages.rateLimited())
                else -> ExploreOutcome.Failed(CheckMessages.server())
            }
        } catch (e: IOException) {
            ExploreOutcome.Failed(CheckMessages.offline())
        }
    }
}
