package app.sniff.seeker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.pressSquash
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.ui.theme.Biscuit

/**
 * The Biscuit "sticker" look: a 2dp outline and a solid edge underneath,
 * like a sticker lifted off the page.
 */
fun Modifier.sticker(
    fill: Color,
    outline: Color,
    radius: Dp,
    drop: Dp = 4.dp,
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .padding(bottom = drop)
        .drawBehind {
            drawRoundRect(
                color = outline,
                topLeft = Offset(0f, drop.toPx()),
                size = size,
                cornerRadius = CornerRadius(radius.toPx()),
            )
        }
        .clip(shape)
        .background(fill)
        .border(2.dp, outline, shape)
}

@Composable
fun StickerCard(
    modifier: Modifier = Modifier,
    fill: Color = Biscuit.colors.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .sticker(fill = fill, outline = Biscuit.colors.outline, radius = 24.dp)
            .padding(20.dp),
        content = content,
    )
}

@Composable
fun BiscuitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    /** The buzz this button gives when tapped. */
    haptic: HapticEvent = HapticEvent.TAP,
) {
    val colors = Biscuit.colors
    val fill = if (primary) colors.primary else colors.surface
    val label = if (primary) colors.onPrimary else colors.text
    val buzz = rememberHaptic()
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val fade = if (enabled) 1f else DISABLED_ALPHA
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressSquash(interactions),
    ) {
        // The sticker fades when the button is off. The label on a primary button does not,
        // so it stays readable on a dark page, where a faded label turns grey on dim blue.
        Box(
            Modifier
                .matchParentSize()
                .alpha(fade)
                .sticker(fill = fill, outline = colors.outline, radius = 16.dp, drop = DROP),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = DROP)
                .clip(shape)
                .clickable(
                    interactionSource = interactions,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                ) {
                    buzz(haptic)
                    onClick()
                }
                .defaultMinSize(minHeight = 52.dp)
                .padding(PaddingValues(horizontal = 20.dp, vertical = 12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (primary) label else label.copy(alpha = fade),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val DISABLED_ALPHA = 0.55f
private val DROP = 3.dp

/** A small rounded label, like "CONNECTED". */
@Composable
fun Chip(text: String, fill: Color, textColor: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = textColor,
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(1.5.dp, textColor.copy(alpha = 0.35f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
