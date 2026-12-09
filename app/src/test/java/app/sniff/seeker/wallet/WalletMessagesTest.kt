package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.SeekerConnectException.Code
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletMessagesTest {

    @Test
    fun `every wallet error code has friendly copy with no code names in it`() {
        for (code in Code.entries) {
            val problem = WalletMessages.problemFor(code)
            assertTrue(code.name, problem.title.isNotBlank())
            assertTrue(code.name, problem.body.isNotBlank())
            assertFalse(code.name, problem.title.contains('_') || problem.body.contains('_'))
            assertFalse(code.name, problem.body.contains(code.name))
        }
    }

    @Test
    fun `codes map to the right kind`() {
        assertEquals(WalletProblemKind.NO_WALLET, WalletMessages.problemFor(Code.NO_WALLET_FOUND).kind)
        assertEquals(WalletProblemKind.DECLINED, WalletMessages.problemFor(Code.AUTHORIZATION_DECLINED).kind)
        assertEquals(WalletProblemKind.DECLINED, WalletMessages.problemFor(Code.REQUEST_DECLINED).kind)
        assertEquals(WalletProblemKind.DECLINED, WalletMessages.problemFor(Code.CANCELLED).kind)
        assertEquals(WalletProblemKind.FAILED, WalletMessages.problemFor(Code.ASSOCIATION_FAILED).kind)
        assertEquals(WalletProblemKind.FAILED, WalletMessages.problemFor(Code.SESSION_CLOSED).kind)
        assertEquals(WalletProblemKind.FAILED, WalletMessages.problemFor(Code.WALLET_ERROR).kind)
    }

    @Test
    fun `short address keeps both ends`() {
        assertEquals("Ho5v…bjfU", WalletMessages.shortAddress("Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"))
        assertEquals("abcdefgh", WalletMessages.shortAddress("abcdefgh"))
        assertEquals("", WalletMessages.shortAddress(""))
        assertEquals("Ho5vmods…Ni2bjfU1", WalletMessages.shortAddress("Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU1", edge = 8))
    }
}
