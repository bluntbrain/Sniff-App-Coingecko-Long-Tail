package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.SeekerConnectException

/** What went wrong, in terms the screen cares about. */
enum class WalletProblemKind {
    /** No wallet app on the phone. */
    NO_WALLET,

    /** The user said no or backed out. Not really an error. */
    DECLINED,

    /** Something broke on the way to or inside the wallet. */
    FAILED,
}

data class WalletProblem(
    val kind: WalletProblemKind,
    val title: String,
    val body: String,
)

object WalletMessages {

    fun problemFor(code: SeekerConnectException.Code): WalletProblem = when (code) {
        SeekerConnectException.Code.NO_WALLET_FOUND -> noWallet()

        SeekerConnectException.Code.AUTHORIZATION_DECLINED -> WalletProblem(
            WalletProblemKind.DECLINED,
            "No worries",
            "You said no to connecting. Nothing was shared. Tap Connect wallet whenever you're ready.",
        )

        SeekerConnectException.Code.REQUEST_DECLINED -> WalletProblem(
            WalletProblemKind.DECLINED,
            "Nothing was signed",
            "You said no in your wallet, so nothing happened. You can try again any time.",
        )

        SeekerConnectException.Code.CANCELLED -> WalletProblem(
            WalletProblemKind.DECLINED,
            "That got cancelled",
            "The wallet closed before it finished. Nothing was shared or signed.",
        )

        SeekerConnectException.Code.ASSOCIATION_FAILED -> WalletProblem(
            WalletProblemKind.FAILED,
            "Couldn't reach your wallet",
            "Your wallet app didn't answer. Open it once, unlock it, then try again.",
        )

        SeekerConnectException.Code.SESSION_CLOSED -> WalletProblem(
            WalletProblemKind.FAILED,
            "The wallet closed too early",
            "The connection dropped before it finished. Please try again.",
        )

        SeekerConnectException.Code.WALLET_ERROR -> unexpected()
    }

    fun noWallet() = WalletProblem(
        WalletProblemKind.NO_WALLET,
        "No wallet app found",
        "Sniff needs a Solana wallet app to connect. On a Seeker, set up Seed Vault Wallet. " +
            "On other phones, install one like Phantom or Solflare, then come back.",
    )

    fun unexpected() = WalletProblem(
        WalletProblemKind.FAILED,
        "Something went wrong",
        "Your wallet hit a snag. Nothing was shared or signed. Please try again.",
    )

    /** "Ho5v…bjfU". Short strings are shown whole. */
    fun shortAddress(address: String, edge: Int = 4): String =
        if (address.length <= edge * 2 + 1) address else "${address.take(edge)}…${address.takeLast(edge)}"
}
