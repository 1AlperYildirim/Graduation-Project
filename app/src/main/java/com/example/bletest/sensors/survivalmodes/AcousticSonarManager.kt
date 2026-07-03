package com.example.bletest.sensors.survivalmodes

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.AudioAttributes
import android.media.MediaRecorder
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * Acoustic Sonar — Breathing Detector (FMCW / Goertzel)
 *
 * Emits an inaudible FMCW chirp (18–22 kHz) and analyses the reflected signal.
 * Detects rhythmic phase shifts (0.1–0.5 Hz) = chest wall displacement (~5 mm).
 * Determines if an unconscious user is ALIVE (breathing) or UNKNOWN (no motion).
 *
 * Mirrors the full iOS AcousticSonarManager (AVAudioEngine + STFT/Goertzel).
 *
 * Required permission: RECORD_AUDIO
 */
class AcousticSonarManager(private val context: Context) {

    enum class TrackingState { Idle, Monitoring, PermissionDenied, Unavailable, Error }

    var isRunning                    by mutableStateOf(false)           ; private set
    var trackingState                by mutableStateOf(TrackingState.Idle); private set
    var statusDetail                 by mutableStateOf("Idle")          ; private set
    var lifeSignDetected             by mutableStateOf(false)           ; private set
    var estimatedBreathsPerMinute    by mutableStateOf(0.0)             ; private set
    var breathingConfidence          by mutableStateOf(0.0)             ; private set
    var inputRMS                     by mutableStateOf(0.0)             ; private set
    var highBandRatio                by mutableStateOf(0.0)             ; private set
    var emitChirp                    by mutableStateOf(true)

    // -----------------------------------------------------------------------
    // Audio configuration
    // -----------------------------------------------------------------------
    private val SAMPLE_RATE     = 48_000
    private val BUFFER_FRAMES   = 2048
    private val CHIRP_START_HZ  = 18_000.0
    private val CHIRP_END_HZ    = 22_000.0
    private val CHIRP_DURATION  = 0.25    // seconds

    private val scope          = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var captureJob     : Job? = null
    private var audioRecord    : AudioRecord? = null
    private var audioTrack     : AudioTrack?  = null   // chirp playback

    // Envelope history for autocorrelation
    private val energyHistory      = mutableListOf<Double>()
    private var lastEnvelopeTime   = 0L
    private val MAX_HISTORY_SEC    = 90
    private val ENVELOPE_INTERVAL  = 1_000L   // ms

    // -----------------------------------------------------------------------

    fun startMonitoring() {
        if (isRunning) return
        if (!hasMicPermission()) {
            trackingState = TrackingState.PermissionDenied
            statusDetail  = "Microphone permission required (RECORD_AUDIO)"
            return
        }
        startAudioPipeline()
    }

    fun stopMonitoring() {
        if (!isRunning) return
        captureJob?.cancel(); captureJob = null
        audioRecord?.stop(); audioRecord?.release(); audioRecord = null
        audioTrack?.stop();  audioTrack?.release();  audioTrack  = null
        isRunning     = false
        trackingState = TrackingState.Idle
        statusDetail  = "Stopped"
        Log.i(TAG, "Acoustic sonar stopped")
    }

    // -----------------------------------------------------------------------
    // Pipeline
    // -----------------------------------------------------------------------

