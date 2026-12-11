package app.sniff.seeker.check

/**
 * The one example token: behind "Try an example" on the entry screen, and in the previews.
 * To change the example, change it here and nowhere else in the app.
 *
 * It is an example and nothing more: not a token the user holds, and not one Sniff recommends.
 * It was picked on 11 December 2026 because the live check on it runs every check but one and
 * comes back with no red flag and no caution, so a first-time user sees a full result. A verdict
 * is worked out fresh from live data each time, so what the example shows can change.
 */
object Example {
    /** Claudia (CLAUDIA) on Solana. */
    const val ADDRESS = "2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM"
    const val NAME = "Claudia"
    const val SYMBOL = "CLAUDIA"
    /** Short on purpose: with the ticker in it, the link beside it wraps on a 360 dp screen. */
    const val LABEL = "Try an example"
    const val DESCRIPTION = "Try an example. Checks $SYMBOL, a Solana token used only as an example. It is not a recommendation."
}
