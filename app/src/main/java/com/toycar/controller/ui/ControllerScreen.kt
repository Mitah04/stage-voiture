package com.toycar.controller.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.toycar.controller.R
import com.toycar.controller.car.CarDevice
import com.toycar.controller.car.ConnectionState
import com.toycar.controller.car.DriveDirection
import com.toycar.controller.car.LogDirection
import com.toycar.controller.car.LogEntry
import com.toycar.controller.controller.ControllerUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Landscape gamepad controller:
 *  - LEFT thumb: joystick; holding a direction accelerates automatically;
 *  - RIGHT side: speedometer gauge (current speed %) + circular PHARE button.
 */
@Composable
fun ControllerScreen(
    ui: ControllerUiState,
    onPress: (DriveDirection) -> Unit,
    onRelease: () -> Unit,
    onAccelerateStart: () -> Unit,
    onAccelerateStop: () -> Unit,
    onLedToggle: () -> Unit,
    onConnectDemo: () -> Unit,
    onConnectDevice: (CarDevice) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshDevices: () -> Unit,
) {
    var showConnectionSheet by rememberSaveable { mutableStateOf(false) }
    var showLog by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0D1620), Color(0xFF070A0F)),
                ),
            )
            .drawBehind {
                // Subtle diagonal carbon-style stripes.
                val stripeGap = 30.dp.toPx()
                val stripeWidth = 10.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.022f),
                        start = Offset(x, 0f),
                        end = Offset(x + size.height, size.height),
                        strokeWidth = stripeWidth,
                    )
                    x += stripeGap
                }
                // Team-coloured glows behind each half.
                val leftCenter = Offset(size.width * 0.25f, size.height * 0.55f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF4FC3F7).copy(alpha = 0.11f), Color.Transparent),
                        center = leftCenter,
                        radius = size.height * 0.85f,
                    ),
                    radius = size.height * 0.85f,
                    center = leftCenter,
                )
                val rightCenter = Offset(size.width * 0.75f, size.height * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFB74D).copy(alpha = 0.09f), Color.Transparent),
                        center = rightCenter,
                        radius = size.height * 0.85f,
                    ),
                    radius = size.height * 0.85f,
                    center = rightCenter,
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(top = 2.dp, bottom = 4.dp),
        ) {
            // Top bar: status (opens connection sheet) + log toggle.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp),
            ) {
                StatusPill(
                    connection = ui.connection,
                    onClick = { showConnectionSheet = true },
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                TextButton(
                    onClick = { showLog = !showLog },
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = stringResource(
                            if (showLog) R.string.journal_hide else R.string.journal_show,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // ---------- LEFT PANEL: joystick ----------
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val joystickSize = minOf(maxHeight - 40.dp, maxWidth - 16.dp)
                        .coerceIn(96.dp, 250.dp)
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Joystick(
                            enabled = ui.isConnected,
                            onDirectionPress = onPress,
                            onRelease = onRelease,
                            size = joystickSize,
                        )
                        if (!ui.isConnected) {
                            Text(
                                text = stringResource(R.string.not_connected_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }

                // Faint divider between the two halves.
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.outlineVariant),
                )

                // ---------- RIGHT PANEL: gauge + ACCÉLÉRER + PHARE ----------
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val gaugeSize = minOf(maxHeight * 0.62f, maxWidth - 130.dp)
                        .coerceIn(92.dp, 190.dp)
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        ThrottleGauge(
                            percent = ui.speedPercent,
                            active = ui.isConnected && ui.isMoving,
                            size = gaugeSize,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AccelerateButton(
                                held = ui.accelerating,
                                enabled = ui.isConnected,
                                onPress = onAccelerateStart,
                                onRelease = onAccelerateStop,
                            )
                            LedArcadeButton(
                                on = ui.ledOn,
                                onClick = onLedToggle,
                            )
                            AppliedSpeedChip(
                                applied = ui.appliedSpeedPercent,
                                connected = ui.isConnected,
                            )
                        }
                    }
                }
            }
        }

        if (showLog) {
            DebugLog(
                entries = ui.log,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 6.dp)
                    .widthIn(max = 560.dp),
            )
        }
    }

    if (showConnectionSheet) {
        ConnectionSheet(
            ui = ui,
            onDismiss = { showConnectionSheet = false },
            onConnectDemo = {
                onConnectDemo()
                showConnectionSheet = false
            },
            onConnect = {
                onConnectDevice(it)
                showConnectionSheet = false
            },
            onDisconnect = onDisconnect,
            onRefreshDevices = onRefreshDevices,
        )
    }
}

@Composable
private fun StatusPill(
    connection: ConnectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val label: String
    val dotColor: Color
    when (connection) {
        is ConnectionState.Disconnected -> {
            label = stringResource(R.string.status_disconnected)
            dotColor = colors.onSurfaceVariant
        }

        is ConnectionState.Connecting -> {
            label = stringResource(R.string.status_connecting)
            dotColor = colors.secondary
        }

        is ConnectionState.Connected -> {
            if (connection.device.demo) {
                label = stringResource(R.string.status_demo)
                dotColor = colors.primary
            } else {
                label = stringResource(R.string.status_connected)
                dotColor = colors.tertiary
            }
        }

        is ConnectionState.Failed -> {
            label = stringResource(R.string.status_failed)
            dotColor = colors.error
        }
    }

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = colors.surfaceVariant,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun AppliedSpeedChip(
    applied: Int?,
    connected: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (connected) colors.tertiary else colors.outline),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.engine_label),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (applied != null) {
                    stringResource(R.string.applied_percent_format, applied.toString())
                } else {
                    stringResource(R.string.value_placeholder)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (connected) colors.secondary else colors.onSurfaceVariant,
            )
        }
    }
}

