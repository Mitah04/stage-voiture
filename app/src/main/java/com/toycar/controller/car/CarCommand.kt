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
 *   F / B / L / R         drive mode
 *   FL / FR / BL / BR     diagonal drive modes (8-way joystick)
 *   S                     stop
 *   PING                  heartbeat sent while a direction is held (keeps the car's
 *                         safety watchdog alive; it has no other effect)
 *   LED:1 / LED:0         headlight button state (toggle)
 *
 * The speed/power of the motors is chosen by the students' mBlock program in the car
 * (extension "Voiture"): the application does not send any speed command.
 * The car answers with "STATE:<mode>,<speed_cm_s>,<led>" (see [CarTelemetry]).
 */
sealed interface CarCommand {
    val wire: String

    data class Drive(val direction: DriveDirection) : CarCommand {
        override val wire: String get() = direction.code
    }

    data class SetLed(val on: Boolean) : CarCommand {
        override val wire: String get() = if (on) "LED:1" else "LED:0"
    }

    /** Heartbeat: not shown in the on-screen journal, no effect other than feeding the watchdog. */
    data object Ping : CarCommand {
        override val wire: String get() = "PING"
    }
}
