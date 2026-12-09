package app.sniff.seeker.feel

import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.Verdict
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotAssetsTest {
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
        assertEquals(MascotState.NORMAL, MascotAssets.forVerdict(Verdict.SAFE, enoughData = true))
        assertEquals(MascotState.CAREFUL, MascotAssets.forVerdict(Verdict.CAREFUL, enoughData = true))
        assertEquals(MascotState.DANGER, MascotAssets.forVerdict(Verdict.DANGER, enoughData = true))
        assertEquals(MascotState.NO_DATA, MascotAssets.forVerdict(Verdict.CAREFUL, enoughData = false))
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
        // Every file is one the code can reach, and the moods in use today have their art.
        assertTrue((loops + posters).all { it in wanted })
        for (state in listOf(MascotState.IDLE, MascotState.LOADING, MascotState.NORMAL, MascotState.CAREFUL)) {
            assertTrue(state.name, "loop_${state.key}" in loops)
            assertTrue(state.name, "poster_${state.key}" in posters)
        }
        // Every mood has at least a poster, so none falls back to the old stills.
        assertTrue(MascotState.entries.all { "poster_${it.key}" in posters })
        // Every loop has a still to fall back on.
        assertTrue(loops.all { it.replaceFirst("loop_", "poster_") in posters })
    }
}
