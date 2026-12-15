package app.sniff.seeker.wallet

import app.sniff.seeker.check.CheckMessages
import app.sniff.seeker.check.CheckOutcome
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.DiskReferenceStore
import app.sniff.seeker.check.HttpProxyClient
import app.sniff.seeker.check.Networks
import app.sniff.seeker.check.ProxyClient
import app.sniff.seeker.check.ProxyResponse
import app.sniff.seeker.check.ReferenceData
import app.sniff.seeker.check.ReferenceFiles
import app.sniff.seeker.check.TokenChecker
import app.sniff.seeker.check.TokenReport
import app.sniff.seeker.check.Verdict
import java.math.BigDecimal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WalletToken(
    val holding: Holding,
    val report: TokenReport? = null,
    val problem: CheckProblem? = null,
) {
    val mint get() = holding.mint
    val pending get() = report == null && problem == null
    // A real red flag still matters when other checks have no data.
    val verdict get() = report?.takeIf { it.enoughData || it.verdict == Verdict.DANGER }?.verdict
}

data class WalletScan(
    val owner: String? = null,
    val loading: Boolean = true,
    val sol: BigDecimal? = null,
    val missingPrograms: Int = 0,
    val tokens: List<WalletToken> = emptyList(),
    val active: String? = null,
    val waitSeconds: Int = 0,
) {
    val finished get() = tokens.count { !it.pending }
}

/** One queue per open wallet. All state updates run on the UI thread. */
class WalletScanner(
    private val scope: CoroutineScope,
    private val read: suspend (String) -> WalletHoldings,
    private val check: suspend (String) -> CheckOutcome,
    private val waitMs: () -> Long = { 0L },
) {
    private val current = MutableStateFlow(WalletScan())
    val state = current.asStateFlow()
    private var job: Job? = null
    private var priority: String? = null

    fun start(owner: String, refresh: Boolean = false) {
        if (current.value.owner != owner || refresh) clear()
        if (job?.isActive == true) return
        current.value = current.value.copy(owner = owner)
        job = scope.launch {
            if (current.value.loading) {
                val holdings = read(owner)
                currentCoroutineContext().ensureActive()
                current.value = WalletScan(
                    owner, loading = false, sol = holdings.sol, missingPrograms = holdings.missingPrograms,
                    tokens = holdings.tokens.map { WalletToken(it) },
                )
            }
            val retried = mutableSetOf<String>()
            while (current.value.tokens.any { it.pending }) {
                val wait = waitMs()
                if (wait > 0) {
                    current.value = current.value.copy(waitSeconds = ((wait + 999) / 1000).toInt())
                    delay(minOf(wait, 1000))
                    continue
                }
                val rows = current.value.tokens
                val row = rows.find { it.pending && it.mint == priority } ?: rows.first { it.pending }
                if (priority == row.mint) priority = null
                current.value = current.value.copy(active = row.mint, waitSeconds = 0)
                val result = check(row.mint)
                currentCoroutineContext().ensureActive()
                val limited = when (result) {
                    is CheckOutcome.Found -> result.report.facts.rateLimited
                    is CheckOutcome.Failed -> result.problem.kind == CheckProblemKind.RATE_LIMITED
                    is CheckOutcome.Choose -> false
                }
                if (limited && retried.add(row.mint)) {
                    // ScanClient enforces the cooldown. Avoid publishing a partially checked Pass.
                    current.value = current.value.copy(active = null)
                    continue
                }
                val checked = when (result) {
                    is CheckOutcome.Found -> if (limited && result.report.verdict == Verdict.PASS) {
                        row.copy(problem = CheckMessages.rateLimited())
                    } else row.copy(report = result.report)
                    is CheckOutcome.Failed -> row.copy(problem = result.problem)
                    is CheckOutcome.Choose -> row.copy(problem = CheckMessages.server())
                }
                // Preserve any retry queued while the previous token was in flight.
                val updated = current.value.tokens.map { if (it.mint == row.mint) checked else it }
                current.value = current.value.copy(active = null, tokens = updated)
            }
        }
    }

    /** Queue a tapped mint next, or retry an unavailable result without restarting the wallet. */
    fun prioritize(mint: String) {
        val scan = current.value
        val owner = scan.owner ?: return
        val row = scan.tokens.find { it.mint == mint } ?: return
        if (row.report != null || mint == scan.active) return
        priority = mint
        if (!row.pending) {
            current.value = scan.copy(tokens = scan.tokens.map { if (it == row) WalletToken(row.holding) else it })
        }
        start(owner)
    }

    fun pause() {
        job?.cancel()
        job = null
        current.value = current.value.copy(active = null, waitSeconds = 0)
    }

    fun clear() {
        pause()
        priority = null
        current.value = WalletScan()
    }

    companion object {
        fun live(scope: CoroutineScope): WalletScanner {
            val client = ScanClient()
            val checker = TokenChecker(
                client,
                reference = ReferenceData(client, store = DiskReferenceStore { ReferenceFiles.dir }),
            )
            return WalletScanner(scope, WalletReader()::read, { checker.checkOn(Networks.SOLANA, it) }, client::waitMs)
        }
    }
}

/** The proxy allows 30 calls a minute. Leave space for a full check and the occasional manual request. */
internal class ScanClient(
    private val delegate: ProxyClient = HttpProxyClient(),
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) : ProxyClient {
    private val calls = ArrayDeque<Long>()
    private var resumeAfter = 0L

    override fun get(path: String, query: Map<String, String>): ProxyResponse {
        synchronized(this) { calls.addLast(now()) }
        val result = delegate.get(path, query)
        if (result.status == 429) synchronized(this) { resumeAfter = now() + 61_000 }
        return result
    }

    @Synchronized
    fun waitMs(): Long {
        val time = now()
        while (calls.isNotEmpty() && calls.first() + 61_000 <= time) calls.removeFirst()
        val next = if (calls.size > 20) calls.first() + 61_000 else 0L
        return (maxOf(next, resumeAfter) - time).coerceAtLeast(0)
    }
}
