package app.sniff.seeker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sniff.seeker.check.CheckProblemKind
import app.sniff.seeker.check.Verdict
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.wallet.WalletBusy
import app.sniff.seeker.wallet.WalletMessages
import app.sniff.seeker.wallet.WalletScan
import app.sniff.seeker.wallet.WalletToken
import app.sniff.seeker.wallet.WalletUiState
import com.funkatronics.encoders.Base58
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
internal fun WalletScreen(
    wallet: WalletUiState,
    scan: WalletScan,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onPrioritize: (String) -> Unit,
    onOpenAttribution: () -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier,
    mascot: @Composable () -> Unit,
    problem: @Composable () -> Unit,
) {
    val colors = Biscuit.colors
    val type = MaterialTheme.typography
    val list = rememberLazyListState()
    var filter by rememberSaveable(wallet.address) { mutableStateOf<Verdict?>(null) }
    var selected by rememberSaveable(wallet.address) { mutableStateOf<String?>(null) }
    val token = scan.tokens.find { it.mint == selected }
    if (token != null) {
        val close = { selected = null }
        BackHandler(onBack = close)
        if (token.report != null) {
            ResultScreen(
                report = token.report,
                onBack = close,
                onOpenAttribution = onOpenAttribution,
                onOpenLink = onOpenLink,
                backLabel = "Back to wallet",
                modifier = modifier,
            )
        } else {
            Column(
                modifier.fillMaxSize().background(colors.bg).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PillButton("Back", onClick = close)
                Text(token.problem?.title ?: "Checking this token", style = type.headlineSmall, color = colors.text)
                StickerCard {
                    Text(token.holding.amount.stripTrailingZeros().toPlainString(), style = type.titleLarge, color = colors.text)
                    SelectionContainer { Text(token.mint, style = type.bodySmall, color = colors.muted) }
                    Spacer(Modifier.height(16.dp))
                    Text(token.problem?.body ?: scan.progressText(token.mint), color = colors.text, style = type.bodyMedium)
                    if (token.problem != null) {
                        Spacer(Modifier.height(16.dp))
                        BiscuitButton("Try again", onClick = { onPrioritize(token.mint) })
                    } else {
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primary)
                    }
                }
                Attribution(onOpenAttribution)
            }
        }
        return
    }

    Box(modifier.fillMaxSize().background(colors.bg), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = list,
            modifier = Modifier.widthIn(max = 440.dp).fillMaxSize().padding(horizontal = 20.dp).testTag("wallet-list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton("Back", onClick = onBack)
                    TextButton(onClick = onDisconnect, enabled = !wallet.isBusy) {
                        Text("Disconnect", color = colors.muted, style = type.titleMedium)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val headline = when {
                            wallet.busy == WalletBusy.SIGNING -> "Waiting for wallet…"
                            wallet.busy == WalletBusy.DISCONNECTING -> "Disconnecting…"
                            wallet.signedIn && wallet.problem != null -> "Still signed in"
                            wallet.signedIn -> "You're signed in"
                            else -> "Wallet connected"
                        }
                        Text(headline, color = colors.text, style = type.headlineSmall)
                        Text(WalletMessages.shortAddress(wallet.address.orEmpty(), 6), style = type.bodyMedium, color = colors.muted)
                        Text(
                            scan.sol?.let { "${formatBalance(it)} SOL" } ?: if (scan.loading) "Reading balance…" else "SOL unavailable",
                            color = colors.text, style = type.titleLarge,
                        )
                    }
                    mascot()
                }
                if (wallet.problem != null) {
                    if (wallet.signedIn) Text("Your previous sign-in is still active.", color = colors.muted, style = type.bodySmall)
                    problem()
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onSignIn, enabled = !wallet.isBusy) {
                        Text(if (wallet.signedIn) "Sign again" else "Sign in with wallet", color = colors.primary, style = type.titleMedium)
                    }
                    Text(
                        wallet.signature?.let { "Signature  " + WalletMessages.shortAddress(Base58.encodeToString(it)) }
                            ?: "Optional for scans",
                        color = colors.muted, style = type.bodySmall, modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                ScanSummary(
                    scan, filter,
                    onFilter = { filter = if (filter == it) null else it },
                    onRefresh = { filter = null; onRefresh() },
                )
            }
            if (scan.missingPrograms > 0) {
                item {
                    Text(
                        if (scan.missingPrograms == 2) "Couldn’t read your tokens. Check your connection and refresh."
                        else "Partial list. One Solana token program didn’t respond. Refresh to try again.",
                        color = colors.carefulText, style = type.bodyMedium,
                    )
                }
            }
            if (scan.tokens.isNotEmpty()) {
                item {
                    if (filter == null) {
                        Text("Your tokens", color = colors.text, style = type.titleLarge)
                        Text("Tap a token for details or to check it next.", style = type.bodySmall, color = colors.muted)
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Filtered tokens", color = colors.text, style = type.titleLarge)
                            TextButton(onClick = { filter = null }) { Text("Show all", color = colors.primary, style = type.titleMedium) }
                        }
                    }
                }
                items(scan.tokens.filter { filter == null || it.verdict == filter }, key = { it.mint }) { row ->
                    HoldingRow(row, scan.active == row.mint) {
                        selected = row.mint
                        if (row.pending) onPrioritize(row.mint)
                    }
                }
            }
            item {
                Text("SOL is the network’s native currency. Sniff checks token mints separately.", style = type.bodySmall, color = colors.muted)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Attribution(onOpenAttribution) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private fun WalletScan.progressText(selected: String? = null): String = when {
    waitSeconds > 0 -> "Rate limit · resuming in ${waitSeconds}s"
    selected != null && active != selected -> "This token is next in line."
    else -> "Checking token data on CoinGecko…"
}

@Composable
private fun ScanSummary(scan: WalletScan, filter: Verdict?, onFilter: (Verdict) -> Unit, onRefresh: () -> Unit) {
    val colors = Biscuit.colors
    val type = MaterialTheme.typography
    val total = scan.tokens.size
    val done = scan.finished
    val pass = scan.tokens.count { it.verdict == Verdict.PASS }
    val caution = scan.tokens.count { it.verdict == Verdict.CAUTION }
    val danger = scan.tokens.count { it.verdict == Verdict.DANGER }
    val unknown = done - pass - caution - danger
    Column(Modifier.fillMaxWidth().sticker(colors.surface, colors.outline, 22.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    scan.loading -> "Reading wallet…"
                    total == 0 && scan.missingPrograms > 0 -> "Wallet scan"
                    total == 0 -> "No tokens yet"
                    done < total -> "Scanning · $done of $total"
                    total == 1 -> "1 token"
                    else -> "$total tokens"
                },
                modifier = Modifier.weight(1f), style = type.titleLarge, color = colors.text,
            )
            if (!scan.loading) {
                TextButton(onClick = onRefresh) { Text("Refresh", style = type.titleMedium, color = colors.primary) }
            }
        }
        if (scan.loading) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.surface2)
        } else if (total > 0) {
            if (done < total) {
                LinearProgressIndicator(
                    progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth(),
                    color = colors.primary, trackColor = colors.surface2,
                )
                Spacer(Modifier.height(6.dp))
                Text(scan.progressText(), style = type.bodySmall, color = colors.muted)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable
                fun Count(verdict: Verdict, label: String, count: Int, fill: Color, ink: Color) {
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(fill)
                            .then(if (filter == verdict) Modifier.border(2.dp, ink, shape) else Modifier)
                            .selectable(filter == verdict, enabled = count > 0, role = Role.Button) { onFilter(verdict) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(count.toString(), color = ink, style = type.headlineSmall)
                        Text(label, color = ink, style = type.bodySmall)
                    }
                }
                Count(Verdict.DANGER, "Danger", danger, colors.dangerSoft, colors.dangerText)
                Count(Verdict.CAUTION, "Caution", caution, colors.carefulSoft, colors.carefulText)
                Count(Verdict.PASS, "Pass", pass, colors.safeSoft, colors.safeText)
            }
            if (unknown > 0) {
                Spacer(Modifier.height(8.dp))
                Text("$unknown without a verdict", color = colors.muted, style = type.bodySmall)
            }
        } else if (scan.missingPrograms == 0) {
            Text("No positive token balances on Solana.", style = type.bodyMedium, color = colors.muted)
        }
    }
}

