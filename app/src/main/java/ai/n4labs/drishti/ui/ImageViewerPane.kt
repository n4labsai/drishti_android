package ai.n4labs.drishti.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.n4labs.drishti.engine.DecodedImage
import ai.n4labs.drishti.ui.theme.DrishtiColors
import kotlin.math.roundToInt

@Composable
fun ImageViewerPane(
    decoded: DecodedImage,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(decoded.bitmap) { decoded.bitmap.asImageBitmap() }
    var scale by remember(decoded.bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(decoded.bitmap) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DrishtiColors.Bg)
            .clipToBounds()
            .pointerInput(decoded.bitmap) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(0.5f, 8f)
                    scale = nextScale
                    offset = if (nextScale <= 1.01f) {
                        Offset.Zero
                    } else {
                        offset + pan
                    }
                }
            }
            .pointerInput(decoded.bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Studio-dark transparency checkerboard background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = 24f
            val cols = (size.width / cell).toInt() + 1
            val rows = (size.height / cell).toInt() + 1
            val dark = Color(0xFF12161D)
            val light = Color(0xFF1A2029)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    drawRect(
                        color = if ((r + c) % 2 == 0) dark else light,
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell, cell)
                    )
                }
            }
        }

        Image(
            bitmap = imageBitmap,
            contentDescription = "Rendered image",
            contentScale = ContentScale.Fit,
            filterQuality = if (scale > 2.5f) FilterQuality.None else FilterQuality.Medium,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )

        // Floating zoom + dimensions overlay
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .background(DrishtiColors.Side.copy(alpha = 0.92f), RoundedCornerShape(10.dp))
                .border(1.dp, DrishtiColors.Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${decoded.origWidth}×${decoded.origHeight}  ·  ${(scale * 100).roundToInt()}%  ·  ${decoded.decoderLabel}",
                color = DrishtiColors.Text,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            if (scale != 1f || offset != Offset.Zero) {
                TextButton(
                    onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    }
                ) {
                    Text("Reset", color = DrishtiColors.Accent, fontSize = 11.sp)
                }
            }
        }
    }
}
