package app.sniff.seeker.feel

import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.Verdict

/** The moods the mascot can be shown in. [key] is the word used in the art file names. */
enum class MascotState(
    val key: String,
    val playOnce: Boolean = false,
    val tapDescription: String? = null,
) {
    IDLE("idle"),
    PASTED("paste", playOnce = true),
    LOADING("loading"),
    NORMAL("safe", playOnce = true),
    CAREFUL("careful", playOnce = true),
    DANGER("danger", playOnce = true),
    NO_DATA("nodata", playOnce = true),
    CONNECTED("connected"),
    SIGNED("signed", playOnce = true),
    EMPTY("empty"),
    ERROR("error"),
    WAVE("wave", playOnce = true, tapDescription = "Waving a paw"),
    FLOP("flop", playOnce = true, tapDescription = "Tumbling forward"),
    SNEEZE("sneeze", playOnce = true, tapDescription = "Sneezing"),
    PEEK("peek", playOnce = true, tapDescription = "Playing peekaboo"),
    HOWL("howl", playOnce = true, tapDescription = "Howling"),
}

enum class MascotShow { VIDEO, POSTER, FALLBACK }

/**
 * Works out which art to show. Files are found by name (res/raw/loop_<key>.mp4 and
 * drawable-nodpi/poster_<key>.webp), so a mood whose files have not been added yet
 * simply falls back: loop, then poster, then the older still picture.
 */
object MascotAssets {
    val tapReactions = MascotState.entries.filter { it.tapDescription != null }

    /** Width over height of the window for both the portrait loops and the cropped reactions. */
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
        verdict == Verdict.PASS -> MascotState.NORMAL
        verdict == Verdict.CAUTION -> MascotState.CAREFUL
        else -> MascotState.DANGER
    }

    /** A check that failed. "Nothing there" problems get the empty basket, the rest the error puppy. */
    fun forProblem(kind: CheckProblemKind): MascotState = when (kind) {
        CheckProblemKind.NOT_FOUND, CheckProblemKind.NOTHING_SHARED, CheckProblemKind.NOT_A_TOKEN -> MascotState.EMPTY
        else -> MascotState.ERROR
    }

    /** The wallet screen: busy wins, then a problem, then connected. */
    fun forWallet(busy: Boolean, hasProblem: Boolean, connected: Boolean, justSigned: Boolean = false): MascotState = when {
        busy -> MascotState.LOADING
        hasProblem -> MascotState.ERROR
        connected && justSigned -> MascotState.SIGNED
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
