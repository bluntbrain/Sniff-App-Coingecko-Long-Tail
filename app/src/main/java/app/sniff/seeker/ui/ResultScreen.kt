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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import app.sniff.seeker.feel.appear
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.feel.shake
import app.sniff.seeker.feel.washColor
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.BiscuitColors
import app.sniff.seeker.ui.theme.SniffTheme
import app.sniff.seeker.wallet.WalletMessages
import java.time.Instant

private class VerdictLook(
    val title: String,
    val line: String,
    val fill: Color,
    val accent: Color,
    val puppy: Int,
)

private fun lookFor(report: TokenReport, colors: BiscuitColors): VerdictLook = when (report.verdict) {
    Verdict.SAFE -> VerdictLook(
        "Looks normal",
        "Nothing worrying in the basics we checked.",
        colors.safeSoft, colors.safeText, R.drawable.sniff_happy,
    )
    Verdict.CAREFUL -> VerdictLook(
        "Careful",
        if (report.enoughData) "A few things to think about before you buy." else "Not enough data to judge this token.",
        colors.carefulSoft, colors.carefulText, R.drawable.sniff_tilt,
    )
    Verdict.DANGER -> VerdictLook(
        "Looks dangerous",
        "Sniff found a serious warning sign.",
        colors.dangerSoft, colors.dangerText, R.drawable.sniff_alarmed,
    )
}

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
) {
    val colors = Biscuit.colors
    val look = lookFor(report, colors)
    val facts = report.facts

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

            MascotLoop(
                state = MascotAssets.forVerdict(report.verdict, report.enoughData),
                fallback = look.puppy,
            )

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
                Text(sentence ?: look.line, style = MaterialTheme.typography.bodyLarge, color = colors.text)
                if (sentence != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Summary written by AI from the reasons below. The verdict comes from Sniff's fixed rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = tokenTitle(facts),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
                Text(
                    text = "${WalletMessages.shortAddress(facts.address, edge = 6)} on ${Networks.name(facts.network)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                if (fromPost) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "From the post: ${facts.symbol ?: WalletMessages.shortAddress(facts.address, edge = 6)} on ${Networks.name(facts.network)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Says which checks ran, so the verdict never reads as covering more than it did.
                Text(Coverage.summary(report), style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }

            StickerCard(modifier = Modifier.appear(1)) {
                Text(
                    "Why",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    report.reasons.forEach { ReasonRow(it) }
                }
                report.note?.let {
                    Spacer(Modifier.height(14.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            }

            Box(Modifier.appear(2)) { DipCard(facts) }

            Box(Modifier.appear(3)) { HoldersCard(facts) }

            if (alternatives.isNotEmpty() && report.verdict != Verdict.SAFE) {
                Box(Modifier.appear(4)) { AlternativesCard(alternatives, Networks.name(facts.network), onPickAlternative) }
            }

            Text(
                text = "Sniff checks a few basics from market data. It can't promise any token is safe.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
            )

            BiscuitButton("Check another token", onClick = onBack)
            Attribution(onOpenAttribution)
            Spacer(Modifier.height(8.dp))
        }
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
        if (top10 != null) {
            val accent = when {
                VerdictRules.isBigListed(facts) -> colors.muted
                top10 >= VerdictRules.TOP10_DANGER_PCT -> colors.danger
                top10 >= VerdictRules.TOP10_CAREFUL_PCT -> colors.careful
                else -> colors.safe
            }
            Text("${Math.round(top10)}%", style = MaterialTheme.typography.displaySmall, color = colors.text)
            Text("held by the 10 biggest wallets", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            Spacer(Modifier.height(10.dp))
            ShareBar(fraction = (top10 / 100.0).toFloat(), fill = accent)
            if (top10 >= VerdictRules.TOP10_CAREFUL_PCT && VerdictRules.isBigListed(facts)) {
                Spacer(Modifier.height(10.dp))
                Text(
                    VerdictRules.BIG_LISTED_HOLDERS_NOTE,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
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
                            text = "${index + 1}. ${holder.label ?: WalletMessages.shortAddress(holder.address)}",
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
            Spacer(Modifier.height(10.dp))
            Text(
                "Big wallets can be exchanges or trading pools, not only people.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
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

private fun tokenTitle(facts: TokenFacts): String {
    val name = facts.name
    val symbol = facts.symbol
    return when {
        name != null && symbol != null -> "$name ($symbol)"
        name != null -> name
        symbol != null -> symbol
        else -> "Unnamed token"
    }
}

@Composable
private fun ReasonRow(reason: Reason) {
    val colors = Biscuit.colors
    val (dot, label) = when (reason.tone) {
        ReasonTone.BAD -> colors.danger to "Warning"
        ReasonTone.WARN -> colors.careful to "Careful"
        ReasonTone.UNKNOWN -> colors.muted to "Unknown"
        ReasonTone.NEUTRAL -> colors.muted to "Note"
        ReasonTone.GOOD -> colors.safe to "Good"
    }
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.size(12.dp))
        Column {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = colors.muted)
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
        liquidityUsd = 2_100.0,
        volume24hUsd = 40_000.0,
        poolCount = 1,
        oldestPoolCreatedAt = now.minusSeconds(5 * 3600),
    )
    ResultScreen(VerdictRules.judge(facts, now), {}, {})
}
