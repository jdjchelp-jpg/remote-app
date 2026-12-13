package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import kotlin.math.roundToInt

data class GlassNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Rich ambient gradient canvas placed behind glass surfaces so blur, vibrancy,
 * and edge lens refraction show authentic depth without cluttering readability.
 */
@Composable
fun AmbientBackdropCanvas(
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val isDark = bg.red < 0.3f && bg.green < 0.3f && bg.blue < 0.3f
    val primaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.20f else 0.06f)
    val secondaryGlow = MaterialTheme.colorScheme.secondary.copy(alpha = if (isDark) 0.14f else 0.04f)
    val tertiaryGlow = MaterialTheme.colorScheme.error.copy(alpha = if (isDark) 0.09f else 0.03f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow, Color.Transparent),
                center = Offset(size.width * 0.2f, size.height * 0.18f),
                radius = size.maxDimension * 0.55f
            ),
            radius = size.maxDimension * 0.55f,
            center = Offset(size.width * 0.2f, size.height * 0.18f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryGlow, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.58f),
                radius = size.maxDimension * 0.52f
            ),
            radius = size.maxDimension * 0.52f,
            center = Offset(size.width * 0.85f, size.height * 0.58f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tertiaryGlow, Color.Transparent),
                center = Offset(size.width * 0.35f, size.height * 0.88f),
                radius = size.maxDimension * 0.42f
            ),
            radius = size.maxDimension * 0.42f,
            center = Offset(size.width * 0.35f, size.height * 0.88f)
        )
    }
}

/**
 * Applies Kyant0 AndroidLiquidGlass (Backdrop) optical effects when enabled,
 * or falls back to a clean solid M3 tonal surface when disabled.
 */
fun Modifier.liquidGlassSurface(
    backdrop: Backdrop?,
    enabled: Boolean,
    shape: Shape,
    tintColor: Color,
    blurRadius: Dp = 16.dp,
    refractionHeight: Dp = 10.dp,
    refractionAmount: Dp = 20.dp
): Modifier {
    return if (enabled && backdrop != null) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
                lens(
                    refractionHeight = refractionHeight.toPx(),
                    refractionAmount = refractionAmount.toPx(),
                    depthEffect = true
                )
            },
            highlight = { Highlight.Default },
            onDrawSurface = {
                drawRect(tintColor)
            }
        )
    } else {
        this
            .clip(shape)
            .background(tintColor)
    }
}

/**
 * Interactive floating Liquid Glass bottom navigation capsule with a draggable Glass Slider thumb.
 * Uses rememberCombinedBackdrop(backdrop, trackBackdrop) so the sliding glass lens refracts
 * both the scrolling page backdrop and the tab track simultaneously.
 */
@Composable
fun InteractiveGlassBottomBar(
    items: List<GlassNavItem>,
    selectedRoute: String?,
    backdrop: Backdrop?,
    useLiquidGlass: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val barShape = RoundedCornerShape(34.dp)
    val surfaceTint = if (useLiquidGlass) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    var isDragging by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var lastHapticIndex by remember(selectedIndex) { mutableIntStateOf(selectedIndex) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .liquidGlassSurface(
                        backdrop = backdrop,
                        enabled = useLiquidGlass,
                        shape = barShape,
                        tintColor = surfaceTint,
                        blurRadius = 20.dp,
                        refractionHeight = 12.dp,
                        refractionAmount = 22.dp
                    )
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val tabWidth = maxWidth / items.size
                val tabWidthPx = with(density) { tabWidth.toPx() }
                val maxOffsetPx = (tabWidthPx * (items.size - 1)).coerceAtLeast(0f)
                val targetOffsetPx = selectedIndex * tabWidthPx

                val animatedOffsetPx by animateFloatAsState(
                    targetValue = if (isDragging) dragOffsetPx else targetOffsetPx,
                    animationSpec = spring(
                        dampingRatio = if (isDragging) 1f else 0.72f,
                        stiffness = if (isDragging) 1600f else 480f
                    ),
                    label = "glass_slider_offset"
                )
                val thumbScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.07f else 1f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
                    label = "glass_slider_scale"
                )

                val trackBackdrop = rememberLayerBackdrop()
                val activeHoverIndex = if (isDragging && tabWidthPx > 0f) {
                    (dragOffsetPx / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                } else {
                    selectedIndex
                }

                // 1. Track layer: tab icons & labels captured into trackBackdrop when Liquid Glass is active
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { base ->
                            if (useLiquidGlass) base.layerBackdrop(trackBackdrop) else base
                        }
                        .pointerInput(items, tabWidthPx, selectedIndex) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    dragOffsetPx = (selectedIndex * tabWidthPx).coerceIn(0f, maxOffsetPx)
                                    lastHapticIndex = selectedIndex
                                },
                                onDragEnd = {
                                    val snapped = if (tabWidthPx > 0f) {
                                        (dragOffsetPx / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                                    } else {
                                        selectedIndex
                                    }
                                    isDragging = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(items[snapped].route)
                                },
                                onDragCancel = {
                                    isDragging = false
                                }
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                                if (tabWidthPx > 0f) {
                                    val hovered = (dragOffsetPx / tabWidthPx).roundToInt().coerceIn(0, items.lastIndex)
                                    if (hovered != lastHapticIndex) {
                                        lastHapticIndex = hovered
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val active = index == activeHoverIndex
                        val contentTint by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            label = "glass_tab_tint"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .testTag("nav_${item.route}")
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = androidx.compose.material3.ripple()
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(item.route)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = contentTint,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentTint,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 2. Sliding Liquid Glass Thumb: combines outer page backdrop + inner trackBackdrop
                val combinedThumbBackdrop = androidx.compose.runtime.key(backdrop != null) {
                    if (backdrop != null) {
                        rememberCombinedBackdrop(backdrop, trackBackdrop)
                    } else {
                        trackBackdrop
                    }
                }
                val thumbTint = if (useLiquidGlass) {
                    MaterialTheme.colorScheme.primary.copy(alpha = if (isDragging) 0.14f else 0.18f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                }

                val thumbModifier = Modifier
                    .offset { IntOffset(animatedOffsetPx.roundToInt(), 0) }
                    .width(tabWidth)
                    .height(56.dp)
                    .scale(thumbScale)
                    .testTag("glass_nav_slider_thumb")
                    .let { base ->
                        if (useLiquidGlass && tabWidth > 0.dp) {
                            base.drawBackdrop(
                                backdrop = combinedThumbBackdrop,
                                shape = { CircleShape },
                                effects = {
                                    vibrancy()
                                    lens(
                                        refractionHeight = 12f.dp.toPx(),
                                        refractionAmount = 16f.dp.toPx(),
                                        depthEffect = true,
                                        chromaticAberration = true
                                    )
                                },
                                highlight = { Highlight.Default },
                                onDrawSurface = {
                                    drawRect(thumbTint)
                                }
                            )
                        } else {
                            base
                                .clip(CircleShape)
                                .background(thumbTint)
                        }
                    }

                Box(modifier = thumbModifier)
            }
        }
    }
}
