package app.sniff.seeker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/** Sniff's look: the Biscuit palette, light or dark to match the phone. */
@Composable
fun SniffTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val biscuit = if (darkTheme) BiscuitDark else BiscuitLight
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = biscuit.primary,
            onPrimary = biscuit.onPrimary,
            background = biscuit.bg,
            onBackground = biscuit.text,
            surface = biscuit.surface,
            onSurface = biscuit.text,
            surfaceVariant = biscuit.surface2,
            onSurfaceVariant = biscuit.muted,
            error = biscuit.danger,
            outline = biscuit.outline,
        )
    } else {
        lightColorScheme(
            primary = biscuit.primary,
            onPrimary = biscuit.onPrimary,
            background = biscuit.bg,
            onBackground = biscuit.text,
            surface = biscuit.surface,
            onSurface = biscuit.text,
            surfaceVariant = biscuit.surface2,
            onSurfaceVariant = biscuit.muted,
            error = biscuit.danger,
            outline = biscuit.outline,
        )
    }

    CompositionLocalProvider(LocalBiscuitColors provides biscuit) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}

object Biscuit {
    val colors: BiscuitColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBiscuitColors.current
}
