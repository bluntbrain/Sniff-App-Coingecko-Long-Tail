package app.sniff.seeker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.ExploreFinder
import app.sniff.seeker.check.ExploreOutcome
import app.sniff.seeker.check.HttpProxyClient
import app.sniff.seeker.check.TrendingToken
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
)

class ExploreViewModel : ViewModel() {
    private val finder = ExploreFinder(HttpProxyClient())

    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    /** Loads the list the first time the page opens. Later visits keep what is there. */
    fun open() {
        if (_state.value.tokens == null) refresh()
    }

    fun refresh() {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, problem = null) }
        viewModelScope.launch {
            val outcome = finder.load()
            _state.update {
                when (outcome) {
                    is ExploreOutcome.Found -> ExploreUiState(tokens = outcome.tokens)
                    // Keep an older list on screen if a refresh fails.
                    is ExploreOutcome.Failed -> it.copy(loading = false, problem = outcome.problem)
                }
            }
        }
    }
}
