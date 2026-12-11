package app.sniff.seeker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.sniff.seeker.ExploreUiState
import app.sniff.seeker.R
import app.sniff.seeker.check.CheckProblem
import app.sniff.seeker.check.Example
import app.sniff.seeker.check.Explore
import app.sniff.seeker.check.Networks
import app.sniff.seeker.check.TrendingToken
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.feel.MascotState
import app.sniff.seeker.feel.appear
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme

/**
 * Trending tokens from CoinGecko on one chain, with a filter to switch chain. Tapping a
 * row runs the normal check on that chain: [onPick] gets the row and the usual result
 * screen follows.
 * [checking] and [checkProblem] come from that check, so the page can show it running
 * or failing without leaving the list.
 */
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    checking: Boolean,
    checkProblem: CheckProblem?,
    onPick: (TrendingToken) -> Unit,
    onSelectNetwork: (String) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Biscuit.colors
    val tokens = state.tokens.orEmpty()
    val problem = checkProblem ?: state.problem
    val busy = checking || state.loading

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
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PillButton("Back", onClick = onBack)
                if (!busy) PillButton("Refresh", onClick = onRefresh)
            }

            val mood = when {
                busy -> MascotState.LOADING
                problem != null -> MascotAssets.forProblem(problem.kind)
                state.tokens != null && tokens.isEmpty() -> MascotState.EMPTY
                else -> MascotState.IDLE
            }
            MascotLoop(mood, fallback = R.drawable.sniff_nose_up, height = 168.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = when {
                        checking -> "Sniffing..."
                        state.loading -> "Fetching what's moving..."
                        problem != null -> problem.title
                        state.tokens != null && tokens.isEmpty() -> "Nothing trending right now"
                        else -> "Trending on ${Networks.name(state.network)}"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = when {
                        checking -> "Checking the token you picked."
                        state.loading -> "Asking CoinGecko for the trending list."
                        problem != null -> problem.body
                        state.tokens != null && tokens.isEmpty() ->
                            "CoinGecko sent no trending tokens for ${Networks.name(state.network)}. Try Refresh, or pick another chain."
                        else -> "What's being traded most right now. Trending is not a verdict: tap a token and Sniff checks it."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }

            NetworkFilter(state.networks, state.network, enabled = !checking, onSelect = onSelectNetwork)

            if (tokens.isNotEmpty()) {
                Attribution(onOpenAttribution)
                tokens.forEachIndexed { i, token ->
                    Box(Modifier.appear(i.coerceAtMost(6))) {
                        TokenRow(token, enabled = !checking, onClick = { onPick(token) })
                    }
                }
            }

            Attribution(onOpenAttribution)
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** One chip per chain, in a row that scrolls sideways. The chosen one is filled. */
@Composable
private fun NetworkFilter(networks: List<String>, selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Chain filter" },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(networks, key = { it }) { id ->
            val chosen = id == selected
            val shape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(if (chosen) colors.primary else colors.surface)
                    .border(2.dp, colors.outline, shape)
                    .selectable(selected = chosen, enabled = enabled, role = Role.Tab) {
                        haptic(HapticEvent.SEGMENT)
                        onSelect(id)
                    }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(start = 10.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChainMark(id, size = 24.dp)
                Text(
                    text = Networks.name(id),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (chosen) colors.onPrimary else colors.text,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TokenRow(token: TrendingToken, enabled: Boolean, onClick: () -> Unit) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    val change = token.change24hPct
    val (fill, textColor) = when {
        change == null -> colors.surface2 to colors.muted
        change >= 0.05 -> colors.safeSoft to colors.safeText
        change <= -0.05 -> colors.dangerSoft to colors.dangerText
        else -> colors.surface2 to colors.muted
    }
    val spoken = "${token.name}, ${token.symbol}, on ${token.chain}. Price ${Explore.price(token.priceUsd)}. " +
        "Last day ${Explore.change(change)}. Check this token."
    StickerCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Check this token") {
                haptic(HapticEvent.TAP)
                onClick()
            }
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TokenImage(token.imageUrl, token.symbol)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    token.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ChainMark(token.network, size = 16.dp)
                    Text(
                        "${token.symbol} · ${Networks.shortName(token.network)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Explore.price(token.priceUsd), style = MaterialTheme.typography.titleMedium, color = colors.text)
                Chip(text = if (change == null) "no 24h data" else "${Explore.change(change)} 24h", fill = fill, textColor = textColor)
            }
        }
    }
}

private val SAMPLE_NETWORKS = listOf("solana", "eth", "base", "bsc", "polygon_pos", "arbitrum")

private val SAMPLE = listOf(
    TrendingToken(Example.ADDRESS, Example.NAME, Example.SYMBOL, 0.01203, 12.4),
    TrendingToken("9BB6NFEcjBCtnNLFko2FqVQBq8HHM13kCyYcdQbgpump", "Fartcoin", "FARTCOIN", 0.4512, -8.2),
    TrendingToken("7jHGjfwer6d7eMjvPuHJdxpRxsQk7TDZ7BxVyHEFpump", "TwoStrangers", "TWO", 0.000664, 2319.57),
)

@Preview(name = "Explore")
@Composable
private fun ExplorePreview() = SniffTheme(darkTheme = false) {
    ExploreScreen(ExploreUiState(tokens = SAMPLE, networks = SAMPLE_NETWORKS), false, null, {}, {}, {}, {}, {})
}

@Preview(name = "Explore dark")
@Composable
private fun ExploreDarkPreview() = SniffTheme(darkTheme = true) {
    ExploreScreen(ExploreUiState(tokens = SAMPLE, networks = SAMPLE_NETWORKS), false, null, {}, {}, {}, {}, {})
}
