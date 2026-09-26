package com.example.parcelfinder.ui.camera

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/** 只负责执行一次短震动；是否应震动由 FoundFeedbackController 决定。 */
class FoundHapticFeedback(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun pulse() {
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(
                    VibrationEffect.createOneShot(PULSE_DURATION_MS, VibrationEffect.DEFAULT_AMPLITUDE),
                )
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(PULSE_DURATION_MS)
            }
        } catch (exception: SecurityException) {
            Log.w(TAG, "Found haptic unavailable", exception)
        }
    }

    private companion object {
        const val TAG = "FoundHapticFeedback"
        const val PULSE_DURATION_MS = 45L
    }
}