    private fun startAudioPipeline() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBuf == AudioRecord.ERROR_BAD_VALUE) {
            trackingState = TrackingState.Unavailable
            statusDetail  = "Audio format not supported on this device"
            return
        }
        val bufSize = maxOf(minBuf, BUFFER_FRAMES * 4)

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, bufSize
        )
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            trackingState = TrackingState.Error
            statusDetail  = "AudioRecord initialization failed"
            Log.e(TAG, "AudioRecord failed to init")
            return
        }

        if (emitChirp) startChirpPlayback()

        audioRecord?.startRecording()
        isRunning     = true
        trackingState = TrackingState.Monitoring
        statusDetail  = if (emitChirp) "FMCW chirp + Goertzel active" else "Passive monitoring active"
        Log.i(TAG, "Acoustic sonar started (chirp=$emitChirp)")

        captureJob = scope.launch {
            val buf = FloatArray(BUFFER_FRAMES)
            while (isActive) {
                val read = audioRecord?.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING) ?: break
                if (read > 0) processBuffer(buf, read)
            }
        }
    }

    // -----------------------------------------------------------------------
    // Buffer processing
    // -----------------------------------------------------------------------

    private fun processBuffer(buf: FloatArray, frames: Int) {
        val count = nearestPow2(minOf(2048, frames))
        if (count < 256) return
        val windowed  = applyHann(buf, count)
        val rms       = rootMeanSquare(windowed)
        val highRatio = computeBandEnergyRatio(windowed, SAMPLE_RATE.toDouble(), CHIRP_START_HZ, CHIRP_END_HZ)

        val now = System.currentTimeMillis()
        if (now - lastEnvelopeTime >= ENVELOPE_INTERVAL) {
            lastEnvelopeTime = now
            energyHistory.add(highRatio)
            trimHistory()
        }

        val breathing = estimateBreathing()

        CoroutineScope(Dispatchers.Main).launch {
            inputRMS                  = rms.toDouble()
            this@AcousticSonarManager.highBandRatio = highRatio
            estimatedBreathsPerMinute = breathing.first
            breathingConfidence       = breathing.second
            lifeSignDetected = breathing.second >= 0.45 && breathing.first in 6.0..30.0
            statusDetail = if (lifeSignDetected)
                String.format("Life-sign detected (%.1f bpm)", breathing.first)
            else
                "Monitoring reflections for breathing periodicity"
        }
    }

    // -----------------------------------------------------------------------
    // Breathing autocorrelation (mirrors iOS estimateBreathing)
    // -----------------------------------------------------------------------

    private fun estimateBreathing(): Pair<Double, Double> {
        val values = synchronized(energyHistory) { energyHistory.toList() }
        if (values.size < 16) return Pair(0.0, 0.0)
        val mean     = values.average()
        val centered = values.map { it - mean }
        val variance = centered.sumOf { it * it }
        if (variance < 1e-8) return Pair(0.0, 0.0)

        var bestLag  = 0; var bestCorr = 0.0
        for (lag in 2..10) {
            if (lag >= centered.size) continue
            var num = 0.0; var dA = 0.0; var dB = 0.0
            for (i in lag until centered.size) {
                num += centered[i] * centered[i - lag]
                dA  += centered[i] * centered[i]
                dB  += centered[i - lag] * centered[i - lag]
            }
            val corr = num / (sqrt(dA * dB) + 1e-9)
            if (corr > bestCorr) { bestCorr = corr; bestLag = lag }
        }
        if (bestLag == 0) return Pair(0.0, 0.0)
        val bpm = 60.0 / bestLag.toDouble()
        val confidence = max(0.0, min(1.0, (bestCorr - 0.2) / 0.6))
        return Pair(bpm, confidence)
    }

    // -----------------------------------------------------------------------
    // Chirp playback
    // -----------------------------------------------------------------------

    private fun startChirpPlayback() {
        val frameCount = (SAMPLE_RATE * CHIRP_DURATION).toInt()
        val chirpBuf   = FloatArray(frameCount)
        val sweepRate  = (CHIRP_END_HZ - CHIRP_START_HZ) / CHIRP_DURATION
        for (i in chirpBuf.indices) {
            val t     = i.toDouble() / SAMPLE_RATE
            val phase = 2.0 * PI * (CHIRP_START_HZ * t + 0.5 * sweepRate * t * t)
            chirpBuf[i] = (0.1 * sin(phase)).toFloat()
        }

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
            .setBufferSizeInBytes(maxOf(minBuf, frameCount * 4))
            .setTransferMode(AudioTrack.MODE_STATIC).build()

        audioTrack?.write(chirpBuf, 0, chirpBuf.size, AudioTrack.WRITE_BLOCKING)
        audioTrack?.setLoopPoints(0, frameCount - 1, -1) // infinite loop
        audioTrack?.play()
    }

    // -----------------------------------------------------------------------
    // DSP helpers
    // -----------------------------------------------------------------------

    private fun applyHann(samples: FloatArray, count: Int): FloatArray {
        val out = FloatArray(count)
        for (i in 0 until count) {
            val w = 0.5 * (1.0 - cos(2.0 * PI * i / (count - 1)))
            out[i] = (samples[i] * w).toFloat()
        }
        return out
    }

    private fun rootMeanSquare(s: FloatArray): Float {
        var sum = 0.0
        for (v in s) sum += v * v
        return sqrt(sum / s.size).toFloat()
    }

    private fun computeBandEnergyRatio(samples: FloatArray, sr: Double, loHz: Double, hiHz: Double): Double {
        val total = samples.sumOf { (it * it).toDouble() } + 1e-9
        val band  = goertzelBandEnergy(samples, sr, loHz, hiHz, 250.0)
        return band / total
    }

    private fun goertzelBandEnergy(s: FloatArray, sr: Double, lo: Double, hi: Double, step: Double): Double {
        var energy = 0.0; var f = lo
        while (f <= hi) { energy += goertzelPower(s, sr, f); f += step }
        return energy
    }

    private fun goertzelPower(s: FloatArray, sr: Double, hz: Double): Double {
        val omega = 2.0 * PI * hz / sr; val coeff = 2.0 * cos(omega)
        var q0 = 0.0; var q1 = 0.0; var q2 = 0.0
        for (sample in s) { q0 = coeff * q1 - q2 + sample; q2 = q1; q1 = q0 }
        return q1 * q1 + q2 * q2 - coeff * q1 * q2
    }

    private fun nearestPow2(v: Int): Int {
        var c = 1; while (c * 2 <= v) c *= 2; return c
    }

    private fun trimHistory() {
        val maxSamples = MAX_HISTORY_SEC  // 1 sample/s
        if (energyHistory.size > maxSamples) {
            repeat(energyHistory.size - maxSamples) { energyHistory.removeAt(0) }
        }
    }

    private fun hasMicPermission() =
        context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED

    private companion object { const val TAG = "AcousticSonarManager" }
}