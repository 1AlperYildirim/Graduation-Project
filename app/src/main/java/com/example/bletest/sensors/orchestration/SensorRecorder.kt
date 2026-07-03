package com.example.bletest.sensors.orchestration

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SensorRecorder(context: Context, fileName: String = "sensor_snapshots.ndjson") {
    private val file = File(context.filesDir, fileName)
    private val scope = CoroutineScope(Dispatchers.IO)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)

    fun startSession(label: String) {
        scope.launch {
            val line = """{"event":"session_start","label":"$label","timestamp":"${dateFormat.format(Date())}"}""" + "\n"
            writeRawLine(line)
        }
    }

    fun stopSession(label: String, samples: Int) {
        scope.launch {
            val line = """{"event":"session_stop","label":"$label","samples":$samples,"timestamp":"${dateFormat.format(Date())}"}""" + "\n"
            writeRawLine(line)
        }
    }

    fun append(snapshot: SensorSnapshot) {
        scope.launch {
            val line = """{"timestamp":"${snapshot.timestamp}","unixMillis":${snapshot.unixMillis},"alt":${snapshot.relativeAltitudeMeters},"lux":${snapshot.ambientLux},"accel":${snapshot.accelerationMagnitudeG},"har":"${snapshot.harLabel}"}""" + "\n"
            writeRawLine(line)
        }
    }

    private fun writeRawLine(line: String) {
        try {
            FileOutputStream(file, true).use {
                it.write(line.toByteArray())
            }
        } catch (e: Exception) {
            Log.e("SensorRecorder", "Write failed: ${e.message}")
        }
    }
}