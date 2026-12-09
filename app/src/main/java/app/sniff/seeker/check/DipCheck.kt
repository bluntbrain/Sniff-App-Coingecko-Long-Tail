package app.sniff.seeker.check

enum class DipLevel { UNKNOWN, CRASH, BIG_DIP, DIP, STEADY, UP }

data class DipReport(
    val level: DipLevel,
    val title: String,
    /** Plain sentences, each one from a number we have. */
    val lines: List<String>,
)

/**
 * Says whether a token is dipping, from the price change and trading volume of its
 * biggest pool over the last hour and day. This is a description, not a prediction,
 * and it never changes the verdict.
 */
object DipCheck {
    const val DIP_PCT = -5.0
    const val BIG_DIP_PCT = -20.0
    const val CRASH_PCT = -50.0
    const val UP_PCT = 5.0
    const val BUSY_RATIO = 2.0
    const val QUIET_RATIO = 0.5

    const val NO_DATA = "Sniff couldn't get this token's recent price moves."
    const val CAUTION = "A dip is not a discount. The price can keep falling."

    fun of(facts: TokenFacts): DipReport {
        val day = facts.priceChange24hPct ?: return DipReport(DipLevel.UNKNOWN, "Not enough data", listOf(NO_DATA))
        val level = when {
            day <= CRASH_PCT -> DipLevel.CRASH
            day <= BIG_DIP_PCT -> DipLevel.BIG_DIP
            day <= DIP_PCT -> DipLevel.DIP
            day >= UP_PCT -> DipLevel.UP
            else -> DipLevel.STEADY
        }
        val title = when (level) {
            DipLevel.CRASH -> "Falling hard"
            DipLevel.BIG_DIP -> "Big dip"
            DipLevel.DIP -> "Small dip"
            DipLevel.UP -> "Not dipping"
            else -> "Holding steady"
        }
        val lines = buildList {
            add(move(day, "day"))
            facts.priceChange1hPct?.let { add(move(it, "hour")) }
            volumeLine(facts)?.let(::add)
            if (level == DipLevel.CRASH || level == DipLevel.BIG_DIP || level == DipLevel.DIP) add(CAUTION)
        }
        return DipReport(level, title, lines)
    }

    private fun move(pct: Double, span: String): String {
        val size = VerdictRules.percent(Math.abs(pct))
        return when {
            Math.abs(pct) < 1 -> "About flat in the last $span."
            pct < 0 -> "Down about $size% in the last $span."
            else -> "Up about $size% in the last $span."
        }
    }

    /** Compares this hour's trading with an average hour of the last day. */
    private fun volumeLine(facts: TokenFacts): String? {
        val hour = facts.poolVolume1hUsd ?: return null
        val traded = "About ${VerdictRules.usd(hour)} traded in the last hour"
        val day = facts.poolVolume24hUsd?.takeIf { it > 0 } ?: return "$traded."
        val ratio = hour * 24 / day
        return when {
            ratio >= BUSY_RATIO -> "$traded. That's much busier than its usual hour."
            ratio <= QUIET_RATIO -> "$traded. That's quieter than its usual hour."
            else -> "$traded. That's about its usual pace."
        }
    }
}
