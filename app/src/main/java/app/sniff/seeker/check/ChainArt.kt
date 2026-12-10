package app.sniff.seeker.check

/**
 * Which pictures the app can show for chains and tokens.
 *
 * Chain icons are bundled in the app for a fixed set of chains, because CoinGecko's network
 * list has no logos. Every other chain gets a plain chip with its initials: never another
 * chain's logo. Token pictures come from CoinGecko's own image links.
 */
object ChainArt {
    /** CoinGecko network ids that have an icon bundled in the app. */
    val BUNDLED: Set<String> = setOf(
        "solana", "eth", "base", "bsc", "polygon_pos", "arbitrum", "optimism", "avax", "tron", "ton", "sui-network",
    )

    fun hasIcon(network: String): Boolean = network in BUNDLED

    /** Up to two letters for a name: "Sei Network" gives "SN", "Linea" gives "LI", "zkSync" gives "ZK". */
    fun initials(name: String): String {
        val words = name.split(' ', '-', '_').map { word -> word.filter(Char::isLetterOrDigit) }.filter { it.isNotEmpty() }
        val letters = when {
            words.isEmpty() -> "?"
            words.size == 1 -> words[0].take(2)
            else -> "${words[0][0]}${words[1][0]}"
        }
        return letters.uppercase()
    }

    /** A picture link is used only if it is a plain https link. CoinGecko sends "missing.png" when it has none. */
    fun imageUrl(raw: String?): String? {
        val url = raw?.trim().orEmpty()
        if (url.length !in 12..300 || !url.startsWith("https://")) return null
        if (url.any { it.isWhitespace() || it.code < 0x21 || it.code > 0x7e }) return null
        return url
    }
}
