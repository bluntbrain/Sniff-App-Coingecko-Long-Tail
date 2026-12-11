package app.sniff.seeker.check

import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** What kind of address someone gave us, worked out from its shape alone. No network call. */
sealed interface AddressKind {
    /** Base58 that decodes to 32 bytes: a Solana address. Checked on Solana directly. */
    data class Solana(val address: String) : AddressKind

    /** 0x and 40 hex digits. The same address can be a token on several EVM chains. */
    data class Evm(val address: String) : AddressKind

    /** A Bitcoin wallet address. Bitcoin has no token contracts or pools for Sniff to read. */
    data class Bitcoin(val address: String) : AddressKind

    /** Looks like an address from some other chain (Tron, TON, Sui and so on). CoinGecko is asked which. */
    data class Other(val address: String) : AddressKind

    data object Invalid : AddressKind
}

object ChainDetector {
    const val MAX_CHARS = 128

    private const val BASE58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private const val BECH32 = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private val EVM = Regex("^0x[0-9a-fA-F]{40}$")
    /** The same characters the proxy accepts in an address. */
    private val ANY = Regex("^[A-Za-z0-9][A-Za-z0-9_.:\\-]{5,${MAX_CHARS - 1}}$")
    private val FIFTY_EIGHT = BigInteger.valueOf(58)

    fun detect(input: String): AddressKind {
        val text = input.trim()
        return when {
            EVM.matches(text) -> AddressKind.Evm(text.lowercase())
            isBitcoinSegwit(text) || isBitcoinLegacy(text) -> AddressKind.Bitcoin(text)
            // A legacy Bitcoin address and a Solana address can both be 32 to 35 base58
            // characters. They are told apart by what they decode to: Bitcoin's is 25 bytes
            // ending in a checksum (handled above), Solana's is exactly 32 bytes.
            decodeBase58(text)?.size == 32 && text.length in 32..44 -> AddressKind.Solana(text)
            ANY.matches(text) -> AddressKind.Other(text)
            else -> AddressKind.Invalid
        }
    }

    /**
     * A first look, on the phone, before anything is asked of the proxy: could [input] be a
     * token address at all? It is deliberately loose. It must never turn away a real address
     * on a chain CoinGecko covers, so it only refuses text with no address shape whatsoever.
     *
     * The three shapes Sniff knows by heart always pass. For the rest, the rule was drawn
     * from real token addresses on the non-EVM networks (Tron, TON, Sui, Aptos, Near,
     * Stellar, Cardano, Hyperliquid, Injective and more). Every one of them has at least
     * one of these: a separator (. : _ -), only digits, a 0x start with hex after it, or 25
     * characters or more. Text with none of them, such as "hello123", is not an address.
     */
    fun looksLikeAddress(input: String): Boolean {
        val text = input.trim()
        if (EVM.matches(text) || isBitcoinSegwit(text) || isBitcoinLegacy(text)) return true
        if (decodeBase58(text)?.size == 32 && text.length in 32..44) return true
        if (!ANY.matches(text)) return false
        return text.any { it in SEPARATORS } ||
            text.all { it.isDigit() } ||
            HEX_START.matches(text.substringBefore(':')) ||
            text.length >= LONG_ENOUGH
    }

    private const val SEPARATORS = ".:_-"
    private const val LONG_ENOUGH = 25
    private val HEX_START = Regex("^0x[0-9a-fA-F]+$")

    /** Base58 to bytes, or null if a character is not base58. */
    fun decodeBase58(text: String): ByteArray? {
        if (text.isEmpty() || text.length > 64) return null
        var value = BigInteger.ZERO
        for (c in text) {
            val digit = BASE58.indexOf(c)
            if (digit < 0) return null
            value = value.multiply(FIFTY_EIGHT).add(BigInteger.valueOf(digit.toLong()))
        }
        val zeros = text.takeWhile { it == '1' }.length
        val body = value.toByteArray().dropWhile { it == 0.toByte() }
        return ByteArray(zeros) + body
    }

    /**
     * "1..." (pay to key) or "3..." (pay to script): 26 to 35 base58 characters that decode to
     * a version byte of 0 or 5, 20 bytes, and a 4 byte checksum that must match.
     */
    fun isBitcoinLegacy(text: String): Boolean {
        if (text.length !in 26..35 || (text[0] != '1' && text[0] != '3')) return false
        val bytes = decodeBase58(text) ?: return false
        if (bytes.size != 25 || (bytes[0] != 0.toByte() && bytes[0] != 5.toByte())) return false
        val sha = MessageDigest.getInstance("SHA-256")
        val check = sha.digest(sha.digest(bytes.copyOfRange(0, 21)))
        return (0 until 4).all { check[it] == bytes[21 + it] }
    }

