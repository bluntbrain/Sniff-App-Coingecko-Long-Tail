package app.sniff.seeker.check

import java.math.BigInteger

/**
 * Finds a Solana address inside text shared from another app or read from a QR code:
 * a bare address, a link that contains one, or a "solana:" payment link.
 */
object AddressFinder {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private const val CHARS = "[1-9A-HJ-NP-Za-km-z]"

    /** A run of 32 to 44 address characters that is not part of a longer run. */
    private val CANDIDATE = Regex("(?<!$CHARS)$CHARS{32,44}(?!$CHARS)")
    private const val MAX_TEXT = 4_000
    private val FIFTY_EIGHT = BigInteger.valueOf(58)

    /** The first real address in [text], or null. */
    fun find(text: String): String? =
        CANDIDATE.findAll(text.take(MAX_TEXT)).map { it.value }.firstOrNull(::isAddress)

    /** True when [candidate] decodes to exactly 32 bytes, as every Solana address does. */
    fun isAddress(candidate: String): Boolean {
        if (candidate.length !in 32..44) return false
        var value = BigInteger.ZERO
        for (c in candidate) {
            val digit = ALPHABET.indexOf(c)
            if (digit < 0) return false
            value = value.multiply(FIFTY_EIGHT).add(BigInteger.valueOf(digit.toLong()))
        }
        val leadingZeros = candidate.takeWhile { it == '1' }.length
        val bytes = if (value.signum() == 0) 0 else (value.bitLength() + 7) / 8
        return leadingZeros + bytes == 32
    }
}
