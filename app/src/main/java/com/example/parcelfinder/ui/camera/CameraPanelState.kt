package com.example.parcelfinder.ui.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ephemeral presentation state only; does not own Camera, OCR, search or benchmark state. */
internal class CameraPanelState {
    enum class Panel { NONE, TARGETS, DEBUG }
    var current by mutableStateOf(Panel.NONE)
        private set

    fun openTargets() { current = Panel.TARGETS }
    fun closeTargets() { if (current == Panel.TARGETS) current = Panel.NONE }
    fun toggleDebug() { current = if (current == Panel.DEBUG) Panel.NONE else Panel.DEBUG }
    fun closeDebug() { if (current == Panel.DEBUG) current = Panel.NONE }
}
