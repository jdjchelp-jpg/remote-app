package com.example.universalremote.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
fun Modifier.tactileClickable(enabled:Boolean=true,onClick:()->Unit):Modifier {
 val source=MutableInteractionSource(); val pressed by source.collectIsPressedAsState(); val scale by animateFloatAsState(if(pressed).94f else 1f,spring(dampingRatio=Spring.DampingRatioMediumBouncy),label="tactile")
 val haptics=LocalHapticFeedback.current
 return graphicsLayer{scaleX=scale;scaleY=scale}.clickable(source, null, enabled){haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove);onClick()}
}

@Composable fun TactileBox(modifier:Modifier=Modifier,onClick:()->Unit,content:@Composable ()->Unit){Box(modifier.tactileClickable(onClick=onClick)){content()}}
