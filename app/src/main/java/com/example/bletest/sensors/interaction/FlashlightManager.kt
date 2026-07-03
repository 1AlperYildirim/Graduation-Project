package com.example.bletest.sensors.interaction

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*

// ============================================================================
// FlashlightManager — Torch API via CameraManager
// ============================================================================

/**
 * Manages the device torch for visual SOS beacon.
 * Mirrors iOS AVCaptureDevice torch usage.
 * Automatically strobes S-O-S in Morse code when triggered.
 *
 * Required permission: CAMERA
 */
class FlashlightManager(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val cameraId      = getBackCameraId()

    var isOn         by mutableStateOf(false)
        private set
    var isAvailable  by mutableStateOf(cameraId != null)
        private set
    var statusDetail by mutableStateOf("Ready")
        private set

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var sosJob: Job? = null

    // -----------------------------------------------------------------------
    // Basic on/off
    // -----------------------------------------------------------------------

    fun turnOn() {
        val id = cameraId ?: return
        try {
            cameraManager.setTorchMode(id, true)
            isOn         = true
            statusDetail = "Torch ON"
            Log.i(TAG, "Torch ON")
        } catch (e: Exception) { Log.e(TAG, "Torch ON failed: ${e.message}") }
    }

    fun turnOff() {
        val id = cameraId ?: return
        try {
            cameraManager.setTorchMode(id, false)
            isOn         = false
            statusDetail = "Torch OFF"
            Log.i(TAG, "Torch OFF")
        } catch (e: Exception) { Log.e(TAG, "Torch OFF failed: ${e.message}") }
    }

    fun toggle() { if (isOn) turnOff() else turnOn() }

    // -----------------------------------------------------------------------
    // SOS Morse code strobe: • • •  — — —  • • •
    // -----------------------------------------------------------------------

    /**
     * Emit the international SOS Morse pattern continuously until [stopSOS] is called.
     * dot=200ms  dash=600ms  symbol gap=200ms  letter gap=600ms  word gap=1400ms
     */
    fun startSOS() {
        sosJob?.cancel()
        statusDetail = "SOS strobe active"
        sosJob = scope.launch {
            while (isActive) {
                // S: •••
                repeat(3) { dot(); delay(SYMBOL_GAP) }
                delay(LETTER_GAP)
                // O: —————
                repeat(3) { dash(); delay(SYMBOL_GAP) }
                delay(LETTER_GAP)
                // S: •••
                repeat(3) { dot(); delay(SYMBOL_GAP) }
                delay(WORD_GAP)
            }
        }
        Log.i(TAG, "SOS strobe started")
    }

    fun stopSOS() {
        sosJob?.cancel()
        sosJob = null
        turnOff()
        statusDetail = "Ready"
        Log.i(TAG, "SOS strobe stopped")
    }

    // -----------------------------------------------------------------------
    // Private helpers
    // -----------------------------------------------------------------------

    private suspend fun dot() {
        turnOn(); delay(DOT_MS); turnOff()
    }
    private suspend fun dash() {
        turnOn(); delay(DASH_MS); turnOff()
    }

    private fun getBackCameraId(): String? =
        try {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (_: Exception) { null }

    private companion object {
        const val TAG         = "FlashlightManager"
        const val DOT_MS      = 200L
        const val DASH_MS     = 600L
        const val SYMBOL_GAP  = 200L
        const val LETTER_GAP  = 600L
        const val WORD_GAP    = 1_400L
    }
}

// ============================================================================
// MicrophoneManager — AudioRecord-based microphone capture
// ============================================================================

/**
 * Manages continuous microphone capture using AudioRecord.
 * Provides raw PCM buffers to be consumed by acoustic analysis classes
 * (AcousticSonarManager, AudioTriangulationManager).
 *
 * Required permission: RECORD_AUDIO
 */
class MicrophoneManager(private val context: Context) {

    var isRecording  by mutableStateOf(false)
        private set
    var statusDetail by mutableStateOf("Idle")
        private set

    private var audioRecord    : AudioRecord? = null
    private var audioTrack     : AudioTrack?  = null   // for chirp playback
    private val scope           = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var captureJob      : Job? = null

    val SAMPLE_RATE      = 48_000
    val CHANNEL_IN       = AudioFormat.CHANNEL_IN_MONO
    val ENCODING         = AudioFormat.ENCODING_PCM_FLOAT
    val BUFFER_FRAMES    = 2048

    // Callbacks set by consumers (AcousticSonarManager etc.)
    var onBuffer: ((FloatArray, Int /*frames*/, Double /*sampleRate*/) -> Unit)? = null

    // -----------------------------------------------------------------------

    fun startCapture() {
        if (isRecording) return
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING)
        val bufSize = maxOf(minBuf, BUFFER_FRAMES * 4)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_IN, ENCODING, bufSize
        )
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            statusDetail = "Microphone unavailable"
            Log.e(TAG, "AudioRecord initialization failed")
            return
        }

        audioRecord?.startRecording()
        isRecording  = true
        statusDetail = "Recording at $SAMPLE_RATE Hz"
        Log.i(TAG, "Microphone capture started")

        captureJob = scope.launch {
            val buf = FloatArray(BUFFER_FRAMES)
            while (isActive) {
                val read = audioRecord?.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING) ?: break
                if (read > 0) onBuffer?.invoke(buf, read, SAMPLE_RATE.toDouble())
            }
        }
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord  = null
        isRecording  = false
        statusDetail = "Idle"
        Log.i(TAG, "Microphone capture stopped")
    }

    // -----------------------------------------------------------------------
    // Chirp playback (for AcousticSonarManager FMCW)
    // -----------------------------------------------------------------------

    /**
     * Play a looping FMCW chirp (18–22 kHz) from the speaker.
     * Used by AcousticSonarManager for sonar ranging.
     */
    fun startChirpPlayback(startHz: Double = 18_000.0, endHz: Double = 22_000.0, durationSec: Double = 0.25) {
        stopChirpPlayback()
        val frameCount = (SAMPLE_RATE * durationSec).toInt()
        val buf        = FloatArray(frameCount)
        val sweepRate  = (endHz - startHz) / durationSec
        for (i in 0 until frameCount) {
            val t     = i.toDouble() / SAMPLE_RATE
            val phase = 2.0 * Math.PI * (startHz * t + 0.5 * sweepRate * t * t)
            buf[i]    = (0.1 * Math.sin(phase)).toFloat()
        }

        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, ENCODING)
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(ENCODING).build())
            .setBufferSizeInBytes(maxOf(minBuf, buf.size * 4))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack?.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
        audioTrack?.setLoopPoints(0, frameCount - 1, -1) // loop forever
        audioTrack?.play()
        Log.i(TAG, "FMCW chirp playback started")
    }

    fun stopChirpPlayback() {
        audioTrack?.stop()
        audioTrack?.release()
        audioTrack = null
        Log.i(TAG, "FMCW chirp playback stopped")
    }

    private companion object { const val TAG = "MicrophoneManager" }
}

