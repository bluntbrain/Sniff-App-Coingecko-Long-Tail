package app.sniff.seeker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import app.sniff.seeker.wallet.SniffIdentity
import app.sniff.seeker.wallet.WalletController
import app.sniff.seeker.wallet.WalletScanner
import app.sniff.seeker.wallet.WalletUiState
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    // The wallet's auth token is kept in app-private SharedPreferences so the
    // connection comes back on relaunch without asking the wallet again.
    private val controller = WalletController(
        SeekerConnect(
            SniffIdentity.config,
            MwaSeekerLink(application),
            SharedPreferencesAuthorizationCache(application),
        ),
    )

    val uiState: StateFlow<WalletUiState> = controller.state
    val scanner = WalletScanner.live(viewModelScope)

    init {
        viewModelScope.launch { controller.start() }
    }

    // Wallet round trips run in the activity's scope because they need the activity
    // to open the wallet and to receive its result.
    fun connect(host: ComponentActivity) = host.lifecycleScope.launch { controller.connect(host) }

    fun signIn(host: ComponentActivity) = host.lifecycleScope.launch { controller.signIn(host) }

    fun disconnect() = viewModelScope.launch { controller.disconnect() }

    fun dismissProblem() = controller.dismissProblem()
}
