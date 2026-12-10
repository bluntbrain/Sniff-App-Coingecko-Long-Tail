package app.sniff.seeker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.ExploreFinder
import app.sniff.seeker.check.ExploreOutcome
import app.sniff.seeker.check.HttpProxyClient
import app.sniff.seeker.check.Networks
import app.sniff.seeker.check.TrendingToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExploreUiState(
    val loading: Boolean = false,
    /** Null until the first load finishes. An empty list means CoinGecko sent nothing usable. */
    val tokens: List<TrendingToken>? = null,
    val problem: CheckProblem? = null,
    /** The network whose trending tokens are shown. */
    val network: String = Networks.SOLANA,
    /** Networks offered in the filter, in display order. Solana alone until the list arrives. */
    val networks: List<String> = listOf(Networks.SOLANA),
)

class ExploreViewModel : ViewModel() {
    private val finder = ExploreFinder(HttpProxyClient())

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var askedNetworks = false

    /** Loads the list the first time the page opens. Later visits keep what is there. */
    fun open() {
        if (_state.value.tokens == null) refresh()
        if (!askedNetworks) {
            askedNetworks = true
            viewModelScope.launch {
                val networks = finder.networks()
                _state.update { it.copy(networks = networks) }
            }
        }
    }

    /** Switches the filter to another network and loads its trending tokens. */
    fun select(network: String) {
        if (network == _state.value.network) return
        job?.cancel()
        _state.update { it.copy(network = network, tokens = null, problem = null, loading = false) }
        refresh()
    }

    fun refresh() {
        if (_state.value.loading) return
        val network = _state.value.network
        _state.update { it.copy(loading = true, problem = null) }
        job = viewModelScope.launch {
            val outcome = finder.load(network)
            _state.update {
                when {
                    it.network != network -> it
                    outcome is ExploreOutcome.Found -> it.copy(loading = false, tokens = outcome.tokens, problem = null)
                    // Keep an older list on screen if a refresh fails.
                    outcome is ExploreOutcome.Failed -> it.copy(loading = false, problem = outcome.problem)
                    else -> it
                }
            }
        }
    }
}
