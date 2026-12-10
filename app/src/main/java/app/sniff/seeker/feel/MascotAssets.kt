package app.sniff.seeker.feel

import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.Verdict

/** The moods the mascot can be shown in. [key] is the word used in the art file names. */
enum class MascotState(val key: String) {
    IDLE("idle"),
    LOADING("loading"),
    NORMAL("safe"),
    CAREFUL("careful"),
    DANGER("danger"),
    NO_DATA("nodata"),
    CONNECTED("connected"),
    EMPTY("empty"),
    ERROR("error"),
}

enum class MascotShow { VIDEO, POSTER, FALLBACK }

/**
 * Works out which art to show. Files are found by name (res/raw/loop_<key>.mp4 and
 * drawable-nodpi/poster_<key>.webp), so a mood whose files have not been added yet
 * simply falls back: loop, then poster, then the older still picture.
 */
object MascotAssets {
    /** Width over height of the window the art is shown through (the art itself is 9:16). */
    const val WINDOW_ASPECT = 3f / 4f

    /**
     * Loop file names to try, best first. Dark mode uses the dark file, whose background is
     * the dark screen colour, and only falls back to the light one if it is missing.
     */
    fun loopNames(state: MascotState, dark: Boolean): List<String> = names("loop", state, dark)

    fun posterNames(state: MascotState, dark: Boolean): List<String> = names("poster", state, dark)

    private fun names(kind: String, state: MascotState, dark: Boolean): List<String> =
        listOfNotNull("${kind}_${state.key}_dark".takeIf { dark }, "${kind}_${state.key}")

    fun forVerdict(verdict: Verdict, enoughData: Boolean): MascotState = when {
        !enoughData -> MascotState.NO_DATA
        verdict == Verdict.SAFE -> MascotState.NORMAL
        verdict == Verdict.CAREFUL -> MascotState.CAREFUL
        else -> MascotState.DANGER
    }

    /** A check that failed. "Nothing there" problems get the empty basket, the rest the error puppy. */
    fun forProblem(kind: CheckProblemKind): MascotState = when (kind) {
        CheckProblemKind.NOT_FOUND, CheckProblemKind.NOTHING_SHARED, CheckProblemKind.NOT_A_TOKEN -> MascotState.EMPTY
        else -> MascotState.ERROR
    }

    /** The wallet screen: busy wins, then a problem, then connected. */
    fun forWallet(busy: Boolean, hasProblem: Boolean, connected: Boolean): MascotState = when {
        busy -> MascotState.LOADING
        hasProblem -> MascotState.ERROR
        connected -> MascotState.CONNECTED
        else -> MascotState.IDLE
    }

    /** With animations removed on the phone, a loop is never played: the poster stands in. */
    fun show(hasLoop: Boolean, hasPoster: Boolean, motionAllowed: Boolean): MascotShow = when {
        hasLoop && motionAllowed -> MascotShow.VIDEO
        hasPoster -> MascotShow.POSTER
        else -> MascotShow.FALLBACK
    }
}
