package com.tangtongda.tlauncher.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale

/**
 * Frosted glass that works on every TV, not only Android 12+ with GPU window blur (which the
 * A80J and the emulator don't have): when an overlay opens, copy the home screen once with
 * PixelCopy at 1/8 size, blur that tiny picture in software (a few box-blur passes: cheap at
 * 240×135) and draw it stretched behind the overlay with smooth filtering.
 */
object Frost {
    var backdrop by mutableStateOf<ImageBitmap?>(null)
        private set

    /** Snapshot and blur the activity's window; [backdrop] updates a frame or two later. */
    fun capture(activity: Activity?) {
        val window = activity?.window ?: return
        val decor = window.decorView
        // Also in 低性能模式: one 240×135 blur per opening is cheap (it's the per-frame effects
        // that low-end TVs can't afford).
        if (decor.width <= 0 || decor.height <= 0) {
            backdrop = null
            return
        }
        val bmp = Bitmap.createBitmap((decor.width / 8).coerceAtLeast(1), (decor.height / 8).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        runCatching {
            PixelCopy.request(window, bmp, { result ->
                if (result != PixelCopy.SUCCESS) {
                    android.util.Log.w("Frost", "PixelCopy failed: $result")
                    backdrop = null
                } else {
                    Thread {
                        boxBlur(bmp, radius = 4, passes = 3)
                        val image = bmp.asImageBitmap()
                        Handler(Looper.getMainLooper()).post { backdrop = image }
                    }.start()
                }
            }, Handler(Looper.getMainLooper()))
        }
    }

    /** In-place separable box blur; 3 passes ≈ a Gaussian. */
    private fun boxBlur(bmp: Bitmap, radius: Int, passes: Int) {
        val w = bmp.width
        val h = bmp.height
        val src = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val tmp = IntArray(w * h)
        repeat(passes) {
            blurLine(src, tmp, w, h, radius, horizontal = true)
            blurLine(tmp, src, w, h, radius, horizontal = false)
        }
        bmp.setPixels(src, 0, w, 0, 0, w, h)
    }

    private fun blurLine(input: IntArray, output: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            var sr = 0; var sg = 0; var sb = 0
            fun at(i: Int): Int {
                val c = i.coerceIn(0, len - 1)
                return if (horizontal) input[line * w + c] else input[c * w + line]
            }
            for (i in -r..r) {
                val p = at(i)
                sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF
            }
            for (i in 0 until len) {
                val idx = if (horizontal) line * w + i else i * w + line
                output[idx] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val add = at(i + r + 1)
                val sub = at(i - r)
                sr += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                sb += (add and 0xFF) - (sub and 0xFF)
            }
        }
    }
}

/**
 * Full-screen frosted background: the blurred home screen, darkened by [dim]. Until the snapshot
 * is ready (or if the device can't take one) it's a see-through dark veil over the real home
 * screen, never an opaque black screen.
 */
@Composable
fun FrostBackground(dim: Float, modifier: Modifier = Modifier) {
    val backdrop = Frost.backdrop
    Box(modifier.fillMaxSize()) {
        if (backdrop != null) {
            Image(
                bitmap = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        } else {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (dim + 0.35f).coerceAtMost(0.85f))))
        }
    }
}
