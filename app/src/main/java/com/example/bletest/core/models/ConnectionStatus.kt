package com.example.bletest.core.models

import androidx.compose.ui.graphics.Color
import com.example.bletest.theme.Theme

enum class ConnectionStatus {
    Disconnected, Connecting, Connected;

    val color: Color
        get() = when (this) {
            Connected -> Theme.green
            Connecting -> Theme.orange
            Disconnected -> Theme.red
        }
}