package app.sniff.seeker.feel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun `no motion when the phone has animations removed`() {
        assertFalse(Motion.allowed(0f))
        assertTrue(Motion.allowed(1f))
        assertTrue(Motion.allowed(0.5f))
        assertTrue(Motion.allowed(2f))
    }

    @Test
    fun `cards arrive one after another, and late cards do not wait forever`() {
        assertEquals(0, Motion.staggerDelayMs(0))
        assertEquals(70, Motion.staggerDelayMs(1))
        assertEquals(210, Motion.staggerDelayMs(3))
        assertEquals(Motion.staggerDelayMs(6), Motion.staggerDelayMs(20))
        assertEquals(0, Motion.staggerDelayMs(-1))
        assertTrue(Motion.staggerDelayMs(20) + Motion.APPEAR_MS < 1_000)
    }

    @Test
    fun `loading dots peak in order and repeat without a jump`() {
        for (i in 0..2) {
            assertEquals(1f, Motion.dotPulse(i / 3f, i), 0.0001f)
            assertEquals(0f, Motion.dotPulse(i / 3f + 0.5f, i), 0.0001f)
            assertEquals(Motion.dotPulse(0f, i), Motion.dotPulse(1f, i), 0.0001f)
        }
    }

    @Test
    fun `motion stays short and subtle`() {
        assertTrue(Motion.SHAKE_MS <= 500)
        assertTrue(Motion.WASH_MS <= 800)
        assertTrue(Motion.PRESSED_SCALE in 0.9f..0.99f)
    }
}
