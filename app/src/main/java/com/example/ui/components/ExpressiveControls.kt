package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ActionSupport
import com.example.model.RemoteAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private fun Modifier.repeatableActionClickable(
    action: RemoteAction,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    haptics: HapticFeedback,
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    onTrigger: (RemoteAction) -> Unit
): Modifier = composed {
    val coroutineScope = rememberCoroutineScope()
    val currentAction by rememberUpdatedState(action)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val currentOnTrigger by rememberUpdatedState(onTrigger)

    this
        .indication(interactionSource, indication)
        .semantics {
            role = Role.Button
            if (enabled) {
                onClick(label = currentAction.label) {
                    if (currentHapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    currentOnTrigger(currentAction)
                    true
                }
            } else {
                disabled()
            }
        }
        .pointerInput(action.id, enabled, action.repeatable) {
            if (!enabled) return@pointerInput
            val exitSlop = 14.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val press = PressInteraction.Press(down.position)
                coroutineScope.launch { interactionSource.emit(press) }

                var firedByHold = false
                var cancelled = false
                val repeatJob = if (currentAction.repeatable) {
                    coroutineScope.launch {
                        delay(180L)
                        firedByHold = true
                        if (currentHapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        currentOnTrigger(currentAction)
                        delay(125L)
                        while (isActive) {
                            if (currentHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentOnTrigger(currentAction)
                            delay(90L)
                        }
                    }
                } else {
                    null
                }

                var releasePos = down.position
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (change != null) releasePos = change.position
                            break
                        }
                        val pos = change.position
                        releasePos = pos
                        val outside = pos.x < -exitSlop || pos.y < -exitSlop ||
                            pos.x > size.width + exitSlop || pos.y > size.height + exitSlop
                        if (change.isConsumed || outside) {
                            cancelled = true
                            break
                        }
                    }
                } finally {
                    repeatJob?.cancel()
                    coroutineScope.launch {
                        interactionSource.emit(
                            if (cancelled) PressInteraction.Cancel(press) else PressInteraction.Release(press)
                        )
                    }
                }

                val movedTooFarForTap = (releasePos - down.position).getDistance() > viewConfiguration.touchSlop
                if (!cancelled && !firedByHold && !movedTooFarForTap) {
                    if (currentHapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    currentOnTrigger(currentAction)
                }
            }
        }
}

@Composable
fun ExpressiveActionButton(
    action: RemoteAction,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    showSupportTag: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "btn_scale"
    )

    val isUnsupported = action.support == ActionSupport.UNSUPPORTED
    val effectiveContainer = if (isUnsupported) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
    } else {
        containerColor
    }
    val effectiveContent = if (isUnsupported) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    } else {
        contentColor
    }

    val border = when (action.support) {
        ActionSupport.MAPPED -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
        ActionSupport.UNSUPPORTED -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        ActionSupport.NATIVE -> null
    }

    Surface(
        modifier = modifier
            .scale(scale)
            .minimumInteractiveComponentSize()
            .testTag("action_btn_${action.id}")
            .semantics {
                contentDescription = "${action.label} (${action.support.badgeText})"
            },
        shape = shape,
        color = effectiveContainer,
        contentColor = effectiveContent,
        border = border,
        tonalElevation = if (isUnsupported) 0.dp else 3.dp
    ) {
        Box(
            modifier = Modifier
                .repeatableActionClickable(
                    action = action,
                    enabled = !isUnsupported,
                    hapticsEnabled = hapticsEnabled,
                    haptics = haptics,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onTrigger = onTrigger
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val icon = iconForKey(action.iconKey)
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showSupportTag && action.support != ActionSupport.NATIVE) {
                    Text(
                        text = action.support.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (action.support == ActionSupport.MAPPED) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Centered circular Power button matching the minimalist coral-accented design in Compact
 * and airy minimal design in Full mode.
 */
@Composable
fun PowerCircleButton(
    action: RemoteAction,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    minimalStyle: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "power_btn_scale"
    )
    val enabled = action.support != ActionSupport.UNSUPPORTED
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        minimalStyle -> Color.Transparent
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val fgColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        minimalStyle -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        modifier = modifier
            .size(if (minimalStyle) 56.dp else 64.dp)
            .scale(scale)
            .minimumInteractiveComponentSize()
            .testTag("action_btn_${action.id}")
            .semantics {
                contentDescription = "${action.label} (${action.support.badgeText})"
            },
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor,
        shadowElevation = if (enabled && !minimalStyle) 1.dp else 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = false),
                    enabled = enabled
                ) {
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onTrigger(action)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = action.label,
                modifier = Modifier.size(if (minimalStyle) 26.dp else 28.dp)
            )
        }
    }
}

/**
 * Clean cross-shaped (+) D-Pad with 4 rounded-squircle directional tiles surrounding a
 * deep teal circular center select button (Compact) or airy minimal icons (Full).
 */
