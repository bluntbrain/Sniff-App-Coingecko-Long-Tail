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
    const val PATH = "/api/onchain/networks/solana/trending_pools"

    fun pick(body: String, exclude: String, now: Instant): List<Alternative> =
        TokenParser.parsePoolList(body)
            .asSequence()
            .filter { it.baseAddress != exclude && SolanaAddress.isValid(it.baseAddress) }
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

    private fun passesRules(pool: TokenParser.PoolItem, now: Instant): Boolean {
        val facts = TokenFacts(
            address = pool.baseAddress,
            liquidityUsd = pool.liquidityUsd,
            volume24hUsd = pool.volume24hUsd,
            poolCount = 1,
            oldestPoolCreatedAt = pool.createdAt,
            priceChange24hPct = pool.priceChange24hPct,
        )
        // Trading volume must be known too: an unknown is fine for a verdict, not for a suggestion.
        return pool.volume24hUsd != null && VerdictRules.judge(facts, now).verdict == Verdict.SAFE
    }
}

/** Fetches the trending list through the proxy. Any failure gives an empty list. */
class AlternativesFinder(
    private val client: ProxyClient,
    private val now: () -> Instant = Instant::now,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun find(exclude: String): List<Alternative> = withContext(io) {
        try {
            val response = client.get(Alternatives.PATH, emptyMap())
            if (response.status == 200) Alternatives.pick(response.body, exclude, now()) else emptyList()
        } catch (e: IOException) {
            emptyList()
        }
    }
}
