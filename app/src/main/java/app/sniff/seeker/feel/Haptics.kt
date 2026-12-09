package app.sniff.seeker.feel

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Plays the buzzes from [HapticMap]. It does nothing, quietly, when the phone has no
 * vibrator, when the user has switched touch feedback off in the phone's settings, or
 * when anything goes wrong.
 */
object Haptics {
    /** A master switch for the whole app. There is no settings screen yet, so nothing changes it. */
    @Volatile
    var enabled: Boolean = true

    fun play(context: Context, event: HapticEvent) {
        if (!enabled) return
        try {
            val vibrator = vibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val effect = effect(HapticMap.pattern(event), vibrator.hasAmplitudeControl())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Marked as touch feedback, so the phone applies the user's own setting for it.
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else if (touchFeedbackOn(context)) {
                vibrator.vibrate(effect)
            }
        } catch (e: Exception) {
            // A buzz is never worth a crash.
        }
    }

    private fun effect(pattern: HapticPattern, amplitudeControl: Boolean): VibrationEffect {
        val timings = pattern.timingsMs.toLongArray()
        return if (amplitudeControl) {
            VibrationEffect.createWaveform(timings, pattern.amplitudes.toIntArray(), -1)
        } else {
            // On/off only: a leading 0 makes the first step a buzz, then pause, buzz, ...
            VibrationEffect.createWaveform(longArrayOf(0) + timings, -1)
        }
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    @Suppress("DEPRECATION")
    private fun touchFeedbackOn(context: Context): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
}

/** A function that plays a buzz, for use inside composables. */
@Composable
fun rememberHaptic(): (HapticEvent) -> Unit {
    val context = LocalContext.current.applicationContext
    return remember(context) { { event -> Haptics.play(context, event) } }
}
