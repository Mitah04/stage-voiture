package com.toycar.controller.controller

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.toycar.controller.R
import com.toycar.controller.car.BluetoothCarLink
import com.toycar.controller.car.CarCommand
import com.toycar.controller.car.CarDevice
import com.toycar.controller.car.CarLink
import com.toycar.controller.car.ConnectionState
import com.toycar.controller.car.DriveDirection
import com.toycar.controller.car.LogEntry
import com.toycar.controller.car.MockCarLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Everything the controller screen needs to render. */
data class ControllerUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val mode: DriveDirection = DriveDirection.STOP,
    val ledOn: Boolean = false,
    /** Estimated speed in m/s reported by the car in its telemetry (null until it arrives). */
    val estimatedSpeedMetersPerSecond: Double? = null,
    val log: List<LogEntry> = emptyList(),
    val pairedDevices: List<CarDevice> = emptyList(),
) {
    val isConnected: Boolean get() = connection is ConnectionState.Connected
    val isMoving: Boolean get() = mode != DriveDirection.STOP
}

/**
 * Holds the controller state and forwards user actions to whichever [CarLink]
 * is active (demo simulator or the real Bluetooth module).
 *
 * Driving model: the speed/power of the motors is chosen by the students' mBlock program
 * in the car; the application only sends the direction (or `S`). While a direction is
 * held it sends a [CarCommand.Ping] heartbeat every [HEARTBEAT_INTERVAL_MS] so the car's
 * safety watchdog (500 ms without a valid line) stays awake. The estimated speed shown on
 * the gauge comes from the car's `STATE:` telemetry.
 */
class ControllerViewModel(
    private val demoLink: CarLink,
    private val bluetoothLink: CarLink,
    private val demoDevice: CarDevice = CarDevice("Voiture démo", "demo", demo = true),
) : ViewModel() {

    private val _ui = MutableStateFlow(ControllerUiState())
    val ui: StateFlow<ControllerUiState> = _ui.asStateFlow()

    private val active = MutableStateFlow<CarLink?>(null)
    private var heartbeatJob: Job? = null

    init {
        observe(demoLink)
        observe(bluetoothLink)
    }

    private fun observe(link: CarLink) {
        viewModelScope.launch {
            link.connection.collect { conn ->
                if (active.value !== link) return@collect
                val wasConnected = _ui.value.connection is ConnectionState.Connected
                val nowConnected = conn is ConnectionState.Connected
                if (!nowConnected) cancelHeartbeat()
                _ui.update { state ->
                    state.copy(
                        connection = conn,
                        mode = if (nowConnected) state.mode else DriveDirection.STOP,
                        estimatedSpeedMetersPerSecond = if (nowConnected) {
                            state.estimatedSpeedMetersPerSecond
                        } else {
                            null
                        },
                    )
                }
                if (nowConnected && !wasConnected) {
                    // Sync the headlight button state with the car as soon as the link is up.
                    link.send(CarCommand.SetLed(_ui.value.ledOn))
                }
            }
        }
        viewModelScope.launch {
            link.telemetry.collect { telemetry ->
                if (active.value !== link) return@collect
                _ui.update {
                    it.copy(estimatedSpeedMetersPerSecond = telemetry?.speedMetersPerSecond)
                }
            }
        }
        viewModelScope.launch {
            link.log.collect { entries ->
                if (active.value !== link) return@collect
                _ui.update { it.copy(log = entries) }
            }
        }
    }

    /** Stops the drive mode on the car (the motor power is handled by its own program). */
    private fun sendStop(link: CarLink) {
        link.send(CarCommand.Drive(DriveDirection.STOP))
    }

    private fun selectLink(link: CarLink) {
        val current = active.value
        if (current != null && current !== link) {
            cancelHeartbeat()
            if (current.connection.value is ConnectionState.Connected) {
                sendStop(current)
            }
            current.disconnect()
        }
        active.value = link
        _ui.update { state ->
            state.copy(
                connection = link.connection.value,
                mode = DriveDirection.STOP,
                estimatedSpeedMetersPerSecond = null,
                log = link.log.value,
            )
        }
    }

    fun connectDemo() {
        selectLink(demoLink)
        demoLink.connect(demoDevice)
    }

    fun connect(device: CarDevice) {
        if (device.demo) {
            connectDemo()
        } else {
            selectLink(bluetoothLink)
            bluetoothLink.connect(device)
        }
    }

    fun disconnect() {
        cancelHeartbeat()
        active.value?.disconnect()
    }

    fun refreshPairedDevices() {
        _ui.update { it.copy(pairedDevices = bluetoothLink.pairedDevices()) }
    }

    /** Called when the joystick engages a direction (or changes to another one). */
    fun press(direction: DriveDirection) {
        if (direction == DriveDirection.STOP) {
            stopMoving(force = true)
            return
        }
        if (_ui.value.connection !is ConnectionState.Connected) return
        val link = active.value ?: return
        _ui.update { it.copy(mode = direction) }
        link.send(CarCommand.Drive(direction))
        restartHeartbeat(link)
    }

    /**
     * Sends [CarCommand.Ping] every [HEARTBEAT_INTERVAL_MS] while a direction is held.
     * The car stops by itself after 500 ms without a valid line (safety when the Bluetooth
     * link is lost); the heartbeat keeps it alive during normal driving.
     */
    private fun restartHeartbeat(link: CarLink) {
        cancelHeartbeat()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                val state = _ui.value
                if (state.mode == DriveDirection.STOP || state.connection !is ConnectionState.Connected) break
                link.send(CarCommand.Ping)
            }
            heartbeatJob = null
        }
    }

    private fun cancelHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    /** Called when the joystick returns to the centre or the finger is lifted: dead-man stop. */
    fun release() {
        stopMoving(force = false)
    }

    private fun stopMoving(force: Boolean) {
        cancelHeartbeat()
        val state = _ui.value
        val wasActive = state.mode != DriveDirection.STOP
        if (!wasActive && !force) return
        if (wasActive) {
            _ui.update { it.copy(mode = DriveDirection.STOP) }
        }
        if (state.connection is ConnectionState.Connected) {
            active.value?.let { sendStop(it) }
        }
    }

    fun toggleLed() {
        val next = !_ui.value.ledOn
        _ui.update { it.copy(ledOn = next) }
        if (_ui.value.connection is ConnectionState.Connected) {
            active.value?.send(CarCommand.SetLed(next))
        }
    }

    /** Lifecycle hook: stop the car when the app goes to the background. */
    fun onHostPause() {
        cancelHeartbeat()
        val state = _ui.value
        if (state.mode != DriveDirection.STOP) {
            _ui.update { it.copy(mode = DriveDirection.STOP) }
            if (state.connection is ConnectionState.Connected) {
                active.value?.let { sendStop(it) }
            }
        }
    }

    override fun onCleared() {
        cancelHeartbeat()
        if (_ui.value.connection is ConnectionState.Connected) {
            active.value?.let { sendStop(it) }
        }
        active.value?.disconnect()
        demoLink.shutdown()
        bluetoothLink.shutdown()
    }

    companion object {
        /** Interval between two heartbeats while a direction is held (the car watchdog is 500 ms). */
        const val HEARTBEAT_INTERVAL_MS = 200L

        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val demoDevice = CarDevice(
                        name = appContext.getString(R.string.demo_device_name),
                        address = "demo",
                        demo = true,
                    )
                    return ControllerViewModel(
                        demoLink = MockCarLink(),
                        bluetoothLink = BluetoothCarLink(appContext),
                        demoDevice = demoDevice,
                    ) as T
                }
            }
        }
    }
}