/** Glossy green ACCÉLÉRER button: hold to ramp the speed up, release to coast back. */
@Composable
private fun AccelerateButton(
    held: Boolean,
    enabled: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val description = stringResource(R.string.accelerate_cd)
    val pressedLabel = stringResource(R.string.pressed_state)
    val releasedLabel = stringResource(R.string.released_state)
    val active = held && enabled
    val pressOffset by animateDpAsState(
        targetValue = if (active) 3.dp else 0.dp,
        label = "accelPressOffset",
    )
    val green = Color(0xFF7BE495)
    val shape = RoundedCornerShape(50)
    val rim = 4.dp
    val buttonWidth = 114.dp
    val buttonHeight = 42.dp

    Box(
        modifier = modifier
            .width(buttonWidth + 10.dp)
            .height(buttonHeight + rim + 10.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .semantics {
                contentDescription = description
                role = Role.Button
                stateDescription = if (held) pressedLabel else releasedLabel
            }
            .pointerInput(enabled) {
                if (!currentEnabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnPress()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        currentOnRelease()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .width(buttonWidth + 8.dp)
                    .height(buttonHeight + rim + 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(green.copy(alpha = 0.16f)),
            )
        }
        Box(modifier = Modifier.width(buttonWidth).height(buttonHeight + rim)) {
            // Rim.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(buttonWidth)
                    .height(buttonHeight)
                    .clip(shape)
                    .background(Color(0xFF0B2A18)),
            )
            // Face.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, pressOffset.roundToPx()) }
                    .width(buttonWidth)
                    .height(buttonHeight)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            if (active) {
                                listOf(Color(0xFFA7F5BE), Color(0xFF34B86A))
                            } else {
                                listOf(Color(0xFF4BCB80), Color(0xFF1F7C47))
                            },
                        ),
                    )
                    .border(
                        width = if (active) 3.dp else 2.dp,
                        color = if (active) Color(0xFFE3FFEA) else green,
                        shape = shape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.accelerate_label),
                    color = Color(0xFF05301A),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    letterSpacing = 0.6.sp,
                )
            }
        }
    }
}

/** Round arcade push-button that glows amber when the LED is on. */
@Composable
private fun LedArcadeButton(
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val amber = Color(0xFFFFC857)
    val amberBright = Color(0xFFFFE08A)
    val amberDeep = Color(0xFFF59E0B)
    val description = stringResource(R.string.led_switch_cd)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        targetValue = if (pressed) 3.dp else 0.dp,
        label = "ledPressOffset",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        label = "ledScale",
    )
    val shape = CircleShape
    val rim = 4.dp
    val face = 56.dp

    Box(
        modifier = modifier.size(face + rim + 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Glow halo when lit.
        if (on) {
            Box(
                modifier = Modifier
                    .size(face + 12.dp)
                    .clip(CircleShape)
                    .background(amber.copy(alpha = 0.18f)),
            )
        }
        Box(
            modifier = Modifier
                .size(face + rim)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .semantics { contentDescription = description }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Rim.
            Box(
                modifier = Modifier
                    .offset(y = rim)
                    .size(face)
                    .clip(shape)
                    .background(if (on) Color(0xFF7A4A00) else Color(0xFF080D14)),
            )
            // Face.
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, pressOffset.roundToPx()) }
                    .size(face)
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            if (on) {
                                listOf(amberBright, amberDeep)
                            } else {
                                listOf(Color(0xFF2B3546), Color(0xFF171F2B))
                            },
                        ),
                    )
                    .border(2.dp, if (on) Color(0xFFFFF1C1) else colors.outline, shape),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.led_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        color = if (on) Color(0xFF3D2600) else colors.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(if (on) R.string.led_on else R.string.led_off),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        letterSpacing = 0.2.sp,
                        color = if (on) Color(0xFF5A3A00) else colors.outline,
                    )
                }
            }
        }
    }
}

private val logTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
private fun DebugLog(
    entries: List<LogEntry>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = colors.surfaceContainerHigh.copy(alpha = 0.97f),
        ),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.log_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                entries.takeLast(5).forEach { entry ->
                    val (prefix, tint) = when (entry.direction) {
                        LogDirection.SENT -> stringResource(R.string.log_sent) to colors.primary
                        LogDirection.RECEIVED -> stringResource(R.string.log_received) to colors.tertiary
                        LogDirection.INFO -> stringResource(R.string.log_info) to colors.onSurfaceVariant
                        LogDirection.ERROR -> stringResource(R.string.log_error) to colors.error
                    }
                    Row(modifier = Modifier.padding(vertical = 0.5.dp)) {
                        Text(
                            text = logTimeFormatter.format(Instant.ofEpochMilli(entry.timestamp)),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = prefix,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = tint,
                            fontSize = 11.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = entry.text.ifBlank { " " },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (entry.direction == LogDirection.ERROR) {
                                colors.error
                            } else {
                                colors.onSurface
                            },
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}
