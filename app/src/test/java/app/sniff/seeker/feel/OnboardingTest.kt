package app.sniff.seeker.feel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test
    fun `three slides with the agreed words`() {
        assertEquals(
            listOf(
                "Paste any token. Sniff it.",
                "Looks normal, Careful, or Looks dangerous. Plain words, no jargon.",
                "Sign in only. Sniff never moves your funds.",
            ),
            Onboarding.SLIDES,
        )
    }

    @Test
    fun `the slides never call a token safe`() {
        assertFalse(Onboarding.SLIDES.any { Regex("\\bsafe\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) })
    }

    @Test
    fun `shown once, and not when a share opened the app`() {
        assertTrue(Onboarding.shouldShow(alreadySeen = false, openedByShare = false))
        assertFalse(Onboarding.shouldShow(alreadySeen = true, openedByShare = false))
        assertFalse(Onboarding.shouldShow(alreadySeen = false, openedByShare = true))
        assertFalse(Onboarding.shouldShow(alreadySeen = true, openedByShare = true))
    }
}
