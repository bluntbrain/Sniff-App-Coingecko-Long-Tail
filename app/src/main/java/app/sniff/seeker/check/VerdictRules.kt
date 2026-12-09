package app.sniff.seeker.check

import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * Sniff's verdict rules. Plain rules, no model: the same facts always give the same verdict.
 *
 * - Any BAD reason makes the verdict DANGER.
 * - Otherwise any WARN reason, or missing liquidity or age data, makes it CAREFUL.
 * - Only a token with known, healthy liquidity and age and no warnings is SAFE.
 *
 * A reason is only written from a fact we have. Missing facts say "not enough data".
 */
object VerdictRules {
    const val LIQUIDITY_DANGER_USD = 5_000.0
    const val LIQUIDITY_CAREFUL_USD = 50_000.0
    val AGE_DANGER: Duration = Duration.ofDays(1)
    val AGE_CAREFUL: Duration = Duration.ofDays(30)
    const val VOLUME_CAREFUL_USD = 1_000.0
    const val DROP_CAREFUL_PCT = -50.0
    const val DROP_DANGER_PCT = -80.0
    const val TOP10_CAREFUL_PCT = 50.0
    const val TOP10_DANGER_PCT = 80.0

    /**
     * A token that CoinGecko lists and that has at least this much in its pools is not
     * marked down for top-10 concentration: its biggest wallets are usually trading pools
     * and exchanges, not a few people.
     */
    const val BIG_LISTED_LIQUIDITY_USD = 250_000.0
    const val BIG_LISTED_HOLDERS_NOTE =
        "Top wallets on a big listed token usually include pool and exchange wallets, so concentration is less meaningful here."

    /** True when the holders rule is relaxed for this token. */
    fun isBigListed(facts: TokenFacts): Boolean =
        facts.listedOnCoinGecko == true && (facts.liquidityUsd ?: 0.0) >= BIG_LISTED_LIQUIDITY_USD

    const val QUOTE_SIDE_NOTE =
        "This token is only the second coin in the pools we found, so the pool numbers here are a rough guide."

    const val MIN_REASONS = 2
    const val MAX_REASONS = 4

    fun judge(facts: TokenFacts, now: Instant): TokenReport {
        val liquidity = liquidityReason(facts)
        val age = ageReason(facts, now)
        val all = listOfNotNull(
            liquidity,
            age,
            holdersReason(facts),
            volumeReason(facts),
            priceDropReason(facts),
            listingReason(facts),
        )

        val coreMissing = liquidity.tone == ReasonTone.UNKNOWN || age.tone == ReasonTone.UNKNOWN
        val verdict = when {
            all.any { it.tone == ReasonTone.BAD } -> Verdict.DANGER
            all.any { it.tone == ReasonTone.WARN } || coreMissing -> Verdict.CAREFUL
            else -> Verdict.SAFE
        }
        val enoughData = !(liquidity.tone == ReasonTone.UNKNOWN && age.tone == ReasonTone.UNKNOWN)

        // Most serious first. sortedBy is stable, so ties keep the order above.
        val reasons = all.sortedBy { it.tone.ordinal }.take(MAX_REASONS)
        val note = if (facts.poolsAreQuoteSideOnly) QUOTE_SIDE_NOTE else null
        return TokenReport(facts, verdict, reasons, enoughData, note)
    }

    private fun liquidityReason(facts: TokenFacts): Reason {
        val usd = facts.liquidityUsd
        return when {
            facts.poolCount == 0 ->
                Reason(ReasonTone.WARN, "We found no trading pool for this token, so there may be no easy way to sell it.")
            usd == null ->
                Reason(ReasonTone.UNKNOWN, "Not enough data on how much money is in its trading pools.")
            usd < LIQUIDITY_DANGER_USD ->
                Reason(ReasonTone.BAD, "Only about ${usd(usd)} sits in its trading pools. Selling could be hard.")
            usd < LIQUIDITY_CAREFUL_USD ->
                Reason(ReasonTone.WARN, "About ${usd(usd)} sits in its trading pools. That's thin, so big sells can move the price.")
            else ->
                Reason(ReasonTone.GOOD, "About ${usd(usd)} sits in its trading pools. That's a healthy amount.")
        }
    }

    private fun ageReason(facts: TokenFacts, now: Instant): Reason {
        val created = facts.oldestPoolCreatedAt
            ?: return Reason(ReasonTone.UNKNOWN, "Not enough data on how long it has been trading.")
        val age = Duration.between(created, now).let { if (it.isNegative) Duration.ZERO else it }
        val text = "The oldest pool we can see opened ${ago(age)}."
        return when {
            age < AGE_DANGER -> Reason(ReasonTone.BAD, "$text Brand-new tokens are the riskiest.")
            age < AGE_CAREFUL -> Reason(ReasonTone.WARN, "$text It's still new.")
            else -> Reason(ReasonTone.GOOD, "$text It has been around a while.")
        }
    }

    /**
     * How much of the supply the 10 biggest wallets hold. The list can include pool and
     * exchange wallets, so the wording says "wallets", not "people".
     */
    private fun holdersReason(facts: TokenFacts): Reason {
        val pct = facts.top10HolderPct
            ?: return Reason(ReasonTone.UNKNOWN, "Not enough data on who holds it.")
        val share = "The 10 biggest wallets hold about ${Math.round(pct)}% of it."
        return when {
            pct >= TOP10_CAREFUL_PCT && isBigListed(facts) ->
                Reason(ReasonTone.NEUTRAL, "$share On a big listed token these are often pool and exchange wallets.")
            pct >= TOP10_DANGER_PCT -> Reason(ReasonTone.BAD, "$share A few wallets could crash the price by selling.")
            pct >= TOP10_CAREFUL_PCT -> Reason(ReasonTone.WARN, "$share That's a lot in few hands.")
            else -> Reason(ReasonTone.GOOD, "$share It's fairly spread out.")
        }
    }

    private fun volumeReason(facts: TokenFacts): Reason {
        val usd = facts.volume24hUsd
        return when {
            usd == null -> Reason(ReasonTone.UNKNOWN, "Not enough data on how much it trades.")
            usd < VOLUME_CAREFUL_USD ->
                Reason(ReasonTone.WARN, "Only about ${usd(usd)} traded in the last day. Few people are buying or selling.")
            else -> Reason(ReasonTone.GOOD, "About ${usd(usd)} traded in the last day.")
        }
    }

    /** Only speaks up about a big fall. A calm or rising price is not a safety signal. */
    private fun priceDropReason(facts: TokenFacts): Reason? {
        val pct = facts.priceChange24hPct ?: return null
        val fell = "Its price fell about ${Math.round(-pct)}% in the last day."
        return when {
            pct <= DROP_DANGER_PCT -> Reason(ReasonTone.BAD, fell)
            pct <= DROP_CAREFUL_PCT -> Reason(ReasonTone.WARN, fell)
            else -> null
        }
    }

    private fun listingReason(facts: TokenFacts): Reason? = when (facts.listedOnCoinGecko) {
        true -> Reason(ReasonTone.GOOD, "CoinGecko lists this token.")
        false -> Reason(ReasonTone.NEUTRAL, "CoinGecko doesn't list this token. That's common for new tokens.")
        null -> null
    }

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
