package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * Sniff's verdict rules. Plain rules, no model: the same facts always give the same verdict.
 *
 * Every check ends in one of five states: a red flag, a caution, waived, clear, or not run.
 * One more row, community reports, has no data source at all. It is shown as "no source" and is
 * never counted as a check, run or not.
 *
 * - Any single red flag makes the verdict DANGER. Nothing is averaged.
 * - Otherwise any caution makes it CAUTION, and so does a main check that could not run.
 * - PASS means no red flag, no caution, and the main checks (who holds it, pool money) ran.
 *
 * Waived means the fact is there and would be a red flag on an ordinary token, but CoinGecko's own
 * data says this token is a kind where it is expected. There are three such cases and no others: a small
 * pool-to-market-cap share on a very large coin, mint or freeze control on a stablecoin, and unlocked
 * liquidity in the main pool of a very large stablecoin. A waived
 * fact is shown with its number and its reason, never as clear, and it does not change the verdict.
 *
 * A check only speaks from a fact we have. A missing fact means the check did not run:
 * it is never read as zero, as "no", or as a pass.
 */
object VerdictRules {
    /** Top 10 wallets with identified pools taken out. */
    const val TOP10_RED_PCT = 50.0
    const val TOP10_CAUTION_PCT = 25.0

    /** One wallet that is not an identified pool. */
    const val WALLET_RED_PCT = 30.0
    const val WALLET_CAUTION_PCT = 15.0

    const val LIQUIDITY_RED_USD = 10_000.0

    /** Pool money as a share of market cap. */
    const val LIQUIDITY_VS_CAP_RED_PCT = 2.0

    /**
     * A big listed token: CoinGecko lists it, ranks it in its top [BIG_LISTED_MAX_RANK] coins by
     * market cap, and it has at least [BIG_LISTED_LIQUIDITY_USD] in its pools. Such a coin trades
     * mostly on exchanges, so its on-chain pools are small next to its market cap, and that one
     * comparison is waived. Every other check runs on it as on any token.
     *
     * Rank is used and not a dollar figure because it does not drift as the whole market moves.
     *
     * All three parts must be known to be true. If the listing, the rank or the pool money is
     * missing, the token is not big and listed, so a missing signal never excuses anything.
     */
    const val BIG_LISTED_MAX_RANK = 200
    const val BIG_LISTED_LIQUIDITY_USD = 250_000.0

    fun isBigListed(facts: TokenFacts): Boolean {
        if (facts.coinId == null) return false
        val rank = facts.marketCapRank ?: return false
        val liquidity = facts.liquidityUsd ?: return false
        return rank in 1..BIG_LISTED_MAX_RANK && liquidity >= BIG_LISTED_LIQUIDITY_USD
    }

    /**
     * A top-ranked stablecoin: big and listed by [isBigListed], and in CoinGecko's "Stablecoins"
     * category. Its pools are filled by many market makers who do not lock what they add, so
     * unlocked liquidity in its main pool is waived. Both signals must be known to be true.
     */
    fun isBigListedStablecoin(facts: TokenFacts): Boolean = isBigListed(facts) && facts.isStablecoin

    /** Locked liquidity in the main pool: 0 is a red flag, anything under this a caution. */
    const val LOCKED_CLEAR_PCT = 90.0

    const val DROP_RED_PCT = -50.0

    /** A fall only counts as a red flag when at least this much traded in the day. */
    const val REAL_VOLUME_USD = 10_000.0

    const val DEVELOPER_CAUTION_PCT = 5.0
    const val ONE_POOL_CAUTION_PCT = 95.0
    val NEW_POOL: Duration = Duration.ofHours(24)

    /** Market cap divided by fully diluted value. */
    const val CIRCULATING_CAUTION_PCT = 50.0

    /** Supply implied from the 30 day chart growing by more than this is a caution. */
    const val SUPPLY_GROWTH_CAUTION_PCT = 10.0

