package com.example.ime

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Low-latency haptic feedback helper designed to fire immediately on key touch-down.
 * Caches VibrationEffect & VibrationAttributes once to avoid per-keystroke allocations or binder lag.
 */
class KeyboardHapticHelper(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val hasHardwareVibrator: Boolean = runCatching {
        vibrator?.hasVibrator() == true
    }.getOrDefault(false)

    private val keyTickEffect: VibrationEffect? = run {
        val vib = vibrator
        if (hasHardwareVibrator && vib != null) {
            val supportsPredefinedTick = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && runCatching {
                vib.areAllEffectsSupported(VibrationEffect.EFFECT_TICK) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
            }.getOrDefault(false)

            if (supportsPredefinedTick && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            } else {
                val amplitude = if (vib.hasAmplitudeControl()) 135 else VibrationEffect.DEFAULT_AMPLITUDE
                VibrationEffect.createOneShot(9L, amplitude)
            }
        } else {
            null
        }
    }

    private val touchAttributes: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_TOUCH)
            .build()
    } else {
        null
    }

    fun triggerKeyDown(view: View) {
        val vib = vibrator
        val effect = keyTickEffect
        if (hasHardwareVibrator && vib != null && effect != null) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touchAttributes is VibrationAttributes) {
                    vib.vibrate(effect, touchAttributes)
                } else {
                    vib.vibrate(effect)
                }
                return
            }
        }
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.KEYBOARD_PRESS
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(constant, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }
}
