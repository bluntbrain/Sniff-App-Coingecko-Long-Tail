package app.sniff.seeker.check

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrDecoderTest {
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    private val size = 240

    /** Draws a QR code as a grey picture, the way a camera frame arrives. */
    private fun picture(text: String, inverted: Boolean = false): ByteArray {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        return ByteArray(size * size) { i ->
            val dark = matrix.get(i % size, i / size) != inverted
            (if (dark) 0x10 else 0xF0).toByte()
        }
    }

    @Test
    fun `reads an address from a QR code`() {
        assertEquals(bonk, QrDecoder().decode(picture(bonk), size, size))
    }

    @Test
    fun `reads a light on dark QR code`() {
        assertEquals(bonk, QrDecoder().decode(picture(bonk, inverted = true), size, size))
    }

    @Test
    fun `a scanned link or payment code still leads to the address`() {
        val decoder = QrDecoder()
        val link = decoder.decode(picture("https://www.geckoterminal.com/solana/tokens/$bonk"), size, size)!!
        assertEquals(bonk, AddressFinder.find(link))
        val pay = decoder.decode(picture("solana:$bonk?amount=1"), size, size)!!
        assertEquals(bonk, AddressFinder.find(pay))
        val other = decoder.decode(picture("https://example.com/menu"), size, size)!!
        assertNull(AddressFinder.find(other))
    }

    @Test
    fun `a frame without a QR code gives null`() {
        val decoder = QrDecoder()
        assertNull(decoder.decode(ByteArray(size * size) { 0x80.toByte() }, size, size))
        assertNull(decoder.decode(ByteArray(size * size) { (it * 31 % 251).toByte() }, size, size))
        assertNull(decoder.decode(ByteArray(10), size, size))
        assertNull(decoder.decode(ByteArray(0), 0, 0))
        // The same decoder keeps working after misses.
        assertEquals(bonk, decoder.decode(picture(bonk), size, size))
    }
}
