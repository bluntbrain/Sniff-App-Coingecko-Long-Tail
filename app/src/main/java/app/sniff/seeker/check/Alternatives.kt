package app.sniff.seeker.check

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A token from the trending list whose biggest pool passes Sniff's basic rules. */
data class Alternative(
    val address: String,
    /** The token's short name as the pool shows it, for example "BONK". */
    val name: String,
    val liquidityUsd: Double,
    val volume24hUsd: Double?,
    val poolCreatedAt: Instant,
)

/**
 * Picks tokens to show under a Careful or Danger verdict. They come from CoinGecko's
 * trending Solana pools, and each one must pass the same rules as a normal check
 * (pool money, age, trading, no big fall). Holders are not checked here, so the app
 * calls these "stronger basics", not "safe". Tapping one runs the full check.
 */
object Alternatives {
    const val MAX = 3

    /** What a suggestion must have. These are pool basics only, not a full check. */
    const val MIN_LIQUIDITY_USD = 50_000.0
    const val MIN_VOLUME_USD = 1_000.0
    val MIN_AGE: java.time.Duration = java.time.Duration.ofDays(30)
    const val MAX_DROP_PCT = -50.0
    const val MAX_TOP10_PCT = 50.0
    const val TRENDING_PATH = "/api/onchain/networks/solana/trending_pools"

    /** Trending pools on one network. */
    fun trendingPath(network: String): String = "/api/onchain/networks/$network/trending_pools"
    const val MEGAFILTER_PATH = "/api/onchain/pools/megafilter"

    /**
     * Asks CoinGecko's megafilter for Solana pools that already meet the rules' minimums:
     * pool money, age, trading, no big fall, top 10 wallets under the Careful line, listed
     * on CoinGecko. The app then orders them by pool size. [pick] still runs the rules on whatever comes back.
     */
    val MEGAFILTER_QUERY: Map<String, String> = mapOf(
        "reserve_in_usd_min" to MIN_LIQUIDITY_USD.toLong().toString(),
        "h24_volume_usd_min" to MIN_VOLUME_USD.toLong().toString(),
        "pool_created_hour_min" to MIN_AGE.toHours().toString(),
        "price_change_percentage_min" to MAX_DROP_PCT.toLong().toString(),
        "price_change_percentage_duration" to "24h",
        "top_10_holders_percentage_max" to MAX_TOP10_PCT.toLong().toString(),
        // Known honeypots are left out. Most tokens have no honeypot result, so those stay in.
        "checks" to "on_coingecko,no_honeypot",
        "include_unknown_honeypot_tokens" to "true",
        // Trending order gives a mix of tokens. By volume the page is mostly SOL and stablecoin pools.
        "sort" to "h24_trending",
    )

    fun pick(body: String, exclude: String, now: Instant, network: String = Networks.SOLANA): List<Alternative> =
        TokenParser.parsePoolList(body, network)
            .asSequence()
            .filter { !it.baseAddress.equals(exclude, ignoreCase = true) }
            .filter { if (network == Networks.SOLANA) SolanaAddress.isValid(it.baseAddress) else ChainDetector.detect(it.baseAddress) != AddressKind.Invalid }
            .filter { passesRules(it, now) }
            .mapNotNull { pool ->
                Alternative(
                    address = pool.baseAddress,
                    name = pool.baseName ?: return@mapNotNull null,
                    liquidityUsd = pool.liquidityUsd ?: return@mapNotNull null,
                    volume24hUsd = pool.volume24hUsd,
                    poolCreatedAt = pool.createdAt ?: return@mapNotNull null,
                )
            }
            .sortedByDescending { it.liquidityUsd }
            .distinctBy { it.address }
            .take(MAX)
            .toList()

    /** Pool money, trading and age must all be known and healthy, with no big fall in the last day. */
    private fun passesRules(pool: TokenParser.PoolItem, now: Instant): Boolean {
        val liquidity = pool.liquidityUsd ?: return false
        val volume = pool.volume24hUsd ?: return false
        val created = pool.createdAt ?: return false
        val change = pool.priceChange24hPct
        return liquidity >= MIN_LIQUIDITY_USD &&
            volume >= MIN_VOLUME_USD &&
            java.time.Duration.between(created, now) >= MIN_AGE &&
            (change == null || change > MAX_DROP_PCT)
    }
}

/**
 * Finds alternatives through the proxy: the megafilter first, then trending pools if
 * that fails or has nothing usable. Any failure gives an empty list.
 */
class AlternativesFinder(
    private val client: ProxyClient,
    private val now: () -> Instant = Instant::now,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Suggestions come from the same network as the token that was checked. */
    suspend fun find(exclude: String, network: String = Networks.SOLANA): List<Alternative> = withContext(io) {
        // On Solana the request is exactly what it always was. Elsewhere it names the network.
        val megaQuery = if (network == Networks.SOLANA) Alternatives.MEGAFILTER_QUERY else Alternatives.MEGAFILTER_QUERY + ("networks" to network)
        fetch(Alternatives.MEGAFILTER_PATH, megaQuery, exclude, network)
            .ifEmpty { fetch(Alternatives.trendingPath(network), emptyMap(), exclude, network) }
    }

    private fun fetch(path: String, query: Map<String, String>, exclude: String, network: String): List<Alternative> = try {
        val response = client.get(path, query)
        if (response.status == 200) Alternatives.pick(response.body, exclude, now(), network) else emptyList()
    } catch (e: IOException) {
        emptyList()
    }
}
