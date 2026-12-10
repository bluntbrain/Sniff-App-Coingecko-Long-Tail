package app.sniff.seeker.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.sniff.seeker.R
import app.sniff.seeker.feel.HapticEvent
import app.sniff.seeker.feel.Onboarding
import app.sniff.seeker.feel.motionAllowed
import app.sniff.seeker.feel.rememberHaptic
import app.sniff.seeker.ui.theme.Biscuit
import app.sniff.seeker.ui.theme.SniffTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private val ART = listOf(R.drawable.onboarding_1, R.drawable.onboarding_2, R.drawable.onboarding_3)

/** Three first-run slides. [onDone] runs for both Skip and Get started. */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Biscuit.colors
    val slides = Onboarding.SLIDES
    val pager = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val moving = motionAllowed()
    val last = pager.currentPage == slides.lastIndex

    // A small tick each time the page changes, by swipe or by button.
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.drop(1).collect { haptic(HapticEvent.SEGMENT) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            Box(Modifier.fillMaxSize()) {
                // The art is 9:16. It fills the width from the top edge, so a taller phone
                // never cuts its sides. Any gap left below is under the scrim.
                Image(
                    painter = painterResource(ART[page]),
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
                // Bottom scrim in the screen colour: clear over the art, solid under the words.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to colors.bg.copy(alpha = 0f),
                                Onboarding.SCRIM_START to colors.bg.copy(alpha = 0f),
                                Onboarding.SCRIM_SOLID to colors.bg.copy(alpha = 0.94f),
                                1f to colors.bg,
                            ),
                        ),
                )
                Text(
                    text = slides[page],
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .widthIn(max = 440.dp)
                        .padding(start = 24.dp, end = 24.dp, bottom = CONTROLS_HEIGHT)
                        .semantics { heading() },
                )
            }
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            if (!last) PillButton("Skip", onClick = onDone)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 440.dp)
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics {
                    contentDescription = "Page ${pager.currentPage + 1} of ${slides.size}"
                },
            ) {
                repeat(slides.size) { i ->
                    val width by animateDpAsState(
                        targetValue = if (i == pager.currentPage) 28.dp else 10.dp,
                        animationSpec = if (moving) spring() else snap(),
                        label = "dot",
                    )
                    Box(
                        Modifier
                            .height(10.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(if (i == pager.currentPage) colors.primary else colors.text.copy(alpha = 0.3f)),
                    )
                }
            }

            if (last) {
                BiscuitButton("Get started", onClick = onDone, haptic = HapticEvent.CONFIRM)
            } else {
                BiscuitButton(
                    "Next",
                    onClick = {
                        scope.launch {
                            val next = pager.currentPage + 1
                            if (moving) pager.animateScrollToPage(next) else pager.scrollToPage(next)
                        }
                    },
                )
            }
        }
    }
}

/** Room kept under the words for the page dots and the button. */
private val CONTROLS_HEIGHT = 132.dp

@Preview(name = "Onboarding")
@Composable
private fun OnboardingPreview() = SniffTheme(darkTheme = false) {
    OnboardingScreen(onDone = {})
}

@Preview(name = "Onboarding dark")
@Composable
private fun OnboardingDarkPreview() = SniffTheme(darkTheme = true) {
    OnboardingScreen(onDone = {})
}
