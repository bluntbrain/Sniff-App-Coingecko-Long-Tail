package app.sniff.seeker.check

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** Reads a QR code from a grey camera frame, on the phone. No image leaves the device. */
class QrDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
    }

    /**
     * [luma] holds one brightness byte per pixel, row by row. Returns the QR code's text,
     * or null when the frame has no readable QR code.
     */
    fun decode(luma: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || luma.size < width * height) return null
        val source = PlanarYUVLuminanceSource(luma, width, height, 0, 0, width, height, false)
        // Some QR codes are light on dark, so try the inverted picture too.
        return read(BinaryBitmap(HybridBinarizer(source)))
            ?: read(BinaryBitmap(HybridBinarizer(source.invert())))
    }

    private fun read(bitmap: BinaryBitmap): String? = try {
        reader.decodeWithState(bitmap).text?.takeIf { it.isNotBlank() }
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}