    /** An exchange ranked below this by CoinGecko's trust score, or not ranked at all, is a low-rank venue. */
    const val LOW_RANK_ABOVE = 50

    /** More than this share of exchange volume on low-rank venues is a caution. */
    const val LOW_RANK_SHARE_PCT = 50.0

    const val NO_COMMUNITY_SOURCE =
        "Sniff has no source for community reports. CoinGecko removed its community data in August 2026 and " +
            "nothing replaced it, so this was not checked."

    const val QUOTE_SIDE_NOTE =
        "This token is only the second coin in the pools we found, so the pool numbers here are a rough guide."
    const val RATE_LIMITED_NOTE =
        "CoinGecko was busy and refused some of the calls, so some checks did not run. Try again in a minute."
    const val NOT_CHECKED_NOTE =
        "Sniff can't see buy or sell taxes, upgradeable contracts or bundled launch wallets. CoinGecko's data doesn't have them."

    /** The label every concentration number carries. */
    const val TOP10_LABEL = "Top 10 wallets excluding identified pools"

    /** Why a concentration number can still include wallets that are not ordinary holders. */
    fun concentrationCaveat(network: String): String =
        if (network == Networks.SOLANA) "Exchange and team wallets can't be excluded on Solana, so they are still counted."
        else "Exchange and team wallets can't be excluded, so they are still counted."

    /** The main checks. If one of these did not run, the verdict cannot be a pass. */
    val CORE: Set<Check> = setOf(Check.TOP10, Check.BIGGEST_WALLET, Check.LIQUIDITY)

    /** What the holder list says once identified pools are taken out. */
    data class Concentration(
        /** Share held by the wallets in the top 10 that are not identified pools. */
        val top10ExPoolsPct: Double,
        val biggestWallet: Holder?,
        /** How many of the top 10 were identified as pools and left out. */
        val poolsExcluded: Int,
    )

    /** Null when there is no holder list. The pools are taken out before any sum is made. */
    fun concentration(facts: TokenFacts): Concentration? {
        val top = facts.topHolders.take(10)
        if (top.isEmpty()) return null
        val wallets = top.filterNot(facts::isIdentifiedPool)
        return Concentration(
            top10ExPoolsPct = wallets.sumOf { it.percentage }.coerceAtMost(100.0),
            biggestWallet = wallets.maxByOrNull { it.percentage },
            poolsExcluded = top.size - wallets.size,
        )
    }

    fun judge(facts: TokenFacts, now: Instant): TokenReport {
        val spread = concentration(facts)
        // Ties keep this order, so the reasons a person most needs come first.
        val all = listOfNotNull(
            top10Reason(facts, spread),
            biggestWalletReason(facts, spread),
            honeypotReason(facts),
            authorityReason(facts),
            liquidityReason(facts),
            liquidityVsCapReason(facts),
            lockedReason(facts),
            priceReason(facts),
            tickerReason(facts),
            delistedReason(facts),
            developerReason(facts),
            poolsReason(facts, now),
            supplyReason(facts),
            supplyGrowthReason(facts),
            venuesReason(facts),
            launchpadReason(facts),
        )
        // Shown with the rest, but it is not a check: it is left out of every count below.
        val noSource = listOf(Reason(ReasonTone.NO_SOURCE, NO_COMMUNITY_SOURCE, Check.COMMUNITY))

        val reds = all.count { it.tone == ReasonTone.BAD }
        val cautions = all.count { it.tone == ReasonTone.WARN }
        val waived = all.filter { it.tone == ReasonTone.WAIVED }
        val notRun = all.filter { it.tone == ReasonTone.UNKNOWN }
        val coreMissing = notRun.any { it.check in CORE }
        val verdict = when {
            reds > 0 -> Verdict.DANGER
            cautions > 0 || coreMissing -> Verdict.CAUTION
            else -> Verdict.PASS
        }
        val enoughData = !CORE.all { core -> notRun.any { it.check == core } }

        val ran = "${all.size - notRun.size} of ${all.size} checks"
        val missed = (if (waived.isEmpty()) "" else " Waived: ${list(waived.mapNotNull { it.check?.label })}.") +
            (if (notRun.isEmpty()) "" else " Not run: ${list(notRun.mapNotNull { it.check?.label })}.") +
            " No source: ${list(noSource.mapNotNull { it.check?.label })}."
        val headline = when {
            reds > 0 -> "${counted(reds, "red flag")} in $ran. One is enough.$missed"
            cautions > 0 -> "${counted(cautions, "caution")} and no red flags in $ran.$missed"
            coreMissing -> "Not a pass: a main check could not run. $ran ran.$missed"
            else -> "No red flags in $ran.$missed"
        }

        val notes = buildList {
            if (spread != null) add(concentrationCaveat(facts.network))
            if (facts.poolsAreQuoteSideOnly) add(QUOTE_SIDE_NOTE)
            if (facts.rateLimited) add(RATE_LIMITED_NOTE)
            add(NOT_CHECKED_NOTE)
        }
        // Most serious first. sortedBy is stable.
        return TokenReport(facts, verdict, (all + noSource).sortedBy { it.tone.ordinal }, enoughData, headline, notes)
    }

