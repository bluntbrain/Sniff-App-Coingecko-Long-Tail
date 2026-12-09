package app.sniff.seeker.check

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

enum class CheckProblemKind { NOTHING_SHARED, BAD_ADDRESS, NOT_FOUND, RATE_LIMITED, OFFLINE, SERVER }

data class CheckProblem(val kind: CheckProblemKind, val title: String, val body: String)

sealed interface CheckOutcome {
    data class Found(val report: TokenReport) : CheckOutcome
    data class Failed(val problem: CheckProblem) : CheckOutcome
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
) {
    suspend fun check(input: String): CheckOutcome {
        val address = input.trim()
        if (!SolanaAddress.isValid(address)) return CheckOutcome.Failed(CheckMessages.badAddress())

        val base = "/api/onchain/networks/solana/tokens/$address"
        val fetched = coroutineScope {
            listOf("$base/info", base, "$base/pools", "$base/top_holders")
                .map { path -> async { fetch(path) } }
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
                    main.any { it.status == 404 } -> CheckMessages.notFound()
                    main.all { it.networkFailed } -> CheckMessages.offline()
                    else -> CheckMessages.server()
                },
            )
        }

        val poolsPart = pools.okBody()?.let { TokenParser.parsePools(it, address) }
        // Holder data is optional: CoinGecko does not have it for every token.
        val holdersPart = holders.okBody()?.let(TokenParser::parseHolders)
        val facts = TokenParser.facts(address, infoPart, tokenPart, poolsPart, holdersPart)
        return CheckOutcome.Found(VerdictRules.judge(facts, now()))
    }

    private class Fetched(val status: Int?, val body: String?) {
        val networkFailed: Boolean get() = status == null
        fun okBody(): String? = body.takeIf { status == 200 }
    }

    private suspend fun fetch(path: String): Fetched = withContext(io) {
        try {
            val response = client.get(path, emptyMap())
            Fetched(response.status, response.body)
        } catch (e: IOException) {
            Fetched(null, null)
        }
    }
}

object CheckMessages {
    fun badAddress() = CheckProblem(
        CheckProblemKind.BAD_ADDRESS,
        "That doesn't look like a token address",
        "A Solana token address is 32 to 44 letters and numbers. Copy it again and paste the whole thing.",
    )

    fun nothingShared() = CheckProblem(
        CheckProblemKind.NOTHING_SHARED,
        "Sniff couldn't find a token address in that",
        "Share or scan something that contains a Solana token address, or paste the address here.",
    )

    fun notFound() = CheckProblem(
        CheckProblemKind.NOT_FOUND,
        "Sniff couldn't find that token",
        "CoinGecko has no data for this address on Solana. Check the address, or it may be too new to show up yet.",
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
