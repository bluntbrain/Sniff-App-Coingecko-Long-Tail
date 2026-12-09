package app.sniff.seeker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sniff.seeker.check.CheckOutcome
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.HttpProxyClient
import app.sniff.seeker.check.TokenChecker
import app.sniff.seeker.check.TokenReport
import kotlinx.coroutines.Job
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
)

class CheckViewModel : ViewModel() {
    private val checker = TokenChecker(HttpProxyClient())

    private val _state = MutableStateFlow(CheckUiState())
    val state: StateFlow<CheckUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun onInputChange(text: String) {
        // Addresses never contain spaces or line breaks, and pasted text often does.
        val cleaned = text.filterNot { it.isWhitespace() }.take(MAX_INPUT)
        _state.update { it.copy(input = cleaned, problem = null) }
    }

    fun check() {
        if (_state.value.loading) return
        val input = _state.value.input
        _state.update { it.copy(loading = true, problem = null) }
        job = viewModelScope.launch {
            val outcome = checker.check(input)
            _state.update {
                when (outcome) {
                    is CheckOutcome.Found -> it.copy(loading = false, report = outcome.report)
                    is CheckOutcome.Failed -> it.copy(loading = false, problem = outcome.problem)
                }
            }
        }
    }

    /** Leaves the result screen and gets ready for the next address. */
    fun closeReport() {
        _state.update { it.copy(report = null, input = "", problem = null) }
    }

    private companion object {
        const val MAX_INPUT = 64
    }
}