    private fun top10Reason(facts: TokenFacts, spread: Concentration?): Reason {
        if (spread == null) {
            val raw = facts.top10HolderPct
            return when {
                raw == null -> unknown(Check.TOP10, Coverage.holdersGap(facts) ?: Coverage.HOLDERS_NOT_FOR_TOKEN)
                // Pools can only make the number bigger, so a small one is small either way.
                raw < TOP10_CAUTION_PCT ->
                    clear(Check.TOP10, "The 10 biggest wallets hold ${percent(raw)}%, pools included. It's fairly spread out.")
                else -> unknown(
                    Check.TOP10,
                    "The 10 biggest wallets hold ${percent(raw)}%, pools included. Sniff couldn't tell the pools apart, so this check did not run.",
                )
            }
        }
        val pct = spread.top10ExPoolsPct
        val share = "$TOP10_LABEL: ${percent(pct)}%."
        // A list shorter than 10 that is not the whole token can only show a floor, never a clear.
        val listed = facts.topHolders.size
        val partial = listed < 10 && (facts.holderCount == null || facts.holderCount > listed)
        return when {
            partial && pct <= TOP10_RED_PCT -> unknown(
                Check.TOP10,
                "CoinGecko listed only ${if (listed == 1) "1 wallet" else "$listed wallets"}, so Sniff couldn't add up the top 10.",
            )
            pct > TOP10_RED_PCT -> red(Check.TOP10, "$share A few wallets could crash the price by selling.")
            pct >= TOP10_CAUTION_PCT -> caution(Check.TOP10, "$share That's a lot in few hands.")
            else -> clear(Check.TOP10, "$share It's fairly spread out.")
        }
    }

    private fun biggestWalletReason(facts: TokenFacts, spread: Concentration?): Reason {
        val wallet = spread?.biggestWallet
            ?: return unknown(Check.BIGGEST_WALLET, "No holder list for this token, so Sniff couldn't check its biggest wallet.")
        val pct = wallet.percentage
        return when {
            pct > WALLET_RED_PCT ->
                red(Check.BIGGEST_WALLET, "One wallet that isn't an identified pool holds ${percent(pct)}%. It could crash the price alone.")
            pct >= WALLET_CAUTION_PCT ->
                caution(Check.BIGGEST_WALLET, "One wallet that isn't an identified pool holds ${percent(pct)}%.")
            else -> clear(Check.BIGGEST_WALLET, "The biggest wallet that isn't an identified pool holds ${percent(pct)}%.")
        }
    }

