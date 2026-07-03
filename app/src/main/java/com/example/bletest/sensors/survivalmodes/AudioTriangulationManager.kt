package com.example.bletest.sensors.survivalmodes

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * Stereo Audio Triangulation — TDOA direction-of-arrival
 *
 * Listens for high-energy acoustic signatures (screams, whistles, claps).
 * Computes millisecond delays between left/right mic channels using
 * Normalised Cross-Correlation + transient onset lag (matches iOS TDOA logic).
 * Points a directional indicator toward the source.
 *
 * Mirrors the full iOS AudioTriangulationManager (AVAudioEngine + NCC + onset).
 *
 * Required permission: RECORD_AUDIO
 */
class AudioTriangulationManager(private val context: Context) {

    enum class TrackingState { Idle, Listening, PermissionDenied, Unavailable, Error }

    var isRunning                by mutableStateOf(false)              ; private set
    var trackingState            by mutableStateOf(TrackingState.Idle) ; private set
    var channelMode              by mutableStateOf("Unknown")          ; private set
    var directionalAudioAvailable by mutableStateOf(false)            ; private set
    var directionDegrees         by mutableStateOf(0.0)               ; private set
    var directionText            by mutableStateOf("Center")          ; private set
    var triangulationConfidence  by mutableStateOf(0.0)               ; private set
    var soundLevelDecibels       by mutableStateOf(-90.0)             ; private set
    var transientMagnitude       by mutableStateOf(0.0)               ; private set
    var clapDetected             by mutableStateOf(false)             ; private set
    var clapConfidence           by mutableStateOf(0.0)               ; private set
    var clapDirectionDegrees     by mutableStateOf(0.0)               ; private set
    var clapDirectionText        by mutableStateOf("Center")          ; private set
    var statusDetail             by mutableStateOf("Idle")            ; private set
    var levelHistory             by mutableStateOf(listOf<Double>())  ; private set

    private val SAMPLE_RATE           = 48_000
    private val BUFFER_FRAMES         = 2048
    private val MAX_MIC_SPACING_M     = 0.12
    private val SPEED_OF_SOUND        = 343.0
    private val MAX_HISTORY_POINTS    = 44
    private val PUBLISH_INTERVAL_MS   = 66L   // ~15 fps

    private val scope       = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var captureJob  : Job? = null
    private var audioRecord : AudioRecord? = null

    private var prevRMS        = 0.0
    private var prevLevelDB    = -90.0
    private var clapHoldUntil  = 0L
    private var lastPublish    = 0L
    private var lastClapDir    = 0.0
    private var lastClapText   = "Center"
    private val levelHistoryMut = ArrayDeque<Double>(MAX_HISTORY_POINTS)

    // -----------------------------------------------------------------------

    fun startListening() {
        if (isRunning) return
        if (!hasMicPermission()) {
            trackingState = TrackingState.PermissionDenied
            statusDetail  = "Microphone permission required (RECORD_AUDIO)"
            return
        }
        startAudioPipeline()
    }

    fun stopListening() {
        if (!isRunning) return
        captureJob?.cancel(); captureJob = null
        audioRecord?.stop(); audioRecord?.release(); audioRecord = null
        isRunning     = false
        trackingState = TrackingState.Idle
        statusDetail  = "Stopped"
        prevRMS = 0.0; prevLevelDB = -90.0; clapHoldUntil = 0L; lastPublish = 0L
        Log.i(TAG, "Audio triangulation stopped")
    }

    // -----------------------------------------------------------------------
    // Pipeline — try stereo first, fall back to mono
    // -----------------------------------------------------------------------

    private fun startAudioPipeline() {
        // Try stereo (2-channel), fall back to mono
        val channelConfig = if (AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_FLOAT
            ) > 0) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO

        val minBuf  = AudioRecord.getMinBufferSize(SAMPLE_RATE, channelConfig, AudioFormat.ENCODING_PCM_FLOAT)
        if (minBuf == AudioRecord.ERROR_BAD_VALUE) {
            trackingState = TrackingState.Unavailable; statusDetail = "Audio format unsupported"; return
        }
        val bufSize = maxOf(minBuf, BUFFER_FRAMES * (if (channelConfig == AudioFormat.CHANNEL_IN_STEREO) 8 else 4))

        audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, channelConfig, AudioFormat.ENCODING_PCM_FLOAT, bufSize)
        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            trackingState = TrackingState.Error; statusDetail = "AudioRecord init failed"; return
        }

        val isStereo = channelConfig == AudioFormat.CHANNEL_IN_STEREO
        audioRecord?.startRecording()
        isRunning     = true
        trackingState = TrackingState.Listening
        statusDetail  = "Listening (${if (isStereo) "stereo" else "mono"})"
        Log.i(TAG, "Audio triangulation started (stereo=$isStereo)")

        captureJob = scope.launch {
            val buf = FloatArray(BUFFER_FRAMES * (if (isStereo) 2 else 1))
            while (isActive) {
                val read = audioRecord?.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING) ?: break
                if (read > 0) processBuffer(buf, read, isStereo)
            }
        }
    }

    // -----------------------------------------------------------------------
    // Buffer processing
    // -----------------------------------------------------------------------

    private fun processBuffer(buf: FloatArray, frames: Int, isStereo: Boolean) {
        val now = System.currentTimeMillis()

        if (isStereo) {
            // Deinterleave L/R channels
            val frameCount = frames / 2
            val left  = FloatArray(frameCount) { buf[it * 2]     }
            val right = FloatArray(frameCount) { buf[it * 2 + 1] }
            val mono  = FloatArray(frameCount) { (left[it] + right[it]) * 0.5f }

            val tdoa        = estimateTDOA(left.toDoubleArray(), right.toDoubleArray(), SAMPLE_RATE.toDouble())
            val separation  = estimateStereoSeparation(left, right)
            val dirAvail    = separation > 0.03
            val clapMetrics = estimateClapMetrics(mono)
            val clapActive  = clapMetrics.detected || now < clapHoldUntil

            if (clapMetrics.detected && dirAvail) {
                clapHoldUntil = now + 450L
                if (tdoa.confidence >= 0.08 || abs(tdoa.angle) >= 4.0) {
                    lastClapDir  = blendAngle(lastClapDir, tdoa.angle, 0.55)
                }
                lastClapText = sectorLabel(tdoa.angle)
            }

            val shouldPublish = clapMetrics.detected || (now - lastPublish >= PUBLISH_INTERVAL_MS)
            if (!shouldPublish) return
            lastPublish = now

            CoroutineScope(Dispatchers.Main).launch {
                channelMode             = if (dirAvail) "Stereo" else "Dual-Mic (Collapsed)"
                directionalAudioAvailable = dirAvail
                directionDegrees        = if (dirAvail) tdoa.angle else directionDegrees
                directionText           = if (dirAvail) sectorLabel(tdoa.angle) else "No separation"
                triangulationConfidence = if (dirAvail) tdoa.confidence else 0.0
                soundLevelDecibels      = clapMetrics.levelDB
                transientMagnitude      = clapMetrics.transient
                this@AudioTriangulationManager.clapConfidence = clapMetrics.confidence
                clapDetected            = clapActive
                clapDirectionDegrees    = if (dirAvail && clapActive) lastClapDir else tdoa.angle
                clapDirectionText       = if (dirAvail) lastClapText else "Rotate to localize"
                appendHistory(normDB(clapMetrics.levelDB))
                statusDetail = if (dirAvail)
                    "Angle %.0f° • conf %.0f%% • %.1f dB".format(tdoa.angle, tdoa.confidence * 100, clapMetrics.levelDB)
                else
                    "Channels near-identical (%.0f%% sep) • %.1f dB".format(separation * 100, clapMetrics.levelDB)
            }
        } else {
            val mono = buf.take(frames).toFloatArray()
            val clapMetrics = estimateClapMetrics(mono)
            val clapActive  = clapMetrics.detected || now < clapHoldUntil
            if (clapMetrics.detected) clapHoldUntil = now + 450L

            val shouldPublish = clapMetrics.detected || (now - lastPublish >= PUBLISH_INTERVAL_MS)
            if (!shouldPublish) return
            lastPublish = now

            CoroutineScope(Dispatchers.Main).launch {
                channelMode           = "Mono Fallback"
                directionalAudioAvailable = false
                directionDegrees      = 0.0; directionText = "Scan mode"
                triangulationConfidence = 0.15
                soundLevelDecibels    = clapMetrics.levelDB
                transientMagnitude    = clapMetrics.transient
                this@AudioTriangulationManager.clapConfidence = clapMetrics.confidence
                clapDetected          = clapActive
                clapDirectionDegrees  = 0.0; clapDirectionText = "Rotate to localize"
                appendHistory(normDB(clapMetrics.levelDB))
                statusDetail = "Single channel • %.1f dB • rotate to localize".format(clapMetrics.levelDB)
            }
        }
    }

    // -----------------------------------------------------------------------
    // TDOA estimation — NCC + transient onset lag fusion (mirrors iOS)
    // -----------------------------------------------------------------------

    private data class TDOAResult(val angle: Double, val confidence: Double)

    private fun estimateTDOA(left: DoubleArray, right: DoubleArray, sr: Double): TDOAResult {
        val maxLag = max(2, min(24, ((MAX_MIC_SPACING_M / SPEED_OF_SOUND) * sr).toInt()))

        // Focus on the transient region
        val focused = transientFocus(left, right)
        val cl = firstDiff(demean(focused.first))
        val cr = firstDiff(demean(focused.second))

        var bestLag = 0; var bestScore = Double.MIN_VALUE; var secondBest = Double.MIN_VALUE
        for (lag in -maxLag..maxLag) {
            val score = ncc(cl, cr, lag)
            if (score > bestScore) { secondBest = bestScore; bestScore = score; bestLag = lag }
            else if (score > secondBest) secondBest = score
        }

        val onsetLag = transientOnsetLag(cl, cr, maxLag)
        val fusedLag = if (abs(bestLag) <= 1 && abs(onsetLag) >= 2) onsetLag
        else (bestLag * 0.72 + onsetLag * 0.28).roundToInt()
        val boundedLag = fusedLag.coerceIn(-maxLag, maxLag)

        val delay     = boundedLag / sr
        val normalized = (delay / (MAX_MIC_SPACING_M / SPEED_OF_SOUND)).coerceIn(-1.0, 1.0)
        val angle     = asin(normalized) * 180.0 / PI

        val peakScore  = max(0.0, min(1.0, (bestScore + 1) * 0.5))
        val sharpness  = max(0.0, bestScore - secondBest)
        val onsetScore = min(1.0, abs(onsetLag).toDouble() / max(1, maxLag))
        var confidence = min(1.0, 0.58 * peakScore + 0.24 * min(1.0, sharpness / 0.14) + 0.18 * onsetScore)
        if (abs(boundedLag) <= 1 && sharpness < 0.025 && onsetScore < 0.2) confidence *= 0.45

        return TDOAResult(angle, confidence)
    }

    // -----------------------------------------------------------------------
    // DSP helpers (mirrors iOS implementations)
    // -----------------------------------------------------------------------

    private fun transientFocus(left: DoubleArray, right: DoubleArray): Pair<DoubleArray, DoubleArray> {
        if (left.size != right.size || left.isEmpty()) return Pair(left, right)
        val energy = DoubleArray(left.size) { abs(left[it] - right[it]) + abs((left[it] + right[it]) * 0.5) }
        val peakIdx = energy.indices.maxByOrNull { energy[it] } ?: return Pair(left, right)
        val half  = max(96, min(320, left.size / 2))
        val start = max(0, peakIdx - half)
        val end   = min(left.size, peakIdx + half)
        return Pair(left.slice(start until end).toDoubleArray(), right.slice(start until end).toDoubleArray())
    }

    private fun demean(v: DoubleArray): DoubleArray {
        val mean = v.average(); return DoubleArray(v.size) { v[it] - mean }
    }

    private fun firstDiff(v: DoubleArray): DoubleArray {
        if (v.size < 2) return v
        return DoubleArray(v.size - 1) { v[it + 1] - v[it] }
    }

    private fun ncc(a: DoubleArray, b: DoubleArray, lag: Int): Double {
        if (a.isEmpty() || a.size != b.size) return 0.0
        val start = max(0, lag); val end = min(a.size, b.size + lag)
        if (start >= end) return 0.0
        var num = 0.0; var dA = 0.0; var dB = 0.0
        for (i in start until end) {
            val j = i - lag; if (j < 0 || j >= b.size) continue
            num += a[i] * b[j]; dA += a[i] * a[i]; dB += b[j] * b[j]
        }
        return num / (sqrt(dA * dB) + 1e-9)
    }

    private fun transientOnsetLag(left: DoubleArray, right: DoubleArray, maxLag: Int): Int {
        if (left.size != right.size || left.isEmpty()) return 0
        val lEnv = smoothEnvelope(left); val rEnv = smoothEnvelope(right)
        val lPeak = lEnv.max() ?: return 0; val rPeak = rEnv.max() ?: return 0
        if (lPeak <= 0 || rPeak <= 0) return 0
        val lOnset = lEnv.indexOfFirst { it >= lPeak * 0.35 }.takeIf { it >= 0 } ?: (lEnv.size / 2)
        val rOnset = rEnv.indexOfFirst { it >= rPeak * 0.35 }.takeIf { it >= 0 } ?: (rEnv.size / 2)
        return (lOnset - rOnset).coerceIn(-maxLag, maxLag)
    }

    private fun smoothEnvelope(v: DoubleArray): DoubleArray {
        val out = DoubleArray(v.size); var prev = 0.0; val a = 0.28
        for (i in v.indices) { prev = a * abs(v[i]) + (1 - a) * prev; out[i] = prev }
        return out
    }

    private fun estimateStereoSeparation(left: FloatArray, right: FloatArray): Double {
        if (left.size != right.size || left.isEmpty()) return 0.0
        val lD = left.map(Float::toDouble); val rD = right.map(Float::toDouble)
        val corr = abs(ncc(demean(lD.toDoubleArray()), demean(rD.toDoubleArray()), 0))
        var diffE = 0.0; var baseE = 0.0
        for (i in left.indices) {
            val d = lD[i] - rD[i]; val avg = (lD[i] + rD[i]) * 0.5
            diffE += d * d; baseE += avg * avg
        }
        val normDiff = sqrt(diffE / (baseE + 1e-9))
        val decorr   = max(0.0, 1.0 - corr)
        return max(0.0, min(1.0, 0.65 * min(1.0, normDiff * 0.9) + 0.35 * min(1.0, decorr * 10)))
    }

    private data class ClapMetrics(val levelDB: Double, val transient: Double, val confidence: Double, val detected: Boolean)

    private fun estimateClapMetrics(samples: FloatArray): ClapMetrics {
        if (samples.isEmpty()) return ClapMetrics(prevLevelDB, 0.0, 0.0, false)
        val rms      = max(samples.rmsDouble(), 1e-7)
        val levelDB  = 20 * log10(rms)
        val transient = max(0.0, rms - prevRMS)
        val dbJump   = max(0.0, levelDB - prevLevelDB)
        prevRMS = rms; prevLevelDB = levelDB

        val tScore = min(1.0, transient / 0.035)
        val lScore = min(1.0, max(0.0, (levelDB + 52.0) / 34.0))
        val jScore = min(1.0, dbJump / 16.0)
        val conf   = 0.52 * tScore + 0.28 * lScore + 0.20 * jScore
        return ClapMetrics(levelDB, transient, conf, conf > 0.56 && levelDB > -42)
    }

    private fun FloatArray.rmsDouble(): Double {
        var sum = 0.0; for (v in this) sum += v * v; return sqrt(sum / size)
    }

    private fun FloatArray.toDoubleArray() = DoubleArray(size) { this[it].toDouble() }

    private fun blendAngle(prev: Double, next: Double, w: Double) =
        ((prev * (1 - w) + next * w)).coerceIn(-90.0, 90.0)

    private fun normDB(db: Double) = ((db + 70) / 60.0).coerceIn(0.0, 1.0)

    private fun sectorLabel(angle: Double) = when {
        angle < -38 -> "Far Left"; angle < -12 -> "Left"
        angle < 12  -> "Center";   angle < 38  -> "Right"
        else        -> "Far Right"
    }

    private fun appendHistory(v: Double) {
        levelHistoryMut.addLast(v)
        if (levelHistoryMut.size > MAX_HISTORY_POINTS) levelHistoryMut.removeFirst()
        levelHistory = levelHistoryMut.toList()
    }

    private fun hasMicPermission() =
        context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED

    private companion object { const val TAG = "AudioTriangulation" }
}