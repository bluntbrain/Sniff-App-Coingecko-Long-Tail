package app.sniff.seeker.check

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleTest {
    @Test
    fun `the example is a valid Solana address`() {
        assertEquals(AddressKind.Solana(Example.ADDRESS), ChainDetector.detect(Example.ADDRESS))
    }

    @Test
    fun `the label says it is an example, and the spoken description names the token`() {
        assertEquals("Try an example", Example.LABEL)
        assertTrue(Example.DESCRIPTION.contains(Example.SYMBOL))
        // Read aloud, it also says it is not a recommendation.
        assertTrue(Example.DESCRIPTION.contains("only as an example") && Example.DESCRIPTION.contains("not a recommendation"))
    }

    @Test
    fun `the example is the token in the saved live answers that pass, not Bonk`() {
        // The same address ListedCoinFixtureTest checks from answers saved on 11 December 2026: Pass, 15 of 16 checks.
        assertEquals("2j5SaS7xy776qCBpyPQbZjyQSAtKiFgrwjfErthnW2ZM", Example.ADDRESS)
        val info = checkNotNull(javaClass.getResourceAsStream("/live/checks/claudia-info.json")).bufferedReader().use { it.readText() }
        val saved = TokenParser.parseToken(info)!!
        assertEquals(Example.NAME, saved.name)
        assertEquals(Example.SYMBOL, saved.symbol)
        assertTrue(info.contains(Example.ADDRESS))
    }
}