    private fun honeypotReason(facts: TokenFacts): Reason = when (facts.honeypot) {
        Honeypot.YES ->
            red(Check.HONEYPOT, "CoinGecko flags this token as a honeypot: you may be able to buy it but not sell it.")
        Honeypot.NO -> clear(Check.HONEYPOT, "CoinGecko's honeypot check came back clear.")
        // "unknown" is not "no". With no mint or freeze data either, none of the contract checks ran.
        else ->
            if (facts.mintAuthority == null && facts.freezeAuthority == null) {
                caution(Check.HONEYPOT, "CoinGecko has no honeypot result and no mint or freeze data for this token, so no contract check ran.")
            } else {
                unknown(Check.HONEYPOT, "CoinGecko has no honeypot result for this token.")
            }
    }

    private fun authorityReason(facts: TokenFacts): Reason {
        val mint = facts.mintAuthority
        val freeze = facts.freezeAuthority
        if (mint == null && freeze == null) return unknown(Check.AUTHORITIES, "CoinGecko has no mint or freeze data for this token.")
        val canMint = mint != null && !mint.equals("no", ignoreCase = true)
        val canFreeze = freeze != null && !freeze.equals("no", ignoreCase = true)
        // CoinGecko's own "Stablecoins" category. An issuer that mints and freezes is how a stablecoin works.
        if ((canMint || canFreeze) && facts.isStablecoin) {
            val can = when {
                canMint && canFreeze -> "mint new tokens and freeze holders' tokens"
                canMint -> "mint new tokens"
                else -> "freeze holders' tokens"
            }
            return waived(
                Check.AUTHORITIES,
                "Its issuer can $can. CoinGecko classes this coin as a stablecoin, where that is by design, so it isn't counted as a red flag.",
            )
        }
        return when {
            canMint && canFreeze -> red(Check.AUTHORITIES, "Someone can still mint new tokens and freeze holders' tokens.")
            canMint -> red(Check.AUTHORITIES, "Someone can still mint new tokens, which would water down everyone else.")
            canFreeze -> red(Check.AUTHORITIES, "Someone can still freeze holders' tokens.")
            mint != null && freeze != null -> clear(Check.AUTHORITIES, "Nobody can mint more of it or freeze it.")
            mint != null -> clear(Check.AUTHORITIES, "Nobody can mint more of it. CoinGecko has no freeze data.")
            else -> clear(Check.AUTHORITIES, "Nobody can freeze it. CoinGecko has no mint data.")
        }
    }

    private fun liquidityReason(facts: TokenFacts): Reason {
        val usd = facts.liquidityUsd
        return when {
            facts.poolCount == 0 && (usd == null || usd < LIQUIDITY_RED_USD) ->
                red(Check.LIQUIDITY, "We found no trading pool for this token, so there may be no way to sell it.")
            usd == null -> unknown(Check.LIQUIDITY, "Not enough data on how much money is in its trading pools.")
            usd < LIQUIDITY_RED_USD ->
                red(Check.LIQUIDITY, "Only about ${usd(usd)} sits in its trading pools. Selling could be hard.")
            else -> clear(Check.LIQUIDITY, "About ${usd(usd)} sits in its trading pools.")
        }
    }

