package com.zeus.v2

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView

/** Video en bucle y sin sonido; [crop] llena el cuadro, si no se ve completo. */
private class LoopVideoView(context: Context, private val res: Int, private val crop: Boolean) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var videoW = 0
    private var videoH = 0
    var zoom = 1f
        set(value) { field = value; fit() }

    init { surfaceTextureListener = this }

    private fun fit() {
        if (width == 0 || height == 0 || videoW == 0 || videoH == 0) return
        val sx = width.toFloat() / videoW
        val sy = height.toFloat() / videoH
        val s = (if (crop) maxOf(sx, sy) else minOf(sx, sy)) * zoom
        setTransform(Matrix().apply { setScale(videoW * s / width, videoH * s / height, width / 2f, height / 2f) })
        invalidate()
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        val s = Surface(st)
        surface = s
        player = runCatching {
            MediaPlayer().apply {
                setDataSource(context, Uri.parse("android.resource://${context.packageName}/$res"))
                setSurface(s)
                isLooping = true
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, vw, vh -> videoW = vw; videoH = vh; fit() }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        }.getOrNull()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = fit()

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        player?.release(); player = null
        surface?.release(); surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
}

/** Visualizaciones con video o imagen que crecen y brillan con la musica. */
@Composable
fun ZeusMediaVisual(style: Int, amp: () -> Float, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds()) {
        if (style == 7) {
            Image(
                painterResource(R.drawable.viz_led), null,
                Modifier.fillMaxSize().graphicsLayer { val z = 1f + amp() * .16f; scaleX = z; scaleY = z },
                contentScale = ContentScale.Crop
            )
        } else key(style) {
            val res = when (style) {
                2 -> R.raw.viz_808
                3 -> R.raw.viz_sub
                4 -> R.raw.viz_donk
                5 -> R.raw.viz_dona
                else -> R.raw.viz_estrella
            }
            AndroidView(
                factory = { LoopVideoView(it, res, crop = style < 5) },
                update = { it.zoom = 1f + amp() * .16f },
                modifier = Modifier.fillMaxSize()
            )
        }
        // En silencio se atenua; con cada golpe recupera todo su brillo.
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = (.35f * (1f - amp())).coerceIn(0f, 1f)) }
    }
}
