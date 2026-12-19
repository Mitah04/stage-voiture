package com.toycar.controller.car

/** Directions understood by the car firmware. The code is the wire format. */
enum class DriveDirection(val code: String) {
    FORWARD("F"),
    BACKWARD("B"),
    LEFT("L"),
    RIGHT("R"),
    FORWARD_LEFT("FL"),
    FORWARD_RIGHT("FR"),
    BACKWARD_LEFT("BL"),
    BACKWARD_RIGHT("BR"),
    STOP("S");

    companion object {
        fun fromCode(code: String): DriveDirection? =
            entries.firstOrNull { it.code == code.trim().uppercase() }
    }
}

/**
 * Commands sent from the phone to the car (newline-terminated text protocol).
 *
 * Protocol (9600 baud, 8N1):
 *   F / B / L / R / S     drive mode
 *   FL / FR / BL / BR     diagonal drive modes
 *   SPD:<0-255>           motor PWM duty cycle
 *   LED:1 / LED:0         LED on / off
 * The car answers with "STATE:<mode>,<pwm>,<led>" (see [CarTelemetry]).
 */
sealed interface CarCommand {
    val wire: String

    data class Drive(val direction: DriveDirection) : CarCommand {
        override val wire: String get() = direction.code
    }

    data class SetThrottle(val percent: Int) : CarCommand {
        val clampedPercent: Int get() = percent.coerceIn(0, 100)
        val pwm: Int get() = percentToPwm(clampedPercent)
        override val wire: String get() = "SPD:$pwm"
    }

    data class SetLed(val on: Boolean) : CarCommand {
        override val wire: String get() = if (on) "LED:1" else "LED:0"
    }

    companion object {
        /** Maps 0..100 % to 0..255 PWM using integer rounding. */
        fun percentToPwm(percent: Int): Int {
            val clamped = percent.coerceIn(0, 100)
            return (clamped * 255 + 50) / 100
        }
    }
}
