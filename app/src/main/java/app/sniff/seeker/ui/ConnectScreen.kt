package app.sniff.seeker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.sniff.seeker.R
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme
import app.sniff.seeker.wallet.WalletBusy
import app.sniff.seeker.wallet.WalletMessages
import app.sniff.seeker.wallet.WalletProblem
import app.sniff.seeker.wallet.WalletProblemKind
import app.sniff.seeker.wallet.WalletUiState
import app.sniff.seeker.wallet.WalletScan

@Composable
fun ConnectScreen(
    state: WalletUiState,
    onConnect: () -> Unit,
    onSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onFindWallet: () -> Unit,
    onDismissProblem: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    scan: WalletScan? = null,
    onRefresh: () -> Unit = {},
    onPrioritize: (String) -> Unit = {},
    onOpenAttribution: () -> Unit = {},
    onOpenLink: (String) -> Unit = {},
) {
    val colors = Biscuit.colors
    // If we already know there is no wallet app, say so before the user taps Connect.
    val problem = state.problem
        ?: WalletMessages.noWallet().takeIf { !state.walletInstalled && !state.isConnected && !state.isBusy }
    // Each successful sign produces a fresh byte array. Opening an already signed wallet is quiet.
    var seenSignature by remember { mutableStateOf(state.signature) }
    LaunchedEffect(state.busy, problem) {
        // A retry can interrupt the celebration and then return the old signature on cancellation.
        if (state.isBusy || problem != null) seenSignature = state.signature
    }

    if (state.address != null) {
        WalletScreen(
            wallet = state,
            scan = scan ?: WalletScan(),
            onBack = onBack ?: {},
            onSignIn = onSignIn,
            onDisconnect = onDisconnect,
            onRefresh = onRefresh,
            onPrioritize = onPrioritize,
            onOpenAttribution = onOpenAttribution,
            onOpenLink = onOpenLink,
            modifier = modifier,
            mascot = {
                MascotLoop(
                    state = MascotAssets.forWallet(
                        busy = state.isBusy,
                        hasProblem = problem != null,
                        connected = true,
                        justSigned = state.signedIn && state.signature != null && state.signature !== seenSignature,
                    ),
                    fallback = puppyFor(state, problem),
                    height = 118.dp,
                    onFinished = { seenSignature = state.signature },
                )
            },
            problem = {
                if (problem != null) ProblemCard(problem, onFindWallet, onDismissProblem, dismissable = true)
            },
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onBack != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PillButton("Back", onClick = onBack)
                }
            } else {
                Text("Sniff", style = MaterialTheme.typography.headlineSmall, color = colors.text)
            }

            MascotLoop(
                state = MascotAssets.forWallet(state.isBusy, problem != null, connected = false),
                fallback = puppyFor(state, problem),
            )

            Headline(state)

            if (problem != null) {
                ProblemCard(
                    problem = problem,
                    onFindWallet = onFindWallet,
                    onDismiss = onDismissProblem,
                    dismissable = state.problem != null,
                )
            }

            DisconnectedCard(state, onConnect)

            Text(
                text = "Sniff never asks for your secret phrase.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun puppyFor(state: WalletUiState, problem: WalletProblem?): Int = when {
    state.isBusy -> R.drawable.sniff_sniffing
    problem?.kind == WalletProblemKind.FAILED -> R.drawable.sniff_alarmed
    problem != null -> R.drawable.sniff_tilt
    state.isConnected -> R.drawable.sniff_happy
    else -> R.drawable.sniff_nose_up
}

@Composable
private fun Headline(state: WalletUiState) {
    val (title, body) = when {
        state.busy == WalletBusy.RESTORING -> "Sniffing around…" to "Checking if your wallet is still connected."
        state.busy == WalletBusy.CONNECTING -> "Opening your wallet…" to "Say yes in your wallet to connect."
        else -> "Connect your wallet" to "Get one verdict for each token you hold."
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = Biscuit.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = Biscuit.colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProblemCard(
    problem: WalletProblem,
    onFindWallet: () -> Unit,
    onDismiss: () -> Unit,
    dismissable: Boolean,
) {
    val colors = Biscuit.colors
    val (fill, accent, label) = when (problem.kind) {
        WalletProblemKind.NO_WALLET -> Triple(colors.carefulSoft, colors.carefulText, "Wallet needed")
        WalletProblemKind.DECLINED -> Triple(colors.carefulSoft, colors.carefulText, "Heads up")
        WalletProblemKind.FAILED -> Triple(colors.dangerSoft, colors.dangerText, "Didn't work")
    }
    StickerCard(
        fill = fill,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Chip(text = label, fill = colors.surface, textColor = accent)
        Spacer(Modifier.height(12.dp))
        Text(problem.title, style = MaterialTheme.typography.titleLarge, color = colors.text)
        Spacer(Modifier.height(6.dp))
        Text(problem.body, style = MaterialTheme.typography.bodyMedium, color = colors.text)
        if (problem.kind == WalletProblemKind.NO_WALLET) {
            Spacer(Modifier.height(16.dp))
            BiscuitButton("Find a wallet app", onClick = onFindWallet, primary = false)
        } else if (dismissable) {
            Spacer(Modifier.height(16.dp))
            BiscuitButton("Got it", onClick = onDismiss, primary = false)
        }
    }
}

@Composable
private fun DisconnectedCard(state: WalletUiState, onConnect: () -> Unit) {
    val colors = Biscuit.colors
    StickerCard {
        Text(
            "Sniff reads your public Solana balances and checks each token with CoinGecko. No signature or transaction needed.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Spacer(Modifier.height(16.dp))
        BiscuitButton(
            text = when {
                state.busy == WalletBusy.CONNECTING -> "Opening your wallet…"
                state.problem != null || !state.walletInstalled -> "Try again"
                else -> "Connect wallet"
            },
            onClick = onConnect,
            enabled = !state.isBusy,
        )
    }
}

private const val PREVIEW_ADDRESS = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"

@Composable
private fun PreviewScreen(state: WalletUiState, dark: Boolean = false) {
    SniffTheme(darkTheme = dark) {
        ConnectScreen(state, {}, {}, {}, {}, {})
    }
}

@Preview(name = "Disconnected")
@Composable
private fun DisconnectedPreview() = PreviewScreen(WalletUiState())

@Preview(name = "No wallet, dark")
@Composable
private fun NoWalletPreview() = PreviewScreen(WalletUiState(walletInstalled = false), dark = true)

@Preview(name = "Connected")
@Composable
private fun ConnectedPreview() = PreviewScreen(WalletUiState(address = PREVIEW_ADDRESS))

@Preview(name = "Signed in, dark")
@Composable
private fun SignedInPreview() = PreviewScreen(
    WalletUiState(address = PREVIEW_ADDRESS, signedIn = true, signature = ByteArray(64) { it.toByte() }),
    dark = true,
)

@Preview(name = "Declined")
@Composable
private fun DeclinedPreview() = PreviewScreen(
    WalletUiState(
        address = PREVIEW_ADDRESS,
        problem = WalletMessages.problemFor(com.solanamobile.seekerconnect.SeekerConnectException.Code.REQUEST_DECLINED),
    ),
)
