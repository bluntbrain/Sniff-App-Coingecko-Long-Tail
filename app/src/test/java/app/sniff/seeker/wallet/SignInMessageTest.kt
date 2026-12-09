package app.sniff.seeker.wallet

import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInMessageTest {

    private val address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"
    private val nonce = "00112233445566778899aabbccddeeff"
    private val time = Instant.parse("2026-12-09T10:15:30.987Z")

    @Test
    fun `message has the exact expected text`() {
        val expected = """
            Sniff wants you to sign in with your Solana wallet.

            Wallet: $address
            This only proves the wallet is yours. It costs nothing and moves no funds.

            Site: sniff.bluntbrain.com
            Nonce: $nonce
            Issued at: 2026-12-09T10:15:30Z
        """.trimIndent()
        assertEquals(expected, SignInMessage.build(address, nonce, time))
    }

    @Test
    fun `message is short and plain ASCII`() {
        val message = SignInMessage.build(address, nonce, time)
        assertTrue(message.length < 400)
        assertTrue(message.all { it == '\n' || it in ' '..'~' })
    }

    @Test
    fun `nonces are 32 hex characters and differ each time`() {
        val a = SignInMessage.newNonce()
        val b = SignInMessage.newNonce()
        assertTrue(a.matches(Regex("^[0-9a-f]{32}$")))
        assertNotEquals(a, b)
    }

    @Test
    fun `bad input is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { SignInMessage.build("", nonce, time) }
        assertThrows(IllegalArgumentException::class.java) { SignInMessage.build(address, "short", time) }
        assertThrows(IllegalArgumentException::class.java) { SignInMessage.build(address, "$nonce\nextra", time) }
    }

    @Test
    fun `identity points at the live site`() {
        assertEquals("Sniff", SniffIdentity.NAME)
        assertEquals("https://sniff.bluntbrain.com", SniffIdentity.URI)
        assertEquals("images/app-icon.png", SniffIdentity.ICON)
        assertFalse(SniffIdentity.URI.contains("yourdapp"))
        assertEquals(SniffIdentity.dappIdentity, SniffIdentity.config.identity)
    }

    @Test
    fun `wallet chain is Solana mainnet`() {
        assertEquals("solana:mainnet", SniffIdentity.CHAIN)
        assertEquals("solana:mainnet", SniffIdentity.config.chain)
    }

    @Test
    fun `app code never calls a transaction API`() {
        // Sniff is sign-only. This fails if anyone adds a call that signs or sends a transaction.
        val banned = Regex("signTransactions|signAndSendTransactions|sendTransaction|\\.transact\\(")
        val sources = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no sources found from ${File(".").absolutePath}", sources.size > 5)
        val hits = sources.filter { banned.containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(emptyList<String>(), hits)
    }
}
