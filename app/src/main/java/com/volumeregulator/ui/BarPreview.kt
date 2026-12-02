package com.volumeregulator.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.volumeregulator.OverlaySettings
import com.volumeregulator.OverlaySettings.Glass
import com.volumeregulator.OverlaySettings.Position
import com.volumeregulator.PreviewPlayer
import com.volumeregulator.VolumeBarView

/**
 * Live preview over a colourful backdrop. When real blur is available, the backdrop
 * under the bar is drawn blurred, like the overlay window will look.
 */
@Composable
fun BarPreview(
    settings: OverlaySettings,
    realBlur: Boolean,
    onPlayer: (PreviewPlayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    var barBounds by remember { mutableStateOf(Rect.Zero) }
    var cornerPx by remember { mutableStateOf(0f) }
    val blurOn = realBlur && settings.glass != Glass.OFF
    val blurRadius = with(LocalDensity.current) { (settings.glass.radiusDp / 2).dp }

    Box(modifier.clip(RoundedCornerShape(24.dp))) {
        Backdrop(Modifier.fillMaxSize())
        if (blurOn && barBounds != Rect.Zero) {
            Backdrop(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val path = Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(barBounds, CornerRadius(cornerPx, cornerPx))
                            )
                        }
                        clipPath(path) { this@drawWithContent.drawContent() }
                    }
                    .blur(blurRadius),
            )
        }
        val context = LocalContext.current
        AndroidView(
            factory = {
                VolumeBarView(context).also { view ->
                    view.inWindow = true
                    onPlayer(PreviewPlayer(view).also { it.reset() })
                }
            },
            update = { view ->
                view.settings = settings
                view.realBlur = blurOn
                cornerPx = view.cornerRadiusPx()
            },
            modifier = Modifier
                .align(alignmentOf(settings.position))
                .padding(16.dp)
                .onGloballyPositioned { barBounds = it.boundsInParent() },
        )
    }
}

/** Stand-in for video content: gradient with soft colour blobs (so blur is visible). */
@Composable
fun Backdrop(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF3A2A5D), Color(0xFF15324F), Color(0xFF0E3B33))))
        drawCircle(Color(0xFFFF7A59), radius = size.minDimension * 0.28f, center = Offset(size.width * 0.78f, size.height * 0.28f))
        drawCircle(Color(0xFF4FC3F7), radius = size.minDimension * 0.22f, center = Offset(size.width * 0.2f, size.height * 0.75f))
        drawCircle(Color(0xFFFFD54F), radius = size.minDimension * 0.12f, center = Offset(size.width * 0.5f, size.height * 0.45f))
        for (i in 0 until 6) {
            drawRect(
                Color.White.copy(alpha = 0.10f),
                topLeft = Offset(size.width * (0.08f + i * 0.15f), size.height * 0.08f),
                size = Size(size.width * 0.1f, size.height * 0.04f),
            )
        }
    }
}

fun alignmentOf(p: Position): Alignment = when (p) {
    Position.TOP_LEFT -> Alignment.TopStart
    Position.TOP_CENTER -> Alignment.TopCenter
    Position.TOP_RIGHT -> Alignment.TopEnd
    Position.LEFT -> Alignment.CenterStart
    Position.CENTER -> Alignment.Center
    Position.RIGHT -> Alignment.CenterEnd
    Position.BOTTOM_LEFT -> Alignment.BottomStart
    Position.BOTTOM_CENTER -> Alignment.BottomCenter
    Position.BOTTOM_RIGHT -> Alignment.BottomEnd
}

