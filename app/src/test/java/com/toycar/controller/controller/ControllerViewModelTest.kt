package com.toycar.controller.controller

import com.toycar.controller.car.CarDevice
import com.toycar.controller.car.ConnectionState
import com.toycar.controller.car.DriveDirection
import com.toycar.controller.car.LogDirection
import com.toycar.controller.car.MockCarLink
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ControllerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val demoDevice = CarDevice("Voiture démo", "demo", demo = true)

    private class Fixture(scope: TestScope) {
        val demoLink = MockCarLink(
            scope = scope.backgroundScope,
            connectDelayMs = 300L,
            telemetryIntervalMs = 500L,
        )
        val bluetoothLink = MockCarLink(
            scope = scope.backgroundScope,
            connectDelayMs = 300L,
            telemetryIntervalMs = 500L,
        )
        val vm = ControllerViewModel(demoLink, bluetoothLink, CarDevice("Voiture démo", "demo", demo = true))

        fun sentWires(): List<String> = vm.ui.value.log
            .filter { it.direction == LogDirection.SENT }
            .map { it.text }
    }

    private fun TestScope.connectDemo(fixture: Fixture) {
        fixture.vm.connectDemo()
        advanceTimeBy(400L)
        runCurrent()
    }

    @Test
    fun `initial state is disconnected and stopped at zero speed`() = runTest {
        val f = Fixture(this)
        val state = f.vm.ui.value
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertFalse(state.isConnected)
        assertFalse(state.isMoving)
        assertFalse(state.accelerating)
        assertEquals(DriveDirection.STOP, state.mode)
        assertEquals(0, state.speedPercent)
        assertFalse(state.ledOn)
        assertNull(state.appliedSpeedPercent)
    }

    @Test
    fun `demo connection syncs speed and led to the car`() = runTest {
        val f = Fixture(this)
        f.vm.connectDemo()
        advanceTimeBy(100L)
        runCurrent()
        assertTrue(f.vm.ui.value.connection is ConnectionState.Connecting)

        advanceTimeBy(250L)
        runCurrent()
        val state = f.vm.ui.value
        assertTrue(state.connection is ConnectionState.Connected)
        assertTrue((state.connection as ConnectionState.Connected).device.demo)
        assertEquals(0, state.speedPercent)
        assertEquals(0, state.appliedSpeedPercent)
        assertEquals(listOf("SPD:0", "LED:0"), f.sentWires())
    }

    @Test
    fun `direction buttons are ignored while disconnected`() = runTest {
        val f = Fixture(this)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertFalse(f.vm.ui.value.accelerating)
        assertTrue(f.sentWires().isEmpty())
        advanceTimeBy(1000L)
        runCurrent()
        assertTrue(f.sentWires().isEmpty())
    }

    @Test
    fun `holding a direction drives at base speed without accelerator`() = runTest {
        val f = Fixture(this)
        connectDemo(f)

        f.vm.press(DriveDirection.FORWARD)
        assertEquals(DriveDirection.FORWARD, f.vm.ui.value.mode)
        assertTrue(f.vm.ui.value.isMoving)
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals(listOf("SPD:128", "F"), f.sentWires().drop(2))

        val sentCount = f.sentWires().size
        advanceTimeBy(2000L)
        runCurrent()
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals(sentCount, f.sentWires().size)
        assertEquals(50, f.vm.ui.value.appliedSpeedPercent)
    }

    @Test
    fun `holding accelerate while moving ramps up to 100 and caps`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)

        f.vm.startAccelerating()
        assertTrue(f.vm.ui.value.accelerating)
        assertEquals(50, f.vm.ui.value.speedPercent)

        advanceTimeBy(150L)
        runCurrent()
        assertEquals(55, f.vm.ui.value.speedPercent)
        assertEquals("SPD:140", f.sentWires().last())

        advanceTimeBy(1500L)
        runCurrent()
        assertEquals(100, f.vm.ui.value.speedPercent)
        assertEquals("SPD:255", f.sentWires().last())
        assertEquals(100, f.vm.ui.value.appliedSpeedPercent)

        val sentCount = f.sentWires().size
        advanceTimeBy(2000L)
        runCurrent()
        assertEquals(100, f.vm.ui.value.speedPercent)
        assertEquals(sentCount, f.sentWires().size)
    }

    @Test
    fun `releasing accelerate coasts back to base speed while still moving`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()

        advanceTimeBy(600L)
        runCurrent()
        assertEquals(70, f.vm.ui.value.speedPercent)

        f.vm.stopAccelerating()
        assertFalse(f.vm.ui.value.accelerating)
        assertEquals(DriveDirection.FORWARD, f.vm.ui.value.mode)

        advanceTimeBy(150L)
        runCurrent()
        assertEquals(65, f.vm.ui.value.speedPercent)

        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals("SPD:128", f.sentWires().last())
        assertEquals(DriveDirection.FORWARD, f.vm.ui.value.mode)

        val sentCount = f.sentWires().size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals(sentCount, f.sentWires().size)
    }

    @Test
    fun `accelerator held before moving ramps once a direction is engaged`() = runTest {
        val f = Fixture(this)
        connectDemo(f)

        val initialSent = f.sentWires().size
        f.vm.startAccelerating()
        assertTrue(f.vm.ui.value.accelerating)
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertEquals(initialSent, f.sentWires().size)

        f.vm.press(DriveDirection.FORWARD)
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals(listOf("SPD:128", "F"), f.sentWires().takeLast(2))

        advanceTimeBy(150L)
        runCurrent()
        assertEquals(55, f.vm.ui.value.speedPercent)

        advanceTimeBy(1500L)
        runCurrent()
        assertEquals(100, f.vm.ui.value.speedPercent)
    }

    @Test
    fun `releasing the joystick stops the car resets speed and cancels the ramp`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(60, f.vm.ui.value.speedPercent)

        f.vm.release()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertFalse(f.vm.ui.value.isMoving)
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertEquals(listOf("SPD:0", "S"), f.sentWires().takeLast(2))
        assertEquals(0, f.vm.ui.value.appliedSpeedPercent)

        val sentCount = f.sentWires().size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(sentCount, f.sentWires().size)
        assertEquals(0, f.vm.ui.value.speedPercent)
    }

    @Test
    fun `releasing when already stopped does not send anything`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        val sentCount = f.sentWires().size
        f.vm.release()
        assertEquals(sentCount, f.sentWires().size)
    }

    @Test
    fun `all eight directions send their code with a fresh base speed`() = runTest {
        val f = Fixture(this)
        connectDemo(f)

        val directions = listOf(
            DriveDirection.FORWARD to "F",
            DriveDirection.BACKWARD to "B",
            DriveDirection.LEFT to "L",
            DriveDirection.RIGHT to "R",
            DriveDirection.FORWARD_LEFT to "FL",
            DriveDirection.FORWARD_RIGHT to "FR",
            DriveDirection.BACKWARD_LEFT to "BL",
            DriveDirection.BACKWARD_RIGHT to "BR",
        )
        for ((direction, code) in directions) {
            f.vm.press(direction)
            assertEquals(50, f.vm.ui.value.speedPercent)
            assertEquals(listOf("SPD:128", code), f.sentWires().takeLast(2))
            f.vm.release()
            assertEquals(listOf("SPD:0", "S"), f.sentWires().takeLast(2))
        }
    }

    @Test
    fun `pressing a new direction restarts at base speed and keeps accelerating`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(60, f.vm.ui.value.speedPercent)

        f.vm.press(DriveDirection.FORWARD_LEFT)
        assertEquals(DriveDirection.FORWARD_LEFT, f.vm.ui.value.mode)
        assertEquals(50, f.vm.ui.value.speedPercent)
        assertEquals(listOf("SPD:128", "FL"), f.sentWires().takeLast(2))

        advanceTimeBy(150L)
        runCurrent()
        assertEquals(55, f.vm.ui.value.speedPercent)
    }

    @Test
    fun `host pause stops the car resets accelerator and cancels the ramp`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(60, f.vm.ui.value.speedPercent)

        f.vm.onHostPause()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertFalse(f.vm.ui.value.accelerating)
        assertEquals(listOf("SPD:0", "S"), f.sentWires().takeLast(2))

        val sentCount = f.sentWires().size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(sentCount, f.sentWires().size)
    }

    @Test
    fun `led toggle flips state and sends command`() = runTest {
        val f = Fixture(this)
        connectDemo(f)

        f.vm.toggleLed()
        assertTrue(f.vm.ui.value.ledOn)
        assertEquals("LED:1", f.sentWires().last())

        f.vm.toggleLed()
        assertFalse(f.vm.ui.value.ledOn)
        assertEquals("LED:0", f.sentWires().last())
    }

    @Test
    fun `led toggle before connecting is applied on connect`() = runTest {
        val f = Fixture(this)
        f.vm.toggleLed()
        assertTrue(f.vm.ui.value.ledOn)
        assertTrue(f.sentWires().isEmpty())

        connectDemo(f)
        assertEquals("LED:1", f.sentWires().last())
    }

    @Test
    fun `disconnect resets driving state speed accelerator and telemetry`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        f.vm.startAccelerating()
        advanceTimeBy(300L)
        runCurrent()

        f.vm.disconnect()
        val state = f.vm.ui.value
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(DriveDirection.STOP, state.mode)
        assertEquals(0, state.speedPercent)
        assertFalse(state.accelerating)
        assertNull(state.appliedSpeedPercent)

        val sentCount = f.sentWires().size
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertEquals(sentCount, f.sentWires().size)
    }

    @Test
    fun `can switch from demo to bluetooth device`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        assertEquals(ConnectionState.Connected(demoDevice), f.vm.ui.value.connection)

        val hc05 = CarDevice("HC-05", "98:D3:31:F5:12:34")
        f.vm.connect(hc05)
        assertEquals(ConnectionState.Disconnected, f.demoLink.connection.value)
        assertEquals(ConnectionState.Connecting(hc05), f.vm.ui.value.connection)
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals(0, f.vm.ui.value.speedPercent)
        assertFalse(f.vm.ui.value.accelerating)
        // Demo car was stopped before disconnecting.
        assertTrue(f.demoLink.log.value.any { it.text == "S" })

        advanceTimeBy(400L)
        runCurrent()
        assertEquals(ConnectionState.Connected(hc05), f.vm.ui.value.connection)
        assertFalse(f.vm.ui.value.connection.let { it is ConnectionState.Connected && it.device.demo })
        assertEquals(listOf("SPD:0", "LED:0"), f.sentWires().takeLast(2))
    }

    @Test
    fun `demo device flag routes to demo link`() = runTest {
        val f = Fixture(this)
        f.vm.connect(demoDevice)
        advanceTimeBy(400L)
        runCurrent()
        assertTrue(f.vm.ui.value.connection is ConnectionState.Connected)
        assertTrue(f.demoLink.connection.value is ConnectionState.Connected)
        assertEquals(ConnectionState.Disconnected, f.bluetoothLink.connection.value)
    }
}
