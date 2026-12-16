package com.tangtongda.tlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.tangtongda.tlauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 背景 (控制中心 → 背景): what the home screen shows behind the tiles.
 * - [Mode.App]: the current behaviour, artwork that follows the focused tile (default).
 * - [Mode.Weather]: today's weather sky, drawn live, whatever tile is focused.
 * - [Mode.Custom]: a picture the user picked (from a USB drive or the TV's storage), optional clock.
 * - [Mode.Preset]: one of the built-in landscapes, with a "depth" clock: drawn between the photo
 *   and a cut-out of its foreground (mountain, dune), so the peak overlaps the digits.
 */
object Wallpaper {
    enum class Mode { App, Weather, Custom, Preset }

    /**
     * A built-in landscape: full photo, the same photo with only the foreground kept (alpha), a
     * thumbnail, and where the clock goes (centre, as fractions of the screen) so the subject
     * overlaps its lower part.
     */
    data class Preset(
        val id: String,
        val name: String,
        val bg: Int,
        val fg: Int,
        val thumb: Int,
        val clockX: Float,
        val clockY: Float,
        val clockColor: Color,
        val clockShadow: Boolean,
    )

    // Photos: Unsplash (Unsplash License), see CREDITS.md.
    val presets = listOf(
        // First = the default when 预设风景 is chosen.
        Preset("faroe", "法罗", R.drawable.bg_preset5, R.drawable.bg_preset5_fg, R.drawable.bg_preset5_thumb, 0.625f, 0.26f, Color.White, clockShadow = true),
        Preset("sheep", "羊群", R.drawable.bg_preset6, R.drawable.bg_preset6_fg, R.drawable.bg_preset6_thumb, 0.5f, 0.42f, Color.White, clockShadow = true),
        Preset("ama_dablam", "雪峰", R.drawable.bg_preset1, R.drawable.bg_preset1_fg, R.drawable.bg_preset1_thumb, 0.54f, 0.33f, Color.White, clockShadow = true),
        Preset("annapurna", "星夜", R.drawable.bg_preset2, R.drawable.bg_preset2_fg, R.drawable.bg_preset2_thumb, 0.585f, 0.33f, Color.White, clockShadow = false),
        Preset("dune", "沙丘", R.drawable.bg_preset3, R.drawable.bg_preset3_fg, R.drawable.bg_preset3_thumb, 0.5f, 0.38f, Color.White, clockShadow = false),
        Preset("coast", "海岸", R.drawable.bg_preset4, R.drawable.bg_preset4_fg, R.drawable.bg_preset4_thumb, 0.26f, 0.27f, Color.White, clockShadow = true),
    )

    var mode by mutableStateOf(Mode.App)
        private set
    var presetId by mutableStateOf(presets.first().id)
        private set
    var showClock by mutableStateOf(true)
        private set
    /** Bumped when the custom picture changes, so the UI reloads it. */
    var customVersion by mutableIntStateOf(0)
        private set

    val preset: Preset get() = presets.firstOrNull { it.id == presetId } ?: presets.first()

    private const val PREFS = "wallpaper"

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = Mode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: Mode.App
        presetId = p.getString("preset", presetId) ?: presetId
        showClock = p.getBoolean("clock", true)
        if (mode == Mode.Custom && !customFile(context).exists()) mode = Mode.App
    }

    fun customFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

    fun hasCustom(context: Context) = customFile(context).exists()

    fun setMode(context: Context, value: Mode) {
        mode = value
        save(context)
    }

    fun setPreset(context: Context, id: String) {
        presetId = id
        mode = Mode.Preset
        save(context)
    }


    fun setShowClock(context: Context, value: Boolean) {
        showClock = value
        save(context)
    }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name).putString("preset", presetId).putBoolean("clock", showClock).apply()
    }

    /**
     * Use the picture at [uri] (a MediaStore image) as the custom background: scaled and
     * centre-cropped to 1920×1080 and copied into the app, so it stays after the drive is removed.
     */
    suspend fun setCustom(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1920 && bounds.outHeight / (sample * 2) >= 1080) sample *= 2
            val src = cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: error("can't decode")
            val scale = maxOf(1920f / src.width, 1080f / src.height)
            val w = (1920 / scale).toInt().coerceAtMost(src.width)
            val h = (1080 / scale).toInt().coerceAtMost(src.height)
            val cropped = Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
            val out = Bitmap.createScaledBitmap(cropped, 1920, 1080, true)
            customFile(context).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            withContext(Dispatchers.Main) {
                customVersion++
                mode = Mode.Custom
                save(context)
            }
            true
        }.getOrDefault(false)
    }
}