@Composable
fun ExpressiveDPadCluster(
    upAction: RemoteAction?,
    downAction: RemoteAction?,
    leftAction: RemoteAction?,
    rightAction: RemoteAction?,
    okAction: RemoteAction?,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 228.dp,
    useLiquidGlass: Boolean = false,
    minimalStyle: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val cellSize = (diameter - 20.dp) / 3f
    val clampedCell = cellSize.coerceAtLeast(62.dp)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top row: Up
        upAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.Rounded.KeyboardArrowUp,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                buttonSize = clampedCell,
                minimalStyle = minimalStyle,
                useLiquidGlass = useLiquidGlass
            )
        }

        // Middle row: Left + Center Select + Right
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leftAction?.let { act ->
                DPadDirectionButton(
                    action = act,
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger,
                    buttonSize = clampedCell,
                    minimalStyle = minimalStyle,
                    useLiquidGlass = useLiquidGlass
                )
            }

            okAction?.let { ok ->
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (isPressed) 0.91f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
                    label = "ok_scale"
                )
                val enabled = ok.support != ActionSupport.UNSUPPORTED
                val centerBg = when {
                    !enabled -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
                    minimalStyle -> Color.Transparent
                    else -> MaterialTheme.colorScheme.primary
                }
                val centerFg = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    minimalStyle -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onPrimary
                }

                Surface(
                    modifier = Modifier
                        .size(clampedCell)
                        .scale(scale)
                        .minimumInteractiveComponentSize()
                        .testTag("action_btn_ok")
                        .semantics {
                            contentDescription = "${ok.label} (${ok.support.badgeText})"
                        },
                    shape = CircleShape,
                    color = centerBg,
                    contentColor = centerFg,
                    shadowElevation = if (enabled && !minimalStyle) 2.dp else 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = interactionSource,
                                indication = androidx.compose.material3.ripple(bounded = false),
                                enabled = enabled
                            ) {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onTrigger(ok)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Adjust,
                            contentDescription = ok.label,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            rightAction?.let { act ->
                DPadDirectionButton(
                    action = act,
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger,
                    buttonSize = clampedCell,
                    minimalStyle = minimalStyle,
                    useLiquidGlass = useLiquidGlass
                )
            }
        }

        // Bottom row: Down
        downAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.Rounded.KeyboardArrowDown,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                buttonSize = clampedCell,
                minimalStyle = minimalStyle,
                useLiquidGlass = useLiquidGlass
            )
        }
    }
}