    private fun liquidityVsCapReason(facts: TokenFacts): Reason {
        val usd = facts.liquidityUsd
        // A missing market cap is not a market cap of zero.
        val cap = facts.marketCapUsd?.takeIf { it > 0 }
        if (cap == null) {
            return unknown(Check.LIQUIDITY_VS_CAP, "CoinGecko gives no market cap for this token, so Sniff couldn't compare it with the pool money.")
        }
        if (usd == null) return unknown(Check.LIQUIDITY_VS_CAP, "No pool money figure to compare with its market cap.")
        val pct = usd / cap * 100
        return if (pct < LIQUIDITY_VS_CAP_RED_PCT && isBigListed(facts)) {
            waived(
                Check.LIQUIDITY_VS_CAP,
                "Its pools hold about ${usd(usd)}, ${smallPercent(pct)}% of its ${usd(cap)} market cap. " +
                    "CoinGecko ranks this coin #${facts.marketCapRank} by market cap. A coin that big trades mostly on exchanges, so this isn't counted as a red flag.",
            )
        } else if (pct < LIQUIDITY_VS_CAP_RED_PCT) {
            red(
                Check.LIQUIDITY_VS_CAP,
                "Its pools hold about ${usd(usd)}, only ${smallPercent(pct)}% of its ${usd(cap)} market cap. Holders couldn't sell much without moving the price.",
            )
        } else if (pct > 100) {
            clear(Check.LIQUIDITY_VS_CAP, "Its pools hold more than its ${usd(cap)} market cap.")
        } else {
            clear(Check.LIQUIDITY_VS_CAP, "Its pools hold about ${percent(pct)}% of its ${usd(cap)} market cap.")
        }
    }

    private fun lockedReason(facts: TokenFacts): Reason {
        val pct = facts.lockedLiquidityPct
        return when {
            facts.poolCount == 0 -> unknown(Check.LOCKED, "No pool to check for locked liquidity.")
            pct == null && (facts.mainPoolAddress == null || facts.mainPoolUnreadable) ->
                caution(Check.LOCKED, "Sniff couldn't read its main pool, so it doesn't know if the liquidity is locked.")
            pct == null -> caution(Check.LOCKED, "CoinGecko doesn't say whether the liquidity in its main pool is locked.")
            pct <= 0.0 && isBigListedStablecoin(facts) -> waived(
                Check.LOCKED,
                "None of the liquidity in its main pool is locked. CoinGecko classes this coin as a stablecoin and ranks it " +
                    "#${facts.marketCapRank} by market cap. A stablecoin that big is traded by many market makers who don't lock their liquidity, so this isn't counted as a red flag.",
            )
            pct <= 0.0 -> red(Check.LOCKED, "None of the liquidity in its main pool is locked. Whoever added it can take it out.")
            pct < LOCKED_CLEAR_PCT -> caution(Check.LOCKED, "Only ${percent(pct)}% of the liquidity in its main pool is locked.")
            else -> clear(Check.LOCKED, "${percent(pct)}% of the liquidity in its main pool is locked.")
        }
    }

    private fun priceReason(facts: TokenFacts): Reason {
        val pct = facts.priceChange24hPct ?: return unknown(Check.PRICE, "No price moves to check for a crash.")
        if (pct > DROP_RED_PCT) return clear(Check.PRICE, "No price crash in the last day.")
        val fell = "Its price fell about ${Math.round(-pct)}% in the last day"
        val volume = facts.poolVolume24hUsd ?: facts.volume24hUsd
        return if (volume != null && volume >= REAL_VOLUME_USD) {
            red(Check.PRICE, "$fell, on about ${usd(volume)} of trading.")
        } else {
            caution(Check.PRICE, "$fell, on thin trading.")
        }
    }

    private fun tickerReason(facts: TokenFacts): Reason {
        if (facts.coinDelisted == true) return clear(Check.TICKER, "This contract belongs to a CoinGecko coin, so nothing is borrowing its ticker.")
        if (facts.coinId != null || facts.listedOnCoinGecko == true) return clear(Check.TICKER, "CoinGecko lists this contract.")
        val search = facts.tickerSearch
            ?: return unknown(Check.TICKER, "Sniff couldn't check whether a listed coin already uses this ticker.")
        val other = search.sameTicker
            ?: return clear(Check.TICKER, "CoinGecko doesn't list this token, and no ranked coin uses its ticker.")
        val ticker = facts.symbol ?: "this ticker"
        val who = other.name?.let { "$it, rank #${other.rank}" } ?: "rank #${other.rank}"
        return red(Check.TICKER, "CoinGecko lists a different coin as $ticker ($who). This contract isn't it.")
    }

