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
    /** Current commanded speed, 0–100 %. Ramps up while the accelerator button is held. */
    val speedPercent: Int = 0,
    /** True while the ACCÉLÉRER button is held down. */
    val accelerating: Boolean = false,
    val ledOn: Boolean = false,
    /** Speed % reported back by the car (null until telemetry arrives). */
    val appliedSpeedPercent: Int? = null,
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
 * Driving model: holding a direction drives the car at [BASE_SPEED_PERCENT]. Holding the
 * accelerator button ramps the speed up by [SPEED_STEP_PERCENT] every [RAMP_INTERVAL_MS]
 * up to [MAX_SPEED_PERCENT]; releasing it coasts back down to [BASE_SPEED_PERCENT].
 * Releasing the joystick stops the car and resets the speed to 0.
 */
class ControllerViewModel(
    private val demoLink: CarLink,
    private val bluetoothLink: CarLink,
    private val demoDevice: CarDevice = CarDevice("Voiture démo", "demo", demo = true),
) : ViewModel() {

    private val _ui = MutableStateFlow(ControllerUiState())
    val ui: StateFlow<ControllerUiState> = _ui.asStateFlow()

    private val active = MutableStateFlow<CarLink?>(null)
    private var speedJob: Job? = null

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
                if (!nowConnected) cancelSpeedJob()
                _ui.update { state ->
                    state.copy(
                        connection = conn,
                        mode = if (nowConnected) state.mode else DriveDirection.STOP,
                        speedPercent = if (nowConnected) state.speedPercent else 0,
                        accelerating = if (nowConnected) state.accelerating else false,
                        appliedSpeedPercent = if (nowConnected) state.appliedSpeedPercent else null,
                    )
                }
                if (nowConnected && !wasConnected) {
                    // Sync the car with the controls as soon as the link is up.
                    link.send(CarCommand.SetThrottle(_ui.value.speedPercent))
                    link.send(CarCommand.SetLed(_ui.value.ledOn))
                }
            }
        }
        viewModelScope.launch {
            link.telemetry.collect { telemetry ->
                if (active.value !== link) return@collect
                _ui.update { it.copy(appliedSpeedPercent = telemetry?.throttlePercent) }
            }
        }
        viewModelScope.launch {
            link.log.collect { entries ->
                if (active.value !== link) return@collect
                _ui.update { it.copy(log = entries) }
            }
        }
    }

    /** Zeroes the motor PWM then stops the drive mode. */
    private fun sendStop(link: CarLink) {
        link.send(CarCommand.SetThrottle(0))
        link.send(CarCommand.Drive(DriveDirection.STOP))
    }

    private fun selectLink(link: CarLink) {
        val current = active.value
        if (current != null && current !== link) {
            cancelSpeedJob()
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
                speedPercent = 0,
                accelerating = false,
                appliedSpeedPercent = null,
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
        cancelSpeedJob()
        active.value?.disconnect()
    }

    fun refreshPairedDevices() {
        _ui.update { it.copy(pairedDevices = bluetoothLink.pairedDevices()) }
    }

    /**
     * Called when the joystick engages a direction: starts the car at the base speed.
     * If the accelerator button is already held, the speed then ramps up automatically.
     */
    fun press(direction: DriveDirection) {
        if (direction == DriveDirection.STOP) {
            stopMoving(force = true)
            return
        }
        if (_ui.value.connection !is ConnectionState.Connected) return
        val link = active.value ?: return
        cancelSpeedJob()
        _ui.update {
            it.copy(
                mode = direction,
                speedPercent = BASE_SPEED_PERCENT,
            )
        }
        link.send(CarCommand.SetThrottle(BASE_SPEED_PERCENT))
        link.send(CarCommand.Drive(direction))
        restartSpeedJob(link)
    }

    /** Called when the ACCÉLÉRER button goes down: ramps up to max speed while moving. */
    fun startAccelerating() {
        if (_ui.value.connection !is ConnectionState.Connected) return
        if (_ui.value.accelerating) return
        _ui.update { it.copy(accelerating = true) }
        active.value?.let { link ->
            if (_ui.value.isMoving) restartSpeedJob(link)
        }
    }

    /** Called when the ACCÉLÉRER button is released: coasts back to the base speed. */
    fun stopAccelerating() {
        if (!_ui.value.accelerating) return
        _ui.update { it.copy(accelerating = false) }
        active.value?.let { link ->
            if (_ui.value.isMoving) restartSpeedJob(link)
        }
    }

    private fun targetSpeed(state: ControllerUiState): Int = when {
        state.mode == DriveDirection.STOP -> 0
        state.accelerating -> MAX_SPEED_PERCENT
        else -> BASE_SPEED_PERCENT
    }

    /**
     * Steps the speed by [SPEED_STEP_PERCENT] every [RAMP_INTERVAL_MS] toward the current
     * target (100 % when accelerating, 50 % cruise otherwise). Stops when the target is reached.
     */
    private fun restartSpeedJob(link: CarLink) {
        cancelSpeedJob()
        val initial = _ui.value
        if (initial.mode == DriveDirection.STOP) return
        if (initial.speedPercent == targetSpeed(initial)) return
        speedJob = viewModelScope.launch {
            while (isActive) {
                delay(RAMP_INTERVAL_MS)
                val state = _ui.value
                if (state.mode == DriveDirection.STOP || state.connection !is ConnectionState.Connected) break
                val desired = targetSpeed(state)
                val current = state.speedPercent
                if (current == desired) break
                val next = if (current < desired) {
                    (current + SPEED_STEP_PERCENT).coerceAtMost(desired)
                } else {
                    (current - SPEED_STEP_PERCENT).coerceAtLeast(desired)
                }
                _ui.update { it.copy(speedPercent = next) }
                link.send(CarCommand.SetThrottle(next))
            }
            speedJob = null
        }
    }

    private fun cancelSpeedJob() {
        speedJob?.cancel()
        speedJob = null
    }

    /** Called when the joystick returns to the centre or the finger is lifted: dead-man stop. */
    fun release() {
        stopMoving(force = false)
    }

    private fun stopMoving(force: Boolean) {
        cancelSpeedJob()
        val state = _ui.value
        val wasActive = state.mode != DriveDirection.STOP || state.speedPercent != 0
        if (!wasActive && !force) return
        if (wasActive) {
            _ui.update { it.copy(mode = DriveDirection.STOP, speedPercent = 0) }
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
        cancelSpeedJob()
        val state = _ui.value
        val changed = state.mode != DriveDirection.STOP || state.speedPercent != 0 || state.accelerating
        if (changed) {
            _ui.update {
                it.copy(
                    mode = DriveDirection.STOP,
                    speedPercent = 0,
                    accelerating = false,
                )
            }
            if (state.connection is ConnectionState.Connected &&
                (state.mode != DriveDirection.STOP || state.speedPercent != 0)
            ) {
                active.value?.let { sendStop(it) }
            }
        }
    }

    override fun onCleared() {
        cancelSpeedJob()
        if (_ui.value.connection is ConnectionState.Connected) {
            active.value?.let { sendStop(it) }
        }
        active.value?.disconnect()
        demoLink.shutdown()
        bluetoothLink.shutdown()
    }

    companion object {
        const val BASE_SPEED_PERCENT = 50
        const val SPEED_STEP_PERCENT = 5
        const val MAX_SPEED_PERCENT = 100
        const val RAMP_INTERVAL_MS = 150L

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