    /** "bc1q..." (bech32) or "bc1p..." (bech32m, taproot), with a checksum that must match. */
    fun isBitcoinSegwit(text: String): Boolean {
        if (text.length !in 14..90) return false
        if (text != text.lowercase() && text != text.uppercase()) return false
        val lower = text.lowercase()
        if (!lower.startsWith("bc1")) return false
        val data = lower.substring(3).map { BECH32.indexOf(it) }
        if (data.size < 7 || data.any { it < 0 }) return false
        // The human-readable part "bc", expanded as the checksum wants it.
        val values = listOf(3, 3, 0, 2, 3) + data
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0 until 5) if ((top ushr i) and 1 == 1) chk = chk xor GENERATOR[i]
        }
        // Version 0 addresses end in the bech32 constant, later versions in the bech32m one.
        return if (data[0] == 0) chk == 1 else chk == 0x2bc830a3
    }

    private val GENERATOR = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
}

/** A network where an address turned out to be a token, with what its pools there add up to. */
data class NetworkHit(
    /** CoinGecko's network id, for example "eth" or "base". */
    val network: String,
    /** The address as CoinGecko writes it on that network. */
    val address: String,
    /** The token's short name there, from a pool name. May be missing. */
    val symbol: String?,
    /** Money in the pools the search showed for this network, in US dollars. */
    val liquidityUsd: Double,
)

sealed interface Resolution {
    /** One or more networks, the one with the most pool money first. */
    data class Found(val hits: List<NetworkHit>) : Resolution
    data object NotFound : Resolution
    data class Failed(val problem: CheckProblem) : Resolution
}

/**
 * Finds which networks an address is a token on, with one call.
 *
 * CoinGecko's "Search Pools & Tokens" endpoint (/onchain/search/pools) is documented as:
 * "To search for pools across all networks by pool address, token name, token symbol, or
 * token contract address", with `network` optional. So one search with no network returns
 * the address's pools on every network at once. The proxy spells "no network" as
 * `network=all`. Source: https://docs.coingecko.com/reference/search-pools
 *
 * The search also matches on names, so only pools whose base or quote token is exactly
 * this address are counted. Answers are kept per address, so a repeated check asks nothing.
 */
class NetworkResolver(
    private val client: ProxyClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val known = ConcurrentHashMap<String, List<NetworkHit>>()

    suspend fun resolve(address: String): Resolution = withContext(io) {
        val key = cacheKey(address)
        known[key]?.let { return@withContext found(it) }
        try {
            val response = client.get(PATH, mapOf("query" to address, "network" to "all"))
            when (response.status) {
                200 -> {
                    val hits = parse(response.body, address)
                        ?: return@withContext Resolution.Failed(CheckMessages.server())
                    known[key] = hits
                    found(hits)
                }
                429 -> Resolution.Failed(CheckMessages.rateLimited())
                400 -> Resolution.Failed(CheckMessages.badAddress())
                else -> Resolution.Failed(CheckMessages.server())
            }
        } catch (e: IOException) {
            Resolution.Failed(CheckMessages.offline())
        }
    }

    private fun found(hits: List<NetworkHit>): Resolution =
        if (hits.isEmpty()) Resolution.NotFound else Resolution.Found(hits)

    companion object {
        const val PATH = "/api/onchain/search/pools"

        /** Hex addresses are the same whatever their capitals. Others are case-sensitive. */
        private fun cacheKey(address: String) = if (address.startsWith("0x")) address.lowercase() else address

        /** Null if the body is not a search answer at all. An empty list means "no such token". */
        fun parse(body: String, address: String): List<NetworkHit>? {
            val data = try {
                JSONObject(body).optJSONArray("data") ?: return null
            } catch (e: JSONException) {
                return null
            }
            val hex = address.startsWith("0x")
            val suffix = "_$address"
            class Sum(val address: String, var symbol: String?, var liquidity: Double)
            val byNetwork = LinkedHashMap<String, Sum>()
            for (i in 0 until data.length()) {
                val pool = data.optJSONObject(i) ?: continue
                val attrs = pool.optJSONObject("attributes") ?: continue
                val relations = pool.optJSONObject("relationships") ?: continue
                for (side in listOf("base_token", "quote_token")) {
                    val id = relations.optJSONObject(side)?.optJSONObject("data")?.optString("id").orEmpty()
                    if (!id.endsWith(suffix, ignoreCase = hex) || id.length <= suffix.length) continue
                    val network = id.dropLast(suffix.length)
                    val sum = byNetwork.getOrPut(network) { Sum(id.takeLast(address.length), null, 0.0) }
                    sum.liquidity += attrs.opt("reserve_in_usd")?.toString()?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: 0.0
                    // A pool is named "BASE / QUOTE", sometimes with a fee after it.
                    val names = attrs.optString("name").split(" / ")
                    val name = if (side == "base_token") names.getOrNull(0) else names.getOrNull(1)?.substringBefore(' ')
                    if (sum.symbol == null) sum.symbol = name?.trim()?.takeIf { it.isNotEmpty() }
                    break
                }
            }
            return byNetwork.map { (network, sum) -> NetworkHit(network, sum.address, sum.symbol, sum.liquidity) }
                .sortedByDescending { it.liquidityUsd }
        }
    }
}

