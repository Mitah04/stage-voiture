package com.toycar.controller.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.toycar.controller.R
import com.toycar.controller.car.DriveDirection
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fraction of the stick travel that is ignored around the centre. */
internal const val JOYSTICK_DEAD_ZONE = 0.30f

/**
 * Maps a stick offset (pixels relative to the base centre, y pointing down) to one of
 * the eight drive directions, or null inside the dead zone. Each direction owns a 45°
 * sector centred on that direction, so diagonals produce FL/FR/BL/BR.
 */
internal fun joystickDirection(
    dx: Float,
    dy: Float,
    travel: Float,
    deadZone: Float = JOYSTICK_DEAD_ZONE,
): DriveDirection? {
    if (travel <= 0f) return null
    val nx = dx / travel
    val ny = dy / travel
    val magnitude = hypot(nx.toDouble(), ny.toDouble()).toFloat()
    if (magnitude < deadZone) return null
    val angle = Math.toDegrees(atan2(ny.toDouble(), nx.toDouble())) // -180..180, 0 = right
    val sector = (((angle + 22.5 + 360.0) % 360.0) / 45.0).toInt().coerceIn(0, 7)
    return SECTORS[sector]
}

// Sector 0 starts at -22.5° (right) and advances clockwise on screen (y down).
private val SECTORS = arrayOf(
    DriveDirection.RIGHT,
    DriveDirection.BACKWARD_RIGHT,
    DriveDirection.BACKWARD,
    DriveDirection.BACKWARD_LEFT,
    DriveDirection.LEFT,
    DriveDirection.FORWARD_LEFT,
    DriveDirection.FORWARD,
    DriveDirection.FORWARD_RIGHT,
)

private val IdleArrow = Color(0xFF3F5870)
private val ActiveArrow = Color(0xFFFFC857)

/**
 * On-screen analog-style joystick. Dragging the thumb away from the centre starts the
 * selected direction (press-and-hold semantics); returning to the centre or lifting the
 * finger releases it, which stops the car. The thumb springs back to the centre on release.
 */
