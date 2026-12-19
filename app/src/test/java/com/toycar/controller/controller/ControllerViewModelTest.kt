package com.toycar.controller.controller

import com.toycar.controller.car.CarCommand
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

        /** Sent lines shown in the journal (heartbeat PINGs are filtered out by the links). */
        fun sentWires(): List<String> = vm.ui.value.log
            .filter { it.direction == LogDirection.SENT }
            .map { it.text }

        fun allSentWires(link: MockCarLink): List<String> = link.sentCommands.map { it.wire }

        fun pingCount(link: MockCarLink): Int = link.sentCommands.count { it is CarCommand.Ping }
    }

    private fun TestScope.connectDemo(f: Fixture) {
        f.vm.connectDemo()
        advanceTimeBy(400L)
        runCurrent()
    }

    @Test
    fun `initial state is disconnected stopped without speed`() = runTest {
        val f = Fixture(this)
        val state = f.vm.ui.value
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertFalse(state.isConnected)
        assertFalse(state.isMoving)
        assertEquals(DriveDirection.STOP, state.mode)
        assertFalse(state.ledOn)
        assertNull(state.estimatedSpeedMetersPerSecond)
        assertTrue(state.log.isEmpty())
    }

    @Test
    fun `demo connection syncs only the led and shows zero estimated speed`() = runTest {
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
        assertEquals(0.0, state.estimatedSpeedMetersPerSecond!!, 1e-9)
        assertEquals(listOf("LED:0"), f.sentWires())
        assertTrue(f.allSentWires(f.demoLink).none { it.startsWith("SPD") })
    }

    @Test
    fun `direction buttons are ignored while disconnected`() = runTest {
        val f = Fixture(this)
        f.vm.press(DriveDirection.FORWARD)
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertTrue(f.sentWires().isEmpty())
        advanceTimeBy(1000L)
        runCurrent()
        assertTrue(f.demoLink.sentCommands.isEmpty())
        assertTrue(f.bluetoothLink.sentCommands.isEmpty())
    }

    @Test
    fun `holding a direction sends it then a periodic heartbeat hidden from the journal`() = runTest {
        val f = Fixture(this)
        connectDemo(f)

        f.vm.press(DriveDirection.FORWARD)
        runCurrent()
        assertEquals(DriveDirection.FORWARD, f.vm.ui.value.mode)
        assertTrue(f.vm.ui.value.isMoving)
        assertEquals("F", f.demoLink.sentCommands.last().wire)
        assertEquals("F", f.sentWires().last())
        assertTrue(f.sentWires().none { it.startsWith("SPD") })
        assertEquals(0, f.pingCount(f.demoLink))

        advanceTimeBy(200L)
        runCurrent()
        assertEquals(1, f.pingCount(f.demoLink))
        assertTrue(f.sentWires().none { it == "PING" })

        advanceTimeBy(400L)
        runCurrent()
        assertEquals(3, f.pingCount(f.demoLink))
        assertEquals(DriveDirection.FORWARD, f.vm.ui.value.mode)
        assertEquals(0.25, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        // Always stop at the end of the test: a running heartbeat would never let runTest finish.
        f.vm.release()
        runCurrent()
    }

    @Test
    fun `estimated speed comes from the car telemetry`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        assertEquals(0.0, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        f.vm.press(DriveDirection.FORWARD)
        runCurrent()
        assertEquals(0.25, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        f.vm.press(DriveDirection.FORWARD_LEFT)
        runCurrent()
        assertEquals(0.21, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        f.vm.press(DriveDirection.BACKWARD_LEFT)
        runCurrent()
        assertEquals(0.24, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        f.vm.release()
        runCurrent()
        assertEquals(0.0, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)
    }

    @Test
    fun `releasing the joystick stops the car and cancels the heartbeat`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(450L)
        runCurrent()
        assertEquals(2, f.pingCount(f.demoLink))

        f.vm.release()
        runCurrent()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertFalse(f.vm.ui.value.isMoving)
        assertEquals("S", f.demoLink.sentCommands.last().wire)
        assertEquals("S", f.sentWires().last())
        assertEquals(0.0, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        val sentCount = f.demoLink.sentCommands.size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(sentCount, f.demoLink.sentCommands.size)
        assertEquals(2, f.pingCount(f.demoLink))
    }

    @Test
    fun `releasing when already stopped does not send anything`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        val sentCount = f.demoLink.sentCommands.size
        f.vm.release()
        runCurrent()
        assertEquals(sentCount, f.demoLink.sentCommands.size)
    }

    @Test
    fun `all eight directions send their code and release sends stop`() = runTest {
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
            runCurrent()
            assertEquals(code, f.demoLink.sentCommands.last().wire)
            assertEquals(code, f.sentWires().last())
            f.vm.release()
            runCurrent()
            assertEquals("S", f.demoLink.sentCommands.last().wire)
            assertEquals("S", f.sentWires().last())
        }
        assertTrue(f.sentWires().none { it.startsWith("SPD") })
    }

    @Test
    fun `changing direction while moving sends the new code without stop and keeps the heartbeat`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(200L)
        runCurrent()
        assertEquals(1, f.pingCount(f.demoLink))

        f.vm.press(DriveDirection.FORWARD_LEFT)
        runCurrent()
        assertEquals(DriveDirection.FORWARD_LEFT, f.vm.ui.value.mode)
        assertEquals("FL", f.demoLink.sentCommands.last().wire)
        assertEquals(0.21, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)
        assertTrue(f.sentWires().none { it == "S" })

        advanceTimeBy(200L)
        runCurrent()
        assertEquals(2, f.pingCount(f.demoLink))

        f.vm.release()
        runCurrent()
        assertEquals("S", f.demoLink.sentCommands.last().wire)
    }

    @Test
    fun `host pause stops the car and cancels the heartbeat`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(200L)
        runCurrent()
        assertEquals(1, f.pingCount(f.demoLink))

        f.vm.onHostPause()
        runCurrent()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals("S", f.demoLink.sentCommands.last().wire)
        assertEquals("S", f.sentWires().last())
        assertEquals(0.0, f.vm.ui.value.estimatedSpeedMetersPerSecond!!, 1e-9)

        val sentCount = f.demoLink.sentCommands.size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(sentCount, f.demoLink.sentCommands.size)

        // Pausing again while already stopped does nothing.
        f.vm.onHostPause()
        runCurrent()
        assertEquals(sentCount, f.demoLink.sentCommands.size)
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
        assertEquals("LED:1", f.demoLink.sentCommands.last().wire)
        assertEquals(listOf("LED:1"), f.sentWires())
    }

    @Test
    fun `led toggle is not sent while disconnected`() = runTest {
        val f = Fixture(this)
        f.vm.toggleLed()
        advanceTimeBy(500L)
        runCurrent()
        assertTrue(f.demoLink.sentCommands.isEmpty())
        assertTrue(f.bluetoothLink.sentCommands.isEmpty())
        assertTrue(f.vm.ui.value.ledOn)
    }

    @Test
    fun `disconnect resets driving state and telemetry and cancels the heartbeat`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(200L)
        runCurrent()

        f.vm.disconnect()
        runCurrent()
        val state = f.vm.ui.value
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(DriveDirection.STOP, state.mode)
        assertNull(state.estimatedSpeedMetersPerSecond)

        val sentCount = f.demoLink.sentCommands.size
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertEquals(sentCount, f.demoLink.sentCommands.size)
    }

    @Test
    fun `connection loss stops the driving state and the heartbeat`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        f.vm.press(DriveDirection.FORWARD)
        advanceTimeBy(200L)
        runCurrent()

        f.demoLink.disconnect()
        runCurrent()
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertNull(f.vm.ui.value.estimatedSpeedMetersPerSecond)

        val sentCount = f.demoLink.sentCommands.size
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(sentCount, f.demoLink.sentCommands.size)
    }

    @Test
    fun `can switch from demo to bluetooth device`() = runTest {
        val f = Fixture(this)
        connectDemo(f)
        assertEquals(ConnectionState.Connected(demoDevice), f.vm.ui.value.connection)

        val hc05 = CarDevice("HC-05", "98:D3:31:F5:12:34")
        f.vm.connect(hc05)
        runCurrent()
        assertEquals(ConnectionState.Disconnected, f.demoLink.connection.value)
        assertEquals(ConnectionState.Connecting(hc05), f.vm.ui.value.connection)
        assertEquals(DriveDirection.STOP, f.vm.ui.value.mode)
        assertNull(f.vm.ui.value.estimatedSpeedMetersPerSecond)
        // Demo car was stopped before disconnecting (plain S, no speed command).
        assertTrue(f.demoLink.sentCommands.any { it.wire == "S" })
        assertTrue(f.allSentWires(f.demoLink).none { it.startsWith("SPD") })

        advanceTimeBy(400L)
        runCurrent()
        assertEquals(ConnectionState.Connected(hc05), f.vm.ui.value.connection)
        assertFalse(f.vm.ui.value.connection.let { it is ConnectionState.Connected && it.device.demo })
        assertEquals(listOf("LED:0"), f.sentWires())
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
