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
 * - [Mode.Preset]: one of the built-in landscapes and cityscapes, with a "depth" clock: drawn between the photo
 *   and a cut-out of its foreground (mountain, dune), so the peak overlaps the digits.
 */
object Wallpaper {
    enum class Mode { App, Weather, Custom, Preset }

    /**
     * The typeface of the big clock's digits (like the lock-screen clock styles on a phone).
     * [family] is a system font family, for the styles that need one: TV ROMs don't all ship
     * them, and a missing one would just look like 粗体, so those styles are not offered there.
     */
    /**
     * 时间颜色. Saturated but bright: the pale pastels of 0.12.4 washed out on the photos, worst with
     * the thin styles (双线, 细体), so every tint except white carries real colour now.
     */
    enum class ClockTint(val label: String, val color: Color) {
        White("白色", Color.White), Cream("暖白", Color(0xFFFFD98A)), Gold("金色", Color(0xFFFFBE1A)),
        Orange("橙色", Color(0xFFFF8A3D)), Pink("粉色", Color(0xFFFF6FA5)), Purple("紫色", Color(0xFFA77BFF)),
        Blue("蓝色", Color(0xFF45AEFF)), Green("绿色", Color(0xFF3FD27E)),
    }

    /** "冬月初三", "闰四月十五": the lunar date for the clock's date line (显示农历). */
    fun lunarDate(date: java.time.LocalDate = java.time.LocalDate.now()): String {
        val cal = android.icu.util.ChineseCalendar()
        cal.timeInMillis = date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 12 * 3_600_000L
        val months = listOf("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")
        val digits = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")
        val d = cal.get(android.icu.util.Calendar.DAY_OF_MONTH)
        val day = when {
            d <= 10 -> "初" + digits[d - 1]
            d < 20 -> "十" + digits[d - 11]
            d == 20 -> "二十"
            d < 30 -> "廿" + digits[d - 21]
            else -> "三十"
        }
        val leap = if (cal.get(android.icu.util.ChineseCalendar.IS_LEAP_MONTH) == 1) "闰" else ""
        return leap + months[cal.get(android.icu.util.Calendar.MONTH)] + day
    }

    /** [family] = a system font family (may be missing on a TV); [font] = a bundled digits-only font. */
    enum class ClockStyle(val label: String, val family: String? = null, val font: Int? = null) {
        Bold("粗体"), Thin("纤细"), Black("特粗"), Outline("双线"),
        Serif("衬线", "serif"), Slab("方衬", font = com.tangtongda.tlauncher.R.font.clock_slab),
        Condensed("窄体", "sans-serif-condensed"),
        Stencil("模板", font = com.tangtongda.tlauncher.R.font.clock_stencil),
        Tech("科技", font = com.tangtongda.tlauncher.R.font.clock_tech),
        Mono("等宽", "monospace");

