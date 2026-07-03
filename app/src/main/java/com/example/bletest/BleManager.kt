package com.example.bletest

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

typealias ScanResultCallback = (deviceName: String, deviceAddress: String) -> Unit
typealias ScanFailedCallback = (errorCode: Int) -> Unit

