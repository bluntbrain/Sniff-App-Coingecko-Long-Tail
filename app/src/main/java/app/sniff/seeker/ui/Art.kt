package app.sniff.seeker.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sniff.seeker.R
import app.sniff.seeker.check.ChainArt
import app.sniff.seeker.check.Networks
import app.sniff.seeker.ui.theme.Biscuit
import coil3.compose.AsyncImage

/** The bundled icon for a chain, or 0 when the app has none. Must match [ChainArt.BUNDLED]. */
@DrawableRes
fun chainIcon(network: String): Int = when (network) {
    "solana" -> R.drawable.chain_solana
    "eth" -> R.drawable.chain_eth
    "base" -> R.drawable.chain_base
    "bsc" -> R.drawable.chain_bsc
    "polygon_pos" -> R.drawable.chain_polygon_pos
    "arbitrum" -> R.drawable.chain_arbitrum
    "optimism" -> R.drawable.chain_optimism
    "avax" -> R.drawable.chain_avax
    "tron" -> R.drawable.chain_tron
    "ton" -> R.drawable.chain_ton
    "sui-network" -> R.drawable.chain_sui_network
    else -> 0
}

/** A round chain mark: the bundled icon, or a neutral circle with the chain's initials. */
@Composable
fun ChainMark(network: String, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val icon = chainIcon(network)
    if (icon != 0) {
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, Biscuit.colors.outline.copy(alpha = 0.35f), CircleShape),
        )
    } else {
        InitialsCircle(ChainArt.initials(Networks.name(network)), size, modifier)
    }
}

/** A chip with the chain's mark and name, like "◎ SOLANA". */
@Composable
fun ChainChip(network: String, modifier: Modifier = Modifier) {
    val colors = Biscuit.colors
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.surface2)
            .border(1.5.dp, colors.text.copy(alpha = 0.35f), shape)
            .padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ChainMark(network, size = 18.dp)
        Text(Networks.name(network).uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.text)
    }
}

/**
 * A token's picture from CoinGecko, in a circle that is always the same size. Until the
 * picture arrives, and whenever there is none or it fails to load, the circle shows the
 * symbol's first letters instead. Coil keeps pictures in memory and on disk.
 */
@Composable
fun TokenImage(imageUrl: String?, symbol: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    var loaded by remember(imageUrl) { mutableStateOf(false) }
    Box(modifier.size(size).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (!loaded) InitialsCircle(ChainArt.initials(symbol), size)
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    // Many token pictures are cut-outs. A white disc keeps them readable in dark theme.
                    .background(if (loaded) Color.White else Color.Transparent)
                    .border(1.dp, Biscuit.colors.outline.copy(alpha = if (loaded) 0.35f else 0f), CircleShape),
            )
        }
    }
}

@Composable
private fun InitialsCircle(letters: String, size: Dp, modifier: Modifier = Modifier) {
    val colors = Biscuit.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.surface2)
            .border(1.dp, colors.outline.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            letters,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = (size.value * 0.36f).sp, letterSpacing = 0.sp),
            color = colors.muted,
            maxLines = 1,
        )
    }
}
