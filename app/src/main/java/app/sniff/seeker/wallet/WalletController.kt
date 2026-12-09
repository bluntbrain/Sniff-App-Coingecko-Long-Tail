package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.WalletAvailability
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class WalletBusy { RESTORING, CONNECTING, SIGNING, DISCONNECTING }

data class WalletUiState(
    val address: String? = null,
    val busy: WalletBusy? = null,
    /** True once the wallet has signed the sign-in message in this session. */
    val signedIn: Boolean = false,
    /** The signature from the last sign-in, as raw bytes. Public data, shown shortened. */
    val signature: ByteArray? = null,
    val problem: WalletProblem? = null,
    /** False only when we know there is no wallet app on the phone. */
    val walletInstalled: Boolean = true,
) {
    val isBusy: Boolean get() = busy != null
    val isConnected: Boolean get() = address != null
}

/**
 * The connect, sign in and disconnect flow, kept free of Android classes so it can be
 * unit tested with a fake wallet. [H] is whatever the wallet link needs to open the
 * wallet (a ComponentActivity in the app).
 */
class WalletController<H>(
    private val seekerConnect: SeekerConnect<H>,
    private val newNonce: () -> String = { SignInMessage.newNonce() },
    private val now: () -> Instant = Instant::now,
) {
    private val _state = MutableStateFlow(WalletUiState(busy = WalletBusy.RESTORING))
    val state: StateFlow<WalletUiState> = _state.asStateFlow()

    /** Call once at launch. Brings back the last connection if the wallet's token was saved. */
    suspend fun start() {
        run(WalletBusy.RESTORING) { seekerConnect.restore() }
        refreshWalletInstalled()
    }

    suspend fun connect(host: H) {
        if (_state.value.isBusy) return
        run(WalletBusy.CONNECTING) { seekerConnect.connect(host) }
        refreshWalletInstalled()
    }

    /** Asks the wallet to sign the Sniff sign-in message. */
    suspend fun signIn(host: H) {
        if (_state.value.isBusy) return
        val address = _state.value.address
        if (address == null) {
            _state.update { it.copy(problem = WalletMessages.unexpected()) }
            return
        }
        run(WalletBusy.SIGNING) {
            val message = SignInMessage.build(address, newNonce(), now())
            val signed = seekerConnect
                .signMessages(host, listOf(address), listOf(message.encodeToByteArray()))
                .singleOrNull()
            // Some wallets return the message with the signature appended, so take the tail.
            if (signed == null || signed.size < SIGNATURE_BYTES) {
                throw SeekerConnectException(
                    SeekerConnectException.Code.WALLET_ERROR,
                    "The wallet returned no usable signature",
                    null,
                )
            }
            val signature = signed.copyOfRange(signed.size - SIGNATURE_BYTES, signed.size)
            _state.update { it.copy(signedIn = true, signature = signature) }
        }
    }

    suspend fun disconnect() {
        if (_state.value.isBusy) return
        run(WalletBusy.DISCONNECTING) { seekerConnect.disconnect() }
        _state.update { it.copy(problem = null) }
    }

    fun dismissProblem() = _state.update { it.copy(problem = null) }

    private suspend fun run(busy: WalletBusy, action: suspend () -> Unit) {
        _state.update { it.copy(busy = busy, problem = null) }
        var problem: WalletProblem? = null
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SeekerConnectException) {
            problem = WalletMessages.problemFor(e.code)
        } catch (e: Exception) {
            problem = WalletMessages.unexpected()
        } finally {
            // The library is the source of truth for who is connected. It can also drop
            // a connection mid-request (for example when a saved token is no longer valid).
            val address = seekerConnect.authorization.value?.accounts?.firstOrNull()?.address
            _state.update {
                val sameWallet = address != null && address == it.address
                it.copy(
                    address = address,
                    busy = null,
                    problem = problem,
                    signedIn = it.signedIn && sameWallet,
                    signature = if (sameWallet) it.signature else null,
                )
            }
        }
    }

    private fun refreshWalletInstalled() {
        val installed = try {
            seekerConnect.walletAvailability() != WalletAvailability.NONE
        } catch (e: Exception) {
            true
        }
        _state.update { it.copy(walletInstalled = installed) }
    }

    companion object {
        const val SIGNATURE_BYTES = 64
    }
}
