package app.sniff.seeker.check

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

enum class CheckProblemKind { NOTHING_SHARED, BAD_ADDRESS, NOT_FOUND, NOT_A_TOKEN, RATE_LIMITED, OFFLINE, SERVER }

data class CheckProblem(val kind: CheckProblemKind, val title: String, val body: String)

sealed interface CheckOutcome {
    data class Found(val report: TokenReport) : CheckOutcome
    data class Failed(val problem: CheckProblem) : CheckOutcome

    /** The address is a token on more than one network. The person picks, Sniff does not guess. */
    data class Choose(val hits: List<NetworkHit>) : CheckOutcome
}

object SolanaAddress {
    private val PATTERN = Regex("^[1-9A-HJ-NP-Za-km-z]{32,44}$")

    fun isValid(text: String): Boolean = PATTERN.matches(text)
}

/** Fetches a token's data through the proxy and runs the verdict rules on it. */
class TokenChecker(
    private val client: ProxyClient,
    private val now: () -> Instant = Instant::now,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val resolver: NetworkResolver = NetworkResolver(client, io),
    /** The daily reference lists. Shared by every check this checker runs. */
    private val reference: ReferenceData = ReferenceData(client, now),
) {
    /**
     * Checks whatever was pasted. A Solana address goes straight to Solana, as it always
     * has. Anything else is first looked up to find which network it is a token on.
     */
    suspend fun check(input: String): CheckOutcome {
        val text = input.trim()
        // Text with no address shape at all is answered here. Nothing is sent for it.
        if (!ChainDetector.looksLikeAddress(text)) return CheckOutcome.Failed(CheckMessages.badAddress())
        return when (val kind = ChainDetector.detect(text)) {
            is AddressKind.Solana -> checkOn(Networks.SOLANA, kind.address)
            is AddressKind.Bitcoin -> CheckOutcome.Failed(CheckMessages.bitcoinAddress())
            is AddressKind.Evm -> lookUp(kind.address)
            is AddressKind.Other -> lookUp(kind.address)
            AddressKind.Invalid -> CheckOutcome.Failed(CheckMessages.badAddress())
        }
    }

    private suspend fun lookUp(address: String): CheckOutcome =
        when (val found = resolver.resolve(address)) {
            is Resolution.Failed -> CheckOutcome.Failed(found.problem)
            Resolution.NotFound -> CheckOutcome.Failed(CheckMessages.notFoundAnywhere())
            is Resolution.Found ->
                if (found.hits.size == 1) checkOn(found.hits[0].network, found.hits[0].address)
                else CheckOutcome.Choose(found.hits)
        }

    /** Checks [address] as a token on one known network. */
    suspend fun checkOn(network: String, address: String): CheckOutcome {
        val valid = if (network == Networks.SOLANA) SolanaAddress.isValid(address) else ChainDetector.detect(address) != AddressKind.Invalid
        if (!valid || !NETWORK_ID.matches(network)) return CheckOutcome.Failed(CheckMessages.badAddress())

        val base = "/api/onchain/networks/$network/tokens/$address"
        // The holder list is only asked for where CoinGecko has one for the network.
        val askHolders = Coverage.of(network).holders
        val fetched = coroutineScope {
            listOf("$base/info", base, "$base/pools", "$base/top_holders")
                .map { path -> async { if (path.endsWith("/top_holders") && !askHolders) Fetched(NOT_ASKED, null) else fetch(path) } }
                .map { it.await() }
        }
        val (info, token, pools, holders) = fetched

        val all = fetched
        val main = listOf(info, token)
        val infoPart = info.okBody()?.let(TokenParser::parseToken)
        val tokenPart = token.okBody()?.let(TokenParser::parseToken)

        if (infoPart == null && tokenPart == null) {
            return CheckOutcome.Failed(
                when {
                    all.any { it.status == 429 } -> CheckMessages.rateLimited()
                    main.any { it.status == 400 } -> CheckMessages.badAddress()
                    main.any { it.status == 404 } -> CheckMessages.notFound(Networks.name(network))
                    main.all { it.networkFailed } -> CheckMessages.offline()
                    else -> CheckMessages.server()
                },
            )
        }

        val poolsPart = pools.okBody()?.let { TokenParser.parsePools(it, address, network) }
        // Holder data is optional: CoinGecko does not have it for every token.
        val holdersPart = holders.okBody()?.let(TokenParser::parseHolders)

        // Second round, all optional: the main pool's own page says how much liquidity is locked.
        // For a token CoinGecko lists, its coin page gives the market cap rank and CoinGecko's categories.
        // For one it does not list, a coin search says if a listed coin has its ticker.
        val symbol = infoPart?.symbol ?: tokenPart?.symbol
        val coinId = (infoPart?.coinId ?: tokenPart?.coinId)
        val listed = coinId != null
        val mainPool = poolsPart?.mainPoolAddress?.takeIf { ANY_ADDRESS.matches(it) }
        // A listed coin also gets its tickers and its 30 day chart, and is looked up in the two daily
        // reference lists. Those lists come from memory or disk, not from a call per check.
        val coinPath = coinId?.takeIf { COIN_ID.matches(it) }?.let { "$COIN_PATH/$it" }
        val round = coroutineScope {
            val coin = async { if (coinPath == null) Fetched(NOT_ASKED, null) else fetch(coinPath) }
            val tickers = async {
                if (coinPath == null) Fetched(NOT_ASKED, null)
                else fetch("$coinPath/tickers", mapOf("order" to "volume_desc", "include_exchange_logo" to "false"))
            }
            val chart = async { if (coinPath == null) Fetched(NOT_ASKED, null) else fetch("$coinPath/market_chart", mapOf("days" to "30")) }
            val inactive = async { if (coinPath == null) null else withContext(io) { reference.inactiveCoinIds() } }
            val ranks = async { if (coinPath == null) null else withContext(io) { reference.exchangeRanks() } }
            val pool = async { if (mainPool == null) Fetched(NOT_ASKED, null) else fetch("/api/onchain/networks/$network/pools/$mainPool") }
            val coins = async {
                if (listed || symbol == null) Fetched(NOT_ASKED, null) else fetch(SEARCH_PATH, mapOf("query" to symbol))
            }
            Round(pool.await(), coins.await(), coin.await(), tickers.await(), chart.await(), inactive.await(), ranks.await())
        }
        val poolPage = round.pool
        val search = round.search
        val coinPage = round.coin
        val poolPart = poolPage.okBody()?.let(TokenParser::parsePoolDetail)
        val tickerSearch = if (symbol == null) null else search.okBody()?.let { TokenParser.parseTickerSearch(it, symbol) }

        val coinPart = coinPage.okBody()?.let(TokenParser::parseCoinPage)

        val facts = TokenParser.facts(address, infoPart, tokenPart, poolsPart, holdersPart, poolPart, coinPart).copy(
            network = network,
            tickerSearch = tickerSearch,
            rateLimited = (all + poolPage + search + coinPage + round.tickers + round.chart).any { it.status == 429 },
            coinDelisted = coinPath?.let { round.inactive?.contains(coinId) },
            supplyTrend = round.chart.okBody()?.let(TokenParser::parseSupplyTrend),
            supplyChartUnreadable = coinPath != null && round.chart.okBody() == null,
            markets = round.tickers.okBody()?.let { TokenParser.parseTickers(it, round.ranks, VerdictRules.LOW_RANK_ABOVE) },
        )
        return CheckOutcome.Found(VerdictRules.judge(facts, now()))
    }

    private class Round(
        val pool: Fetched,
        val search: Fetched,
        val coin: Fetched,
        val tickers: Fetched,
        val chart: Fetched,
        val inactive: Set<String>?,
        val ranks: Map<String, Int?>?,
    )

    private class Fetched(val status: Int?, val body: String?) {
        val networkFailed: Boolean get() = status == null
        fun okBody(): String? = body.takeIf { status == 200 }
    }

    private suspend fun fetch(path: String, query: Map<String, String> = emptyMap()): Fetched = withContext(io) {
        try {
            val response = client.get(path, query)
            Fetched(response.status, response.body)
        } catch (e: IOException) {
            Fetched(null, null)
        }
    }

    private companion object {
        /** Stands for "this call was skipped". Never a real status. */
        const val NOT_ASKED = -1
        val NETWORK_ID = Regex("^[a-z0-9][a-z0-9_-]{0,49}$")
        /** The shape the proxy accepts for a pool address. Anything else is not sent. */
        val ANY_ADDRESS = Regex("^[A-Za-z0-9][A-Za-z0-9_.:\\-]{1,199}$")
        const val SEARCH_PATH = "/api/search"
        const val COIN_PATH = "/api/coins"
        /** The shape the proxy accepts for a CoinGecko coin id. Anything else is not sent. */
        val COIN_ID = Regex("^[a-z0-9][a-z0-9_-]{0,99}$")
    }
}

