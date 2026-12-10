package app.sniff.seeker.feel

import android.content.Context

/** The words on the three first-run slides. */
object Onboarding {
    val SLIDES: List<String> = listOf(
        "Paste any token. Sniff it.",
        "Looks normal, Careful, or Looks dangerous. Plain words, no jargon.",
        "Sign in only. Sniff never moves your funds.",
    )

    /**
     * The scrim over each full-screen picture, as fractions of the screen height from the
     * top: clear down to [SCRIM_START], then fading to nearly solid at [SCRIM_SOLID].
     * The art sits in the top half of each picture, so it stays clear of the scrim.
     */
    const val SCRIM_START = 0.5f
    const val SCRIM_SOLID = 0.72f

    /**
     * Shown once, on a normal launch. Someone who opens Sniff by sharing a token to it
     * wants the check, so they get the slides on a later launch instead.
     */
    fun shouldShow(alreadySeen: Boolean, openedByShare: Boolean): Boolean = !alreadySeen && !openedByShare

    private const val PREFS = "sniff_prefs"
    private const val KEY_SEEN = "onboarding_seen"

    fun seen(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply()
    }
}
