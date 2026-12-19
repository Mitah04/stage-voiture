package com.toycar.controller.ui

import com.toycar.controller.car.DriveDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class JoystickMathTest {

    private val travel = 100f

    private fun offsetAt(angleDeg: Double, radius: Float = 60f): Pair<Float, Float> {
        val rad = Math.toRadians(angleDeg)
        return (cos(rad) * radius).toFloat() to (sin(rad) * radius).toFloat()
    }

    @Test
    fun `centre and small movements are inside the dead zone`() {
        assertNull(joystickDirection(0f, 0f, travel))
        assertNull(joystickDirection(10f, 0f, travel))
        assertNull(joystickDirection(0f, -20f, travel))
        assertNull(joystickDirection(20f, 20f, travel)) // 28 % < 30 %
    }

    @Test
    fun `four cardinal directions`() {
        assertEquals(DriveDirection.FORWARD, joystickDirection(0f, -50f, travel))
        assertEquals(DriveDirection.BACKWARD, joystickDirection(0f, 50f, travel))
        assertEquals(DriveDirection.LEFT, joystickDirection(-50f, 0f, travel))
        assertEquals(DriveDirection.RIGHT, joystickDirection(50f, 0f, travel))
    }

    @Test
    fun `four diagonal directions`() {
        assertEquals(DriveDirection.FORWARD_RIGHT, joystickDirection(50f, -50f, travel))
        assertEquals(DriveDirection.BACKWARD_RIGHT, joystickDirection(50f, 50f, travel))
        assertEquals(DriveDirection.BACKWARD_LEFT, joystickDirection(-50f, 50f, travel))
        assertEquals(DriveDirection.FORWARD_LEFT, joystickDirection(-50f, -50f, travel))
    }

    @Test
    fun `eight 45 degree sectors`() {
        assertEquals(DriveDirection.RIGHT, offsetAt(0.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.BACKWARD_RIGHT, offsetAt(45.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.BACKWARD, offsetAt(90.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.BACKWARD_LEFT, offsetAt(135.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.LEFT, offsetAt(180.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.FORWARD_LEFT, offsetAt(-135.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.FORWARD, offsetAt(-90.0).let { (x, y) -> joystickDirection(x, y, travel) })
        assertEquals(DriveDirection.FORWARD_RIGHT, offsetAt(-45.0).let { (x, y) -> joystickDirection(x, y, travel) })
    }

    @Test
    fun `sector boundaries sit halfway between directions`() {
        assertEquals(
            DriveDirection.FORWARD,
            offsetAt(-68.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
        assertEquals(
            DriveDirection.FORWARD_RIGHT,
            offsetAt(-67.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
        assertEquals(
            DriveDirection.FORWARD_RIGHT,
            offsetAt(-23.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
        assertEquals(
            DriveDirection.RIGHT,
            offsetAt(-22.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
        assertEquals(
            DriveDirection.RIGHT,
            offsetAt(22.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
        assertEquals(
            DriveDirection.BACKWARD_RIGHT,
            offsetAt(23.0).let { (x, y) -> joystickDirection(x, y, travel) },
        )
    }

    @Test
    fun `dead zone boundary uses magnitude of the full offset`() {
        assertNull(joystickDirection(21f, 21f, travel)) // ~29.7 %
        assertEquals(DriveDirection.BACKWARD_RIGHT, joystickDirection(22f, 22f, travel)) // ~31.1 %
    }

    @Test
    fun `non positive travel is ignored`() {
        assertNull(joystickDirection(50f, 0f, 0f))
        assertNull(joystickDirection(50f, 0f, -10f))
    }

    @Test
    fun `offsets beyond travel still resolve to a direction`() {
        assertEquals(DriveDirection.FORWARD, joystickDirection(0f, -500f, travel))
        assertEquals(DriveDirection.FORWARD_LEFT, joystickDirection(-500f, -500f, travel))
    }
}
