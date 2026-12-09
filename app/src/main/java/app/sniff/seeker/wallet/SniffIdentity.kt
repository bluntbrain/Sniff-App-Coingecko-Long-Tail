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

    // Sniff only asks for a connection and a message signature, so the cluster does not
    // matter yet. Switch to "solana:mainnet" when Buy via wallet lands.
    const val CHAIN = "solana:devnet"

    val dappIdentity = DappIdentity(NAME, URI, ICON)

    val config = SeekerConnectConfig(identity = dappIdentity, chain = CHAIN)
}
