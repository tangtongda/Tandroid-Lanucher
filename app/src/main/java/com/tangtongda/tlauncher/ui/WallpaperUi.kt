@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tangtongda.tlauncher.data.MediaItem
import com.tangtongda.tlauncher.data.MediaKind
import com.tangtongda.tlauncher.data.MediaRepository
import com.tangtongda.tlauncher.data.Wallpaper
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Home screen layer
// ---------------------------------------------------------------------------------------------

/** Latest weather, set by the home screen (for the 天气 option's description). */
object WallpaperWeather {
    var current by mutableStateOf<com.tangtongda.tlauncher.data.Weather?>(null)
}

/** True when the home screen shows a chosen wallpaper (not the per-app artwork). */
val wallpaperActive: Boolean get() = Wallpaper.mode != Wallpaper.Mode.App

/** True when the wallpaper has a big clock on it (the hero title is hidden then). */
val wallpaperClock: Boolean get() = wallpaperActive && Wallpaper.showClock

/**
 * The chosen wallpaper, full screen. Preset: photo → clock → foreground cut-out (the depth
 * effect). Custom: picture → clock. Pictures are decoded off the main thread; at half size in
 * 低性能模式 to save memory.
 */
@Composable
fun WallpaperLayer(modifier: Modifier = Modifier, clock: Boolean = true, weather: com.tangtongda.tlauncher.data.Weather? = null) {
    val context = LocalContext.current
    val half = PerfMode.lite
    when (Wallpaper.mode) {
        Wallpaper.Mode.App -> Unit
        Wallpaper.Mode.Custom -> {
            val version = Wallpaper.customVersion
            val picture by produceState<ImageBitmap?>(null, version, half) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        BitmapFactory.decodeFile(
                            Wallpaper.customFile(context).path,
                            BitmapFactory.Options().apply { inSampleSize = if (half) 2 else 1 },
                        )?.asImageBitmap()
                    }.getOrNull()
                }
            }
            Box(modifier.fillMaxSize().background(Color.Black)) {
                picture?.let { FullImage(it) }
                if (clock && Wallpaper.showClock) BigClock(0.5f, 0.3f, Color.White, shadow = true, dateExtra = weather.brief())
            }
        }
        Wallpaper.Mode.Weather -> {
            // 天气: the live weather sky behind every tile, with the clock and today's summary.
            Box(modifier.fillMaxSize()) {
                WeatherScene(weather, Modifier.fillMaxSize())
                if (clock && Wallpaper.showClock) {
                    val summary = weather?.let { w ->
                        listOfNotNull(
                            w.city.ifBlank { null },
                            "${w.temperature}°",
                            w.description,
                            if (w.low != null && w.high != null) "${w.low}° / ${w.high}°" else null,
                        ).joinToString("  ")
                    }
                    BigClock(0.5f, 0.3f, Color.White, shadow = true, extra = summary)
                }
            }
        }
        Wallpaper.Mode.Preset -> {
            // 自动轮换: the hour's preset, cross-faded in.
            Crossfade(currentPreset(), modifier, animationSpec = tween(if (half) 0 else 1200), label = "preset") { p ->
                val bg = rememberResBitmap(p.bg, half)
                val fg = rememberResBitmap(p.fg, half)
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    bg?.let { FullImage(it) }
                    if (clock && Wallpaper.showClock) BigClock(p.clockX, p.clockY, p.clockColor, p.clockShadow, dateExtra = weather.brief())
                    fg?.let { FullImage(it) }
                }
            }
        }
    }
}

/** "小雨 7°" for the clock's date line. */
private fun com.tangtongda.tlauncher.data.Weather?.brief(): String? = this?.let { "${it.description} ${it.temperature}°" }

/** The preset to show now; with 自动轮换 on it changes on each multiple of the interval (:00, :05…). */
@Composable
private fun currentPreset(): Wallpaper.Preset {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val rotate = Wallpaper.rotate
    val every = Wallpaper.rotateMs
    LaunchedEffect(rotate, every) {
        while (rotate) {
            delay(every - System.currentTimeMillis() % every + 500)
            now = System.currentTimeMillis()
        }
    }
    return Wallpaper.presetAt(if (rotate) maxOf(now, System.currentTimeMillis()) else now)
}

@Composable
private fun FullImage(bitmap: ImageBitmap) {
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.Medium,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun rememberResBitmap(res: Int, half: Boolean): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, res, half) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeResource(
                    context.resources, res,
                    BitmapFactory.Options().apply { inSampleSize = if (half) 2 else 1; inScaled = false },
                )?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bitmap
}

