package app.sniff.seeker.check

/**
 * The token behind "Try an example" on the entry screen. It is a well-known token picked
 * so a first-time user sees a full result, not a token the user holds or one Sniff endorses.
 */
object Example {
    /** BONK on Solana. */
    const val ADDRESS = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    const val SYMBOL = "BONK"
    const val LABEL = "Try an example ($SYMBOL)"
    const val DESCRIPTION = "Try an example. Checks $SYMBOL, a well-known Solana token."
}