    /**
     * Delisted is not the same fact as never listed. This speaks only about a contract that has a
     * CoinGecko coin behind it, and only from CoinGecko's own list of coins it no longer lists.
     */
    private fun delistedReason(facts: TokenFacts): Reason {
        if (facts.coinId == null) {
            return unknown(Check.DELISTED, "There's no CoinGecko coin behind this token, so it can't have been delisted.")
        }
        val delisted = facts.coinDelisted
            ?: return unknown(Check.DELISTED, "Sniff couldn't read CoinGecko's list of delisted coins, so this check did not run.")
        if (!delisted) return clear(Check.DELISTED, "CoinGecko still lists this coin. It isn't on its list of delisted coins.")
        val volume = facts.volume24hUsd
        return when {
            volume == null -> caution(Check.DELISTED, "CoinGecko has delisted this coin. Sniff couldn't see whether it still trades.")
            volume > 0 -> red(Check.DELISTED, "CoinGecko has delisted this coin, but about ${usd(volume)} of it still traded in the last day.")
            else -> caution(Check.DELISTED, "CoinGecko has delisted this coin. Sniff saw no trading in it in the last day.")
        }
    }

    private fun supplyGrowthReason(facts: TokenFacts): Reason {
        if (facts.coinId == null) {
            return unknown(Check.SUPPLY_GROWTH, "There's no CoinGecko coin behind this token, so there is no supply history to check.")
        }
        val trend = facts.supplyTrend ?: return unknown(
            Check.SUPPLY_GROWTH,
            if (facts.supplyChartUnreadable) "Sniff couldn't read CoinGecko's 30 day chart for this coin, so this check did not run."
            else "CoinGecko's 30 day chart has fewer than two points with both a price and a market cap for this coin, so Sniff couldn't tell how its supply moved.",
        )
        val pct = trend.changePct
        val span = if (trend.days <= 1L) "the last day" else "the last ${trend.days} days"
        val source = "That's implied from CoinGecko's market cap and price, not its official circulating supply."
        return when {
            pct > SUPPLY_GROWTH_CAUTION_PCT ->
                caution(Check.SUPPLY_GROWTH, "Its supply grew about ${percent(pct)}% in $span. New tokens water down everyone who holds it. $source")
            pct >= 0.05 -> clear(Check.SUPPLY_GROWTH, "Its supply grew about ${percent(pct)}% in $span. $source")
            pct <= -0.05 -> clear(Check.SUPPLY_GROWTH, "Its supply shrank about ${percent(-pct)}% in $span. $source")
            else -> clear(Check.SUPPLY_GROWTH, "Its supply is about the same as it was at the start of $span. $source")
        }
    }

