package io.github.quietflow.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Crisp X-axis linear motor haptic feedback helper using predefined Android
 * VibrationEffects (respecting system touch-feedback settings), with View fallback.
 */
object HapticHelper {

    @Suppress("DEPRECATION")
    private fun isHapticEnabled(context: Context): Boolean {
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1,
            ) != 0
        }.getOrDefault(true)
    }

    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun tick(context: Context, view: View? = null) {
        if (!isHapticEnabled(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val vib = getVibrator(context)
            if (vib?.hasVibrator() == true) {
                runCatching {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    return
                }
            }
        }
        view?.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            },
        )
    }

    fun click(context: Context, view: View? = null) {
        if (!isHapticEnabled(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val vib = getVibrator(context)
            if (vib?.hasVibrator() == true) {
                runCatching {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                    return
                }
            }
        }
        view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun heavyClick(context: Context, view: View? = null) {
        if (!isHapticEnabled(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val vib = getVibrator(context)
            if (vib?.hasVibrator() == true) {
                runCatching {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                    return
                }
            }
        }
        view?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
