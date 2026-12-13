package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Input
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ActionSupport
import com.example.model.RemoteAction
import com.kyant.backdrop.Backdrop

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
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    enabled = !isUnsupported
                ) {
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onTrigger(action)
                }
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
    diameter: Dp = 248.dp,
    backdrop: Backdrop? = null,
    useLiquidGlass: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val glassTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f)
    val ringGradient = Brush.radialGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.surfaceContainer
        )
    )

    val ringModifier = if (useLiquidGlass && backdrop != null) {
        modifier
            .size(diameter)
            .liquidGlassSurface(
                backdrop = backdrop,
                enabled = true,
                shape = CircleShape,
                tintColor = glassTint,
                blurRadius = 20.dp,
                refractionHeight = 14.dp,
                refractionAmount = 28.dp
            )
    } else {
        modifier
            .size(diameter)
            .clip(CircleShape)
            .background(ringGradient)
    }

    Box(
        modifier = ringModifier,
        contentAlignment = Alignment.Center
    ) {
        // Directional buttons
        upAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.Rounded.KeyboardArrowUp,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            )
        }
        downAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.Rounded.KeyboardArrowDown,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            )
        }
        leftAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
            )
        }
        rightAction?.let { act ->
            DPadDirectionButton(
                action = act,
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                hapticsEnabled = hapticsEnabled,
                onTrigger = onTrigger,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            )
        }

        // Center OK button
        okAction?.let { ok ->
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 0.91f else 1f,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
                label = "ok_scale"
            )
            val enabled = ok.support != ActionSupport.UNSUPPORTED
            Surface(
                modifier = Modifier
                    .size(92.dp)
                    .scale(scale)
                    .testTag("action_btn_ok"),
                shape = CircleShape,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(),
                            enabled = enabled
                        ) {
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onTrigger(ok)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "OK",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DPadDirectionButton(
    action: RemoteAction,
    icon: ImageVector,
    hapticsEnabled: Boolean,
    onTrigger: (RemoteAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "dpad_dir_scale"
    )
    val enabled = action.support != ActionSupport.UNSUPPORTED
    Surface(
        modifier = modifier
            .size(58.dp)
            .scale(scale)
            .testTag("action_btn_${action.id}"),
        shape = CircleShape,
        color = if (isPressed) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = false, radius = 29.dp),
                    enabled = enabled
                ) {
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onTrigger(action)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = action.label,
                modifier = Modifier.size(32.dp)
            )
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
    backdrop: Backdrop? = null,
    useLiquidGlass: Boolean = false
) {
    val pillShape = RoundedCornerShape(28.dp)
    val glassTint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (useLiquidGlass) 0.52f else 1f)
    Box(
        modifier = modifier
            .width(76.dp)
            .liquidGlassSurface(
                backdrop = backdrop,
                enabled = useLiquidGlass,
                shape = pillShape,
                tintColor = glassTint,
                blurRadius = 16.dp,
                refractionHeight = 10.dp,
                refractionAmount = 18.dp
            )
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
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .testTag("action_btn_${action.id}")
            .clickable(enabled = enabled) {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onTrigger(action)
            },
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

fun iconForKey(iconKey: String?): ImageVector? = when (iconKey) {
    "power" -> Icons.Rounded.PowerSettingsNew
    "back" -> Icons.AutoMirrored.Rounded.ArrowBack
    "home", "smart_hub" -> Icons.Rounded.Home
    "menu" -> Icons.Rounded.Menu
    "exit" -> Icons.Rounded.Close
    "mute" -> Icons.AutoMirrored.Rounded.VolumeOff
    "vol_up" -> Icons.AutoMirrored.Rounded.VolumeUp
    "play_pause" -> Icons.Rounded.PlayArrow
    "rewind" -> Icons.Rounded.FastRewind
    "fast_forward" -> Icons.Rounded.FastForward
    "stop" -> Icons.Rounded.Stop
    "prev" -> Icons.Rounded.SkipPrevious
    "next" -> Icons.Rounded.SkipNext
    "input" -> Icons.Rounded.Input
    "tools" -> Icons.Rounded.Settings
    "info", "e_manual" -> Icons.Rounded.Info
    "guide", "channel_list" -> Icons.Rounded.Tv
    else -> null
}
