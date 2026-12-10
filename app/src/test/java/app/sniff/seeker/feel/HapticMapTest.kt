package app.sniff.seeker.feel

import app.sniff.seeker.check.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticMapTest {
    private fun p(event: HapticEvent) = HapticMap.pattern(event)

    @Test
    fun `each verdict has its own effect`() {
        assertEquals(HapticEvent.VERDICT_NORMAL, HapticMap.forVerdict(Verdict.PASS))
        assertEquals(HapticEvent.VERDICT_CAREFUL, HapticMap.forVerdict(Verdict.CAUTION))
        assertEquals(HapticEvent.VERDICT_DANGER, HapticMap.forVerdict(Verdict.DANGER))
        assertEquals(Verdict.entries.size, Verdict.entries.map(HapticMap::forVerdict).toSet().size)
    }

    @Test
    fun `verdicts get stronger with severity`() {
        val normal = p(HapticEvent.VERDICT_NORMAL)
        val careful = p(HapticEvent.VERDICT_CAREFUL)
        val danger = p(HapticEvent.VERDICT_DANGER)
        assertEquals(1, normal.pulses)
        assertEquals(1, careful.pulses)
        assertTrue(normal.strongest < careful.strongest)
        assertTrue(careful.strongest < danger.strongest)
        assertTrue(normal.totalMs < careful.totalMs && careful.totalMs < danger.totalMs)
    }

    @Test
    fun `danger is a strong double thump with a pause`() {
        val danger = p(HapticEvent.VERDICT_DANGER)
        assertEquals(2, danger.pulses)
        assertEquals(255, danger.strongest)
        assertEquals(0, danger.amplitudes[1])
        assertTrue(danger.timingsMs[1] >= 80)
    }

    @Test
    fun `taps are light, confirm is a double tick, reject is distinct`() {
        val tap = p(HapticEvent.TAP)
        assertEquals(1, tap.pulses)
        assertTrue(tap.strongest <= 80 && tap.totalMs <= 20)
        assertTrue(p(HapticEvent.SEGMENT).strongest < tap.strongest)
        assertEquals(2, p(HapticEvent.CONFIRM).pulses)
        assertEquals(3, p(HapticEvent.REJECT).pulses)
        assertTrue(p(HapticEvent.CONFIRM) != p(HapticEvent.VERDICT_DANGER))
    }

    @Test
    fun `every effect is well formed and short`() {
        for (event in HapticEvent.entries) {
            val pattern = p(event)
            assertEquals(event.name, pattern.timingsMs.size, pattern.amplitudes.size)
            assertTrue(event.name, pattern.timingsMs.all { it > 0 })
            assertTrue(event.name, pattern.amplitudes.all { it in 0..255 })
            // Starts and ends on a buzz, and pauses sit between buzzes.
            assertTrue(event.name, pattern.amplitudes.first() > 0 && pattern.amplitudes.last() > 0)
            assertTrue(event.name, pattern.amplitudes.withIndex().all { (i, a) -> (a > 0) == (i % 2 == 0) })
            assertTrue(event.name, pattern.totalMs <= 300)
        }
    }
}
