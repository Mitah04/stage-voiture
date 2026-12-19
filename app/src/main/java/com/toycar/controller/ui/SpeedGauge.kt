package com.toycar.controller.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toycar.controller.R
import java.util.Locale

/** Full scale of the gauge in m/s (theoretical maximum of the car is about 0.43 m/s). */
const val SPEED_GAUGE_MAX_MPS = 0.50

/**
 * Speedometer-style gauge displaying the **estimated** speed in m/s reported by the car
 * in its `STATE:` telemetry (computed by the car from the students' motor blocks; there is
 * no wheel sensor, so this is a theoretical estimate, not a measurement).
 * The arc colour follows the level: green → amber → red.
 */
@Composable
fun SpeedGauge(
    speedMetersPerSecond: Double?,
    active: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 170.dp,
) {
    val speed = (speedMetersPerSecond ?: 0.0).coerceIn(0.0, SPEED_GAUGE_MAX_MPS)
    val fraction = (speed / SPEED_GAUGE_MAX_MPS).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        label = "estimatedSpeed",
    )
    val colors = MaterialTheme.colorScheme
    val levelColor = when {
        fraction < 0.34f -> Color(0xFF7BE495)
        fraction < 0.67f -> Color(0xFFFFC857)
        else -> Color(0xFFFF6B5E)
    }
    val progressColor by animateColorAsState(targetValue = levelColor, label = "levelColor")
    val compact = size < 150.dp
    val speedText = String.format(Locale.FRANCE, "%.2f", speed)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = (size.toPx() * 0.09f).coerceAtLeast(9.dp.toPx())
            val inset = strokeWidth / 2f + size.toPx() * 0.06f
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 135f
            val fullSweep = 270f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Inner dial disc for depth.
            drawCircle(
                color = colors.surfaceContainer.copy(alpha = 0.55f),
                radius = size.toPx() * 0.31f,
                center = center,
            )

            // Background track.
            drawArc(
                color = colors.surfaceVariant,
                startAngle = startAngle,
                sweepAngle = fullSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Tick marks every 25 % and minor ticks in between.
            for (i in 0..8) {
                val angle = startAngle + fullSweep * (i / 8f)
                val rad = Math.toRadians(angle.toDouble())
                val outerRadius = size.toPx() / 2f - 1.dp.toPx()
                val isMajor = i % 2 == 0
                val innerRadius = outerRadius - if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = if (isMajor) colors.outline else colors.outlineVariant,
                    start = Offset(
                        center.x + Math.cos(rad).toFloat() * innerRadius,
                        center.y + Math.sin(rad).toFloat() * innerRadius,
                    ),
                    end = Offset(
                        center.x + Math.cos(rad).toFloat() * outerRadius,
                        center.y + Math.sin(rad).toFloat() * outerRadius,
                    ),
                    strokeWidth = (if (isMajor) 2.dp else 1.dp).toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Neon glow behind the progress arc.
            if (animatedFraction > 0.001f) {
                drawArc(
                    color = progressColor.copy(alpha = if (active) 0.40f else 0.22f),
                    startAngle = startAngle,
                    sweepAngle = fullSweep * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 1.6f, cap = StrokeCap.Round),
                )
                drawArc(
                    color = progressColor,
                    startAngle = startAngle,
                    sweepAngle = fullSweep * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speedText,
                style = if (compact) {
                    MaterialTheme.typography.headlineLarge
                } else {
                    MaterialTheme.typography.displaySmall
                },
                fontWeight = FontWeight.ExtraBold,
                color = colors.onBackground,
            )
            Text(
                text = stringResource(R.string.speed_unit),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.speed_gauge_caption),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                letterSpacing = 0.8.sp,
                fontSize = 9.sp,
            )
        }
    }
}
