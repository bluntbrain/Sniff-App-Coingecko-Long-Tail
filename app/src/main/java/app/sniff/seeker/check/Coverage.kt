package app.sniff.seeker.check

/** Which parts of a check CoinGecko's data can fill in for a network. */
data class Capabilities(
    /** Trading pools: the money in them, their age, and trading volume. */
    val pools: Boolean,
    /** The list of biggest wallets. */
    val holders: Boolean,
    /** Price history of a pool, which the dip check reads. */
    val ohlcv: Boolean,
)

/**
 * What can be shown for each network. Pools and their price history exist for every
 * network CoinGecko's on-chain data covers: that data is built from pools. Top holders
 * exist only for the networks CoinGecko's docs list under "Supported networks" for
 * "Top Token Holders by Token Address"
 * (https://docs.coingecko.com/reference/top-token-holders-token-address, read 10 Dec 2026).
 */
object Coverage {
    val HOLDER_NETWORKS: Set<String> = setOf(
        "solana", "eth", "base", "bsc", "polygon_pos", "arbitrum", "optimism", "avax", "stable",
        "robinhood", "linea", "arc", "monad", "unichain", "zksync", "world-chain", "hyperevm",
        "ton", "sui-network", "ronin", "bittensor",
    )

    fun of(network: String): Capabilities =
        Capabilities(pools = true, holders = network in HOLDER_NETWORKS, ohlcv = true)

    const val HOLDERS_NOT_ON_CHAIN = "Top holders aren't in CoinGecko's data for this chain."
    const val HOLDERS_NOT_FOR_TOKEN = "CoinGecko has no holder data for this token."
    const val HOLDERS_NOT_CHECKED = "So Sniff did not check who holds it. The verdict comes from the other checks only."
    const val NO_POOLS = "CoinGecko shows no trading pool for this token, so there are no price moves to read."

    /** Why the holders card is empty, or null when there is holder data to show. */
    fun holdersGap(facts: TokenFacts): String? = when {
        facts.top10HolderPct != null || facts.topHolders.isNotEmpty() -> null
        !of(facts.network).holders -> HOLDERS_NOT_ON_CHAIN
        else -> HOLDERS_NOT_FOR_TOKEN
    }

    /** Why the dip check has nothing to say, or null when it has data. */
    fun dipGap(facts: TokenFacts): String? = when {
        facts.priceChange24hPct != null -> null
        facts.poolCount == 0 -> NO_POOLS
        else -> DipCheck.NO_DATA
    }
}
