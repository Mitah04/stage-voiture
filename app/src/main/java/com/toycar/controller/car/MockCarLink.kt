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
 * Accepts the same commands as the real firmware, logs them, and echoes
 * `STATE:` telemetry immediately after commands and periodically afterwards.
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

    private var job: Job? = null
    private var connected = false
    private var mode = DriveDirection.STOP
    private var pwm = 0
    private var ledOn = false

    override fun pairedDevices(): List<CarDevice> = emptyList()

    override fun connect(device: CarDevice) {
        job?.cancel()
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
        _log.addLog(LogDirection.SENT, command.wire)
        when (command) {
            is CarCommand.Drive -> mode = command.direction
            is CarCommand.SetThrottle -> pwm = command.pwm
            is CarCommand.SetLed -> ledOn = command.on
        }
        emitTelemetry(log = true)
    }

    override fun shutdown() {
        disconnect()
        if (ownsScope) scope.cancel()
    }

    private fun resetState() {
        mode = DriveDirection.STOP
        pwm = 0
        ledOn = false
    }

    private fun emitTelemetry(log: Boolean) {
        val state = CarTelemetry(mode = mode, pwm = pwm, ledOn = ledOn)
        _telemetry.value = state
        if (log) _log.addLog(LogDirection.RECEIVED, state.toWire())
    }
}
