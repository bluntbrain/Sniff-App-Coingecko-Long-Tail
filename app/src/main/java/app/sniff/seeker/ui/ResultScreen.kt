package app.sniff.seeker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.sniff.seeker.R
import app.sniff.seeker.check.Alternative
import app.sniff.seeker.check.Alternatives
import app.sniff.seeker.check.Coverage
import app.sniff.seeker.check.DipCheck
import app.sniff.seeker.check.Networks
import app.sniff.seeker.check.DipLevel
import app.sniff.seeker.check.Reason
import app.sniff.seeker.check.ReasonTone
import app.sniff.seeker.check.TokenFacts
import app.sniff.seeker.check.TokenReport
import app.sniff.seeker.check.Verdict
import app.sniff.seeker.check.VerdictRules
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.MascotAssets
import app.sniff.seeker.feel.motionAllowed
import app.sniff.seeker.feel.appear
import app.sniff.seeker.feel.rememberHaptic
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import app.sniff.seeker.feel.shake
import app.sniff.seeker.feel.washColor
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.BiscuitColors
import app.sniff.seeker.ui.theme.SniffTheme
import app.sniff.seeker.wallet.WalletMessages
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private class VerdictLook(
    val title: String,
    val fill: Color,
    val accent: Color,
    val puppy: Int,
)

private fun lookFor(report: TokenReport, colors: BiscuitColors): VerdictLook = when (report.verdict) {
    Verdict.PASS -> VerdictLook("Pass", colors.safeSoft, colors.safeText, R.drawable.sniff_happy)
    Verdict.CAUTION -> VerdictLook("Caution", colors.carefulSoft, colors.carefulText, R.drawable.sniff_tilt)
    Verdict.DANGER -> VerdictLook("Danger", colors.dangerSoft, colors.dangerText, R.drawable.sniff_alarmed)
}

/** CoinGecko's page for a listed coin, or its on-chain site GeckoTerminal for a token it does not list. */
fun tokenPageUrl(facts: TokenFacts): String =
    facts.coinId?.let { "https://www.coingecko.com/en/coins/$it" }
        ?: "https://www.geckoterminal.com/${facts.network}/tokens/${facts.address}"

