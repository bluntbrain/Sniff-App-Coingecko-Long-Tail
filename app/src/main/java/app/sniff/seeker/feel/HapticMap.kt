package app.sniff.seeker.feel

import app.sniff.seeker.check.Verdict

/** Every moment in the app that can buzz. */
enum class HapticEvent {
    /** Any button, card or link tap. */
    TAP,

    /** Moving between onboarding pages. */
    SEGMENT,

    /** Something worked: wallet connected, signed in, QR code read, Get started. */
    CONFIRM,

    /** Something failed: a declined signature or an error message. */
    REJECT,

    VERDICT_NORMAL,
    VERDICT_CAREFUL,
    VERDICT_DANGER,
}

/**
 * A buzz as on/off steps. [timingsMs] and [amplitudes] line up one to one. Amplitude is
 * 0 (pause) to 255 (strongest).
 */
data class HapticPattern(val timingsMs: List<Long>, val amplitudes: List<Int>) {
    val totalMs: Long get() = timingsMs.sum()
    val pulses: Int get() = amplitudes.count { it > 0 }
    val strongest: Int get() = amplitudes.maxOrNull() ?: 0
}

/** The one place that decides what each moment feels like. Tune the numbers here. */
object HapticMap {
    fun forVerdict(verdict: Verdict): HapticEvent = when (verdict) {
        Verdict.PASS -> HapticEvent.VERDICT_NORMAL
        Verdict.CAUTION -> HapticEvent.VERDICT_CAREFUL
        Verdict.DANGER -> HapticEvent.VERDICT_DANGER
    }

    fun pattern(event: HapticEvent): HapticPattern = when (event) {
        // Light click.
        HapticEvent.TAP -> HapticPattern(listOf(12), listOf(60))
        // Lighter still, so swiping pages feels like notches.
        HapticEvent.SEGMENT -> HapticPattern(listOf(8), listOf(40))
        // Double tick, the second a little firmer.
        HapticEvent.CONFIRM -> HapticPattern(listOf(15, 60, 20), listOf(90, 0, 140))
        // Three quick buzzes.
        HapticEvent.REJECT -> HapticPattern(listOf(25, 45, 25, 45, 25), listOf(160, 0, 160, 0, 160))
        // Soft single tick.
        HapticEvent.VERDICT_NORMAL -> HapticPattern(listOf(18), listOf(80))
        // One medium tick.
        HapticEvent.VERDICT_CAREFUL -> HapticPattern(listOf(45), listOf(150))
        // Strong double thump with a short pause between.
        HapticEvent.VERDICT_DANGER -> HapticPattern(listOf(70, 120, 90), listOf(255, 0, 255))
    }
}