/** How a network is offered when an address is a token on several. */
object NetworkChoice {
    const val MAX = 8

    /** "Ethereum · USDT · about $251K in pools". */
    fun label(hit: NetworkHit): String = listOfNotNull(
        Networks.name(hit.network),
        hit.symbol,
        if (hit.liquidityUsd >= 1) "about ${VerdictRules.usd(hit.liquidityUsd)} in pools" else "almost nothing in pools",
    ).joinToString(" · ")

    /**
     * For tokens found from a shared post. Two different tokens can share a symbol and a
     * chain, so the start and end of the address are shown to tell them apart.
     */
    fun postLabel(hit: NetworkHit): String = listOfNotNull(
        hit.symbol,
        Networks.name(hit.network),
        if (hit.address.length > 12) hit.address.take(4) + "…" + hit.address.takeLast(4) else hit.address,
        if (hit.liquidityUsd >= 1) "about ${VerdictRules.usd(hit.liquidityUsd)} in pools" else "almost nothing in pools",
    ).joinToString(" · ")
}

/** Plain names for CoinGecko's network ids. */
object Networks {
    const val SOLANA = "solana"

    /** The ones people ask for most, so a name is there before the full list has loaded. */
    private val BUILT_IN = mapOf(
        "solana" to "Solana",
        "eth" to "Ethereum",
        "base" to "Base",
        "bsc" to "BNB Chain",
        "polygon_pos" to "Polygon",
        "arbitrum" to "Arbitrum",
        "optimism" to "Optimism",
        "avax" to "Avalanche",
        "ton" to "TON",
        "sui-network" to "Sui",
        "tron" to "Tron",
    )

    private val loaded = ConcurrentHashMap<String, String>()

    /** The network's name, or its id tidied up if we have never been told a name. */
    /** Short labels for tight spots, such as an Explore row. The full name is still read aloud. */
    private val SHORT = mapOf(
        "solana" to "Sol", "eth" to "Eth", "base" to "Base", "bsc" to "BNB", "polygon_pos" to "Polygon",
        "arbitrum" to "Arb", "optimism" to "OP", "avax" to "Avax", "tron" to "Tron", "ton" to "TON",
        "sui-network" to "Sui",
    )

    /** A short form of the chain's name where there is one, otherwise the full name. */
    fun shortName(id: String): String = SHORT[id] ?: name(id)

    fun name(id: String): String =
        BUILT_IN[id] ?: loaded[id] ?: id.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase() }

    /** Remembers names from the proxy's /api/networks answer. Returns the ids in CoinGecko's order. */
    fun learn(body: String): List<String> {
        val data = try {
            JSONObject(body).optJSONArray("data") ?: return emptyList()
        } catch (e: JSONException) {
            return emptyList()
        }
        val ids = ArrayList<String>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").takeIf { ID.matches(it) } ?: continue
            item.optString("name").trim().takeIf { it.isNotEmpty() }?.let { loaded[id] = it.take(40) }
            ids += id
        }
        return ids
    }

    private val ID = Regex("^[a-z0-9][a-z0-9_-]{0,49}$")
}
