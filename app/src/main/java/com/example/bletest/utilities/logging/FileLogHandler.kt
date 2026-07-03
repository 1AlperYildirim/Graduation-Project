package com.example.bletest.utilities.logging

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

class FileLogHandler private constructor(context: Context) {
    private val logFile: File
    private val scope = CoroutineScope(Dispatchers.IO)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)

    init {
        // Android'in uygulama içi özel klasörü (Documents muadili)
        logFile = File(context.filesDir, "runtime.log")
        if (!logFile.exists()) {
            logFile.createNewFile()
        }

        val initMessage = "\n=== Logging started at ${dateFormat.format(Date())} ===\n"
        appendToFile(initMessage)
    }

    fun log(level: Int, category: String, message: String) {
        scope.launch {
            val timestamp = dateFormat.format(Date())
            val levelStr = levelString(level)
            val logLine = "[$timestamp] [$levelStr] [$category] $message\n"
            appendToFile(logLine)
        }
    }

    private fun appendToFile(text: String) {
        try {
            FileOutputStream(logFile, true).use {
                it.write(text.toByteArray())
            }
        } catch (e: Exception) {
            Log.e("FileLogHandler", "Error writing to log file: ${e.message}")
        }
    }

    private fun levelString(level: Int): String {
        return when (level) {
            Log.DEBUG -> "DEBUG"
            Log.INFO -> "INFO"
            Log.ERROR -> "ERROR"
            Log.ASSERT -> "FAULT"
            else -> "INFO"
        }
    }

    companion object {
        @Volatile
        private var instance: FileLogHandler? = null

        // Android'de file system için Context gerektiğinden, Application sınıfından veya
        // ana Activity'den init edilmesi gerekir.
        fun initialize(context: Context) {
            if (instance == null) {
                synchronized(this) {
                    if (instance == null) {
                        instance = FileLogHandler(context.applicationContext)
                    }
                }
            }
        }

        val shared: FileLogHandler
            get() = instance ?: throw IllegalStateException("FileLogHandler is not initialized. Call initialize(context) first.")
    }
}