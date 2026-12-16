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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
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
                if (clock && Wallpaper.showClock) BigClock(0.5f, 0.3f, Color.White, shadow = true)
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
            val p = Wallpaper.preset
            val bg = rememberResBitmap(p.bg, half)
            val fg = rememberResBitmap(p.fg, half)
            Box(modifier.fillMaxSize().background(Color.Black)) {
                bg?.let { FullImage(it) }
                if (clock && Wallpaper.showClock) BigClock(p.clockX, p.clockY, p.clockColor, p.clockShadow)
                fg?.let { FullImage(it) }
            }
        }
    }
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
 * the screen. Its size follows the screen height, so presets line up on any TV.
 */
@Composable
private fun BigClock(cx: Float, cy: Float, color: Color, shadow: Boolean, extra: String? = null) {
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
                        now.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)),
                        style = TextStyle(color = color.copy(alpha = 0.9f), fontSize = dateSize, fontWeight = FontWeight.SemiBold, shadow = shadowStyle),
                    )
                    Text(
                        now.format(DateTimeFormatter.ofPattern("HH:mm")),
                        style = TextStyle(color = color.copy(alpha = 0.92f), fontSize = digits, fontWeight = FontWeight.Bold, shadow = shadowStyle, lineHeight = digits),
                    )
                    if (extra != null) {
                        Text(
                            extra,
                            style = TextStyle(color = color.copy(alpha = 0.9f), fontSize = dateSize, fontWeight = FontWeight.Medium, shadow = shadowStyle),
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(
                    (constraints.maxWidth * cx - placeable.width / 2f).toInt(),
                    (constraints.maxHeight * cy - placeable.height / 2f).toInt(),
                )
            }
        }
    }
}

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
 * The 背景 settings, laid out on the frosted background like Tandroid 设置: three modes, the
 * clock switch, preset thumbnails, and a picture picker for 自选图片.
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
    Text("背景", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OptionRow(
            "APP 背景", "跟随选中的应用变化（默认）", selected = mode == Wallpaper.Mode.App,
            modifier = Modifier.focusRequester(first),
        ) {
            Wallpaper.setMode(context, Wallpaper.Mode.App)
            onApplied() // close the overlay so the home screen shows the result
        }
        val w = WallpaperWeather.current
        OptionRow(
            "天气",
            w?.let { "今天的天气画面，不随应用变化 · 现在 ${it.description} ${it.temperature}°" } ?: "今天的天气画面，不随应用变化",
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
                mode == Wallpaper.Mode.Custom -> "正在使用 · 按 OK 更换图片"
                hasCustom -> "按 OK 使用上次选的图片"
                else -> "按 OK 从 U 盘或电视里选一张图片"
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
        // The row only opens the thumbnails; picking one applies it.
        var showPresets by remember { mutableStateOf(mode == Wallpaper.Mode.Preset) }
        OptionRow(
            "预设风景",
            if (showPresets) "选择下面的一张风景" else "带时间景深效果 · 按 OK 选择",
            selected = mode == Wallpaper.Mode.Preset,
        ) { showPresets = !showPresets }
        if (showPresets) {
            // Two per row; the chosen one is outlined.
            Wallpaper.presets.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { p ->
                        PresetCard(p, selected = p.id == Wallpaper.presetId, modifier = Modifier.weight(1f)) {
                            Wallpaper.setPreset(context, p.id)
                            onApplied()
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f)) // odd count: keep the last card half width
                }
            }
        }
        if (mode != Wallpaper.Mode.App) {
            OptionRow(
                "显示时间", if (Wallpaper.showClock) "已开启 · 按 OK 关闭" else "已关闭 · 按 OK 开启",
                selected = null, toggle = Wallpaper.showClock,
            ) { Wallpaper.setShowClock(context, !Wallpaper.showClock) }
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
    Text("U 盘里的图片排在前面 · 按返回键回到背景设置", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp))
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
    onClick: () -> Unit,
) {
    GlassCard(RoundedCornerShape(16.dp), modifier.fillMaxWidth(), onClick) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
            }
            if (selected == true) {
                // Like Apple TV's lists: only the chosen row is marked, with a blue check.
                androidx.compose.foundation.Canvas(Modifier.padding(start = 12.dp).width(24.dp).height(24.dp)) {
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
        }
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
        modifier = modifier.touchClickable(onClick = onClick),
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
