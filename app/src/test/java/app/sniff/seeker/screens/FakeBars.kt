package app.sniff.seeker.screens

import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** Gives a window the insets a real phone would: a status bar, a camera cutout and a navigation bar. */
object FakeBars {
    fun apply(decor: View, statusDp: Int, cutoutDp: Int, navigationDp: Int, density: Float) {
        fun px(dp: Int) = (dp * density).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(statusDp), 0, 0))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(0, px(cutoutDp), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(navigationDp)))
            .build()
        ViewCompat.dispatchApplyWindowInsets(decor, insets)
    }
}
