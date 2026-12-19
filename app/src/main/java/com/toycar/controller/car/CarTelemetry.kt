package com.toycar.controller.car

/** Telemetry line sent by the car: `STATE:<mode>,<pwm>,<led>`. */
data class CarTelemetry(
    val mode: DriveDirection,
    val pwm: Int,
    val ledOn: Boolean,
) {
    /** PWM converted back to a 0..100 % throttle value. */
    val throttlePercent: Int
        get() = Math.round(pwm.coerceIn(0, 255) * 100.0 / 255.0).toInt()

    fun toWire(): String =
        "STATE:${mode.code},${pwm.coerceIn(0, 255)},${if (ledOn) 1 else 0}"

    companion object {
        const val PREFIX = "STATE:"

        /** Returns null for malformed or unrelated lines so the reader can ignore them. */
        fun parse(line: String): CarTelemetry? {
            val trimmed = line.trim()
            if (!trimmed.startsWith(PREFIX)) return null
            val parts = trimmed.removePrefix(PREFIX).split(",")
            if (parts.size != 3) return null
            val mode = DriveDirection.fromCode(parts[0]) ?: return null
            val pwm = parts[1].trim().toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val ledOn = when (parts[2].trim()) {
                "1" -> true
                "0" -> false
                else -> return null
            }
            return CarTelemetry(mode = mode, pwm = pwm, ledOn = ledOn)
        }
    }
}
