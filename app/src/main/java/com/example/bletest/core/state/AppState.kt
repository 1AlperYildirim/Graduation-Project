package com.example.bletest.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.bletest.core.voice.CustomVoiceCommand
import com.example.bletest.core.voice.DefaultVoiceCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class ConnectionStatus { Disconnected, Connected, Scanning }

class SpeechTranscriptionManager {
    var isRecording by mutableStateOf(false)
    var transcript by mutableStateOf("")
    var lastHeardTranscript by mutableStateOf("")
    var lastResultIsFinal by mutableStateOf(false)

    fun startAlwaysOnListening() { isRecording = true }
    fun stopAlwaysOnListening() { isRecording = false }
}

class AppState {
    enum class MainTab(val value: String) {
        SOS("SOS"), STATUS("Status"), ROUTES("Routes")
    }

    enum class ScrollTarget(val value: String) {
        SOS_TOP("card.sos"), STATUS_TOP("card.status.top"),
        ROUTES_TOP("card.routes.top"), FAMILY("card.family")
    }

    var showSettings by mutableStateOf(false)
    var showMorseComposer by mutableStateOf(false)
    var showVoiceCommandHelp by mutableStateOf(false)
    var selectedTab by mutableStateOf(MainTab.SOS)
    var showHelpNotification by mutableStateOf(false)
    var helpEta by mutableStateOf("15 minutes")
    var showConnectionBanner by mutableStateOf(false)
    var isConnecting by mutableStateOf(false)
    var isConnected by mutableStateOf(false)
    var showBattery by mutableStateOf(false)

    var assistantBubbleVisible by mutableStateOf(false)
    var assistantStatus by mutableStateOf("Say \"Kensai transmit HELP\"")
    var assistantHint by mutableStateOf("Try: \"kensai sos\"")
    var transmitCountdown by mutableDoubleStateOf(0.0)

    var isVoiceUnlocked by mutableStateOf(false)

    var requestedScrollTarget by mutableStateOf<ScrollTarget?>(null)
    var requestedFamilyExpand by mutableStateOf(false)
    var familyExpandRequestToken by mutableStateOf(UUID.randomUUID())
    var requestedFamilyMemberQuery by mutableStateOf<String?>(null)

    // HATA VEREN KISIM BURASIYDI EKLENDİ:
    var selectedAssemblyPointID by mutableStateOf<Int?>(null)

    var loraStatus by mutableStateOf(ConnectionStatus.Disconnected)
    var bleStatus by mutableStateOf(ConnectionStatus.Disconnected)
    var deviceDetected by mutableStateOf(true)
    var isDetecting by mutableStateOf(true)
    var connectionAttempt by mutableIntStateOf(0)

    var batteryLevel by mutableDoubleStateOf(25.0)
    var isCharging by mutableStateOf(false)
    var sosActive by mutableStateOf(false)

    var customVoiceCommands = mutableListOf<CustomVoiceCommand>()
    var defaultVoiceCommands = listOf(
        DefaultVoiceCommand("wake-transmit", "Transmit Morse Message", listOf("KENSAI TRANSMIT HELP", "TRANSMIT HELP"), "Opens Morse composer"),
        DefaultVoiceCommand("wake-family", "Open Family Status", listOf("HOW IS MY FAMILY", "OPEN FAMILY"), "Navigates to Family card"),
        DefaultVoiceCommand("wake-sos-on", "Trigger SOS", listOf("KENSAI SOS", "TRIGGER SOS"), "Opens SOS tab and activates SOS"),
        DefaultVoiceCommand("wake-routes", "Open Routes", listOf("OPEN ROUTES", "START NAVIGATION"), "Navigates to routes")
    )

    init {
        CoroutineScope(Dispatchers.Main).launch {
            delay(5000)
            if (deviceDetected && !isConnected) {
                isDetecting = false
                showConnectionBanner = true
            }
        }
    }

    fun selectTab(tab: MainTab) {
        selectedTab = tab
        if (showSettings) showSettings = false
    }

    fun lockVoice() { isVoiceUnlocked = false }
    fun unlockVoice() { isVoiceUnlocked = true }

    fun showAssistant(status: String? = null) {
        assistantBubbleVisible = true
        status?.let { assistantStatus = it }
    }

    fun hideAssistant(delayMs: Long = 0) {
        if (delayMs <= 0L) {
            assistantBubbleVisible = false
        } else {
            CoroutineScope(Dispatchers.Main).launch {
                delay(delayMs)
                assistantBubbleVisible = false
            }
        }
    }

    fun handleAssistantTranscript(transcript: String, isFinal: Boolean): Boolean {
        return false
    }

    fun consumeQueuedVoiceCommandIfNeeded() {}

    // Arayüzlerin kullandığı yardımcı fonksiyonlar
    fun handleConnect() {
        showConnectionBanner = false
        isConnecting = true
    }
    fun handleSOSPress() { sosActive = true; showHelpNotification = true }
    fun handleSOSCancel() { sosActive = false; showHelpNotification = false }
    fun openMorseComposer() { showMorseComposer = true }

    // Bağlantı simülasyonu için Config döndüren fonksiyon
    data class ConnectionConfig(val duration: Long, val forceFail: Boolean)
    fun getSimulatedConnectionConfig(attempt: Int): ConnectionConfig {
        return ConnectionConfig(2000L, false) // 2 saniye
    }
}