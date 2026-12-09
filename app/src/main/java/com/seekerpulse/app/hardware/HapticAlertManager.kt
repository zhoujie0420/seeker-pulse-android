package com.seekerpulse.app.hardware

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticAlertManager(private val context: Context) {

    fun triggerHighRiskPattern() {
        val vibrator = resolveVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val timings = longArrayOf(0L, 90L, 70L, 140L, 70L, 200L)
        val amplitudes = intArrayOf(0, 200, 0, 255, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    fun triggerWatchAlert() {
        val vibrator = resolveVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(VibrationEffect.createOneShot(85L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun triggerReceiptConfirmed() {
        val vibrator = resolveVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val timings = longArrayOf(0L, 35L, 45L, 55L)
        val amplitudes = intArrayOf(0, 140, 0, 210)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    @Suppress("DEPRECATION")
    private fun resolveVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