@Composable
fun Joystick(
    enabled: Boolean,
    onDirectionPress: (DriveDirection) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPress by rememberUpdatedState(onDirectionPress)
    val currentOnRelease by rememberUpdatedState(onRelease)

    // Position of the thumb while dragging.
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    // Spring animation used to bring the thumb back to the centre on release.
    val snapAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var snapping by remember { mutableStateOf(false) }
    var activeDirection by remember { mutableStateOf<DriveDirection?>(null) }

    val description = stringResource(R.string.joystick_cd)
    val centerLabel = stringResource(R.string.joystick_center)
    val activeLabel = when (activeDirection) {
        DriveDirection.FORWARD -> stringResource(R.string.dir_forward)
        DriveDirection.BACKWARD -> stringResource(R.string.dir_backward)
        DriveDirection.LEFT -> stringResource(R.string.dir_left)
        DriveDirection.RIGHT -> stringResource(R.string.dir_right)
        DriveDirection.FORWARD_LEFT -> stringResource(R.string.dir_forward_left)
        DriveDirection.FORWARD_RIGHT -> stringResource(R.string.dir_forward_right)
        DriveDirection.BACKWARD_LEFT -> stringResource(R.string.dir_backward_left)
        DriveDirection.BACKWARD_RIGHT -> stringResource(R.string.dir_backward_right)
        else -> centerLabel
    }
    val stateText = if (activeDirection == null) {
        centerLabel
    } else {
        stringResource(R.string.joystick_moving, activeLabel)
    }

    val thumbSize = size * 0.40f
    val active = activeDirection != null
    val shownOffset = if (snapping) snapAnim.value else dragOffset

    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                contentDescription = description
                stateDescription = stateText
            }
            .pointerInput(enabled, size) {
                if (!currentEnabled) return@pointerInput
                val baseWidth = this.size.width.toFloat()
                val baseHeight = this.size.height.toFloat()
                val thumbRadiusPx = thumbSize.toPx() / 2f
                val travelPx = (baseWidth / 2f - thumbRadiusPx - 6.dp.toPx()).coerceAtLeast(1f)
                val center = Offset(baseWidth / 2f, baseHeight / 2f)

                coroutineScope {
                    val gestureScope = this
                    var snapJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        snapJob?.cancel()
                        snapping = false

                        var lastDirection: DriveDirection? = null

                        fun update(position: Offset) {
                            val raw = Offset(position.x - center.x, position.y - center.y)
                            val length = hypot(raw.x, raw.y)
                            val clamped = if (length > travelPx && length > 0f) {
                                Offset(raw.x / length * travelPx, raw.y / length * travelPx)
                            } else {
                                raw
                            }
                            dragOffset = clamped
                            val newDirection = joystickDirection(clamped.x, clamped.y, travelPx)
                            if (newDirection != lastDirection) {
                                lastDirection = newDirection
                                activeDirection = newDirection
                                if (newDirection == null) {
                                    currentOnRelease()
                                } else {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnPress(newDirection)
                                }
                            }
                        }

                        try {
                            update(down.position)
                            down.consume()
                            drag(down.id) { change ->
                                update(change.position)
                                change.consume()
                            }
                        } finally {
                            if (lastDirection != null) {
                                lastDirection = null
                                activeDirection = null
                                currentOnRelease()
                            }
                            val releasedOffset = dragOffset
                            snapJob = gestureScope.launch {
                                snapAnim.snapTo(releasedOffset)
                                snapping = true
                                snapAnim.animateTo(
                                    targetValue = Offset.Zero,
                                    animationSpec = spring(
                                        dampingRatio = 0.65f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                                dragOffset = Offset.Zero
                                snapping = false
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Base pad.
        Canvas(modifier = Modifier.matchParentSize()) {
            val radius = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)

            if (active) {
                drawCircle(
                    color = ActiveArrow.copy(alpha = 0.10f),
                    radius = radius,
                    center = c,
                )
            }

            // Dish with a light gradient and bright rim.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1E2D40), Color(0xFF0A1018)),
                    center = Offset(c.x - radius * 0.25f, c.y - radius * 0.30f),
                    radius = radius * 1.4f,
                ),
                radius = radius - 2.dp.toPx(),
                center = c,
            )
            drawCircle(
                color = if (active) ActiveArrow.copy(alpha = 0.85f) else colors.primary.copy(alpha = 0.55f),
                radius = radius - 2.dp.toPx(),
                center = c,
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = colors.outlineVariant.copy(alpha = 0.75f),
                radius = radius * 0.70f,
                center = c,
                style = Stroke(width = 1.5.dp.toPx()),
            )

            // Cardinal direction chevrons (diagonals light up both axes).
            val goForward = activeDirection == DriveDirection.FORWARD ||
                activeDirection == DriveDirection.FORWARD_LEFT ||
                activeDirection == DriveDirection.FORWARD_RIGHT
            val goBackward = activeDirection == DriveDirection.BACKWARD ||
                activeDirection == DriveDirection.BACKWARD_LEFT ||
                activeDirection == DriveDirection.BACKWARD_RIGHT
            val goLeft = activeDirection == DriveDirection.LEFT ||
                activeDirection == DriveDirection.FORWARD_LEFT ||
                activeDirection == DriveDirection.BACKWARD_LEFT
            val goRight = activeDirection == DriveDirection.RIGHT ||
                activeDirection == DriveDirection.FORWARD_RIGHT ||
                activeDirection == DriveDirection.BACKWARD_RIGHT
            val arrowDistance = radius * 0.82f
            val arrowSize = radius * 0.085f
            drawChevron(c, -90f, arrowDistance, arrowSize, goForward)
            drawChevron(c, 90f, arrowDistance, arrowSize, goBackward)
            drawChevron(c, 180f, arrowDistance, arrowSize, goLeft)
            drawChevron(c, 0f, arrowDistance, arrowSize, goRight)
        }

        // Movable thumb (rim + glossy cap).
        Box(
            modifier = Modifier
                .offset { IntOffset(shownOffset.x.roundToInt(), shownOffset.y.roundToInt()) }
                .size(thumbSize),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(y = 4.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF050D15)),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            if (active) {
                                listOf(Color(0xFF66D3FF), Color(0xFF2288C9))
                            } else {
                                listOf(Color(0xFF2A8BC7), Color(0xFF16486B))
                            },
                        ),
                    )
                    .border(
                        width = 2.dp,
                        color = if (active) Color(0xFFFFE08A) else colors.primary,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(thumbSize * 0.42f)) {
                    val r = this.size.minDimension / 2f
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.18f),
                        radius = r,
                        center = center,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawChevron(
    center: Offset,
    angleDeg: Float,
    distance: Float,
    sizePx: Float,
    active: Boolean,
) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
    val perp = Offset(-dir.y, dir.x)
    val tip = center + dir * (distance + sizePx)
    val base = center + dir * (distance - sizePx * 0.5f)
    val left = base + perp * sizePx
    val right = base - perp * sizePx
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = path, color = if (active) ActiveArrow else IdleArrow)
}
