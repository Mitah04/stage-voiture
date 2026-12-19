package com.toycar.controller.car

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Simulated car used for the demo mode and for tests.
 *
 * Accepts the same commands as the real car (directions, `S`, `LED`, `PING`) and echoes
 * `STATE:<mode>,<speed_cm_s>,<led>` immediately after commands that change the state and
 * periodically afterwards.
 *
 * As the demo has no student program, each direction is given a fixed illustrative
 * estimated speed: 25 cm/s for the cardinal directions, 21 cm/s for the forward
 * diagonals and 24 cm/s for the backward diagonals (0 when stopped).
 */
class MockCarLink(
    scope: CoroutineScope? = null,
    private val connectDelayMs: Long = 350L,
    private val telemetryIntervalMs: Long = 500L,
) : CarLink {

    private val ownsScope = scope == null
    private val scope: CoroutineScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _telemetry = MutableStateFlow<CarTelemetry?>(null)
    override val telemetry: StateFlow<CarTelemetry?> = _telemetry.asStateFlow()

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    override val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    /** Every command accepted while connected (including heartbeats), for tests. */
    private val _sentCommands = mutableListOf<CarCommand>()
    val sentCommands: List<CarCommand> get() = _sentCommands.toList()

    private var job: Job? = null
    private var connected = false
    private var mode = DriveDirection.STOP
    private var speedCmS = 0
    private var ledOn = false

    override fun pairedDevices(): List<CarDevice> = emptyList()

    override fun connect(device: CarDevice) {
        job?.cancel()
        _sentCommands.clear()
        resetState()
        _connection.value = ConnectionState.Connecting(device)
        _log.addLog(LogDirection.INFO, "Connexion à ${device.name}…")
        job = scope.launch {
            delay(connectDelayMs)
            connected = true
            _connection.value = ConnectionState.Connected(device)
            _log.addLog(LogDirection.INFO, "Connecté (mode démo)")
            emitTelemetry(log = true)
            while (isActive) {
                delay(telemetryIntervalMs)
                emitTelemetry(log = false)
            }
        }
    }

    override fun disconnect() {
        val wasActive = _connection.value is ConnectionState.Connected ||
            _connection.value is ConnectionState.Connecting
        job?.cancel()
        job = null
        connected = false
        resetState()
        _telemetry.value = null
        _connection.value = ConnectionState.Disconnected
        if (wasActive) _log.addLog(LogDirection.INFO, "Déconnecté")
    }

    override fun send(command: CarCommand) {
        if (!connected) return
        _sentCommands += command
        if (command is CarCommand.Ping) {
            // Heartbeat: accepted (and recorded) but does not change the car's state,
            // is not shown in the journal and does not trigger telemetry.
            return
        }
        _log.addLog(LogDirection.SENT, command.wire)
        when (command) {
            is CarCommand.Drive -> {
                mode = command.direction
                speedCmS = demoSpeedCmS(command.direction)
            }
            is CarCommand.SetLed -> ledOn = command.on
            CarCommand.Ping -> Unit
        }
        emitTelemetry(log = true)
    }

    override fun shutdown() {
        disconnect()
        if (ownsScope) scope.cancel()
    }

    private fun demoSpeedCmS(direction: DriveDirection): Int = when (direction) {
        DriveDirection.STOP -> 0
        DriveDirection.FORWARD_LEFT, DriveDirection.FORWARD_RIGHT -> 21
        DriveDirection.BACKWARD_LEFT, DriveDirection.BACKWARD_RIGHT -> 24
        else -> 25
    }

    private fun resetState() {
        mode = DriveDirection.STOP
        speedCmS = 0
        ledOn = false
    }

    private fun emitTelemetry(log: Boolean) {
        val state = CarTelemetry(mode = mode, speedCmS = speedCmS, ledOn = ledOn)
        _telemetry.value = state
        if (log) _log.addLog(LogDirection.RECEIVED, state.toWire())
    }
}