        val supported: Boolean by lazy {
            family == null || android.graphics.Typeface.create(family, android.graphics.Typeface.NORMAL) != android.graphics.Typeface.DEFAULT
        }
    }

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
        // First = the default when 预设壁纸 is chosen.
        Preset("faroe", "法罗", R.drawable.bg_preset5, R.drawable.bg_preset5_fg, R.drawable.bg_preset5_thumb, 0.625f, 0.26f, Color.White, clockShadow = true),
        Preset("sheep", "羊群", R.drawable.bg_preset6, R.drawable.bg_preset6_fg, R.drawable.bg_preset6_thumb, 0.5f, 0.42f, Color.White, clockShadow = true),
        Preset("ama_dablam", "雪峰", R.drawable.bg_preset1, R.drawable.bg_preset1_fg, R.drawable.bg_preset1_thumb, 0.54f, 0.33f, Color.White, clockShadow = true),
        Preset("annapurna", "星夜", R.drawable.bg_preset2, R.drawable.bg_preset2_fg, R.drawable.bg_preset2_thumb, 0.585f, 0.33f, Color.White, clockShadow = false),
        Preset("dune", "沙丘", R.drawable.bg_preset3, R.drawable.bg_preset3_fg, R.drawable.bg_preset3_thumb, 0.5f, 0.38f, Color.White, clockShadow = false),
        Preset("coast", "海岸", R.drawable.bg_preset4, R.drawable.bg_preset4_fg, R.drawable.bg_preset4_thumb, 0.26f, 0.27f, Color.White, clockShadow = true),
        Preset("braies", "湖畔", R.drawable.bg_preset9, R.drawable.bg_preset9_fg, R.drawable.bg_preset9_thumb, 0.425f, 0.165f, Color.White, clockShadow = true),
        Preset("kamakura", "镰仓", R.drawable.bg_preset8, R.drawable.bg_preset8_fg, R.drawable.bg_preset8_thumb, 0.5f, 0.40f, Color.White, clockShadow = true),
        Preset("tokyo", "Tokyo", R.drawable.bg_preset7, R.drawable.bg_preset7_fg, R.drawable.bg_preset7_thumb, 0.5f, 0.25f, Color.White, clockShadow = false),
        // No depth here: the only open sky is narrower than the clock, so its cut-out is empty
        // (the clock stays in front of the buildings).
        Preset("shibuya", "Shibuya", R.drawable.bg_preset10, R.drawable.bg_preset10_fg, R.drawable.bg_preset10_thumb, 0.5f, 0.22f, Color.White, clockShadow = true),
        // Recovered from pictures pasted into the chat (2000 px wide). Soft cut-outs from tools/cut_matte.swift
        // (alpha follows brightness against the sky). Osaka replaced 霓虹 in 0.12.3 (same asset number).
        Preset("tokyo_tower", "东京塔", R.drawable.bg_preset11, R.drawable.bg_preset11_fg, R.drawable.bg_preset11_thumb, 0.47f, 0.26f, Color.White, clockShadow = false),
        Preset("ice", "极光", R.drawable.bg_preset12, R.drawable.bg_preset12_fg, R.drawable.bg_preset12_thumb, 0.5f, 0.31f, Color.White, clockShadow = false),
        Preset("vernazza", "小镇", R.drawable.bg_preset13, R.drawable.bg_preset13_fg, R.drawable.bg_preset13_thumb, 0.56f, 0.24f, Color.White, clockShadow = true),
        Preset("osaka", "Osaka", R.drawable.bg_preset14, R.drawable.bg_preset14_fg, R.drawable.bg_preset14_thumb, 0.55f, 0.30f, Color.White, clockShadow = true),
    )

    var mode by mutableStateOf(Mode.App)
        private set
    var presetId by mutableStateOf(presets.first().id)
        private set
    var showClock by mutableStateOf(true)
        private set
    var clockStyle by mutableStateOf(ClockStyle.Bold)
        private set
    var clockTint by mutableStateOf(ClockTint.White)
        private set
    var showLunar by mutableStateOf(false)
        private set
    /** 预设壁纸: a different preset every [rotateMinutes] (kinder to OLED panels than one picture all day). */
    var rotate by mutableStateOf(false)
        private set
    var rotateMinutes by mutableIntStateOf(60)
        private set
    /** Bumped when the custom picture changes, so the UI reloads it. */
    var customVersion by mutableIntStateOf(0)
        private set

    val preset: Preset get() = presets.firstOrNull { it.id == presetId } ?: presets.first()

    /** The intervals 轮换间隔 steps through, in minutes. */
    val rotateSteps = listOf(5, 10, 15, 30, 60)
    val rotateMs: Long get() = rotateMinutes * 60_000L

    /** The preset on screen at [now]: the chosen one, or this interval's when [rotate] is on. */
    fun presetAt(now: Long = System.currentTimeMillis()): Preset =
        if (rotate) presets[((now / rotateMs) % presets.size).toInt()] else preset

    private const val PREFS = "wallpaper"

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = Mode.entries.firstOrNull { it.name == p.getString("mode", null) } ?: Mode.App
        presetId = p.getString("preset", presetId) ?: presetId
        showClock = p.getBoolean("clock", true)
        rotate = p.getBoolean("rotate", false)
        rotateMinutes = p.getInt("rotateMinutes", 60).takeIf { it in rotateSteps } ?: 60
        clockStyle = ClockStyle.entries.firstOrNull { it.name == p.getString("clockStyle", null) && it.supported } ?: ClockStyle.Bold
        clockTint = ClockTint.entries.firstOrNull { it.name == p.getString("clockTint", null) } ?: ClockTint.White
        showLunar = p.getBoolean("lunar", false)
        if (mode == Mode.Custom && !customFile(context).exists()) mode = Mode.App
    }

    fun customFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

    fun hasCustom(context: Context) = customFile(context).exists()

    fun setMode(context: Context, value: Mode) {
        mode = value
        save(context)
    }

    /** Picking one by hand also stops the rotation. */
    fun setPreset(context: Context, id: String) {
        presetId = id
        mode = Mode.Preset
        rotate = false
        save(context)
    }

    fun setClockStyle(context: Context, value: ClockStyle) {
        clockStyle = value
        save(context)
    }

    fun setRotate(context: Context, value: Boolean) {
        rotate = value
        if (value) mode = Mode.Preset
        save(context)
    }

    fun setClockTint(context: Context, value: ClockTint) {
        clockTint = value
        save(context)
    }

    fun setShowLunar(context: Context, value: Boolean) {
        showLunar = value
        save(context)
    }

    fun setRotateMinutes(context: Context, value: Int) {
        rotateMinutes = value
        save(context)
    }

    fun setShowClock(context: Context, value: Boolean) {
        showClock = value
        save(context)
    }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("mode", mode.name).putString("preset", presetId).putBoolean("clock", showClock)
            .putBoolean("rotate", rotate).putInt("rotateMinutes", rotateMinutes).putString("clockStyle", clockStyle.name)
            .putString("clockTint", clockTint.name).putBoolean("lunar", showLunar).apply()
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
