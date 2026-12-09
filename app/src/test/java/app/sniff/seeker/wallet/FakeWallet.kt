package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.SeekerAccount
import com.solanamobile.seekerconnect.SeekerAuthorization
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerLink
import com.solanamobile.seekerconnect.SeekerSignAndSendOptions
import com.solanamobile.seekerconnect.SeekerSignInPayload
import com.solanamobile.seekerconnect.SeekerWallet
import com.solanamobile.seekerconnect.SeekerWalletCapabilities
import com.solanamobile.seekerconnect.WalletAvailability

/** Stands in for a wallet app, so the flow can be tested without a phone. */
class FakeWallet : SeekerLink<Unit>, SeekerWallet {
    var installed = true
    var declineAuthorize = false
    var declineSigning = false
    var signedPayload: (ByteArray) -> ByteArray = { ByteArray(64) { i -> (i + 1).toByte() } }

    var opened = 0
    val configs = mutableListOf<SeekerConnectConfig>()
    val authorizeArgs = mutableListOf<List<String?>>()
    val signedAddresses = mutableListOf<String>()
    val signedMessages = mutableListOf<String>()
    var deauthorized = 0

    override fun walletAvailability(config: SeekerConnectConfig) =
        if (installed) WalletAvailability.OTHER else WalletAvailability.NONE

    override suspend fun <T> transact(
        host: Unit,
        config: SeekerConnectConfig,
        walletUriBase: String?,
        block: suspend (SeekerWallet) -> T,
    ): T {
        if (!installed) {
            throw SeekerConnectException(SeekerConnectException.Code.NO_WALLET_FOUND, "no wallet", null)
        }
        opened++
        configs += config
        return block(this)
    }

    override suspend fun authorize(p0: String?, p1: String?, signIn: SeekerSignInPayload?): SeekerAuthorization {
        authorizeArgs += listOf(p0, p1)
        if (declineAuthorize) {
            throw SeekerConnectException(SeekerConnectException.Code.AUTHORIZATION_DECLINED, "declined", null)
        }
        return SeekerAuthorization(
            listOf(SeekerAccount(ADDRESS, ByteArray(32), "Main")),
            TOKEN,
            null,
            null,
        )
    }

    override suspend fun deauthorize(authToken: String) {
        deauthorized++
    }

    override suspend fun getCapabilities() = SeekerWalletCapabilities()

    override suspend fun signMessages(addresses: List<String>, messages: List<ByteArray>): List<ByteArray> {
        if (declineSigning) {
            throw SeekerConnectException(SeekerConnectException.Code.REQUEST_DECLINED, "declined", null)
        }
        signedAddresses += addresses
        signedMessages += messages.map { it.decodeToString() }
        return messages.map(signedPayload)
    }

    var transactionRequests = 0

    override suspend fun signTransactions(transactions: List<ByteArray>): List<ByteArray> {
        transactionRequests++
        error("Sniff must never ask a wallet to sign a transaction")
    }

    override suspend fun signAndSendTransactions(
        transactions: List<ByteArray>,
        options: SeekerSignAndSendOptions?,
    ): List<ByteArray> {
        transactionRequests++
        error("Sniff must never ask a wallet to send a transaction")
    }

    companion object {
        const val ADDRESS = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"
        const val TOKEN = "fake-auth-token"
    }
}
