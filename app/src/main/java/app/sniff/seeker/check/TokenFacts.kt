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
)

data class Holder(
    val rank: Int,
    val address: String,
    /** A name CoinGecko gives some wallets, for example an exchange. Often missing. */
    val label: String?,
    val percentage: Double,
)

enum class Verdict { SAFE, CAREFUL, DANGER }

enum class ReasonTone { BAD, WARN, UNKNOWN, NEUTRAL, GOOD }

data class Reason(val tone: ReasonTone, val text: String)

data class TokenReport(
    val facts: TokenFacts,
    val verdict: Verdict,
    /** Two to four reasons, most serious first. */
    val reasons: List<Reason>,
    /** False when the main checks had nothing to go on. */
    val enoughData: Boolean,
    /** An honest caveat about the data, shown under the reasons. */
    val note: String? = null,
)
