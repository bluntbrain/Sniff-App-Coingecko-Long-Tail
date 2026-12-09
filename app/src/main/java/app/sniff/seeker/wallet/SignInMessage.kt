package app.sniff.seeker.wallet

import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * The short text Sniff asks a wallet to sign. It proves the user holds the wallet.
 * It carries no secrets: only the public address, a random nonce and the time.
 */
object SignInMessage {
    const val NONCE_BYTES = 16

    fun newNonce(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(NONCE_BYTES).also(random::nextBytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun build(address: String, nonce: String, issuedAt: Instant): String {
        require(address.isNotBlank()) { "address is required" }
        require(nonce.matches(NONCE_PATTERN)) { "nonce must be at least 16 hex characters" }
        return buildString {
            append("Sniff wants you to sign in with your Solana wallet.\n")
            append("\n")
            append("Wallet: ").append(address).append('\n')
            append("This only proves the wallet is yours. It costs nothing and moves no funds.\n")
            append("\n")
            append("Site: ").append(SniffIdentity.DOMAIN).append('\n')
            append("Nonce: ").append(nonce).append('\n')
            append("Issued at: ").append(issuedAt.truncatedTo(ChronoUnit.SECONDS))
        }
    }

    private val NONCE_PATTERN = Regex("^[0-9a-f]{16,}$")
}
