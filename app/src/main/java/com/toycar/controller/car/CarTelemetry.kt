package com.toycar.controller.car

/**
 * Telemetry line sent by the car: `STATE:<mode>,<speed_cm_s>,<led>`.
 *
 * [speedCmS] is the **estimated** speed in centimetres per second computed by the car
 * (extension mBlock "Voiture"): 0..43 cm/s, i.e. 0.00..0.43 m/s (theoretical maximum for
 * the 66 mm wheels and the 125 rpm TT motors). Larger values (up to 255) are accepted
 * when parsing, for tolerance and for the demo simulator.
 * [ledOn] is the physical state of the headlight LED on the car.
 */
data class CarTelemetry(
    val mode: DriveDirection,
    val speedCmS: Int,
    val ledOn: Boolean,
) {
    /** Estimated speed in metres per second, as displayed by the gauge. */
    val speedMetersPerSecond: Double
        get() = speedCmS.coerceIn(0, 255) / 100.0

    fun toWire(): String =
        "STATE:${mode.code},${speedCmS.coerceIn(0, 255)},${if (ledOn) 1 else 0}"

    companion object {
        const val PREFIX = "STATE:"

        /** Returns null for malformed or unrelated lines so the reader can ignore them. */
        fun parse(line: String): CarTelemetry? {
            val trimmed = line.trim()
            if (!trimmed.startsWith(PREFIX)) return null
            val parts = trimmed.removePrefix(PREFIX).split(",")
            if (parts.size != 3) return null
            val mode = DriveDirection.fromCode(parts[0]) ?: return null
            val speedCmS = parts[1].trim().toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val ledOn = when (parts[2].trim()) {
                "1" -> true
                "0" -> false
                else -> return null
            }
            return CarTelemetry(mode = mode, speedCmS = speedCmS, ledOn = ledOn)
        }
    }
}
