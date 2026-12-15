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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import app.sniff.seeker.check.Example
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/** Test tags for the entry screen, so a test can measure that it fits without scrolling. */
object HomeTags {
    const val MASCOT = "home-mascot"
    const val FIELD = "home-field"
    const val PASTE = "home-paste"
    const val SCAN = "home-scan"
    const val CHECK = "home-check"
    const val EXAMPLE = "home-example"
    const val EXPLORE = "home-explore"
    const val WALLET = "home-wallet"
    const val ATTRIBUTION = "home-attribution"
    const val PROBLEM = "home-problem"
}

/**
 * The entry screen. It fits one screen and does not scroll: the mascot takes whatever
 * height is left over, so it is big on a tall phone and smaller on a short one. While
 * the keyboard is up only the address card is kept, so the Check button stays in view.
 *
 * A problem is the one thing that is never dropped. An answer Sniff works out on the phone
 * (a Bitcoin address, or text that is no address) comes back at once, with the keyboard still
 * up. So a check puts the keyboard away, and if it is up all the same the note is shown in
 * the space above the card.
 */
@Composable
fun HomeScreen(
    state: CheckUiState,
    walletAddress: String?,
    onInputChange: (String) -> Unit,
    onPaste: () -> Unit,
    onScan: () -> Unit,
    onExplore: () -> Unit,
    onTryExample: () -> Unit,
    onPickNetwork: (NetworkHit) -> Unit,
    onCheck: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
    /** True while the on-screen keyboard is up. A parameter so the keyboard-up layout can be drawn in a test. */
    keyboardUp: Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0,
) {
    val colors = Biscuit.colors
    val typing = keyboardUp
    val choices = state.choices
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var seenPaste by remember { mutableIntStateOf(state.pasteId) }
    var nextReaction by rememberSaveable { mutableIntStateOf(0) }
    val justPasted = state.pasteId > seenPaste
    LaunchedEffect(state.pasteId, state.loading, state.problem, state.input.isEmpty()) {
        if (state.loading || state.problem != null || state.input.isEmpty() || state.pasteId == 0) {
            seenPaste = state.pasteId
        } else if (justPasted) {
            focus.clearFocus()
            keyboard?.hide()
        }
    }
    // Put the keyboard away first, so the answer is not hidden behind it.
    val check = {
        focus.clearFocus()
        keyboard?.hide()
        onCheck()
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    modifier = Modifier.testTag(HomeTags.WALLET),
                )
            }

            // The flexible middle: the mascot, or the chain chooser when an address is on several chains.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (choices != null) {
                    // A list of up to eight chains cannot always fit, so this card alone scrolls inside its space.
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ChainChooser(choices, enabled = !state.loading, onPickNetwork, onOpenAttribution, fromPost = state.fromPost)
                    }
                } else if (state.problem != null && typing) {
                    // The keyboard is still up. The note takes the space above the card and scrolls if it has to.
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Bottom) {
                        ProblemNote(state.problem, Modifier.testTag(HomeTags.PROBLEM), compact = true)
                    }
                } else if (!typing) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val height = minOf(maxHeight, MASCOT_MAX)
                        if (height >= MASCOT_MIN) {
                            val mascot = Modifier.testTag(HomeTags.MASCOT)
                            when {
                                state.loading ->
                                    MascotLoop(MascotState.LOADING, R.drawable.sniff_sniffing, mascot, height)
                                state.problem != null -> MascotLoop(
                                    MascotAssets.forProblem(state.problem.kind),
                                    R.drawable.sniff_tilt,
                                    mascot,
                                    height,
                                )
                                justPasted -> key(state.pasteId) {
                                    MascotLoop(
                                        MascotState.PASTED, R.drawable.sniff_nose_up, mascot, height,
                                        onFinished = { seenPaste = state.pasteId },
                                    )
                                }
                                else -> TappablePuppy(mascot, height) {
                                    val reactions = MascotAssets.tapReactions
                                    val reaction = reactions[nextReaction]
                                    nextReaction = (nextReaction + 1) % reactions.size
                                    reaction
                                }
                            }
                        }
                    }
                }
            }

            if (!typing && choices == null) {
                if (state.problem != null) {
                    ProblemNote(state.problem, Modifier.testTag(HomeTags.PROBLEM), compact = true)
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Text(
                            text = when {
                                state.resolving -> "Looking for the token in that post"
                                state.loading -> "Sniffing…"
                                else -> "Before you ape, sniff it."
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.text,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (state.resolving) {
                                "Reading the post, then looking the token up on CoinGecko."
                            } else if (state.loading) {
                                "Checking pools and trading. A few seconds."
                            } else {
                                "Paste a token address from any chain."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                        if (state.loading) LoadingDots(color = colors.primary)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .sticker(fill = colors.surface, outline = colors.outline, radius = 24.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AddressField(
                    value = state.input,
                    onValueChange = onInputChange,
                    onDone = check,
                    onPaste = onPaste,
                    enabled = !state.loading,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BiscuitButton(
                        "Scan QR",
                        onClick = onScan,
                        enabled = !state.loading,
                        primary = false,
                        modifier = Modifier.weight(1f).testTag(HomeTags.SCAN),
                    )
                    BiscuitButton(
                        text = if (state.loading) "Sniffing…" else "Check",
                        onClick = check,
                        enabled = !state.loading && state.input.isNotEmpty(),
                        modifier = Modifier.weight(1.3f).testTag(HomeTags.CHECK),
                    )
                }
            }

            if (!typing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextLink(
                        text = Example.LABEL,
                        description = Example.DESCRIPTION,
                        onClick = onTryExample,
                        enabled = !state.loading,
                        modifier = Modifier.testTag(HomeTags.EXAMPLE),
                    )
                    TextLink(
                        text = "Explore trending",
                        onClick = onExplore,
                        enabled = !state.loading,
                        modifier = Modifier.testTag(HomeTags.EXPLORE),
                    )
                }
                Attribution(onOpenAttribution, Modifier.testTag(HomeTags.ATTRIBUTION))
            }
        }
    }
}

private val MASCOT_MAX = 280.dp
private val MASCOT_MIN = 72.dp

@Composable
private fun ChainChooser(
    hits: List<NetworkHit>,
    enabled: Boolean,
    onPickNetwork: (NetworkHit) -> Unit,
    onOpenAttribution: () -> Unit,
    /** The choices came from the words of a shared post, not from one address. */
    fromPost: Boolean = false,
) {
    val colors = Biscuit.colors
    StickerCard(fill = colors.carefulSoft) {
        Text(
            if (fromPost) "Which token did the post mean?" else "This address is a token on ${hits.size} chains",
            style = MaterialTheme.typography.titleLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (fromPost) {
                "Sniff found these on CoinGecko from the words in the post. Copies of a token often use the same name, so pick with care."
            } else {
                "The same address can be a different token on each chain. Pick the one you mean."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        hits.take(NetworkChoice.MAX).forEach { hit ->
            Spacer(Modifier.height(12.dp))
            BiscuitButton(
                text = if (fromPost) NetworkChoice.postLabel(hit) else NetworkChoice.label(hit),
                onClick = { onPickNetwork(hit) },
                enabled = enabled,
                primary = false,
            )
        }
        Spacer(Modifier.height(6.dp))
        Attribution(onOpenAttribution)
    }
}

/** A quiet text button with a full 48dp tap target. */
@Composable
private fun TextLink(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    description: String = text,
) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button) {
                haptic(HapticEvent.TAP)
                onClick()
            }
            .semantics { contentDescription = description }
            .alpha(if (enabled) 1f else 0.55f)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                textDecoration = TextDecoration.Underline,
            ),
            color = colors.text,
        )
    }
}