    /**
     * Two halves in one row. The ticker half: is the exchange ticker with the most volume marked stale or
     * anomalous. A DEX pool is never that ticker: its health is the pool checks' job. The venue half: is most of the exchange volume on venues outside CoinGecko's top
     * [LOW_RANK_ABOVE] by trust score rank. DEX tickers are not part of the venue half.
     */
    private fun venuesReason(facts: TokenFacts): Reason {
        if (facts.coinId == null) {
            return unknown(Check.VENUES, "There's no CoinGecko coin behind this token, so it has no exchange tickers to check.")
        }
        val markets = facts.markets
            ?: return unknown(Check.VENUES, "Sniff couldn't read CoinGecko's tickers for this coin, so this check did not run.")
        val top = markets.top
            ?: return unknown(
                Check.VENUES,
                if (markets.tickerCount == 0) "CoinGecko shows no ticker with any volume for this coin, so there was nothing to check."
                else "CoinGecko shows no exchange ticker with any volume for this coin, only DEX pools, so there was nothing to check here. The pool checks cover those.",
            )

        val marked = when {
            top.stale && top.anomaly -> "stale and anomalous"
            top.stale -> "stale"
            top.anomaly -> "anomalous"
            else -> null
        }
        val tickerHalf =
            if (marked != null) "CoinGecko marks its biggest exchange ticker by volume, on ${top.market}, as $marked, so that volume may not be real."
            else "Its biggest exchange ticker by volume, on ${top.market}, isn't marked stale or anomalous."

        val exchangeVolume = markets.exchangeVolumeUsd
        val lowVolume = markets.lowRankVolumeUsd
        val lowPct = if (exchangeVolume != null && lowVolume != null && exchangeVolume > 0) lowVolume / exchangeVolume * 100 else null
        val venueHalf = when {
            exchangeVolume == null || lowVolume == null ->
                "Only the ticker half of this check ran: Sniff couldn't read CoinGecko's exchange list."
            lowPct == null ->
                "Only the ticker half of this check ran: CoinGecko shows no volume for it on an exchange it ranks, only DEX pools or unlisted venues."
            lowPct > LOW_RANK_SHARE_PCT ->
                "${percent(lowPct)}% of its exchange volume is on venues outside CoinGecko's top $LOW_RANK_ABOVE by trust rank."
            else -> "${percent(100 - lowPct)}% of its exchange volume is on venues in CoinGecko's top $LOW_RANK_ABOVE by trust rank."
        }
        val fires = marked != null || (lowPct != null && lowPct > LOW_RANK_SHARE_PCT)
        // The half that fired is said first.
        val text = if (marked == null && fires) "$venueHalf $tickerHalf" else "$tickerHalf $venueHalf"
        return if (fires) caution(Check.VENUES, text) else clear(Check.VENUES, text)
    }

    private fun developerReason(facts: TokenFacts): Reason {
        val pct = facts.developerHoldingPct
        val address = facts.developerAddress
        val inTop = address != null && facts.topHolders.any { it.address.equals(address, ignoreCase = true) }
        return when {
            pct != null && pct >= DEVELOPER_CAUTION_PCT ->
                caution(Check.DEVELOPER, "The developer's wallet holds ${percent(pct)}% of it.")
            inTop -> caution(Check.DEVELOPER, "The developer's wallet is one of its biggest holders.")
            pct != null -> clear(Check.DEVELOPER, "The developer's wallet holds ${percent(pct)}% of it.")
            address != null && facts.topHolders.isNotEmpty() ->
                clear(Check.DEVELOPER, "The developer's wallet isn't one of its biggest holders.")
            else -> unknown(Check.DEVELOPER, "CoinGecko doesn't name a developer wallet for this token.")
        }
    }

    private fun poolsReason(facts: TokenFacts, now: Instant): Reason {
        val created = facts.oldestPoolCreatedAt
        val share = facts.biggestPoolSharePct
        if (created == null && share == null) return unknown(Check.POOLS, "No pool data to check how its liquidity is spread.")
        val age = created?.let { c -> Duration.between(c, now).let { if (it.isNegative) Duration.ZERO else it } }
        return when {
            age != null && age < NEW_POOL ->
                caution(Check.POOLS, "The oldest pool we can see opened ${ago(age)}. Brand-new tokens are the riskiest.")
            share != null && share > ONE_POOL_CAUTION_PCT ->
                caution(
                    Check.POOLS,
                    if (share >= 99.95) "All of its liquidity sits in one pool." else "One pool holds ${percent(share)}% of its liquidity.",
                )
            age != null && share != null ->
                clear(Check.POOLS, "Its liquidity is spread over more than one pool, and the oldest opened ${ago(age)}.")
            age != null -> clear(Check.POOLS, "The oldest pool we can see opened ${ago(age)}.")
            else -> clear(Check.POOLS, "Its liquidity is spread over more than one pool.")
        }
    }