/**
 * Big lock-screen style clock with the date above it, centred on ([cx], [cy]) as fractions of
 * the screen. Its size follows the screen height, so presets line up on any TV. [dateExtra] goes
 * on the date line ("12月18日 星期五 · 小雨 7°"), [extra] on a line of its own below the digits.
 *
 * The clock is the one bright, static thing on a wallpaper, and it can sit there for hours: it
 * moves by a couple of dp every minute (within ±8 dp), so it doesn't burn into an OLED panel.
 */
@Composable
private fun BigClock(cx: Float, cy: Float, presetColor: Color, shadow: Boolean, extra: String? = null, dateExtra: String? = null) {
    // 时间颜色 wins over the preset's own colour (all presets are white today).
    val tint = Wallpaper.clockTint
    val color = if (tint == Wallpaper.ClockTint.White) presetColor else tint.color
    // White is softened a little so it doesn't glare; a tint is drawn at full strength, or it fades into the photo.
    val textAlpha = if (tint == Wallpaper.ClockTint.White) 0.9f else 1f
    val digitAlpha = if (tint == Wallpaper.ClockTint.White) 0.92f else 1f
    val lunar = Wallpaper.showLunar
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000L * (60 - now.second))
        }
    }
    val shadowStyle = if (shadow) Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 4f), 18f) else null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Read the size here: inside Layout's content the BoxWithConstraints scope isn't reachable.
        val screenH = maxHeight.value
        val digits = (screenH * 0.24f).sp
        val dateSize = (screenH * 0.035f).sp
        Layout(
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)) +
                            (if (lunar) " · " + remember(now.toLocalDate()) { Wallpaper.lunarDate(now.toLocalDate()) } else "") +
                            (dateExtra?.let { " · $it" } ?: ""),
                        style = TextStyle(color = color.copy(alpha = textAlpha), fontSize = dateSize, fontWeight = FontWeight.SemiBold, shadow = shadowStyle),
                    )
                    ClockDigits(now.format(DateTimeFormatter.ofPattern("HH:mm")), Wallpaper.clockStyle, color.copy(alpha = digitAlpha), digits, shadowStyle)
                    if (extra != null) {
                        Text(
                            extra,
                            style = TextStyle(color = color.copy(alpha = textAlpha), fontSize = dateSize, fontWeight = FontWeight.Medium, shadow = shadowStyle),
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            val driftX = ((now.minute % 8 - 4) * 2).dp.roundToPx()
            val driftY = ((now.minute / 8 % 4 - 2) * 2).dp.roundToPx()
            // Never above the top safe margin: a preset whose sky is at the very top (湖畔), or a
            // script with taller digits, would otherwise push the date line off the screen.
            val top = maxOf((constraints.maxHeight * cy - placeable.height / 2f).toInt(), 20.dp.roundToPx())
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(
                    (constraints.maxWidth * cx - placeable.width / 2f).toInt() + driftX,
                    top + driftY,
                )
            }
        }
    }
}

/** The digits' text style for a [Wallpaper.ClockStyle]; also used, small, for the sample in the panel. */
private fun clockDigits(style: Wallpaper.ClockStyle, color: Color, size: androidx.compose.ui.unit.TextUnit, shadow: Shadow?): TextStyle {
    val base = TextStyle(color = color, fontSize = size, lineHeight = size, shadow = shadow, fontWeight = FontWeight.Bold)
    // Bundled fonts hold one weight each; naming it as Bold keeps Compose from faking a bolder one.
    style.font?.let {
        return base.copy(fontFamily = androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(it, FontWeight.Bold)))
    }
    style.family?.let { return base.copy(fontFamily = systemFamily(it)) }
    return when (style) {
        Wallpaper.ClockStyle.Thin -> base.copy(fontWeight = FontWeight.Thin)
        Wallpaper.ClockStyle.Black -> base.copy(fontWeight = FontWeight.Black)
        else -> base // Bold; 双线 is drawn by ClockDigits, not as plain text
    }
}

/**
 * The clock's digits in [style]. 双线 is the outline of light-weight digits. Stroking the text itself
 * doesn't work: Roboto's glyphs are built from overlapping shapes (the bowl and the stem of a 6, 9,
 * 4, 8…), and a stroke draws those inner edges too. So the glyph path is united with itself first
 * (Path.op), which leaves one clean contour to stroke: each stem becomes two fine lines.
 */
