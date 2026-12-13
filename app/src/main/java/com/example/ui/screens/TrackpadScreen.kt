package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.RemoteAction
import com.example.ui.components.ExpressiveActionButton
import com.example.ui.viewmodel.BeamRemoteUiState
import kotlin.math.abs

@Composable
fun TrackpadScreen(
    state: BeamRemoteUiState,
    onTriggerAction: (RemoteAction) -> Unit,
    onSendText: (String) -> Unit,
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
    val haptics = LocalHapticFeedback.current
    var gestureHint by remember { mutableStateOf("Swipe to navigate • Tap to select") }
    var textQuery by remember { mutableStateOf("") }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${active.name} Trackpad",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = gestureHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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
                        .pointerInput(active.id, state.actions) {
                            detectTapGestures(
                                onTap = {
                                    actionMap["ok"]?.let { ok ->
                                        if (state.settings.hapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        gestureHint = "Tap -> OK / Select"
                                        onTriggerAction(ok)
                                    }
                                }
                            )
                        }
                        .pointerInput(active.id, state.actions) {
                            val threshold = 76f
                            detectDragGestures(
                                onDragEnd = {
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                },
                                onDragCancel = {
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                dragAccumX += dragAmount.x
                                dragAccumY += dragAmount.y
                                if (abs(dragAccumX) > threshold || abs(dragAccumY) > threshold) {
                                    val dirId = if (abs(dragAccumX) > abs(dragAccumY)) {
                                        if (dragAccumX > 0) "dpad_right" else "dpad_left"
                                    } else {
                                        if (dragAccumY > 0) "dpad_down" else "dpad_up"
                                    }
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                    actionMap[dirId]?.let { act ->
                                        if (state.settings.hapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        gestureHint = "Swipe -> ${act.label}"
                                        onTriggerAction(act)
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
                            text = "Swipe D-Pad • Tap OK",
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
                ) {
                    var scrollAccum by remember { mutableFloatStateOf(0f) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(active.id, state.actions) {
                                detectDragGestures(onDragEnd = { scrollAccum = 0f }) { change, drag ->
                                    change.consume()
                                    scrollAccum += drag.y
                                    if (abs(scrollAccum) > 64f) {
                                        val act = if (scrollAccum > 0) actionMap["dpad_down"] else actionMap["dpad_up"]
                                        scrollAccum = 0f
                                        act?.let {
                                            if (state.settings.hapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            gestureHint = "Scroll -> ${it.label}"
                                            onTriggerAction(it)
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "S\nC\nR\nO\nL\nL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
