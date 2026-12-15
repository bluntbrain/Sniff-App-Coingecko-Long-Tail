package app.sniff.seeker.feel

import android.provider.Settings
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos

/** The numbers behind the app's motion, in one place. */
object Motion {
    const val STAGGER_STEP_MS = 70
    const val STAGGER_MAX_STEPS = 6
    const val APPEAR_MS = 320
    const val WASH_MS = 600
    const val SHAKE_MS = 450
    const val BREATH_MS = 2600
    const val LOOP_FADE_MS = 150L
    const val PRESSED_SCALE = 0.96f

    /**
     * The phone's "remove animations" setting sets the animator duration scale to 0.
     * Then nothing in the app moves.
     */
    fun allowed(animatorDurationScale: Float): Boolean = animatorDurationScale > 0f

    /** How long card number [index] waits before it appears. Later cards share the last slot. */
    fun staggerDelayMs(index: Int): Int = index.coerceIn(0, STAGGER_MAX_STEPS) * STAGGER_STEP_MS

    /** One smooth wave per cycle, with each dot peaking a third of a cycle later. */
    fun dotPulse(phase: Float, index: Int): Float =
        (0.5 + 0.5 * cos(2 * PI * (phase - index / 3.0))).toFloat()
}

@Composable
fun motionAllowed(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Motion.allowed(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
    }
}

/** Pops in with a springy bounce the first time it is shown. */
@Composable
fun Modifier.bounceIn(): Modifier {
    if (!motionAllowed()) return this
    val scale = remember { Animatable(0.6f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(160))
    }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
    }
}

/** A slow, small grow and tilt, like breathing. */
@Composable
fun Modifier.breathing(): Modifier {
    if (!motionAllowed()) return this
    val transition = rememberInfiniteTransition(label = "breathing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(Motion.BREATH_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath",
    )
    return graphicsLayer {
        val scale = 1f + 0.035f * phase
        scaleX = scale
        scaleY = scale
        rotationZ = -1.2f + 2.4f * phase
    }
}

/** Squashes a little while pressed. */
@Composable
fun Modifier.pressSquash(interactions: InteractionSource): Modifier {
    if (!motionAllowed()) return this
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) Motion.PRESSED_SCALE else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Fades and slides up into place. Cards pass their position so they arrive one after another. */
@Composable
fun Modifier.appear(index: Int, slide: Dp = 24.dp): Modifier {
    if (!motionAllowed()) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(Motion.staggerDelayMs(index).toLong())
        progress.animateTo(1f, tween(Motion.APPEAR_MS, easing = FastOutSlowInEasing))
    }
    val slidePx = with(LocalDensity.current) { slide.toPx() }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * slidePx
    }
}

/** A short side to side shake, once, when [on] is true. */
@Composable
fun Modifier.shake(on: Boolean): Modifier {
    if (!on || !motionAllowed()) return this
    val offset = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((Motion.APPEAR_MS + 80).toLong())
        offset.animateTo(
            0f,
            keyframes {
                durationMillis = Motion.SHAKE_MS
                -1f at 60
                1f at 140
                -0.7f at 220
                0.7f at 300
                -0.3f at 380
            },
        )
    }
    val reach = with(LocalDensity.current) { 10.dp.toPx() }
    return graphicsLayer { translationX = offset.value * reach }
}

/** Washes from [from] to [to] once, for the verdict card's colour. */
@Composable
fun washColor(from: Color, to: Color): Color {
    if (!motionAllowed()) return to
    val color = remember(to) { ColorAnimatable(from) }
    LaunchedEffect(to) {
        delay(150)
        color.animateTo(to, tween(Motion.WASH_MS))
    }
    return color.value
}

/** Three dots that pulse one after another while something loads. */
@Composable
fun LoadingDots(color: Color, modifier: Modifier = Modifier) {
    val phase = if (motionAllowed()) {
        val transition = rememberInfiniteTransition(label = "dots")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "dot",
        )
    } else {
        null
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            Box(
                Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        if (phase != null) {
                            val pulse = Motion.dotPulse(phase.value, i)
                            scaleX = 0.9f + 0.25f * pulse
                            scaleY = scaleX
                            translationY = -2.dp.toPx() * pulse
                            alpha = 0.35f + 0.65f * pulse
                        }
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
