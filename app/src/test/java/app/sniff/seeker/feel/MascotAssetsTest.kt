package app.sniff.seeker.feel

import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.Verdict
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotAssetsTest {
    @Test
    fun `tap reactions play once and stay separate from app events`() {
        assertEquals(
            listOf(MascotState.WAVE, MascotState.FLOP, MascotState.SNEEZE, MascotState.PEEK, MascotState.HOWL),
            MascotAssets.tapReactions,
        )
        assertEquals(5, MascotAssets.tapReactions.map { it.tapDescription }.distinct().size)
        assertEquals(
            setOf(MascotState.PASTED, MascotState.SIGNED, MascotState.NORMAL, MascotState.CAREFUL,
                MascotState.DANGER, MascotState.NO_DATA) + MascotAssets.tapReactions,
            MascotState.entries.filter { it.playOnce }.toSet(),
        )
        assertEquals(MascotState.SIGNED, MascotAssets.forWallet(false, false, true, justSigned = true))
        assertEquals(MascotState.LOADING, MascotAssets.forWallet(true, false, true, justSigned = true))
        assertEquals(MascotState.ERROR, MascotAssets.forWallet(false, true, true, justSigned = true))
        assertEquals(MascotState.IDLE, MascotAssets.forWallet(false, false, false, justSigned = true))
    }

    @Test
    fun `file names follow the art naming, and dark mode tries a dark file first`() {
        assertEquals(listOf("loop_idle"), MascotAssets.loopNames(MascotState.IDLE, dark = false))
        assertEquals(listOf("loop_idle_dark", "loop_idle"), MascotAssets.loopNames(MascotState.IDLE, dark = true))
        assertEquals(listOf("poster_safe"), MascotAssets.posterNames(MascotState.NORMAL, dark = false))
        assertEquals(listOf("poster_nodata_dark", "poster_nodata"), MascotAssets.posterNames(MascotState.NO_DATA, dark = true))
        assertEquals(MascotState.entries.size, MascotState.entries.map { it.key }.toSet().size)
        assertTrue(MascotState.entries.all { Regex("[a-z]+").matches(it.key) })
    }

    @Test
    fun `each verdict has a mood, and thin data has its own`() {
        assertEquals(MascotState.NORMAL, MascotAssets.forVerdict(Verdict.PASS, enoughData = true))
        assertEquals(MascotState.CAREFUL, MascotAssets.forVerdict(Verdict.CAUTION, enoughData = true))
        assertEquals(MascotState.DANGER, MascotAssets.forVerdict(Verdict.DANGER, enoughData = true))
        assertEquals(MascotState.NO_DATA, MascotAssets.forVerdict(Verdict.CAUTION, enoughData = false))
    }

    @Test
    fun `failed checks and the wallet screen pick their moods`() {
        assertEquals(MascotState.EMPTY, MascotAssets.forProblem(CheckProblemKind.NOT_FOUND))
        assertEquals(MascotState.EMPTY, MascotAssets.forProblem(CheckProblemKind.NOTHING_SHARED))
        for (kind in listOf(CheckProblemKind.BAD_ADDRESS, CheckProblemKind.RATE_LIMITED, CheckProblemKind.OFFLINE, CheckProblemKind.SERVER)) {
            assertEquals(MascotState.ERROR, MascotAssets.forProblem(kind))
        }
        assertEquals(MascotState.CONNECTED, MascotAssets.forWallet(busy = false, hasProblem = false, connected = true))
        assertEquals(MascotState.IDLE, MascotAssets.forWallet(busy = false, hasProblem = false, connected = false))
        assertEquals(MascotState.ERROR, MascotAssets.forWallet(busy = false, hasProblem = true, connected = true))
        assertEquals(MascotState.LOADING, MascotAssets.forWallet(busy = true, hasProblem = true, connected = true))
    }

    @Test
    fun `loop, then poster, then the old still`() {
        assertEquals(MascotShow.VIDEO, MascotAssets.show(hasLoop = true, hasPoster = true, motionAllowed = true))
        assertEquals(MascotShow.VIDEO, MascotAssets.show(hasLoop = true, hasPoster = false, motionAllowed = true))
        assertEquals(MascotShow.POSTER, MascotAssets.show(hasLoop = false, hasPoster = true, motionAllowed = true))
        assertEquals(MascotShow.FALLBACK, MascotAssets.show(hasLoop = false, hasPoster = false, motionAllowed = true))
    }

    @Test
    fun `with animations removed the poster is shown, never the loop`() {
        assertEquals(MascotShow.POSTER, MascotAssets.show(hasLoop = true, hasPoster = true, motionAllowed = false))
        assertEquals(MascotShow.FALLBACK, MascotAssets.show(hasLoop = true, hasPoster = false, motionAllowed = false))
    }

    @Test
    fun `the art in the app matches the names the code looks for`() {
        val res = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "app/src/main/res") }.first { it.isDirectory }
        val loops = File(res, "raw").list().orEmpty().filter { it.endsWith(".mp4") }.map { it.removeSuffix(".mp4") }
        val posters = File(res, "drawable-nodpi").list().orEmpty()
            .filter { it.startsWith("poster_") }.map { it.substringBeforeLast('.') }
        val wanted = MascotState.entries.flatMap {
            MascotAssets.loopNames(it, dark = true) + MascotAssets.posterNames(it, dark = true)
        }.toSet()
        // Every file is one the code can reach, and every mood has a loop and a poster
        // for the light screen and for the dark screen.
        assertTrue((loops + posters).all { it in wanted })
        for (state in MascotState.entries) {
            for (suffix in listOf("", "_dark")) {
                assertTrue(state.name + suffix, "loop_${state.key}$suffix" in loops)
                assertTrue(state.name + suffix, "poster_${state.key}$suffix" in posters)
            }
            // Dark mode picks the dark file first, light mode never does.
            assertEquals("loop_${state.key}_dark", MascotAssets.loopNames(state, dark = true).first())
            assertEquals("poster_${state.key}_dark", MascotAssets.posterNames(state, dark = true).first())
            assertEquals(listOf("loop_${state.key}"), MascotAssets.loopNames(state, dark = false))
            assertEquals(listOf("poster_${state.key}"), MascotAssets.posterNames(state, dark = false))
        }
        // Every loop has a still to fall back on.
        assertTrue(loops.all { it.replaceFirst("loop_", "poster_") in posters })
    }
}