@Composable
private fun AddressField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    onPaste: () -> Unit,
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
        maxLines = 2,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(HomeTags.FIELD)
            .semantics { contentDescription = "Token address" },
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surface2)
                    .border(2.dp, colors.outline, shape)
                    .defaultMinSize(minHeight = 60.dp)
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            "Token address",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.muted,
                        )
                    }
                    inner()
                }
                Spacer(Modifier.width(8.dp))
                PasteButton(onPaste, enabled)
            }
        },
    )
}

/** Sits inside the address box, so pasting is one tap right where the address goes. */
@Composable
private fun PasteButton(onClick: () -> Unit, enabled: Boolean) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .testTag(HomeTags.PASTE)
            .clip(shape)
            .background(colors.surface)
            .border(2.dp, colors.outline, shape)
            .clickable(enabled = enabled, role = Role.Button) {
                haptic(HapticEvent.TAP)
                onClick()
            }
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Paste", style = MaterialTheme.typography.titleMedium, color = colors.text)
    }
}

/** A friendly note for a check that didn't work. Careful colours, not alarm colours. */
@Composable
fun ProblemNote(problem: CheckProblem, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = Biscuit.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .sticker(fill = colors.carefulSoft, outline = colors.outline, radius = 24.dp)
            .padding(if (compact) 14.dp else 20.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Text(
            problem.title,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = colors.text,
        )
        Spacer(Modifier.height(if (compact) 4.dp else 6.dp))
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
            .defaultMinSize(minHeight = 48.dp)
            .wrapContentHeight()
            .padding(horizontal = 12.dp),
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = text,
    compact: Boolean = false,
) {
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
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = if (compact) 8.dp else 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = MaterialTheme.typography.titleMedium
        Text(
            text,
            style = if (compact) style.copy(fontSize = 15.sp, lineHeight = 18.sp) else style,
            textAlign = TextAlign.Center,
            color = colors.text,
        )
    }
}

/** Only composed while idle. Leaving this branch cancels both the playing and pending gestures. */
@Composable
private fun TappablePuppy(modifier: Modifier, height: Dp, next: () -> MascotState) {
    val haptic = rememberHaptic()
    var mood by remember { mutableStateOf(MascotState.IDLE) }
    var queued by remember { mutableStateOf(false) }
    MascotLoop(
        state = mood,
        fallback = R.drawable.sniff_nose_up,
        modifier = modifier
            .semantics {
                contentDescription = "Sniff the puppy"
                stateDescription = mood.tapDescription ?: "Sitting"
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Play with Sniff",
            ) {
                if (!queued) {
                    haptic(HapticEvent.TAP)
                    if (mood == MascotState.IDLE) mood = next() else queued = true
                }
            },
        height = height,
        onFinished = {
            mood = if (queued) next() else MascotState.IDLE
            queued = false
        },
    )
}

@Preview(name = "Home")
@Composable
private fun HomePreview() = SniffTheme(darkTheme = false) {
    HomeScreen(CheckUiState(), null, {}, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "Home, problem, dark")
@Composable
private fun HomeProblemPreview() = SniffTheme(darkTheme = true) {
    HomeScreen(CheckUiState(input = "abc", problem = CheckMessages.badAddress()), null, {}, {}, {}, {}, {}, {}, {}, {}, {})
}