@Composable
private fun ClockDigits(text: String, style: Wallpaper.ClockStyle, color: Color, size: androidx.compose.ui.unit.TextUnit, shadow: Shadow?) {
    val textStyle = clockDigits(style, color, size, shadow)
    if (style.font != null) {
        // A bundled font has its own line box (Saira Stencil: 1.58 em against Roboto's 1.17), which pushed
        // the date line up into the nav bar, and a line height on the style didn't change it. So the text
        // sits in a box of Roboto's height with its baseline where Roboto's is: presets keep their layout.
        Text(
            text, style = textStyle, maxLines = 1,
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                val em = size.toPx()
                layout(placeable.width, (em * 1.172f).toInt()) {
                    placeable.place(0, (em * 0.928f).toInt() - placeable[androidx.compose.ui.layout.FirstBaseline])
                }
            },
        )
        return
    }
    if (style != Wallpaper.ClockStyle.Outline) {
        Text(text, style = textStyle)
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = with(density) { size.toPx() }
    val line = (px * 0.016f).coerceAtLeast(1.5f) // one line's width
    // The digits as one clean outline: the text's path, united with itself so overlaps dissolve.
    val paint = remember(px) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
            textSize = px
        }
    }
    val width = remember(text, px) { paint.measureText(text) }
    val outline = remember(text, px) {
        val fm = paint.fontMetrics
        val baseline = (px - (fm.descent - fm.ascent)) / 2f - fm.ascent
        val raw = android.graphics.Path().also { paint.getTextPath(text, 0, text.length, 0f, baseline, it) }
        android.graphics.Path().apply { op(raw, android.graphics.Path(), android.graphics.Path.Op.UNION) }
    }
    val strokePaint = remember(line, color) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.style = android.graphics.Paint.Style.STROKE
            strokeWidth = line
            strokeJoin = android.graphics.Paint.Join.ROUND
            this.color = color.toArgb()
        }
    }
    androidx.compose.foundation.Canvas(with(density) { Modifier.width(width.toDp()).height(px.toDp()) }) {
        drawContext.canvas.nativeCanvas.drawPath(outline, strokePaint)
    }
}

/** A system font family by name, bold (see [Wallpaper.ClockStyle.family]). */
private fun systemFamily(name: String) = androidx.compose.ui.text.font.FontFamily(
    android.graphics.Typeface.create(name, android.graphics.Typeface.BOLD),
)

// ---------------------------------------------------------------------------------------------
// 控制中心 → 背景 panel
// ---------------------------------------------------------------------------------------------

/** Which page of the 背景 panel is showing; Back from the picture picker returns to the list. */
internal class WallpaperNav {
    var picking by mutableStateOf(false)

    fun back(): Boolean {
        if (!picking) return false
        picking = false
        return true
    }
}

/**
 * The 背景 settings, laid out like Tandroid 设置: the modes, the clock and rotation switches,
 * preset thumbnails, and a picture picker for 自选图片. The control centre shows the wallpaper
 * itself behind this panel, so each choice is seen at once and the panel stays open.
 */
@Composable
internal fun WallpaperPanel(nav: WallpaperNav, modifier: Modifier = Modifier, onApplied: () -> Unit = {}) {
    Column(modifier.width(440.dp).heightIn(max = 480.dp)) {
        if (nav.picking) {
            PicturePicker(onDone = { applied ->
                nav.picking = false
                if (applied) onApplied()
            })
        } else {
            WallpaperOptions(onPick = { nav.picking = true }, onApplied = onApplied)
        }
    }
}

