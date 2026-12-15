package app.sniff.seeker

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sniff.seeker.check.ReferenceFiles
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.HapticMap
import app.sniff.seeker.feel.Onboarding
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.ui.ConnectScreen
import app.sniff.seeker.ui.HomeScreen
import app.sniff.seeker.ui.ExploreScreen
import app.sniff.seeker.ui.OnboardingScreen
import app.sniff.seeker.ui.ResultScreen
import app.sniff.seeker.ui.ScanScreen
import app.sniff.seeker.ui.screenInsets
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme

class MainActivity : ComponentActivity() {
    private val checkViewModel: CheckViewModel by viewModels()
    private var showWallet by mutableStateOf(false)
    private var showScan by mutableStateOf(false)
    private var showExplore by mutableStateOf(false)
    private var showOnboarding by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Where the two daily reference lists are kept, so they are not fetched again on every start.
        ReferenceFiles.dir = cacheDir
        enableEdgeToEdge()
        // Only on a fresh start: after a rotation the same share must not run again.
        if (savedInstanceState == null) handleShare(intent)
        showOnboarding = Onboarding.shouldShow(
            alreadySeen = Onboarding.seen(this),
            openedByShare = intent?.action == Intent.ACTION_SEND,
        )

        setContent {
            SniffTheme {
                val walletViewModel: MainViewModel = viewModel()
                val wallet by walletViewModel.uiState.collectAsStateWithLifecycle()
                val check by checkViewModel.state.collectAsStateWithLifecycle()
                val exploreViewModel: ExploreViewModel = viewModel()
                val explore by exploreViewModel.state.collectAsStateWithLifecycle()
                val report = check.report
                val haptic = rememberHaptic()

                // Wallet: buzz only for something the user just asked for, not a restored session.
                var walletAsk by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(wallet.address, wallet.signedIn, wallet.problem) {
                    val asked = walletAsk ?: return@LaunchedEffect
                    when {
                        wallet.problem != null -> haptic(HapticEvent.REJECT)
                        asked == "connect" && wallet.address != null -> haptic(HapticEvent.CONFIRM)
                        asked == "sign" && wallet.signedIn -> haptic(HapticEvent.CONFIRM)
                        else -> return@LaunchedEffect
                    }
                    walletAsk = null
                }
                // A failed check.
                LaunchedEffect(check.problem) {
                    if (check.problem != null) haptic(HapticEvent.REJECT)
                }
                // The verdict, once per result. Saved so a screen rotation does not replay it.
                var buzzedFor by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(report) {
                    val key = report?.let { it.facts.address + it.verdict }
                    if (key != null && key != buzzedFor) haptic(HapticMap.forVerdict(report.verdict))
                    buzzedFor = key
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Biscuit.colors.bg,
                    // Each screen pads itself for the system bars and cutout (see screenInsets),
                    // so the scaffold must not add or swallow any of that.
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) { _ ->
                    val screen = Modifier.screenInsets()
                    when {
                        showOnboarding -> OnboardingScreen(
                            onDone = {
                                Onboarding.markSeen(this)
                                showOnboarding = false
                            },
                            // Full screen: the picture runs under the status and navigation bars.
                            modifier = Modifier,
                        )

                        showWallet -> {
                            BackHandler { showWallet = false }
                            val scanner = walletViewModel.scanner
                            val scan by scanner.state.collectAsStateWithLifecycle()
                            val owner = wallet.address
                            DisposableEffect(owner) {
                                onDispose { scanner.clear() }
                            }
                            LifecycleStartEffect(owner) {
                                if (owner != null) scanner.start(owner)
                                onStopOrDispose { scanner.pause() }
                            }
                            ConnectScreen(
                                state = wallet,
                                scan = scan.takeIf { it.owner == owner },
                                onRefresh = { if (owner != null) scanner.start(owner, refresh = true) },
                                onPrioritize = scanner::prioritize,
                                onOpenAttribution = ::openCoinGecko,
                                onOpenLink = ::openTokenPage,
                                onConnect = {
                                    walletAsk = "connect"
                                    walletViewModel.connect(this)
                                },
                                onSignIn = {
                                    walletAsk = "sign"
                                    walletViewModel.signIn(this)
                                },
                                onDisconnect = { walletViewModel.disconnect() },
                                onFindWallet = ::openWalletSearch,
                                onDismissProblem = { walletViewModel.dismissProblem() },
                                modifier = screen,
                                onBack = { showWallet = false },
                            )
                        }

                        showScan -> {
                            BackHandler { showScan = false }
                            ScanScreen(
                                onFound = { address ->
                                    haptic(HapticEvent.CONFIRM)
                                    showScan = false
                                    checkViewModel.checkAddress(address)
                                },
                                onBack = { showScan = false },
                                onOpenSettings = ::openAppSettings,
                                modifier = screen,
                            )
                        }

                        report != null -> {
                            BackHandler { checkViewModel.closeReport() }
                            ResultScreen(
                                report = report,
                                alternatives = check.alternatives,
                                sentence = check.sentence,
                                fromPost = check.fromPost,
                                // A suggestion is on the same chain as the token it sits under.
                                onPickAlternative = { address -> checkViewModel.checkOn(report.facts.network, address) },
                                onBack = { checkViewModel.closeReport() },
                                onOpenAttribution = ::openCoinGecko,
                                onOpenLink = ::openTokenPage,
                                modifier = screen,
                            )
                        }

                        showExplore -> {
                            // Back leaves the page, and drops any check started from it.
                            val leave = {
                                showExplore = false
                                checkViewModel.closeReport()
                            }
                            BackHandler(onBack = leave)
                            ExploreScreen(
                                state = explore,
                                checking = check.loading,
                                checkProblem = check.problem,
                                // The row already says which chain it is on, so nothing has to be looked up.
                                onPick = { token -> checkViewModel.checkOn(token.network, token.address) },
                                onSelectNetwork = exploreViewModel::select,
                                onRefresh = exploreViewModel::refresh,
                                onBack = leave,
                                onOpenAttribution = ::openCoinGecko,
                                modifier = screen,
                            )
                        }

                        else -> HomeScreen(
                            state = check.copy(input = checkViewModel.input),
                            walletAddress = wallet.address,
                            onInputChange = checkViewModel::onInputChange,
                            onPaste = { clipboardText()?.let(checkViewModel::onPaste) },
                            onScan = { showScan = true },
                            onPickNetwork = { hit -> checkViewModel.checkOn(hit.network, hit.address) },
                            onExplore = {
                                showExplore = true
                                exploreViewModel.open()
                            },
                            onTryExample = checkViewModel::tryExample,
                            onCheck = checkViewModel::check,
                            onOpenWallet = { showWallet = true },
                            onOpenAttribution = ::openCoinGecko,
                            modifier = screen,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Text shared to Sniff from another app: find the address in it and check it. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        showWallet = false
        showScan = false
        showExplore = false
        showOnboarding = false
        checkViewModel.checkShared(intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    private fun clipboardText(): String? {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
        } catch (e: ActivityNotFoundException) {
            // No settings screen to open. The scan screen still offers pasting instead.
        }
    }

    private fun openCoinGecko() = open("https://www.coingecko.com/en/api")

    /** Opens a token's page. Only CoinGecko's own two sites are ever opened. */
    private fun openTokenPage(url: String) {
        if (url.startsWith("https://www.coingecko.com/") || url.startsWith("https://www.geckoterminal.com/")) open(url)
    }

    /** Opens a store search for Solana wallet apps. Falls back to the web if there is no store app. */
    private fun openWalletSearch() {
        val query = Uri.encode("solana wallet")
        if (!open("market://search?q=$query&c=apps")) {
            open("https://play.google.com/store/search?q=$query&c=apps")
        }
    }

    private fun open(url: String): Boolean = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