@Composable
fun ResultScreen(
    report: TokenReport,
    onBack: () -> Unit,
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
    alternatives: List<Alternative> = emptyList(),
    onPickAlternative: (String) -> Unit = {},
    sentence: String? = null,
    /** True when the token was found from the words of a shared post, not from an address. */
    fromPost: Boolean = false,
    /** Opens a web page. The app only ever passes CoinGecko's own pages. */
    onOpenLink: (String) -> Unit = {},
    backLabel: String = "Check another token",
) {
    val colors = Biscuit.colors
    val look = lookFor(report, colors)
    val facts = report.facts
    val motion = motionAllowed()
    val firstFrame = remember(report) { CompletableDeferred<Unit>() }
    var showCards by remember(report) { mutableStateOf(!motion) }
    if (!showCards) {
        LaunchedEffect(report) {
            // Give the expression a head start, but never hold the answer for a slow decoder.
            withTimeoutOrNull(650L) {
                firstFrame.await()
                delay(360L)
            }
            showCards = true
        }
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
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PillButton("Back", onClick = onBack)
            }

            key(report) {
                MascotLoop(
                    state = MascotAssets.forVerdict(report.verdict, report.enoughData),
                    fallback = look.puppy,
                    onStarted = { firstFrame.complete(Unit) },
                    onFinished = { showCards = true },
                )
            }
            if (!showCards) return@Column

            StickerCard(
                modifier = Modifier
                    .appear(0, slide = 56.dp)
                    .shake(report.verdict == Verdict.DANGER),
                fill = washColor(from = colors.surface, to = look.fill),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip(text = "Sniff verdict", fill = colors.surface, textColor = look.accent)
                    ChainChip(facts.network)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = look.title,
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.text,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(4.dp))
                // Which checks ran and which did not. Always from the rules, never from the model.
                Text(report.headline, style = MaterialTheme.typography.bodyLarge, color = colors.text)
                if (sentence != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(sentence, style = MaterialTheme.typography.bodyMedium, color = colors.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Summary written by AI from the reasons below. The verdict comes from Sniff's fixed rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Spacer(Modifier.height(16.dp))
                TokenRow(facts)
                if (fromPost) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "From the post: ${facts.symbol ?: WalletMessages.shortAddress(facts.address, edge = 6)} on ${Networks.name(facts.network)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                if (!report.enoughData) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Not enough data: CoinGecko had none of the main numbers Sniff checks for this token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }

            StickerCard(modifier = Modifier.appear(1)) {
                Text(
                    "Why",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(10.dp))
                ReasonTally(report.reasons)
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    report.reasons.forEach { ReasonRow(it) }
                }
                if (report.notes.isNotEmpty()) Spacer(Modifier.height(6.dp))
                report.notes.forEach {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }

            Box(Modifier.appear(2)) { NumbersCard(facts, onOpenLink) }

            Box(Modifier.appear(3)) { DipCard(facts) }

            Box(Modifier.appear(4)) { HoldersCard(facts) }

            if (alternatives.isNotEmpty() && report.verdict != Verdict.PASS) {
                Box(Modifier.appear(5)) { AlternativesCard(alternatives, Networks.name(facts.network), onPickAlternative) }
            }

            Text(
                text = "Sniff checks what CoinGecko's data can show. It can't promise any token is safe.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )

            BiscuitButton(backLabel, onClick = onBack)
            Attribution(onOpenAttribution)
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Price, market cap, trading and pool money, with a link out and a way to copy the address. */
@Composable
private fun NumbersCard(facts: TokenFacts, onOpenLink: (String) -> Unit) {
    val colors = Biscuit.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember(facts.address) { mutableStateOf(false) }
    StickerCard {
        Text(
            "The numbers",
            style = MaterialTheme.typography.titleLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // A number CoinGecko did not give is shown as "No data", never as zero.
            NumberRow("Price", facts.priceUsd?.let(VerdictRules::price))
            NumberRow("Market cap", facts.marketCapUsd?.let(VerdictRules::usd))
            NumberRow("24h volume", facts.volume24hUsd?.let(VerdictRules::usd))
            NumberRow("Liquidity", facts.liquidityUsd?.let(VerdictRules::usd))
        }
        Spacer(Modifier.height(14.dp))
        // Stacked, so neither label wraps on a narrow phone.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(
                if (facts.coinId != null) "View on CoinGecko" else "View on GeckoTerminal",
                onClick = { onOpenLink(tokenPageUrl(facts)) },
            )
            PillButton(
                if (copied) "Copied" else "Copy address",
                onClick = {
                    clipboard.setText(AnnotatedString(facts.address))
                    copied = true
                },
                description = "Copy the token address",
            )
        }
        if (facts.coinId == null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "CoinGecko doesn't list this token. GeckoTerminal is CoinGecko's on-chain site.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun NumberRow(label: String, value: String?) {
    val colors = Biscuit.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.weight(1f))
        Text(
            value ?: "No data",
            style = MaterialTheme.typography.titleMedium,
            color = if (value == null) colors.muted else colors.text,
        )
    }
}

@Composable
private fun DipCard(facts: TokenFacts) {
    val colors = Biscuit.colors
    val dip = DipCheck.of(facts)
    val (fill, textColor) = when (dip.level) {
        DipLevel.CRASH -> colors.dangerSoft to colors.dangerText
        DipLevel.BIG_DIP, DipLevel.DIP -> colors.carefulSoft to colors.carefulText
        DipLevel.STEADY, DipLevel.UP -> colors.safeSoft to colors.safeText
        DipLevel.UNKNOWN -> colors.surface2 to colors.muted
    }
    StickerCard {
        Text(
            "Dip check",
            style = MaterialTheme.typography.titleLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        Chip(text = dip.title, fill = fill, textColor = textColor)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // With nothing to read, say why in plain words. Otherwise the lines from the numbers.
            (Coverage.dipGap(facts)?.let(::listOf) ?: dip.lines).forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.text)
            }
        }
        if (dip.level != DipLevel.UNKNOWN) {
            Spacer(Modifier.height(10.dp))
            Text(
                "From the token's biggest trading pool.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun HoldersCard(facts: TokenFacts) {
    val colors = Biscuit.colors
    StickerCard {
        Text(
            "Who holds it",
            style = MaterialTheme.typography.titleLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        val top10 = facts.top10HolderPct
        Coverage.holdersGap(facts)?.let { gap ->
            Text(gap, style = MaterialTheme.typography.bodyMedium, color = colors.text)
            Spacer(Modifier.height(6.dp))
            Text(Coverage.HOLDERS_NOT_CHECKED, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            return@StickerCard
        }
        val spread = VerdictRules.concentration(facts)
        if (spread != null) {
            val pct = spread.top10ExPoolsPct
            val accent = when {
                pct > VerdictRules.TOP10_RED_PCT -> colors.danger
                pct >= VerdictRules.TOP10_CAUTION_PCT -> colors.careful
                else -> colors.safe
            }
            Text("${VerdictRules.percent(pct)}%", style = MaterialTheme.typography.displaySmall, color = colors.text)
            Text(VerdictRules.TOP10_LABEL, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            Spacer(Modifier.height(10.dp))
            ShareBar(fraction = (pct / 100.0).toFloat(), fill = accent)
            Spacer(Modifier.height(10.dp))
            Text(
                when (spread.poolsExcluded) {
                    0 -> "None of the 10 biggest wallets is a pool CoinGecko identifies."
                    1 -> "1 of the 10 biggest wallets is a trading pool and was left out."
                    else -> "${spread.poolsExcluded} of the 10 biggest wallets are trading pools and were left out."
                } + " " + VerdictRules.concentrationCaveat(facts.network),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        } else if (top10 != null) {
            Text("${VerdictRules.percent(top10)}%", style = MaterialTheme.typography.displaySmall, color = colors.text)
            Text("held by the 10 biggest wallets, pools included", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            Spacer(Modifier.height(10.dp))
            ShareBar(fraction = (top10 / 100.0).toFloat(), fill = colors.muted)
            Spacer(Modifier.height(10.dp))
            Text(
                "CoinGecko gave no wallet list, so Sniff couldn't take the pools out of this number.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        facts.holderCount?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                "${VerdictRules.count(it)} wallets hold this token.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.text,
            )
        }
        if (facts.topHolders.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.topHolders.take(3).forEachIndexed { index, holder ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}. " + when {
                                facts.isIdentifiedPool(holder) -> "Trading pool"
                                else -> holder.label ?: WalletMessages.shortAddress(holder.address)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${VerdictRules.percent(holder.percentage)}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlternativesCard(alternatives: List<Alternative>, chain: String, onPick: (String) -> Unit) {
    val colors = Biscuit.colors
    val haptic = rememberHaptic()
    StickerCard {
        Text(
            "Tokens with stronger basics",
            style = MaterialTheme.typography.titleLarge,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Trending on $chain now, with bigger and older pools. Tap one to sniff it.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            alternatives.take(Alternatives.MAX).forEach { alt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sticker(fill = colors.surface2, outline = colors.outline, radius = 16.dp, drop = 3.dp)
                        .clickable(role = Role.Button, onClickLabel = "Check ${alt.name}") {
                            haptic(HapticEvent.TAP)
                            onPick(alt.address)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(alt.name, style = MaterialTheme.typography.titleMedium, color = colors.text)
                        Text(
                            "${VerdictRules.usd(alt.liquidityUsd)} in its biggest pool",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                    Text("Sniff it", style = MaterialTheme.typography.labelLarge, color = colors.text)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "These pass Sniff's pool checks only. They are not advice, and trending tokens can still fall.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun ShareBar(fraction: Float, fill: Color) {
    val colors = Biscuit.colors
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .fillMaxWidth()
            .height(16.dp)
            .clip(shape)
            .background(colors.surface2)
            .border(2.dp, colors.outline, shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                .height(16.dp)
                .background(fill),
        )
    }
}

/**
 * Which token this is: its picture first, then the name with the ticker under it, then the
 * address. With no picture, or one that does not load, the same circle holds the ticker's
 * first letters, so the row never shows a broken icon or a gap.
 */
@Composable
fun TokenRow(facts: TokenFacts, modifier: Modifier = Modifier) {
    val colors = Biscuit.colors
    val name = facts.name
    val symbol = facts.symbol
    Row(
        modifier.fillMaxWidth().testTag(ResultTags.TOKEN_ROW).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TokenImage(facts.imageUrl, symbol ?: name ?: "", Modifier.testTag(ResultTags.TOKEN_IMAGE), size = 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name ?: symbol ?: "Unnamed token",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null && symbol != null) {
                Text(symbol, style = MaterialTheme.typography.titleSmall, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = "${WalletMessages.shortAddress(facts.address, edge = 6)} on ${Networks.name(facts.network)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

object ResultTags {
    const val TOKEN_ROW = "result-token-row"
    const val TOKEN_IMAGE = "result-token-image"
}

/** How a check's outcome is drawn. Only a clear check is green, and only a waived one is a hollow ring. */
private class ToneLook(val color: Color, val label: String, val hollow: Boolean = false)

@Composable
private fun toneLook(tone: ReasonTone): ToneLook {
    val colors = Biscuit.colors
    return when (tone) {
        ReasonTone.BAD -> ToneLook(colors.danger, "Red flag")
        ReasonTone.WARN -> ToneLook(colors.careful, "Caution")
        ReasonTone.WAIVED -> ToneLook(colors.text, "Waived", hollow = true)
        ReasonTone.UNKNOWN -> ToneLook(colors.muted, "Not run")
        ReasonTone.NO_SOURCE -> ToneLook(colors.muted, "Not run: no source", hollow = true)
        ReasonTone.NEUTRAL -> ToneLook(colors.muted, "Note")
        ReasonTone.GOOD -> ToneLook(colors.safe, "Clear")
    }
}

@Composable
private fun ToneMark(look: ToneLook, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(12.dp)
            .clip(CircleShape)
            .then(if (look.hollow) Modifier.border(3.dp, look.color, CircleShape) else Modifier.background(look.color)),
    )
}

/** What the tally calls each outcome, one and many. */
private fun tallyWord(tone: ReasonTone, n: Int): String = when (tone) {
    ReasonTone.BAD -> if (n == 1) "red flag" else "red flags"
    ReasonTone.WARN -> if (n == 1) "caution" else "cautions"
    ReasonTone.WAIVED -> "waived"
    ReasonTone.UNKNOWN -> "not run"
    ReasonTone.NO_SOURCE -> "no source"
    ReasonTone.NEUTRAL -> if (n == 1) "note" else "notes"
    ReasonTone.GOOD -> "clear"
}

/** The count of each outcome, so the whole result can be read before any row is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReasonTally(reasons: List<Reason>) {
    val colors = Biscuit.colors
    val counts = ReasonTone.entries.map { tone -> tone to reasons.count { it.tone == tone } }.filter { it.second > 0 }
    val spoken = counts.joinToString(", ") { (tone, n) -> "$n ${tallyWord(tone, n)}" }
    FlowRow(
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        counts.forEach { (tone, n) ->
            val look = toneLook(tone)
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.surface2)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToneMark(look)
                Spacer(Modifier.size(6.dp))
                Text("$n ${tallyWord(tone, n)}", style = MaterialTheme.typography.labelMedium, color = colors.text)
            }
        }
    }
}

@Composable
private fun ReasonRow(reason: Reason) {
    val colors = Biscuit.colors
    val look = toneLook(reason.tone)
    val waived = reason.tone == ReasonTone.WAIVED
    // A waived fact sits in its own box, so it is never read as one of the clear checks.
    val box = RoundedCornerShape(14.dp)
    Row(
        modifier = if (waived) {
            Modifier
                .fillMaxWidth()
                .clip(box)
                .background(colors.surface2)
                .border(2.dp, colors.outline, box)
                .padding(12.dp)
        } else {
            Modifier
        },
        verticalAlignment = Alignment.Top,
    ) {
        ToneMark(look, Modifier.padding(top = 5.dp))
        Spacer(Modifier.size(12.dp))
        Column {
            val label = if (waived) "Waived: ${reason.check?.label ?: "a red flag"}, not counted" else look.label
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (waived) colors.text else colors.muted)
            Spacer(Modifier.height(2.dp))
            Text(reason.text, style = MaterialTheme.typography.bodyMedium, color = colors.text)
        }
    }
}

@Preview(name = "Result, danger")
@Composable
private fun ResultDangerPreview() = SniffTheme(darkTheme = false) {
    val now = Instant.parse("2026-12-09T12:00:00Z")
    val facts = TokenFacts(
        address = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU",
        name = "Moon Pup",
        symbol = "MPUP",
        listedOnCoinGecko = false,
        priceUsd = 0.0000021,
        liquidityUsd = 2_100.0,
        volume24hUsd = 40_000.0,
        poolCount = 1,
        oldestPoolCreatedAt = now.minusSeconds(5 * 3600),
    )
    ResultScreen(VerdictRules.judge(facts, now), {}, {})
}
