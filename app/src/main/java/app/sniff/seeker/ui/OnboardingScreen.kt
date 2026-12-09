package app.sniff.seeker.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!last) PillButton("Skip", onClick = onDone)
            }

            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    val shape = RoundedCornerShape(28.dp)
                    Image(
                        painter = painterResource(ART[page]),
                        contentDescription = null,
                        // The art is tall with empty space above and below. Show the middle.
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(shape)
                            .border(2.dp, colors.outline, shape),
                    )
                    Text(
                        text = slides[page],
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }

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
                            .background(if (i == pager.currentPage) colors.primary else colors.outline.copy(alpha = 0.3f)),
                    )
                }
            }

            Box(Modifier.padding(horizontal = 20.dp)) {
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
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Preview(name = "Onboarding")
@Composable
private fun OnboardingPreview() = SniffTheme(darkTheme = false) {
    OnboardingScreen(onDone = {})
}
