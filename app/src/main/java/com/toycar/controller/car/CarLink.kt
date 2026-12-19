package com.toycar.controller.car

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** A car the app can talk to. [demo] marks the in-memory simulator. */
data class CarDevice(
    val name: String,
    val address: String,
    val demo: Boolean = false,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val device: CarDevice) : ConnectionState
    data class Connected(val device: CarDevice) : ConnectionState
    data class Failed(val message: String) : ConnectionState
}

enum class LogDirection { SENT, RECEIVED, INFO, ERROR }

data class LogEntry(
    val timestamp: Long,
    val direction: LogDirection,
    val text: String,
)

const val MAX_LOG_ENTRIES = 60

internal fun MutableStateFlow<List<LogEntry>>.addLog(direction: LogDirection, text: String) {
    update { current ->
        (current + LogEntry(System.currentTimeMillis(), direction, text)).takeLast(MAX_LOG_ENTRIES)
    }
}

/**
 * Transport abstraction between the controller UI and the car.
 *
 * The UI/ViewModel only ever sees this interface, so the demo simulator and the
 * real HC-05 Bluetooth link are interchangeable.
 */
interface CarLink {
    val connection: StateFlow<ConnectionState>
    val telemetry: StateFlow<CarTelemetry?>
    val log: StateFlow<List<LogEntry>>

    /** Bonded HC-05/HC-06 devices. Demo links return an empty list. */
    fun pairedDevices(): List<CarDevice>

    fun connect(device: CarDevice)
    fun disconnect()
    fun send(command: CarCommand)
    fun shutdown()
}
