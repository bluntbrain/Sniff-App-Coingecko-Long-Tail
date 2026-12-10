package app.sniff.seeker.check

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChainArtTest {
    private fun live(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/live/$name")).bufferedReader().use { it.readText() }

    @Test
    fun `the eleven chosen chains have a bundled icon and every one is on CoinGecko's real list`() {
        assertEquals(11, ChainArt.BUNDLED.size)
        val listed = Networks.learn(live("networks.json")).toSet()
        assertTrue((ChainArt.BUNDLED - listed).toString(), listed.containsAll(ChainArt.BUNDLED))
    }

    @Test
    fun `a chain without a bundled icon gets initials, never a logo`() {
        assertFalse(ChainArt.hasIcon("linea"))
        assertFalse(ChainArt.hasIcon("ethereum_classic"))
        assertEquals("LI", ChainArt.initials("Linea"))
        assertEquals("SN", ChainArt.initials("Sei Network"))
        assertEquals("ZK", ChainArt.initials("zkSync"))
        assertEquals("?", ChainArt.initials("  "))
    }

    @Test
    fun `only plain https picture links are used`() {
        val good = "https://coin-images.coingecko.com/coins/images/28600/large/bonk.jpg"
        assertEquals(good, ChainArt.imageUrl(good))
        assertNull(ChainArt.imageUrl("missing.png"))
        assertNull(ChainArt.imageUrl("http://example.com/a.png"))
        assertNull(ChainArt.imageUrl("https://example.com/a b.png"))
        assertNull(ChainArt.imageUrl(null))
    }

    @Test
    fun `trending tokens carry CoinGecko's picture link from the real answer`() {
        val tokens = Explore.parse(live("eth-trending-pools.json"), "eth")
        val pepe = tokens.first { it.symbol == "PEPE" }
        assertEquals(
            "https://coin-images.coingecko.com/coins/images/29850/large/pepe-token.jpeg?1696528776",
            pepe.imageUrl,
        )
        assertTrue(tokens.all { it.imageUrl == null || it.imageUrl!!.startsWith("https://") })
    }

    @Test
    fun `chains have a short label for tight rows, and unknown ones keep their full name`() {
        assertEquals("Eth", Networks.shortName("eth"))
        assertEquals("BNB", Networks.shortName("bsc"))
        assertEquals(Networks.name("linea"), Networks.shortName("linea"))
    }
}
