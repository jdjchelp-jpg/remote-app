package com.example.universalremote.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

fun Modifier.liquidGlassSurface(enabled:Boolean=true):Modifier = if(!enabled) this.background(Color(0xFF202735),RoundedCornerShape(24.dp)) else this
 .background(Color(0xA3151C2C),RoundedCornerShape(24.dp))
 .then(if(Build.VERSION.SDK_INT>=31) Modifier.blur(14.dp) else Modifier)
 .border(1.dp,Brush.verticalGradient(listOf(Color.White.copy(.38f),Color.White.copy(.06f))),RoundedCornerShape(24.dp))
