package app.sniff.seeker.check

import java.time.Instant

/**
 * What we actually learned about a token from the proxy. Every field is nullable:
 * null means "the data did not tell us", never "zero" or "no".
 */
data class TokenFacts(
    val address: String,
    /** CoinGecko's id for the network the token is on, for example "solana" or "eth". */
    val network: String = Networks.SOLANA,
    val name: String? = null,
    val symbol: String? = null,
    /** The token's picture on CoinGecko. Only shown, never judged. Null when there is none. */
    val imageUrl: String? = null,
    /** True or false only when the response said so. */
    val listedOnCoinGecko: Boolean? = null,
    /** US dollars sitting in the token's trading pools. */
    val liquidityUsd: Double? = null,
    val volume24hUsd: Double? = null,
    /** How many pools the proxy returned. 0 means it answered and found none. */
    val poolCount: Int? = null,
    /** When the oldest pool we were shown was created. The token itself may be older. */
    val oldestPoolCreatedAt: Instant? = null,
    /** 24 hour price change of the biggest pool, in percent. */
    val priceChange24hPct: Double? = null,
    /** 1 hour price change of the biggest pool, in percent. */
    val priceChange1hPct: Double? = null,
    /** Trading in the biggest pool over the last hour and day, in US dollars. */
    val poolVolume1hUsd: Double? = null,
    val poolVolume24hUsd: Double? = null,
    /** True when the token was only the second coin in every pool we were shown. */
    val poolsAreQuoteSideOnly: Boolean = false,
    /** Share of the supply held by the 10 biggest wallets, in percent. */
    val top10HolderPct: Double? = null,
    /** How many wallets hold the token. */
    val holderCount: Long? = null,
    /** The biggest wallets, largest first. Empty when the holder list was not available. */
    val topHolders: List<Holder> = emptyList(),
    val priceUsd: Double? = null,
    /** Null means CoinGecko gave no market cap. It is never treated as zero. */
    val marketCapUsd: Double? = null,
    val fdvUsd: Double? = null,
    /** CoinGecko's id for the coin this contract is listed as, when it is listed. */
    val coinId: String? = null,
    /** Null when the field was missing. UNKNOWN is CoinGecko's own "unknown", which is not a "no". */
    val honeypot: Honeypot? = null,
    /** As CoinGecko sends them: "no" means nobody can mint or freeze. Null when missing. */
    val mintAuthority: String? = null,
    val freezeAuthority: String? = null,
    val developerAddress: String? = null,
    val developerHoldingPct: Double? = null,
    /** Null when the token did not come from a launchpad, or the data did not say. */
    val launchpadGraduated: Boolean? = null,
    val launchpadProgressPct: Double? = null,
    /** Addresses of the pools CoinGecko returned for this token. */
    val poolAddresses: Set<String> = emptySet(),
    /** The pool CoinGecko ranks first for this token. */
    val mainPoolAddress: String? = null,
    /** The biggest pool's share of all the pool money we saw, in percent. */
    val biggestPoolSharePct: Double? = null,
    /** Share of the main pool's liquidity that is locked, in percent. Null when CoinGecko does not say. */
    val lockedLiquidityPct: Double? = null,
    /** True when the main pool's own page could not be read at all. */
    val mainPoolUnreadable: Boolean = false,
    /** What the coin search said about this ticker. Null when the search was not run or failed. */
    val tickerSearch: TickerSearch? = null,
    /** True when CoinGecko refused one of the calls for being asked too often. */
    val rateLimited: Boolean = false,
    /** CoinGecko's own page for the listed coin. Null when the token is not listed or the page could not be read. */
    val coinPage: CoinPage? = null,
    /**
     * True when the coin's id is in CoinGecko's list of coins it no longer lists, false when the list
     * was read and the id is not in it. Null when there is no coin id or the list could not be read.
     */
    val coinDelisted: Boolean? = null,
    /** Supply at the two ends of CoinGecko's 30 day chart. Null when it could not be worked out. */
    val supplyTrend: SupplyTrend? = null,
    /** True when the 30 day chart was asked for and could not be read at all. */
    val supplyChartUnreadable: Boolean = false,
    /** Where the coin trades, from CoinGecko's tickers. Null when there is no coin id or the call failed. */
    val markets: TickerMarkets? = null,
) {
    /** CoinGecko's market cap rank for the coin, 1 being the biggest. Null when it gives none. */
    val marketCapRank: Int? get() = coinPage?.rank

    /**
     * True only when CoinGecko itself puts the coin in its "Stablecoins" category. A token
     * CoinGecko has not classified is not a stablecoin here, whatever its name or ticker says.
     */
    val isStablecoin: Boolean get() = coinPage?.categories?.contains(CoinPage.STABLECOINS) == true

    /** True for a wallet that is one of the pools CoinGecko named, or that it labels as a pool. */
    fun isIdentifiedPool(holder: Holder): Boolean =
        holder.label.equals("LP", ignoreCase = true) || poolAddresses.any { it.equals(holder.address, ignoreCase = true) }
}

