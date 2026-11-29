package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

enum class StudioCoverOption(val key: String, val label: String, val drawableRes: Int) {
    MIDNIGHT("midnight", "Medianoche", R.drawable.img_cover_midnight),
    ACOUSTIC("acoustic", "Acústico", R.drawable.img_cover_acoustic),
    SYNTH("synth", "Sintetizador", R.drawable.img_cover_synth),
    STUDIO("studio", "Estudio", R.drawable.img_hero_studio)
}

@Composable
fun CoverArtwork(
    coverKey: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    isPlaying: Boolean = false
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (coverKey.startsWith("file://")) {
            val filePath = coverKey.removePrefix("file://")
            AsyncImage(
                model = File(filePath),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                fallback = painterResource(id = R.drawable.img_hero_studio),
                error = painterResource(id = R.drawable.img_hero_studio),
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val drawableId = when (coverKey) {
                "midnight" -> R.drawable.img_cover_midnight
                "acoustic" -> R.drawable.img_cover_acoustic
                "synth" -> R.drawable.img_cover_synth
                else -> R.drawable.img_hero_studio
            }
            Image(
                painter = painterResource(id = drawableId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.55f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineStatusIcon(
    isOfflineReady: Boolean,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            progress != null -> {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            isOfflineReady -> {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Disponible offline",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = "No descargada",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun AudioSpectrumCanvas(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val transition = rememberInfiniteTransition(label = "spectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spectrum_phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 28
        val gap = size.width / (barCount * 2.1f)
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        val maxH = size.height

        for (i in 0 until barCount) {
            val factor = if (isPlaying) {
                val wave = sin(phase + i * 0.45f) * 0.35f + sin(phase * 1.7f - i * 0.3f) * 0.25f
                (0.45f + wave).coerceIn(0.14f, 1f)
            } else {
                0.16f + ((i % 4) * 0.05f)
            }
            val h = maxH * factor
            val x = i * (barWidth + gap)
            val y = (maxH - h) / 2f
            val barColor = if (i % 5 == 0) tertiaryColor else primaryColor.copy(alpha = 0.85f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
