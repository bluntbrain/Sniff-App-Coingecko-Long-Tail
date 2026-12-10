package app.sniff.seeker.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Keeps a screen's content clear of everything the system draws over the app: the status
 * bar, the camera cutout, the navigation bar and the keyboard. The sizes come from the
 * phone's own window insets, never a fixed number, so it holds on any device, whether or
 * not the app is drawn edge to edge.
 *
 * Every screen except onboarding gets this from MainActivity. Onboarding is full-bleed and
 * pads its own text the same way.
 */
@Composable
fun Modifier.screenInsets(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing)