@Composable
private fun WallpaperOptions(onPick: () -> Unit, onApplied: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val mode = Wallpaper.mode
    Text("主题", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Two groups, each under a small caption: 壁纸 (what's behind the tiles) and 时间 (the clock on it).
        GroupCaption("壁纸", top = 0.dp)
        OptionRow(
            "APP 背景", "跟随选中的应用", selected = mode == Wallpaper.Mode.App,
            modifier = Modifier.focusRequester(first),
        ) {
            Wallpaper.setMode(context, Wallpaper.Mode.App)
            onApplied()
        }
        val w = WallpaperWeather.current
        OptionRow(
            "天气",
            w?.let { "${it.description} ${it.temperature}°" } ?: "实时天气",
            selected = mode == Wallpaper.Mode.Weather,
        ) {
            Wallpaper.setMode(context, Wallpaper.Mode.Weather)
            onApplied()
        }
        // One row: not chosen yet → pick a picture; chosen before → switch back to it;
        // already in use → OK picks another one.
        val hasCustom = Wallpaper.hasCustom(context)
        OptionRow(
            "自选图片",
            when {
                mode == Wallpaper.Mode.Custom -> "正在使用"
                hasCustom -> "上次选的图片"
                else -> "从 U 盘或电视里选一张图片"
            },
            selected = mode == Wallpaper.Mode.Custom,
        ) {
            when {
                mode == Wallpaper.Mode.Custom || !hasCustom -> onPick()
                else -> {
                    Wallpaper.setMode(context, Wallpaper.Mode.Custom)
                    onApplied()
                }
            }
        }
        // Closed until asked for: open, the fourteen thumbnails push the clock's rows far down.
        var showPresets by remember { mutableStateOf(false) }
        var showStyles by remember { mutableStateOf(false) }
        OptionRow(
            "预设壁纸",
            if (mode == Wallpaper.Mode.Preset) currentPreset().name else "景深时钟",
            selected = mode == Wallpaper.Mode.Preset,
        ) {
            // Not on a preset yet: switch to the last one and open the thumbnails. Already on: open / close them.
            if (mode != Wallpaper.Mode.Preset) {
                Wallpaper.setMode(context, Wallpaper.Mode.Preset)
                onApplied()
                showPresets = true
            } else {
                showPresets = !showPresets
            }
        }
        // Right under their row, so OK visibly does something (they used to open below the clock rows).
        // Only while 预设壁纸 is the chosen background and its row has been opened: with another
        // background chosen, none of its rows (rotation, interval, thumbnails) are on screen.
        if (showPresets && mode == Wallpaper.Mode.Preset) {
            OptionRow("自动轮换", "", selected = null, toggle = Wallpaper.rotate) {
                Wallpaper.setRotate(context, !Wallpaper.rotate)
                onApplied()
            }
            if (Wallpaper.rotate) {
                // OK steps to the next interval, like 时间样式.
                val steps = Wallpaper.rotateSteps
                val minutes = Wallpaper.rotateMinutes
                OptionRow("轮换间隔", if (minutes == 60) "1 小时" else "$minutes 分钟", selected = null) {
                    Wallpaper.setRotateMinutes(context, steps[(steps.indexOf(minutes) + 1) % steps.size])
                }
            }
            val current = if (mode == Wallpaper.Mode.Preset) currentPreset().id else null
            // Two per row; the chosen one is outlined.
            Wallpaper.presets.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { p ->
                        PresetCard(p, selected = p.id == current, modifier = Modifier.weight(1f)) {
                            Wallpaper.setPreset(context, p.id)
                            onApplied()
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f)) // odd count: keep the last card half width
                }
            }
        }
        if (mode != Wallpaper.Mode.App) {
            // The clock is its own thing, whatever the background: a group of its own under a caption.
            GroupCaption("时间")
            OptionRow("显示时间", "", selected = null, toggle = Wallpaper.showClock) {
                Wallpaper.setShowClock(context, !Wallpaper.showClock)
            }
            if (Wallpaper.showClock) {
                // One row for the clock's look; OK opens the colours and the styles right under it,
                // each shown as it will look, and picking one applies it (no stepping through).
                val tint = Wallpaper.clockTint
                OptionRow(
                    "时间样式", "${Wallpaper.clockStyle.label} · ${tint.label}", selected = null,
                    trailing = { ClockDigits("12:34", Wallpaper.clockStyle, tint.color, 26.sp, null) },
                ) { showStyles = !showStyles }
                if (showStyles) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Wallpaper.ClockTint.entries.forEach { t ->
                            GlassCard(RoundedCornerShape(12.dp), Modifier.weight(1f).height(40.dp), { Wallpaper.setClockTint(context, t) }, selected = t == tint) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Box(Modifier.width(20.dp).height(20.dp).background(t.color, RoundedCornerShape(50)))
                                }
                            }
                        }
                    }
                    val styles = remember { Wallpaper.ClockStyle.entries.filter { it.supported } }
                    styles.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { st ->
                                GlassCard(
                                    RoundedCornerShape(12.dp), Modifier.weight(1f).height(66.dp),
                                    { Wallpaper.setClockStyle(context, st) }, selected = st == Wallpaper.clockStyle,
                                ) {
                                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        ClockDigits("12:34", st, tint.color, 22.sp, null)
                                        Text(st.label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                OptionRow("显示农历", "", selected = null, toggle = Wallpaper.showLunar) {
                    Wallpaper.setShowLunar(context, !Wallpaper.showLunar)
                }
            }
        }
    }
}

