package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight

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
    val primaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val secondaryGlow = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
    val tertiaryGlow = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)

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
 * Interactive floating Liquid Glass bottom navigation capsule.
 * Respects WindowInsets.navigationBars and provides tactile scale + pill highlight.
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
    val barShape = RoundedCornerShape(32.dp)
    val surfaceTint = if (useLiquidGlass) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .liquidGlassSurface(
                    backdrop = backdrop,
                    enabled = useLiquidGlass,
                    shape = barShape,
                    tintColor = surfaceTint,
                    blurRadius = 20.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 26.dp
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.03f else 0.98f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
                    label = "glass_nav_scale"
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (useLiquidGlass) 0.78f else 1f)
                    } else {
                        Color.Transparent
                    },
                    label = "glass_nav_pill"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "glass_nav_tint"
                )

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .scale(scale)
                        .minimumInteractiveComponentSize()
                        .testTag("nav_${item.route}"),
                    shape = RoundedCornerShape(24.dp),
                    color = pillColor,
                    contentColor = contentTint
                ) {
                    Box(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = androidx.compose.material3.ripple()
                            ) { onSelect(item.route) }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
