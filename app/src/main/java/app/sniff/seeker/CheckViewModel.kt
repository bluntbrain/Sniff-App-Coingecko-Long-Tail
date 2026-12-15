package app.sniff.seeker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sniff.seeker.check.AddressFinder
import app.sniff.seeker.check.Alternative
import app.sniff.seeker.check.AlternativesFinder
import app.sniff.seeker.check.ChainDetector
import app.sniff.seeker.check.CheckMessages
import app.sniff.seeker.check.CheckOutcome
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.Explainer
import app.sniff.seeker.check.HttpProxyClient
import app.sniff.seeker.check.NetworkHit
import app.sniff.seeker.check.SharedLook
import app.sniff.seeker.check.SharedNone
import app.sniff.seeker.check.SharedResolver
import app.sniff.seeker.check.SharedResult
import app.sniff.seeker.check.DiskReferenceStore
import app.sniff.seeker.check.ReferenceData
import app.sniff.seeker.check.ReferenceFiles
import app.sniff.seeker.check.TokenChecker
import app.sniff.seeker.check.TokenReport
import app.sniff.seeker.check.Example
import app.sniff.seeker.check.Verdict
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CheckUiState(
    val input: String = "",
    val loading: Boolean = false,
    val problem: CheckProblem? = null,
    /** Set when a check finished. The result screen shows while this is not null. */
    val report: TokenReport? = null,
    /** Tokens with stronger basics, loaded after a Careful or Danger verdict. */
    val alternatives: List<Alternative> = emptyList(),
    /** One plain sentence about the verdict. Null until it arrives, or if it never does. */
    val sentence: String? = null,
    /** Set when the address is a token on several networks and the person has to pick one. */
    val choices: List<NetworkHit>? = null,
    /** True while the proxy is asked which token a shared post is about. */
    val resolving: Boolean = false,
    /** True when the token on screen, or the choices, came from the words of a shared post. */
    val fromPost: Boolean = false,
    /** Repeating Paste with the same address is still a new interaction. */
    val pasteId: Int = 0,
)

class CheckViewModel : ViewModel() {
    private val client = HttpProxyClient()
    private val checker = TokenChecker(client, reference = ReferenceData(client, store = DiskReferenceStore { ReferenceFiles.dir }))
    private val alternatives = AlternativesFinder(client)
    private val explainer = Explainer(client)
    private val shared = SharedResolver(client)

    private val _state = MutableStateFlow(CheckUiState())
    val state: StateFlow<CheckUiState> = _state.asStateFlow()

    /**
     * The text in the address box. Compose state, not part of the flow above: a text
     * field fed through a flow can drop characters when they arrive quickly.
     */
    var input by mutableStateOf("")
        private set

    private var job: Job? = null

    fun onInputChange(text: String) {
        // The native Paste menu can replace a selected address with one of the same length.
        val inserted = text.length - text.commonPrefixWith(input).length - text.commonSuffixWith(input).length
        if (inserted > 1) onPaste(text) else setInput(text, pasted = false)
    }

    private fun setInput(text: String, pasted: Boolean) {
        // Addresses never contain spaces or line breaks, and pasted text often does.
        val cleaned = text.filterNot { it.isWhitespace() }.take(MAX_INPUT)
        input = cleaned
        _state.update {
            it.copy(input = cleaned, problem = null, pasteId = if (pasted) it.pasteId + 1 else it.pasteId)
        }
    }

    fun check() {
        if (_state.value.loading) return
        val input = this.input
        run { checker.check(input) }
    }

    /** Checks the address on one network: a row picked on Explore, or a choice between networks. */
    fun checkOn(network: String, address: String) {
        // A pick from the choices a shared post gave is still a token that came from the post.
        val fromPost = _state.value.let { it.fromPost && it.choices != null }
        checkOn(network, address, fromPost)
    }

    private fun checkOn(network: String, address: String, fromPost: Boolean) {
        job?.cancel()
        input = address
        _state.update { CheckUiState(input = address, fromPost = fromPost) }
        run { checker.checkOn(network, address) }
    }

    private fun run(check: suspend () -> CheckOutcome) {
        _state.update { it.copy(loading = true, problem = null, alternatives = emptyList(), sentence = null, choices = null) }
        job = viewModelScope.launch {
            val outcome = check()
            _state.update {
                when (outcome) {
                    is CheckOutcome.Found -> it.copy(loading = false, report = outcome.report)
                    is CheckOutcome.Failed -> it.copy(loading = false, problem = outcome.problem)
                    is CheckOutcome.Choose -> it.copy(loading = false, choices = outcome.hits)
                }
            }
            if (outcome is CheckOutcome.Found) loadExtras(outcome.report)
        }
    }

    /** Slower, optional parts. The report is already on screen while these load. */
    private suspend fun loadExtras(report: TokenReport) = coroutineScope {
        launch {
            val sentence = explainer.explain(report)
            _state.update { if (it.report === report) it.copy(sentence = sentence) else it }
        }
        if (report.verdict != Verdict.PASS) {
            launch {
                val found = alternatives.find(exclude = report.facts.address, network = report.facts.network)
                _state.update { if (it.report === report) it.copy(alternatives = found) else it }
            }
        }
    }

    /** Checks an address the user picked or shared, replacing whatever is on screen. */
    fun checkAddress(address: String) {
        job?.cancel()
        input = address
        _state.update { CheckUiState(input = address) }
        check()
    }

    /** Runs the check on the example token, so a first-time user sees a full result in one tap. */
    fun tryExample() = checkAddress(Example.ADDRESS)

    /**
     * Checks text that came from outside the app: shared from another app or read from a
     * QR code. It may be a bare address or a link with an address in it.
     *
     * A post with no address, only a cashtag or a name, is sent to the proxy to find which
     * token it is about. That only picks the token. The check and the verdict are the same
     * fixed rules as for a pasted address, and nothing is checked unless CoinGecko has it.
     */
    fun checkShared(text: String?) {
        // An address in the text is checked as before. The proxy's /api/resolve is not asked.
        val address = text?.let(AddressFinder::find)
        if (address != null) {
            checkAddress(address)
            return
        }
        job?.cancel()
        input = ""
        _state.update { CheckUiState() }
        job = viewModelScope.launch {
            val look = shared.look(text) { _state.update { CheckUiState(loading = true, resolving = true) } }
            when (look) {
                is SharedLook.Address -> checkAddress(look.address)
                is SharedLook.Asked -> when (val result = look.result) {
                    is SharedResult.Resolved -> checkOn(result.network, result.address, fromPost = true)
                    is SharedResult.Choose -> _state.update { CheckUiState(choices = result.hits, fromPost = true) }
                    is SharedResult.None -> _state.update {
                        val problem = if (result.reason == SharedNone.LINK_ONLY) CheckMessages.linkOnly() else CheckMessages.nothingShared()
                        CheckUiState(problem = problem)
                    }
                    SharedResult.Failed -> _state.update { CheckUiState(problem = CheckMessages.nothingShared()) }
                }
            }
        }
    }

    /** Puts pasted text in the box. A pasted link is cut down to the address inside it. */
    fun onPaste(text: String) {
        val address = AddressFinder.find(text)
        setInput(address ?: text, pasted = address != null)
    }

    /** Leaves the result screen and gets ready for the next address. */
    fun closeReport() {
        job?.cancel()
        input = ""
        _state.update { CheckUiState() }
    }

    private companion object {
        const val MAX_INPUT = ChainDetector.MAX_CHARS
    }
}
