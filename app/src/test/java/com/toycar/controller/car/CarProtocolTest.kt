package com.toycar.controller.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarProtocolTest {

    @Test
    fun `drive commands encode to single letters`() {
        assertEquals("F", CarCommand.Drive(DriveDirection.FORWARD).wire)
        assertEquals("B", CarCommand.Drive(DriveDirection.BACKWARD).wire)
        assertEquals("L", CarCommand.Drive(DriveDirection.LEFT).wire)
        assertEquals("R", CarCommand.Drive(DriveDirection.RIGHT).wire)
        assertEquals("S", CarCommand.Drive(DriveDirection.STOP).wire)
    }

    @Test
    fun `diagonal drive commands encode to FL FR BL BR`() {
        assertEquals("FL", CarCommand.Drive(DriveDirection.FORWARD_LEFT).wire)
        assertEquals("FR", CarCommand.Drive(DriveDirection.FORWARD_RIGHT).wire)
        assertEquals("BL", CarCommand.Drive(DriveDirection.BACKWARD_LEFT).wire)
        assertEquals("BR", CarCommand.Drive(DriveDirection.BACKWARD_RIGHT).wire)
    }

    @Test
    fun `eight directions round trip through codes`() {
        val directions = listOf(
            DriveDirection.FORWARD,
            DriveDirection.BACKWARD,
            DriveDirection.LEFT,
            DriveDirection.RIGHT,
            DriveDirection.FORWARD_LEFT,
            DriveDirection.FORWARD_RIGHT,
            DriveDirection.BACKWARD_LEFT,
            DriveDirection.BACKWARD_RIGHT,
            DriveDirection.STOP,
        )
        for (direction in directions) {
            assertEquals(direction, DriveDirection.fromCode(direction.code))
            assertEquals(direction, DriveDirection.fromCode(direction.code.lowercase()))
        }
    }

    @Test
    fun `ping heartbeat wire format`() {
        assertEquals("PING", CarCommand.Ping.wire)
    }

    @Test
    fun `led command wire format`() {
        assertEquals("LED:1", CarCommand.SetLed(true).wire)
        assertEquals("LED:0", CarCommand.SetLed(false).wire)
    }

    @Test
    fun `telemetry parses diagonal modes`() {
        assertEquals(
            CarTelemetry(DriveDirection.FORWARD_LEFT, 21, true),
            CarTelemetry.parse("STATE:FL,21,1"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.FORWARD_RIGHT, 25, false),
            CarTelemetry.parse("STATE:FR,25,0"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.BACKWARD_LEFT, 24, true),
            CarTelemetry.parse("STATE:BL,24,1"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.BACKWARD_RIGHT, 0, false),
            CarTelemetry.parse("STATE:BR,0,0"),
        )
    }

    @Test
    fun `telemetry parses valid state line and converts cm per second to m per s`() {
        val t = CarTelemetry.parse("STATE:F,25,0")
        assertEquals(CarTelemetry(DriveDirection.FORWARD, 25, false), t)
        assertEquals(0.25, t!!.speedMetersPerSecond, 1e-9)

        val full = CarTelemetry.parse("STATE:F,43,1")
        assertEquals(43, full!!.speedCmS)
        assertEquals(0.43, full.speedMetersPerSecond, 1e-9)

        val stopped = CarTelemetry.parse("STATE:S,0,0")
        assertEquals(0.0, stopped!!.speedMetersPerSecond, 1e-9)
    }

    @Test
    fun `telemetry tolerates whitespace and line endings`() {
        assertEquals(
            CarTelemetry(DriveDirection.STOP, 0, false),
            CarTelemetry.parse("  STATE:S,0,0\r\n"),
        )
    }

    @Test
    fun `telemetry accepts larger speeds within 0-255 for tolerance`() {
        val t = CarTelemetry.parse("STATE:F,255,0")
        assertEquals(255, t!!.speedCmS)
        assertEquals(2.55, t.speedMetersPerSecond, 1e-9)
    }

    @Test
    fun `telemetry rejects malformed lines`() {
        assertNull(CarTelemetry.parse(""))
        assertNull(CarTelemetry.parse("hello"))
        assertNull(CarTelemetry.parse("STATE:X,10,0"))
        assertNull(CarTelemetry.parse("STATE:F,300,0"))
        assertNull(CarTelemetry.parse("STATE:F,256,0"))
        assertNull(CarTelemetry.parse("STATE:F,-1,0"))
        assertNull(CarTelemetry.parse("STATE:F,abc,0"))
        assertNull(CarTelemetry.parse("STATE:F,10,2"))
        assertNull(CarTelemetry.parse("STATE:F,10"))
        assertNull(CarTelemetry.parse("STATE:F,10,0,extra"))
    }

    @Test
    fun `telemetry round trips through wire format`() {
        val state = CarTelemetry(DriveDirection.RIGHT, 43, true)
        assertEquals("STATE:R,43,1", state.toWire())
        assertEquals(state, CarTelemetry.parse(state.toWire()))
        assertEquals(0.43, state.speedMetersPerSecond, 1e-9)
    }

    @Test
    fun `telemetry wire format clamps speed to zero and 255`() {
        assertEquals("STATE:S,0,0", CarTelemetry(DriveDirection.STOP, -5, false).toWire())
        assertEquals("STATE:F,255,0", CarTelemetry(DriveDirection.FORWARD, 999, false).toWire())
    }
}
