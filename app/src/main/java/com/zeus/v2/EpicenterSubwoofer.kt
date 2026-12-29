package com.zeus.v2

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

// Posición del cono dentro de la foto recortada (893 x 710).
private const val PHOTO_W = 893f
private const val PHOTO_H = 710f
private const val CONE_X = 221f
private const val CONE_Y = 357f
private const val CONE_RX = 137f
private const val CONE_RY = 189f

/** Golpe de 0 a 1 según el nivel real del sub sintetizado. Lo usan el cono y las barras. */
@Composable
internal fun rememberBassHit(active: Boolean, levelDbfs: Float): Float {
    // -40 dBFS o menos = quieto; -8 dBFS o más = recorrido máximo.
    val target = if (active) ((levelDbfs + 40f) / 32f).coerceIn(0f, 1f) else 0f
    val hit by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "golpe"
    )
    return hit.coerceIn(0f, 1f)
}

/** Subwoofer de la tarjeta Epicenter: el cono golpea con el nivel real del sub sintetizado. */
@Composable
internal fun EpicenterSubwoofer(active: Boolean, levelDbfs: Float) {
    val context = LocalContext.current
    val photo = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.epicenter_subwoofer).asImageBitmap()
    }
    val hit = rememberBassHit(active, levelDbfs)

    Canvas(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .widthIn(max = 420.dp) // en tablet no debe ocupar toda la tarjeta
            .fillMaxWidth()
            .aspectRatio(PHOTO_W / PHOTO_H)
            .semantics { contentDescription = "Subwoofer del Epicenter" }
    ) {
        val k = size.width / PHOTO_W
        val center = Offset(CONE_X * k, CONE_Y * k)
        val dst = IntSize(size.width.toInt(), size.height.toInt())
        fun DrawScope.photoLayer() = drawImage(photo, dstOffset = IntOffset.Zero, dstSize = dst)

        // Ondas de choque detrás de la caja.
        if (hit > 0.02f) {
            for (ring in 1..3) {
                drawCircle(
                    color = Color(0xFF5EE7FF).copy(alpha = (hit * (0.55f - ring * 0.13f)).coerceAtLeast(0f)),
                    radius = (CONE_RY + ring * 55f * hit) * k,
                    center = center,
                    style = Stroke(width = 3f * k)
                )
            }
        }

        translate(left = 0f, top = -2f * k * hit) {
            photoLayer()
            val cone = Path().apply {
                addOval(Rect(center - Offset(CONE_RX * k, CONE_RY * k), Size(CONE_RX * 2 * k, CONE_RY * 2 * k)))
            }
            clipPath(cone) {
                scale(scale = 1f + 0.08f * hit, pivot = center) { photoLayer() }
            }
        }
    }
}
