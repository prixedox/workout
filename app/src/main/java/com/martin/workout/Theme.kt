package com.martin.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Brand = Color(0xFF5B5BD6)
val BrandDeep = Color(0xFF7C3AED)
val Done = Color(0xFF16A34A)

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E6FC), onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Done, secondaryContainer = Color(0xFFDCFCE7), onSecondaryContainer = Color(0xFF14532D),
    background = Color(0xFFF4F5FA), surface = Color(0xFFF4F5FA), surfaceContainer = Color.White,
    surfaceVariant = Color(0xFFECEDF4), onSurfaceVariant = Color(0xFF5F6170),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5A5F7), onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF34338A), onPrimaryContainer = Color(0xFFE6E6FC),
    secondary = Color(0xFF4ADE80), secondaryContainer = Color(0xFF14532D), onSecondaryContainer = Color(0xFFDCFCE7),
    background = Color(0xFF111218), surface = Color(0xFF111218), surfaceContainer = Color(0xFF1C1D26),
    surfaceVariant = Color(0xFF262833), onSurfaceVariant = Color(0xFFB4B6C4),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
        content = content,
    )
}

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) { content() }
}

@Composable
fun GradientCard(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.clip(MaterialTheme.shapes.large).background(Brush.linearGradient(listOf(Brand, BrandDeep))),
        content = content,
    )
}
