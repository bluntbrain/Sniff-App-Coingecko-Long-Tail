package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.AuthorizationCache
import com.solanamobile.seekerconnect.MemoryAuthorizationCache
import com.solanamobile.seekerconnect.SeekerConnect
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the real Seeker Connect core against a fake wallet. This checks Sniff's flow and
 * state handling. It does not check a real wallet app or the Android hand-off.
 */
class WalletControllerTest {

    private val wallet = FakeWallet()
    private val cache = MemoryAuthorizationCache()

    private fun controller(cache: AuthorizationCache = this.cache) = WalletController(
        SeekerConnect(SniffIdentity.config, wallet, cache),
        newNonce = { NONCE },
        now = { Instant.parse("2026-12-09T10:15:30Z") },
    )

    @Test
    fun `starts disconnected when nothing was saved`() = runBlocking {
        val c = controller()
        assertEquals(WalletBusy.RESTORING, c.state.value.busy)
        c.start()
        assertNull(c.state.value.address)
        assertNull(c.state.value.busy)
        assertNull(c.state.value.problem)
        assertTrue(c.state.value.walletInstalled)
        assertEquals(0, wallet.opened)
    }

    @Test
    fun `connect authorizes with the Sniff identity and shows the address`() = runBlocking {
        val c = controller()
        c.start()
        c.connect(Unit)

        assertEquals(FakeWallet.ADDRESS, c.state.value.address)
        assertNull(c.state.value.problem)
        assertFalse(c.state.value.signedIn)
        assertEquals(1, wallet.authorizeArgs.size)
        val identity = wallet.configs.single().identity
        assertEquals("Sniff", identity.name)
        assertEquals("https://sniff.bluntbrain.com", identity.uri)
        assertEquals("images/app-icon.png", identity.icon)
        assertEquals("solana:mainnet", wallet.configs.single().chain)
    }

    @Test
    fun `the whole flow never asks the wallet for a transaction`() = runBlocking {
        val c = controller()
        c.start()
        c.connect(Unit)
        c.signIn(Unit)
        c.signIn(Unit)
        c.disconnect()
        assertEquals(0, wallet.transactionRequests)
        assertEquals(2, wallet.signedMessages.size)
    }

    @Test
    fun `no wallet installed gives the friendly no wallet message`() = runBlocking {
        wallet.installed = false
        val c = controller()
        c.start()
        assertFalse(c.state.value.walletInstalled)

        c.connect(Unit)
        assertNull(c.state.value.address)
        assertNull(c.state.value.busy)
        assertEquals(WalletProblemKind.NO_WALLET, c.state.value.problem?.kind)
    }

    @Test
    fun `declining the connection is reported gently and can be retried`() = runBlocking {
        wallet.declineAuthorize = true
        val c = controller()
        c.start()
        c.connect(Unit)
        assertNull(c.state.value.address)
        assertEquals(WalletProblemKind.DECLINED, c.state.value.problem?.kind)

        wallet.declineAuthorize = false
        c.connect(Unit)
        assertEquals(FakeWallet.ADDRESS, c.state.value.address)
        assertNull(c.state.value.problem)
    }

    @Test
    fun `sign in signs the Sniff message with a nonce for the connected address`() = runBlocking {
        val c = controller()
        c.start()
        c.connect(Unit)
        c.signIn(Unit)

        assertTrue(c.state.value.signedIn)
        assertNull(c.state.value.problem)
        assertEquals(64, c.state.value.signature?.size)
        assertEquals(listOf(FakeWallet.ADDRESS), wallet.signedAddresses)
        val message = wallet.signedMessages.single()
        assertTrue(message.contains("Nonce: $NONCE"))
        assertTrue(message.contains("Wallet: ${FakeWallet.ADDRESS}"))
        assertTrue(message.contains("Issued at: 2026-12-09T10:15:30Z"))
    }

    @Test
    fun `a wallet that returns message plus signature still works`() = runBlocking {
        val sig = ByteArray(64) { 7 }
        wallet.signedPayload = { message -> message + sig }
        val c = controller()
        c.start()
        c.connect(Unit)
        c.signIn(Unit)
        assertTrue(c.state.value.signedIn)
        assertArrayEquals(sig, c.state.value.signature)
    }

    @Test
    fun `declining the signature keeps the wallet connected`() = runBlocking {
        val c = controller()
        c.start()
        c.connect(Unit)
        wallet.declineSigning = true
        c.signIn(Unit)

        assertEquals(FakeWallet.ADDRESS, c.state.value.address)
        assertFalse(c.state.value.signedIn)
        assertNull(c.state.value.signature)
        assertEquals("Nothing was signed", c.state.value.problem?.title)

        c.dismissProblem()
        assertNull(c.state.value.problem)
    }

    @Test
    fun `a too short signature is treated as a failure`() = runBlocking {
        wallet.signedPayload = { ByteArray(10) }
        val c = controller()
        c.start()
        c.connect(Unit)
        c.signIn(Unit)
        assertFalse(c.state.value.signedIn)
        assertEquals(WalletProblemKind.FAILED, c.state.value.problem?.kind)
    }

    @Test
    fun `sign in without a connection does not open the wallet`() = runBlocking {
        val c = controller()
        c.start()
        c.signIn(Unit)
        assertEquals(0, wallet.opened)
        assertNotNull(c.state.value.problem)
    }

    @Test
    fun `disconnect clears the address, the sign in and the saved token`() = runBlocking {
        val c = controller()
        c.start()
        c.connect(Unit)
        c.signIn(Unit)
        c.disconnect()

        assertNull(c.state.value.address)
        assertFalse(c.state.value.signedIn)
        assertNull(c.state.value.signature)
        assertNull(c.state.value.problem)
        assertNull(cache.get())
    }

    @Test
    fun `relaunch restores the connection and reuses the saved token`() = runBlocking {
        val first = controller()
        first.start()
        first.connect(Unit)
        assertEquals(FakeWallet.TOKEN, cache.get()?.authToken)
        val opensAfterConnect = wallet.opened

        // A new controller with the same saved cache is what a relaunch looks like.
        val second = controller()
        second.start()
        assertEquals(FakeWallet.ADDRESS, second.state.value.address)
        assertFalse(second.state.value.signedIn)
        assertEquals("restoring must not open the wallet", opensAfterConnect, wallet.opened)

        second.signIn(Unit)
        assertTrue(second.state.value.signedIn)
        assertTrue(
            "the saved token should be sent when the wallet is reopened",
            wallet.authorizeArgs.last().contains(FakeWallet.TOKEN),
        )
    }

    private companion object {
        const val NONCE = "00112233445566778899aabbccddeeff"
    }
}
