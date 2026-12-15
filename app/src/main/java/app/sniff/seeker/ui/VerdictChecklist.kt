package app.sniff.seeker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sniff.seeker.check.Reason
import app.sniff.seeker.check.ReasonTone
import app.sniff.seeker.ui.theme.Biscuit

// Only decorate the original words. The check results and their order come from VerdictRules.
private val highlights = Regex(
    """\b\d+ of \d+ checks\b|\b\d+ (?:red flags?|cautions?)\b|\bNo red flags\b|""" +
        """(?:under )?\$\d+(?:\.\d+)?[KMB]?|(?:under )?\d+(?:\.\d+)?%|#\d+|""" +
        """\b(?:less than an hour|\d+ (?:minutes?|hours?|days?|months?|years?)) ago\b|""" +
        """\b(?:Not run|No source|Waived|no contract check ran|no trading pool|no way to sell it|""" +
        """a honeypot|no honeypot result|no mint or freeze data|can still mint new tokens|""" +
        """can still freeze|nobody can mint|nobody can freeze|no price crash|has delisted|""" +
        """different coin|no holder list|no market cap|no supply history|no exchange tickers|""" +
        """none of the liquidity in its main pool is locked|more than one pool|one pool|thin trading)\b""",
    RegexOption.IGNORE_CASE,
)

internal fun emphasizeEvidence(text: String, ink: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val emphasis = SpanStyle(color = ink, fontWeight = FontWeight.ExtraBold)
    highlights.findAll(text).forEach { match ->
        addStyle(emphasis, match.range.first, match.range.last + 1)
    }
}

@Composable
internal fun VerdictChecklist(reasons: List<Reason>) {
    val colors = Biscuit.colors
    val type = MaterialTheme.typography
    // A missing data source is a disclosure, not an extra check in the denominator.
    val groups = remember(reasons) { reasons.filterNot { it.tone == ReasonTone.NO_SOURCE }.groupBy { it.tone } }
    var nextNumber = 1
    for ((tone, checks) in groups) {
        val label = when (tone) {
            ReasonTone.BAD -> if (checks.size == 1) "Red flag" else "Red flags"
            ReasonTone.WARN -> if (checks.size == 1) "Caution" else "Cautions"
            ReasonTone.WAIVED -> "Waived · not counted"
            ReasonTone.UNKNOWN -> "Not run"
            ReasonTone.NEUTRAL -> "Notes"
            ReasonTone.GOOD -> "Passed"
            ReasonTone.NO_SOURCE -> continue
        }
        val accent = when (tone) {
            ReasonTone.BAD -> colors.dangerText
            ReasonTone.WARN, ReasonTone.UNKNOWN -> colors.carefulText
            ReasonTone.GOOD -> colors.safeText
            else -> colors.muted
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "$label  ·  ${checks.size}", style = type.titleMedium, color = accent,
                modifier = Modifier.semantics { heading() },
            )
            HorizontalDivider(Modifier.weight(1f), color = accent.copy(alpha = 0.28f))
        }
        val numberWidth = with(LocalDensity.current) { 24.sp.toDp() }
        checks.forEachIndexed { index, reason ->
            val number = nextNumber + index
            if (index > 0) HorizontalDivider(color = colors.muted.copy(alpha = 0.15f))
            Row(
                Modifier.fillMaxWidth().padding(vertical = 9.dp)
                    .semantics(mergeDescendants = true) { stateDescription = label },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    "$number.", style = type.titleMedium, color = colors.muted,
                    modifier = Modifier.width(numberWidth), textAlign = TextAlign.End,
                )
                val ink = if (tone == ReasonTone.BAD) accent else colors.text
                Text(
                    remember(reason.text, ink) { emphasizeEvidence(reason.text, ink) },
                    style = type.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = colors.text.copy(alpha = 0.84f),
                    modifier = Modifier.weight(1f),
                )
                CheckIcon(tone)
            }
        }
        nextNumber += checks.size
    }

    reasons.filter { it.tone == ReasonTone.NO_SOURCE }.forEach { reason ->
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().background(colors.carefulSoft, RoundedCornerShape(14.dp)).padding(12.dp),
        ) {
            Text("No source", style = type.titleMedium, color = colors.carefulText)
            Spacer(Modifier.height(4.dp))
            Text(reason.text, style = type.bodySmall, color = colors.text)
        }
    }
}

/** Distinct silhouettes keep missing evidence, cautions and failures legible without colour. */
@Composable
private fun CheckIcon(tone: ReasonTone) {
    val colors = Biscuit.colors
    val (fill, ink) = when (tone) {
        ReasonTone.GOOD -> colors.safeSoft to colors.safeText
        ReasonTone.BAD -> colors.dangerSoft to colors.dangerText
        ReasonTone.WARN, ReasonTone.UNKNOWN, ReasonTone.NO_SOURCE -> colors.carefulSoft to colors.carefulText
        else -> colors.surface2 to colors.muted
    }
    Canvas(Modifier.size(22.dp).background(fill, RoundedCornerShape(7.dp)).padding(3.dp)) {
        val u = size.width / 16f
        fun line(x: Float, y: Float, endX: Float, endY: Float, width: Float = 2f) {
            drawLine(ink, Offset(x * u, y * u), Offset(endX * u, endY * u), width * u, cap = StrokeCap.Round)
        }
        when (tone) {
            ReasonTone.GOOD -> {
                line(2.5f, 8f, 6.2f, 11.7f, 2.6f)
                line(6.2f, 11.7f, 13.6f, 4.3f, 2.6f)
            }
            ReasonTone.BAD -> {
                line(4f, 2f, 4f, 14f)
                drawPath(Path().apply {
                    moveTo(4 * u, 2 * u)
                    lineTo(14 * u, 2 * u)
                    lineTo(11 * u, 6 * u)
                    lineTo(14 * u, 10 * u)
                    lineTo(4 * u, 10 * u)
                    close()
                }, ink)
            }
            ReasonTone.WARN -> {
                drawPath(Path().apply {
                    moveTo(8 * u, 1.5f * u)
                    lineTo(15 * u, 14 * u)
                    lineTo(u, 14 * u)
                    close()
                }, ink, style = Stroke(1.7f * u, join = StrokeJoin.Round))
                line(8f, 6.1f, 8f, 9f, 1.6f)
                drawCircle(ink, u, Offset(8 * u, 11.5f * u))
            }
            ReasonTone.UNKNOWN, ReasonTone.NO_SOURCE -> line(3.5f, 8f, 12.5f, 8f, 2.6f)
            ReasonTone.WAIVED -> line(4f, 13f, 12f, 3f)
            ReasonTone.NEUTRAL -> {
                drawCircle(ink, 1.2f * u, Offset(8 * u, 3 * u))
                line(8f, 7f, 8f, 13f)
            }
        }
    }
}
