package app.sniff.seeker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.sniff.seeker.CheckUiState
import app.sniff.seeker.R
import app.sniff.seeker.check.CheckMessages
import app.sniff.seeker.check.NetworkChoice
import app.sniff.seeker.check.NetworkHit
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.LoadingDots
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.feel.MascotState
import app.sniff.seeker.feel.pressSquash
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme
import app.sniff.seeker.wallet.WalletMessages

@Composable
fun HomeScreen(
    state: CheckUiState,
    walletAddress: String?,
    onInputChange: (String) -> Unit,
    onPaste: () -> Unit,
    onScan: () -> Unit,
    onExplore: () -> Unit,
    onPickNetwork: (NetworkHit) -> Unit,
    onCheck: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Biscuit.colors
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
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Sniff", style = MaterialTheme.typography.headlineSmall, color = colors.text)
                PillButton(
                    text = walletAddress?.let(WalletMessages::shortAddress) ?: "Connect wallet",
                    description = if (walletAddress == null) "Connect wallet" else "Wallet connected. Open wallet.",
                    onClick = onOpenWallet,
                )
            }

            when {
                state.loading -> MascotLoop(MascotState.LOADING, fallback = R.drawable.sniff_sniffing)
                state.problem != null ->
                    MascotLoop(MascotAssets.forProblem(state.problem.kind), fallback = R.drawable.sniff_tilt)
                else -> MascotLoop(MascotState.IDLE, fallback = R.drawable.sniff_nose_up)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = if (state.loading) "Sniffing…" else "Before you ape,\nsniff it.",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (state.loading) {
                        "Checking this token's pools and trading. This takes a few seconds."
                    } else {
                        "Paste a token address from Solana, Ethereum or another chain and Sniff will check the basics."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
                if (state.loading) LoadingDots(color = colors.primary)
            }

            state.problem?.let { ProblemNote(it) }

            state.choices?.let { hits ->
                StickerCard(fill = colors.carefulSoft) {
                    Text(
                        "This address is a token on ${hits.size} chains",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.text,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "The same address can be a different token on each chain. Pick the one you mean.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                    hits.take(NetworkChoice.MAX).forEach { hit ->
                        Spacer(Modifier.height(12.dp))
                        BiscuitButton(
                            text = NetworkChoice.label(hit),
                            onClick = { onPickNetwork(hit) },
                            enabled = !state.loading,
                            primary = false,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Attribution(onOpenAttribution)
                }
            }

            StickerCard {
                Text("Token address", style = MaterialTheme.typography.titleLarge, color = colors.text)
                Spacer(Modifier.height(10.dp))
                AddressField(
                    value = state.input,
                    onValueChange = onInputChange,
                    onDone = onCheck,
                    enabled = !state.loading,
                )
                Spacer(Modifier.height(14.dp))
                BiscuitButton(
                    text = if (state.loading) "Sniffing…" else "Check",
                    onClick = onCheck,
                    enabled = !state.loading && state.input.isNotEmpty(),
                )
                Spacer(Modifier.height(12.dp))
                BiscuitButton("Paste", onClick = onPaste, enabled = !state.loading, primary = false)
                Spacer(Modifier.height(12.dp))
                BiscuitButton("Scan QR code", onClick = onScan, enabled = !state.loading, primary = false)
                Spacer(Modifier.height(12.dp))
                BiscuitButton("Explore trending tokens", onClick = onExplore, enabled = !state.loading, primary = false)
            }

            Attribution(onOpenAttribution)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AddressField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    enabled: Boolean,
) {
    val colors = Biscuit.colors
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
        cursorBrush = SolidColor(colors.primary),
        maxLines = 3,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Token address" },
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surface2)
                    .border(2.dp, colors.outline, shape)
                    .defaultMinSize(minHeight = 56.dp)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        "Paste the address here",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.muted,
                    )
                }
                inner()
            }
        },
    )
}

/** A friendly note for a check that didn't work. Careful colours, not alarm colours. */
@Composable
fun ProblemNote(problem: CheckProblem, modifier: Modifier = Modifier) {
    val colors = Biscuit.colors
    StickerCard(
        fill = colors.carefulSoft,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Text(problem.title, style = MaterialTheme.typography.titleLarge, color = colors.text)
        Spacer(Modifier.height(6.dp))
        Text(problem.body, style = MaterialTheme.typography.bodyMedium, color = colors.text)
    }
}

/** CoinGecko asks for this credit wherever its data is shown. */
@Composable
fun Attribution(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = "Data by CoinGecko API",
        style = MaterialTheme.typography.bodySmall,
        color = Biscuit.colors.muted,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = "Open CoinGecko", onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 14.dp),
    )
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = text) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressSquash(interactions)
            .sticker(fill = colors.surface, outline = colors.outline, radius = 24.dp, drop = 2.dp)
            .clickable(interactionSource = interactions, indication = LocalIndication.current, role = Role.Button) {
                haptic(HapticEvent.TAP)
                onClick()
            }
            .semantics { contentDescription = description }
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = colors.text)
    }
}

@Preview(name = "Home")
@Composable
private fun HomePreview() = SniffTheme(darkTheme = false) {
    HomeScreen(CheckUiState(), null, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Home, problem, dark")
@Composable
private fun HomeProblemPreview() = SniffTheme(darkTheme = true) {
    HomeScreen(CheckUiState(input = "abc", problem = CheckMessages.badAddress()), null, {}, {}, {}, {}, {}, {}, {}, {})
}