@Composable
private fun DPadDirectionButton(
    action: RemoteAction,
    icon: ImageVector,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    buttonSize: Dp,
    minimalStyle: Boolean,
    useLiquidGlass: Boolean,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "dpad_dir_scale"
    )
    val enabled = action.support != ActionSupport.UNSUPPORTED
    val tileShape = RoundedCornerShape(18.dp)
    val tileColor = when {
        !enabled -> Color.Transparent
        minimalStyle -> if (isPressed) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
        useLiquidGlass -> MaterialTheme.colorScheme.surface.copy(alpha = if (isPressed) 0.96f else 0.78f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (!minimalStyle && enabled) {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
    } else {
        null
    }

    Surface(
        modifier = modifier
            .size(buttonSize)
            .scale(scale)
            .minimumInteractiveComponentSize()
            .testTag("action_btn_${action.id}")
            .semantics {
                contentDescription = "${action.label} (${action.support.badgeText})"
            },
        shape = tileShape,
        color = tileColor,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        border = border,
        shadowElevation = if (!minimalStyle && enabled) 0.5.dp else 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .repeatableActionClickable(
                    action = action,
                    enabled = enabled,
                    hapticsEnabled = hapticsEnabled,
                    haptics = haptics,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = !minimalStyle),
                    onTrigger = onTrigger
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = action.label,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * Clean centered icon + 1-2 line label tile used in the Compact 3-column grid
 * and Full remote command rows.
 */
@Composable
fun MinimalRemoteTile(
    action: RemoteAction,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    displayLabel: String = friendlyActionLabel(action),
    minimalStyle: Boolean = false,
    showSupportTag: Boolean = false,
    accentColor: Color? = null
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "minimal_tile_scale"
    )

    val isUnsupported = action.support == ActionSupport.UNSUPPORTED
    val isMapped = action.support == ActionSupport.MAPPED
    val tileShape = RoundedCornerShape(18.dp)

    val containerColor = when {
        isUnsupported -> if (minimalStyle) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        accentColor != null -> accentColor.copy(alpha = if (minimalStyle) 0.12f else 0.16f)
        minimalStyle -> if (isPressed) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    }

    val contentColor = when {
        isUnsupported -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        accentColor != null -> accentColor
        else -> MaterialTheme.colorScheme.onSurface
    }

    val border = when {
        minimalStyle && isMapped -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
        minimalStyle -> null
        isMapped -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
        isUnsupported -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .scale(scale)
            .minimumInteractiveComponentSize()
            .testTag("action_btn_${action.id}")
            .semantics {
                contentDescription = "$displayLabel (${action.support.badgeText})"
            },
        shape = tileShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        shadowElevation = if (!minimalStyle && !isUnsupported) 0.5.dp else 0.dp
    ) {
        Box(
            modifier = Modifier
                .repeatableActionClickable(
                    action = action,
                    enabled = !isUnsupported,
                    hapticsEnabled = hapticsEnabled,
                    haptics = haptics,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = !minimalStyle),
                    onTrigger = onTrigger
                )
                .padding(horizontal = 6.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val icon = iconForKey(action.iconKey)
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isUnsupported) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    } else if (accentColor != null) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (showSupportTag && action.support != ActionSupport.NATIVE) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isMapped) "Mapped" else "Unsupported",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                        color = if (isMapped) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Clean centered digit tile for the Full remote 1-9 / 0 number pad.
 */
@Composable
fun MinimalNumberTile(
    action: RemoteAction,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    showSupportTag: Boolean = true
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "num_tile_scale"
    )
    val isUnsupported = action.support == ActionSupport.UNSUPPORTED
    val isMapped = action.support == ActionSupport.MAPPED

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .scale(scale)
            .minimumInteractiveComponentSize()
            .testTag("action_btn_${action.id}")
            .semantics {
                contentDescription = "${action.label} (${action.support.badgeText})"
            },
        shape = CircleShape,
        color = if (isPressed && !isUnsupported) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
        contentColor = if (isUnsupported) {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    ) {
        Box(
            modifier = Modifier
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = false),
                    enabled = !isUnsupported
                ) {
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onTrigger(action)
                }
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                if (showSupportTag && action.support != ActionSupport.NATIVE) {
                    Text(
                        text = if (isMapped) "Mapped" else "N/A",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                        color = if (isMapped) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun VerticalRockerPill(
    title: String,
    upAction: RemoteAction?,
    downAction: RemoteAction?,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier,
    useLiquidGlass: Boolean = false
) {
    val pillShape = RoundedCornerShape(28.dp)
    val pillBrush = if (useLiquidGlass) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.54f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
    val pillBorder = if (useLiquidGlass) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f),
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }

    Box(
        modifier = modifier
            .width(76.dp)
            .clip(pillShape)
            .background(pillBrush)
            .border(pillBorder, pillShape)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            upAction?.let { up ->
                RockerSegment(
                    action = up,
                    icon = Icons.Rounded.Add,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            downAction?.let { down ->
                RockerSegment(
                    action = down,
                    icon = Icons.Rounded.Remove,
                    hapticsEnabled = hapticsEnabled,
                    onTrigger = onTrigger
                )
            }
        }
    }
}

@Composable
private fun RockerSegment(
    action: RemoteAction,
    icon: ImageVector,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val enabled = action.support != ActionSupport.UNSUPPORTED
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .testTag("action_btn_${action.id}")
            .repeatableActionClickable(
                action = action,
                enabled = enabled,
                hapticsEnabled = hapticsEnabled,
                haptics = haptics,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false),
                onTrigger = onTrigger
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = action.label,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(26.dp)
        )
    }
}

fun friendlyActionLabel(action: RemoteAction): String = when (action.id) {
    "vol_up" -> "Volume Up"
    "vol_down" -> "Volume Down"
    "ch_up" -> "Channel Up"
    "ch_down" -> "Channel Down"
    "play_pause" -> "Play/Pause"
    "input" -> "Input"
    else -> action.label
}

fun iconForKey(iconKey: String?): ImageVector? = when (iconKey) {
    "power" -> Icons.Rounded.PowerSettingsNew
    "back" -> Icons.AutoMirrored.Rounded.ArrowBack
    "home", "smart_hub" -> Icons.Rounded.Home
    "menu" -> Icons.Rounded.Menu
    "exit" -> Icons.Rounded.Close
    "mute" -> Icons.AutoMirrored.Rounded.VolumeOff
    "vol_up" -> Icons.AutoMirrored.Rounded.VolumeUp
    "vol_down" -> Icons.AutoMirrored.Rounded.VolumeDown
    "ch_up" -> Icons.Rounded.ArrowUpward
    "ch_down" -> Icons.Rounded.ArrowDownward
    "play_pause" -> Icons.Rounded.PlayArrow
    "rewind" -> Icons.Rounded.SkipPrevious
    "fast_forward" -> Icons.Rounded.SkipNext
    "stop" -> Icons.Rounded.Stop
    "prev" -> Icons.Rounded.SkipPrevious
    "next" -> Icons.Rounded.SkipNext
    "input" -> Icons.AutoMirrored.Rounded.Input
    "tools" -> Icons.Rounded.Settings
    "info", "e_manual" -> Icons.Rounded.Info
    "guide", "channel_list" -> Icons.Rounded.Tv
    else -> null
}
