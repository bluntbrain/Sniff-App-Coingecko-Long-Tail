package app.sniff.seeker.check

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressFinderTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val sol = "So11111111111111111111111111111111111111112"
    private val system = "11111111111111111111111111111111"

    @Test
    fun `a bare address is found, with or without spaces around it`() {
        assertEquals(bonk, AddressFinder.find(bonk))
        assertEquals(sol, AddressFinder.find("  $sol\n"))
        assertEquals(system, AddressFinder.find(system))
    }

    @Test
    fun `an address inside a link or a message is found`() {
        assertEquals(bonk, AddressFinder.find("https://www.geckoterminal.com/solana/tokens/$bonk?utm=share"))
        assertEquals(bonk, AddressFinder.find("ape this now!! CA: $bonk 🚀"))
        assertEquals(sol, AddressFinder.find("solana:$sol?amount=1&label=Shop"))
        assertEquals(bonk, AddressFinder.find("first $bonk then $sol"))
    }

    @Test
    fun `finds a 0x address, bare or inside a link`() {
        val pepe = "0x6982508145454Ce325dDbE47a25d4ec3d2311933"
        assertEquals(pepe, AddressFinder.find(pepe))
        assertEquals(pepe, AddressFinder.find("https://etherscan.io/token/$pepe#balances"))
        assertEquals(pepe, AddressFinder.find("CA: $pepe 🚀"))
        // Whichever address comes first in the text wins.
        assertEquals(pepe, AddressFinder.find("$pepe or $bonk"))
        assertEquals(bonk, AddressFinder.find("$bonk or $pepe"))
    }

    @Test
    fun `text without an address gives null`() {
        assertNull(AddressFinder.find(""))
        assertNull(AddressFinder.find("check out this coin, it's going to the moon"))
        assertNull(AddressFinder.find("https://example.com/some/long/path/with/words"))
        // Right letters and length, but it does not decode to 32 bytes.
        assertNull(AddressFinder.find("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))
        assertNull(AddressFinder.find("abcdefghijkmnopqrstuvwxyzabcdefgh"))
        // An Ethereum address has characters Solana addresses never use.
        // A transaction hash is 0x and 64 hex digits: not an address.
        assertNull(AddressFinder.find("0x" + "ab".repeat(32)))
        assertNull(AddressFinder.find("0x6982508145454Ce325dDbE47a25d4ec3d231193"))
    }

    @Test
    fun `a transaction signature is not mistaken for an address`() {
        val signature = "5VERv8NMvzbJMEkV8xnrLkEaWRtSz9CosKDYjCJjBRnbJLgp8uirBgmQpjKhoR4tjF3ZpRzrFmBV6UjKdiSZkQUW"
        assertNull(AddressFinder.find(signature))
        assertNull(AddressFinder.find("https://solscan.io/tx/$signature"))
    }

    @Test
    fun `isAddress wants exactly 32 bytes`() {
        assertTrue(AddressFinder.isAddress(bonk))
        assertTrue(AddressFinder.isAddress(sol))
        assertFalse(AddressFinder.isAddress(bonk.dropLast(1) + "0"))
        assertFalse(AddressFinder.isAddress(system + "1"))
        assertFalse(AddressFinder.isAddress("short"))
    }

    @Test
    fun `very long shared text is handled`() {
        assertNull(AddressFinder.find("a ".repeat(100_000)))
        assertEquals(bonk, AddressFinder.find("x ".repeat(500) + bonk))
    }
}
