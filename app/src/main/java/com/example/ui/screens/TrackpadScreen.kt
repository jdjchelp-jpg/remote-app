package com.example.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.RemoteAction
import com.example.model.TrackpadSpeed
import com.example.ui.components.ExpressiveActionButton
import com.example.ui.viewmodel.BeamRemoteUiState
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackpadScreen(
    state: BeamRemoteUiState,
    onTriggerAction: (RemoteAction) -> Unit,
    onSendText: (String) -> Unit,
    onSelectTrackpadSpeed: (TrackpadSpeed) -> Unit = {},
    onNavigateToDevices: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = state.activeProfile
    if (active == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(48.dp))
                Text("Select or add a device first to use the Trackpad", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onNavigateToDevices) {
                    Text("Go to Devices")
                }
            }
        }
        return
    }

    val actionMap = remember(state.actions) { state.actions.associateBy { it.id } }
    val currentActionMap by rememberUpdatedState(actionMap)
    val currentHapticsEnabled by rememberUpdatedState(state.settings.hapticsEnabled)
    val currentOnTrigger by rememberUpdatedState(onTriggerAction)
    val speed = state.settings.trackpadSpeed
    val currentSpeed by rememberUpdatedState(speed)

    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var gestureHint by remember { mutableStateOf("Swipe fast or swipe & hold • Tap OK") }
    var textQuery by remember { mutableStateOf("") }
    var touchSpot by remember { mutableStateOf<Offset?>(null) }
    var scrollTouchY by remember { mutableStateOf<Float?>(null) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    val glowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    val glassEnabled = state.settings.useLiquidGlass
    val padShape = RoundedCornerShape(28.dp)
    val padBrush = if (glassEnabled) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.48f)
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
    val padBorder = if (glassEnabled) {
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
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${active.name} Trackpad",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = gestureHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = active.platform.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Trackpad Speed Selector (Normal / Fast / Turbo)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = "Trackpad speed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    TrackpadSpeed.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = speed == option,
                            onClick = { onSelectTrackpadSpeed(option) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = TrackpadSpeed.entries.size
                            ),
                            modifier = Modifier.testTag("trackpad_speed_${option.name.lowercase()}")
                        ) {
                            Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Liquid Glass Gesture Touch Surface + Right Scroll Strip
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(padShape)
                        .background(padBrush)
                        .border(padBorder, padShape)
                        .testTag("trackpad_surface")
                        .semantics {
                            role = Role.Button
                            onClick(label = "Select OK") {
                                currentActionMap["ok"]?.let { ok ->
                                    if (currentHapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    gestureHint = "Tap -> OK / Select"
                                    currentOnTrigger(ok)
                                }
                                true
                            }
                        }
                        .pointerInput(active.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                touchSpot = downPos

                                var accumX = 0f
                                var accumY = 0f
                                var totalTravel = 0f
                                var lastDirId: String? = null
                                var lastStepAtMs = SystemClock.uptimeMillis()
                                var holdRepeating = false

                                val tapSlopPx = 10.dp.toPx()
                                val consumeSlopPx = 4.dp.toPx()

                                val holdJob = coroutineScope.launch {
                                    while (isActive) {
                                        delay(25L)
                                        val dir = lastDirId ?: continue
                                        val activeSpeed = currentSpeed
                                        val waitMs = if (holdRepeating) activeSpeed.repeatIntervalMs else activeSpeed.repeatDelayMs
                                        if (SystemClock.uptimeMillis() - lastStepAtMs >= waitMs) {
                                            lastStepAtMs = SystemClock.uptimeMillis()
                                            holdRepeating = true
                                            currentActionMap[dir]?.let { act ->
                                                if (currentHapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                gestureHint = "Hold -> ${act.label}"
                                                currentOnTrigger(act)
                                            }
                                        }
                                    }
                                }

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            break
                                        }

                                        val delta = change.positionChange()
                                        touchSpot = change.position
                                        totalTravel += delta.getDistance()
                                        if (totalTravel > consumeSlopPx) {
                                            change.consume()
                                        }

                                        accumX += delta.x
                                        accumY += delta.y

                                        val stepPx = currentSpeed.stepDp.dp.toPx()
                                        var stepsThisFrame = 0
                                        while ((abs(accumX) >= stepPx || abs(accumY) >= stepPx) && stepsThisFrame < 3) {
                                            val dirId = if (abs(accumX) >= abs(accumY)) {
                                                val id = if (accumX > 0f) {
                                                    accumX -= stepPx
                                                    "dpad_right"
                                                } else {
                                                    accumX += stepPx
                                                    "dpad_left"
                                                }
                                                accumY *= 0.25f
                                                id
                                            } else {
                                                val id = if (accumY > 0f) {
                                                    accumY -= stepPx
                                                    "dpad_down"
                                                } else {
                                                    accumY += stepPx
                                                    "dpad_up"
                                                }
                                                accumX *= 0.25f
                                                id
                                            }
                                            stepsThisFrame++
                                            lastDirId = dirId
                                            lastStepAtMs = SystemClock.uptimeMillis()
                                            holdRepeating = false
                                            currentActionMap[dirId]?.let { act ->
                                                if (currentHapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                gestureHint = "Swipe -> ${act.label}"
                                                currentOnTrigger(act)
                                            }
                                        }
                                    }
                                } finally {
                                    holdJob.cancel()
                                    touchSpot = null
                                }

                                if (totalTravel < tapSlopPx && lastDirId == null) {
                                    currentActionMap["ok"]?.let { ok ->
                                        if (currentHapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        gestureHint = "Tap -> OK / Select"
                                        currentOnTrigger(ok)
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 48.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                            y += step
                        }
                        touchSpot?.let { spot ->
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(glowColor, Color.Transparent),
                                    center = spot,
                                    radius = 96.dp.toPx()
                                ),
                                radius = 96.dp.toPx(),
                                center = spot
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = "Gesture touch surface",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Swipe or Swipe & Hold • Tap OK",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }

                // Vertical Scroll Strip
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .clip(padShape)
                        .background(padBrush)
                        .border(padBorder, padShape)
                        .testTag("trackpad_scroll_strip")
                        .pointerInput(active.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                scrollTouchY = down.position.y
                                var scrollAccum = 0f
                                var lastDirId: String? = null
                                var lastStepAtMs = SystemClock.uptimeMillis()
                                var holdRepeating = false

                                val holdJob = coroutineScope.launch {
                                    while (isActive) {
                                        delay(25L)
                                        val dir = lastDirId ?: continue
                                        val activeSpeed = currentSpeed
                                        val waitMs = if (holdRepeating) activeSpeed.repeatIntervalMs else activeSpeed.repeatDelayMs
                                        if (SystemClock.uptimeMillis() - lastStepAtMs >= waitMs) {
                                            lastStepAtMs = SystemClock.uptimeMillis()
                                            holdRepeating = true
                                            currentActionMap[dir]?.let { act ->
                                                if (currentHapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                gestureHint = "Scroll Hold -> ${act.label}"
                                                currentOnTrigger(act)
                                            }
                                        }
                                    }
                                }

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break

                                        scrollTouchY = change.position.y
                                        val dy = change.positionChange().y
                                        change.consume()
                                        scrollAccum += dy

                                        val stepPx = currentSpeed.scrollStepDp.dp.toPx()
                                        var stepsThisFrame = 0
                                        while (abs(scrollAccum) >= stepPx && stepsThisFrame < 3) {
                                            val dirId = if (scrollAccum > 0f) {
                                                scrollAccum -= stepPx
                                                "dpad_down"
                                            } else {
                                                scrollAccum += stepPx
                                                "dpad_up"
                                            }
                                            stepsThisFrame++
                                            lastDirId = dirId
                                            lastStepAtMs = SystemClock.uptimeMillis()
                                            holdRepeating = false
                                            currentActionMap[dirId]?.let { act ->
                                                if (currentHapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                gestureHint = "Scroll -> ${act.label}"
                                                currentOnTrigger(act)
                                            }
                                        }
                                    }
                                } finally {
                                    holdJob.cancel()
                                    scrollTouchY = null
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        scrollTouchY?.let { y ->
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(glowColor, Color.Transparent),
                                    center = Offset(size.width / 2f, y),
                                    radius = 52.dp.toPx()
                                ),
                                radius = 52.dp.toPx(),
                                center = Offset(size.width / 2f, y)
                            )
                        }
                    }
                    Text(
                        text = "S\nC\nR\nO\nL\nL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Direct Text Input Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textQuery,
                        onValueChange = { textQuery = it },
                        enabled = active.platform.supportsTextInput,
                        label = {
                            Text(
                                if (active.platform.supportsTextInput) "Send text to ${active.name}"
                                else "Direct text unsupported on ${active.platform.displayName}"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trackpad_text_input")
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            onSendText(textQuery)
                            textQuery = ""
                        },
                        enabled = active.platform.supportsTextInput && textQuery.isNotBlank(),
                        modifier = Modifier.testTag("trackpad_send_text_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send text to TV",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Quick Bottom Bar: Back, Home, Play/Pause, Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("back", "home", "play_pause", "menu").forEach { id ->
                    actionMap[id]?.let { act ->
                        ExpressiveActionButton(
                            action = act,
                            hapticsEnabled = state.settings.hapticsEnabled,
                            onTrigger = onTriggerAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
