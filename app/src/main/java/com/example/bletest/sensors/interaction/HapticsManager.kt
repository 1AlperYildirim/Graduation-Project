package com.example.bletest.sensors.interaction

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticsManager(context: Context) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    enum class ObstacleWarning { Close, Medium, Far, Clear }
    enum class TurnDirection { Left, Right, Straight }

    fun triggerObstacleWarning(warning: ObstacleWarning) {
        val pattern = when (warning) {
            ObstacleWarning.Close -> longArrayOf(0, 100, 50, 100) // Double buzz
            ObstacleWarning.Medium -> longArrayOf(0, 150)         // Medium buzz
            ObstacleWarning.Far -> longArrayOf(0, 50)             // Gentle buzz
            ObstacleWarning.Clear -> return
        }
        playPattern(pattern)
    }

    fun triggerTurnGuidance(direction: TurnDirection) {
        val pattern = when (direction) {
            TurnDirection.Left -> longArrayOf(0, 100)             // 1 buzz
            TurnDirection.Right -> longArrayOf(0, 100, 100, 100)  // 2 buzzes
            TurnDirection.Straight -> return
        }
        playPattern(pattern)
    }

    private fun playPattern(pattern: LongArray) {
        if (!vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, -1)
        }
    }
}