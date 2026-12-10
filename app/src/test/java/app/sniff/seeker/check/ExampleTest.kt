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
    fun `the label says it is an example and names the token`() {
        assertTrue(Example.LABEL.startsWith("Try an example"))
        assertTrue(Example.LABEL.contains(Example.SYMBOL))
    }
}
