package app.sniff.seeker.wallet

import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnectConfig

/** Who Sniff says it is when it talks to a wallet. Wallets show this on the approval screen. */
object SniffIdentity {
    const val NAME = "Sniff"
    const val URI = "https://sniff.bluntbrain.com"

    /** Relative to [URI], so wallets load https://sniff.bluntbrain.com/images/app-icon.png. */
    const val ICON = "images/app-icon.png"

    const val DOMAIN = "sniff.bluntbrain.com"

    // Solana mainnet (mainnet-beta). Sniff uses the wallet only to connect and to sign a
    // text message. It never builds, requests or sends a transaction, and never moves funds.
    const val CHAIN = "solana:mainnet"

    val dappIdentity = DappIdentity(NAME, URI, ICON)

    val config = SeekerConnectConfig(identity = dappIdentity, chain = CHAIN)
}
