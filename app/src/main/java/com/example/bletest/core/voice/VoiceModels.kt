package com.example.bletest.core.voice

import java.util.UUID

enum class CustomVoiceAction(val title: String, val detail: String, val requiresPayload: Boolean) {
    OpenFamilyStatus("Open Family Status", "Navigate to Family card and expand details", false),
    TriggerSOS("Trigger SOS", "Activate emergency SOS signal", false),
    CancelSOS("Cancel SOS", "Stop active SOS signal", false),
    OpenRoutes("Open Routes", "Open routes and safe zones", false),
    ShowStatus("Show Status", "Open status dashboard", false),
    OpenSettings("Open Settings", "Open settings panel", false),
    OpenMorse("Open Morse Tool", "Open Morse transmit/decode tool", false),
    TransmitMorse("Transmit Morse Message", "Open Morse and auto-transmit a custom message", true)
}

data class CustomVoiceCommand(
    val id: UUID = UUID.randomUUID(),
    val phrase: String,
    val action: CustomVoiceAction,
    val payload: String = "",
    val isEnabled: Boolean = true
)

data class DefaultVoiceCommand(
    val key: String,
    val title: String,
    val phrases: List<String>,
    val detail: String
)