@Composable
private fun HoldingRow(row: WalletToken, active: Boolean, onClick: () -> Unit) {
    val colors = Biscuit.colors
    val type = MaterialTheme.typography
    val report = row.report
    val mint = WalletMessages.shortAddress(row.mint)
    val symbol = report?.facts?.symbol?.takeIf { it.isNotBlank() }
    val name = symbol ?: report?.facts?.name?.takeIf { it.isNotBlank() }
    Row(
        modifier = Modifier.fillMaxWidth()
            .sticker(colors.surface, colors.outline, radius = 18.dp, drop = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 84.dp).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        TokenImage(report?.facts?.imageUrl, name ?: row.mint, size = 38.dp)
        Column(Modifier.weight(1f)) {
            Text(name ?: mint, style = type.titleMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatBalance(row.holding.amount), style = type.bodyMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (name != null) Text(mint, style = type.bodySmall, color = colors.muted, maxLines = 1)
        }
        when {
            row.verdict == Verdict.DANGER -> Chip("Danger", colors.dangerSoft, colors.dangerText)
            report?.enoughData == false || row.problem?.kind == CheckProblemKind.NOT_FOUND ->
                Chip("No data", colors.surface2, colors.muted)
            row.verdict == Verdict.CAUTION -> Chip("Caution", colors.carefulSoft, colors.carefulText)
            row.verdict == Verdict.PASS -> Chip("✓ Pass", colors.safeSoft, colors.safeText)
            row.problem != null -> Chip("Retry", colors.surface2, colors.muted)
            active -> Chip("Checking", colors.surface2, colors.text)
            else -> Chip("Queued", colors.surface2, colors.muted)
        }
        Text("›", style = type.headlineSmall, color = colors.muted)
    }
}

internal fun formatBalance(amount: BigDecimal): String {
    val pattern = if (amount.signum() != 0 && (amount < BigDecimal("0.000001") || amount >= BigDecimal("1000000000000"))) {
        "0.#####E0"
    } else {
        "#,##0.######"
    }
    return DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.US)).format(amount)
}