// ============================================================================
// ScreenManager — Display brightness / keep-awake control
// ============================================================================

/**
 * Manages screen brightness and keep-awake for navigation / emergency display.
 * Mirrors iOS UIScreen / UIApplication idle timer usage.
 */
class ScreenManager(private val context: Context) {

    var statusDetail by mutableStateOf("Default brightness")
        private set

    /**
     * Request maximum brightness on the given Window (call from Activity).
     * Keeps screen on for navigation / SOS mode.
     */
    fun setMaxBrightness(window: android.view.Window) {
        val params = window.attributes
        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        window.attributes = params
        statusDetail = "Max brightness — screen always on"
        Log.i(TAG, "Screen set to max brightness")
    }

    /**
     * Restore system-controlled brightness and allow screen to sleep.
     */
    fun restoreDefaultBrightness(window: android.view.Window) {
        val params = window.attributes
        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
        window.attributes = params
        statusDetail = "Default brightness"
        Log.i(TAG, "Screen brightness restored")
    }

    /**
     * Set an explicit fractional brightness [0.0, 1.0] on the given Window.
     */
    fun setBrightness(window: android.view.Window, level: Float) {
        val params = window.attributes
        params.screenBrightness = level.coerceIn(0f, 1f)
        window.attributes = params
        statusDetail = "Brightness ${(level * 100).toInt()}%"
    }

    /**
     * Add / remove FLAG_KEEP_SCREEN_ON without changing brightness.
     */
    fun setKeepScreenOn(window: android.view.Window, enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        statusDetail = if (enabled) "Screen always on" else "Screen timeout restored"
        Log.i(TAG, "keepScreenOn=$enabled")
    }

    private companion object { const val TAG = "ScreenManager" }
}