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
    fun `telemetry parses diagonal modes`() {
        assertEquals(
            CarTelemetry(DriveDirection.FORWARD_LEFT, 180, true),
            CarTelemetry.parse("STATE:FL,180,1"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.FORWARD_RIGHT, 100, false),
            CarTelemetry.parse("STATE:FR,100,0"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.BACKWARD_LEFT, 255, true),
            CarTelemetry.parse("STATE:BL,255,1"),
        )
        assertEquals(
            CarTelemetry(DriveDirection.BACKWARD_RIGHT, 0, false),
            CarTelemetry.parse("STATE:BR,0,0"),
        )
    }

    @Test
    fun `throttle percent maps to pwm 0-255`() {
        assertEquals(0, CarCommand.percentToPwm(0))
        assertEquals(128, CarCommand.percentToPwm(50))
        assertEquals(153, CarCommand.percentToPwm(60))
        assertEquals(255, CarCommand.percentToPwm(100))
    }

    @Test
    fun `throttle percent is clamped`() {
        assertEquals(0, CarCommand.percentToPwm(-20))
        assertEquals(255, CarCommand.percentToPwm(150))
        assertEquals("SPD:255", CarCommand.SetThrottle(300).wire)
        assertEquals("SPD:0", CarCommand.SetThrottle(-5).wire)
    }

    @Test
    fun `throttle command wire format`() {
        assertEquals("SPD:153", CarCommand.SetThrottle(60).wire)
        assertEquals(153, CarCommand.SetThrottle(60).pwm)
    }

    @Test
    fun `led command wire format`() {
        assertEquals("LED:1", CarCommand.SetLed(true).wire)
        assertEquals("LED:0", CarCommand.SetLed(false).wire)
    }

    @Test
    fun `telemetry parses valid state line`() {
        val t = CarTelemetry.parse("STATE:F,153,1")
        assertEquals(CarTelemetry(DriveDirection.FORWARD, 153, true), t)
        assertEquals(60, t!!.throttlePercent)
    }

    @Test
    fun `telemetry tolerates whitespace and line endings`() {
        assertEquals(
            CarTelemetry(DriveDirection.STOP, 0, false),
            CarTelemetry.parse("  STATE:S,0,0\r\n"),
        )
    }

    @Test
    fun `telemetry rejects malformed lines`() {
        assertNull(CarTelemetry.parse(""))
        assertNull(CarTelemetry.parse("hello"))
        assertNull(CarTelemetry.parse("STATE:X,10,0"))
        assertNull(CarTelemetry.parse("STATE:F,300,0"))
        assertNull(CarTelemetry.parse("STATE:F,-1,0"))
        assertNull(CarTelemetry.parse("STATE:F,abc,0"))
        assertNull(CarTelemetry.parse("STATE:F,10,2"))
        assertNull(CarTelemetry.parse("STATE:F,10"))
    }

    @Test
    fun `telemetry round trips through wire format`() {
        val state = CarTelemetry(DriveDirection.RIGHT, 128, true)
        assertEquals(state, CarTelemetry.parse(state.toWire()))
        assertEquals(50, state.throttlePercent)
    }
}
