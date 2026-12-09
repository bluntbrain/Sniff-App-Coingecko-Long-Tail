package app.sniff.seeker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sniff.seeker.ui.ConnectScreen
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            SniffTheme {
                val viewModel: MainViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Biscuit.colors.bg,
                ) { innerPadding ->
                    ConnectScreen(
                        state = state,
                        onConnect = { viewModel.connect(this) },
                        onSignIn = { viewModel.signIn(this) },
                        onDisconnect = { viewModel.disconnect() },
                        onFindWallet = ::openWalletSearch,
                        onDismissProblem = { viewModel.dismissProblem() },
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }

    /** Opens a store search for Solana wallet apps. Falls back to the web if there is no store app. */
    private fun openWalletSearch() {
        val query = Uri.encode("solana wallet")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$query&c=apps")))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$query&c=apps")),
                )
            } catch (e: ActivityNotFoundException) {
                // No store and no browser. The card on screen already says what to install.
            }
        }
    }
}