/** Grid of the pictures on USB drives and the TV (MediaStore images); OK uses one. */
@Composable
private fun PicturePicker(onDone: (applied: Boolean) -> Unit) {
    val context = LocalContext.current
    val repo = remember { MediaRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(repo.hasPermission()) }
    var busy by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = repo.hasPermission() }
    val images by produceState<List<MediaItem>?>(null, granted) {
        value = if (!granted) emptyList() else withContext(Dispatchers.IO) {
            repo.load().sortedByDescending { it.removable }.flatMap { v -> v.items.filter { it.kind == MediaKind.Image } }.take(60)
        }
    }
    val first = remember { FocusRequester() }
    Text("选择图片", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    Spacer(Modifier.height(12.dp))
    val list = images
    when {
        !granted -> {
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            OptionRow("允许读取图片", "需要读取存储的权限才能列出图片", selected = null, modifier = Modifier.padding(horizontal = 10.dp).focusRequester(first)) {
                ask.launch(repo.permissions)
            }
        }
        list == null -> Text("正在读取…", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(10.dp))
        list.isEmpty() -> Text("没有找到图片。插上有图片的 U 盘后再试。", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(10.dp))
        else -> {
            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                list.chunked(3).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { c, item ->
                            ImageCard(item, Modifier.weight(1f).then(if (r == 0 && c == 0) Modifier.focusRequester(first) else Modifier)) {
                                if (busy) return@ImageCard
                                busy = true
                                scope.launch {
                                    val ok = Wallpaper.setCustom(context, item.uri)
                                    busy = false
                                    onDone(ok)
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Pieces
// ---------------------------------------------------------------------------------------------

/** Glass row; [selected] true/false draws a radio dot (null = no dot); [toggle] a switch state. */
@Composable
private fun OptionRow(
    title: String,
    subtitle: String,
    selected: Boolean?,
    modifier: Modifier = Modifier,
    toggle: Boolean? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    GlassCard(RoundedCornerShape(16.dp), modifier.fillMaxWidth(), onClick) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
            }
            // Like Apple TV's lists: only the chosen row is marked, with a blue check.
            if (selected == true) CheckDisc(Modifier.padding(start = 12.dp))
            trailing?.invoke()
            val on = toggle
            if (on != null) {
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .width(40.dp)
                        .height(20.dp)
                        .background(if (on) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)),
                    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Box(Modifier.padding(3.dp).width(14.dp).height(14.dp).background(Color.White, RoundedCornerShape(50)))
                }
            }
        }
    }
}

@Composable
private fun GroupCaption(text: String, top: androidx.compose.ui.unit.Dp = 10.dp) {
    Text(
        text, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 6.dp, top = top),
    )
}

@Composable
private fun PresetCard(p: Wallpaper.Preset, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(RoundedCornerShape(14.dp), modifier.aspectRatio(16f / 9f), onClick, selected = selected) {
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(p.thumb), contentDescription = p.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Text(
                p.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 6f)),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            )
            if (selected) CheckDisc(Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
    }
}

/** The "chosen" mark used across the app: blue disc, white check. */
@Composable
private fun CheckDisc(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.width(24.dp).height(24.dp)) {
        val w = size.minDimension
        drawCircle(Color(0xFF0A84FF), radius = w / 2)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.28f, w * 0.52f)
            lineTo(w * 0.44f, w * 0.67f)
            lineTo(w * 0.73f, w * 0.36f)
        }
        drawPath(
            path, Color.White,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = w * 0.12f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun ImageCard(item: MediaItem, modifier: Modifier, onClick: () -> Unit) {
    val thumb = rememberThumbnail(item)
    GlassCard(RoundedCornerShape(12.dp), modifier.aspectRatio(16f / 9f), onClick) {
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f))) {
            thumb?.let { Image(it, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
    }
}

/** Glass focus style shared by the panel: lighter + white outline when focused. */
@Composable
private fun GlassCard(
    shape: RoundedCornerShape,
    modifier: Modifier,
    onClick: () -> Unit,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.menuSound().touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color(0xFF0A84FF) else Color.White.copy(alpha = 0.12f)), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.10f),
            contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.28f),
            focusedContentColor = Color.White,
        ),
    ) { content() }
}