object CheckMessages {
    fun badAddress() = CheckProblem(
        CheckProblemKind.BAD_ADDRESS,
        "That doesn't look like a token address",
        "A Solana token address is 32 to 44 letters and digits. An Ethereum-style one is 0x followed by 40 letters and digits. " +
            "Addresses from the other chains CoinGecko covers work too. Copy the address again and paste the whole thing.",
    )

    fun nothingShared() = CheckProblem(
        CheckProblemKind.NOTHING_SHARED,
        "Sniff couldn't find a token address in that",
        "Share or scan something that contains a token address, or paste the address here.",
    )

    /** A shared post that was a link and nothing else. Sniff does not open links. */
    fun linkOnly() = CheckProblem(
        CheckProblemKind.NOTHING_SHARED,
        "That share was only a link",
        "Sniff can't open the post behind a link. Copy the token's address from the post and paste it here.",
    )

    fun notFound(chain: String = "Solana") = CheckProblem(
        CheckProblemKind.NOT_FOUND,
        "Sniff couldn't find that token",
        "CoinGecko has no data for this address on $chain. Check the address, or it may be too new to show up yet.",
    )

    /** The lookup across every network came back with nothing, so no check was run. */
    fun notFoundAnywhere() = CheckProblem(
        CheckProblemKind.NOT_FOUND,
        "Not enough data to check this",
        "CoinGecko shows no trading pool for this address on any chain it covers, so Sniff has nothing to judge. " +
            "It may be a wallet and not a token, or too new to show up yet.",
    )

    fun bitcoinAddress() = CheckProblem(
        CheckProblemKind.NOT_A_TOKEN,
        "That's a Bitcoin wallet address",
        "Sniff can't check it. CoinGecko's on-chain data has no Bitcoin network, and Bitcoin has no token contracts or trading pools to read. " +
            "A Bitcoin-backed token such as WBTC on Ethereum is checked like any other token: paste its contract address.",
    )

    fun rateLimited() = CheckProblem(
        CheckProblemKind.RATE_LIMITED,
        "Too many checks at once",
        "Sniff needs a short breather. Wait a minute, then try again.",
    )

    fun offline() = CheckProblem(
        CheckProblemKind.OFFLINE,
        "Can't reach the internet",
        "Sniff couldn't connect. Check your Wi-Fi or mobile data and try again.",
    )

    fun server() = CheckProblem(
        CheckProblemKind.SERVER,
        "Something went wrong on our side",
        "Sniff couldn't get the data just now. Please try again in a moment.",
    )
}