enum class Honeypot { YES, NO, UNKNOWN }

/** What Sniff keeps from CoinGecko's coin page: `market_cap_rank` and the names in `categories`. */
data class CoinPage(val rank: Int?, val categories: List<String>) {
    companion object {
        /** The category name CoinGecko gives every stablecoin, exactly as it sends it. */
        const val STABLECOINS = "Stablecoins"
    }
}

/**
 * Supply implied from CoinGecko's chart: market cap divided by price at the first and the last point
 * where both are above zero. It is not CoinGecko's official circulating supply figure.
 */
data class SupplyTrend(val firstSupply: Double, val lastSupply: Double, val days: Long) {
    val changePct: Double get() = (lastSupply - firstSupply) / firstSupply * 100
}

/** The exchange ticker with the most volume, and how CoinGecko marks it. DEX pools are never it. */
data class TopTicker(val market: String, val stale: Boolean, val anomaly: Boolean)

/**
 * What the coin's tickers say. A pair named by contract address is a DEX pool and is left out of
 * everything here but [tickerCount]. Exchange volume counts only the tickers that remain and are on a
 * venue in CoinGecko's exchange list.
 */
data class TickerMarkets(
    val tickerCount: Int,
    /** Null when no exchange ticker has a volume above zero, for example when every ticker is a DEX pool. */
    val top: TopTicker?,
    /** Null when the exchange list could not be read, so no venue could be ranked. */
    val exchangeVolumeUsd: Double? = null,
    /** The part of [exchangeVolumeUsd] on venues ranked below the line, or with no rank. */
    val lowRankVolumeUsd: Double? = null,
)

/** A CoinGecko-listed coin that uses the same ticker as the token being checked. */
data class ListedCoin(val id: String, val name: String?, val rank: Int)

/** The answer to "does a ranked CoinGecko coin already use this ticker?". Null [sameTicker] means no. */
data class TickerSearch(val sameTicker: ListedCoin?)

data class Holder(
    val rank: Int,
    val address: String,
    /** A name CoinGecko gives some wallets, for example an exchange. Often missing. */
    val label: String?,
    val percentage: Double,
)

enum class Verdict { PASS, CAUTION, DANGER }

/**
 * BAD is a red flag, WARN a caution, UNKNOWN a check that did not run, GOOD a check that came back clear.
 * WAIVED is a fact that would be a red flag on an ordinary token and is not counted on this one, for a
 * reason the result states. It is never shown as clear. NO_SOURCE is a check Sniff has no data source
 * for at all: it is shown so nobody assumes it was done, and it is never counted as a check.
 */
enum class ReasonTone { BAD, WARN, WAIVED, UNKNOWN, NO_SOURCE, NEUTRAL, GOOD }

/** The checks Sniff runs. [label] is how a check is named when it did not run. */
enum class Check(val label: String) {
    HONEYPOT("honeypot"),
    AUTHORITIES("mint and freeze control"),
    TOP10("top 10 wallets"),
    BIGGEST_WALLET("biggest wallet"),
    LIQUIDITY("pool money"),
    LIQUIDITY_VS_CAP("pool money against market cap"),
    LOCKED("locked liquidity"),
    PRICE("price crash"),
    DEVELOPER("developer wallet"),
    POOLS("pool spread and age"),
    SUPPLY("supply in circulation"),
    TICKER("ticker match"),
    LAUNCHPAD("launchpad"),
    DELISTED("delisted while trading"),
    SUPPLY_GROWTH("supply growth"),
    VENUES("trading venues"),
    COMMUNITY("community reports"),
}

data class Reason(val tone: ReasonTone, val text: String, val check: Check? = null)

data class TokenReport(
    val facts: TokenFacts,
    val verdict: Verdict,
    /** One reason per check, most serious first. */
    val reasons: List<Reason>,
    /** False when the main checks had nothing to go on. */
    val enoughData: Boolean,
    /** The line under the verdict, for example "No red flags in 9 of 11 checks. Not run: honeypot." */
    val headline: String = "",
    /** Honest caveats about the data, shown under the reasons. */
    val notes: List<String> = emptyList(),
)