    private fun supplyReason(facts: TokenFacts): Reason {
        val cap = facts.marketCapUsd?.takeIf { it > 0 }
        val fdv = facts.fdvUsd?.takeIf { it > 0 }
        if (cap == null || fdv == null) {
            return unknown(Check.SUPPLY, "CoinGecko gives no market cap for this token, so Sniff couldn't check how much of the supply is out.")
        }
        val pct = (cap / fdv * 100).coerceAtMost(100.0)
        return if (pct < CIRCULATING_CAUTION_PCT) {
            caution(Check.SUPPLY, "Only about ${Math.round(pct)}% of its supply is in circulation. The rest could be sold later.")
        } else {
            clear(Check.SUPPLY, "About ${Math.round(pct)}% of its supply is already in circulation.")
        }
    }

    /** Only for tokens that came from a launchpad. */
    private fun launchpadReason(facts: TokenFacts): Reason? = when (facts.launchpadGraduated) {
        null -> null
        true -> clear(Check.LAUNCHPAD, "It graduated from its launchpad.")
        false -> caution(
            Check.LAUNCHPAD,
            "It hasn't graduated from its launchpad yet" +
                (facts.launchpadProgressPct?.let { " (${percent(it)}% of the way)." } ?: "."),
        )
    }

    private fun red(check: Check, text: String) = Reason(ReasonTone.BAD, text, check)
    private fun caution(check: Check, text: String) = Reason(ReasonTone.WARN, text, check)
    private fun waived(check: Check, text: String) = Reason(ReasonTone.WAIVED, text, check)
    private fun unknown(check: Check, text: String) = Reason(ReasonTone.UNKNOWN, text, check)
    private fun clear(check: Check, text: String) = Reason(ReasonTone.GOOD, text, check)

    private fun counted(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

    /** "a", "a and b", "a, b and c". */
    fun list(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> "${items[0]} and ${items[1]}"
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }

    /** "$0.0000123", "$0.42", "$3.10", "$96.2K". */
    fun price(amount: Double): String = when {
        amount <= 0 -> "$0"
        amount >= 1_000 -> usd(amount)
        amount >= 1 -> "$" + String.format(Locale.US, "%.2f", amount)
        else -> "$" + java.math.BigDecimal(amount).round(java.math.MathContext(3)).stripTrailingZeros().toPlainString()
    }

    /** Keeps a small share readable: "0.4", and "under 0.1" for less. */
    private fun smallPercent(pct: Double): String = if (pct < 0.1) "under 0.1" else percent(pct)

    /** "$950", "$12.3K", "$4.1M". */
    fun usd(amount: Double): String = when {
        amount < 1 -> "under $1"
        amount < 1_000 -> "$" + Math.round(amount)
        amount < 1_000_000 -> "$" + compact(amount / 1_000) + "K"
        amount < 1_000_000_000 -> "$" + compact(amount / 1_000_000) + "M"
        else -> "$" + compact(amount / 1_000_000_000) + "B"
    }

    /** "1.0M", "15.4K", "812". */
    fun count(n: Long): String = when {
        n < 1_000 -> n.toString()
        n < 1_000_000 -> compact(n / 1_000.0) + "K"
        else -> compact(n / 1_000_000.0) + "M"
    }

    /** "10.6", "9", "0.4". */
    fun percent(pct: Double): String = compact(pct)

    private fun compact(value: Double): String =
        String.format(Locale.US, "%.1f", value).removeSuffix(".0")

    /** "less than an hour ago", "5 hours ago", "12 days ago", "3 months ago", "2 years ago". */
    fun ago(age: Duration): String {
        val hours = age.toHours()
        val days = age.toDays()
        return when {
            hours < 1 -> "less than an hour ago"
            hours < 24 -> plural(hours, "hour")
            days < 60 -> plural(days, "day")
            days < 730 -> plural(days / 30, "month")
            else -> plural(days / 365, "year")
        }
    }

    private fun plural(n: Long, unit: String) = "about $n $unit${if (n == 1L) "" else "s"} ago"
}
