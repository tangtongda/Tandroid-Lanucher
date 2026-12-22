@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.zIndex
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.tangtongda.tlauncher.data.Weather
import com.tangtongda.tlauncher.data.WeatherKind

/**
 * Sky colors per condition, iOS Weather style: deeper at the top, lighter towards the bottom.
 * The clear-day pair is sampled from the iOS Weather card (#285B91 → #789DC3); the others
 * follow the same light-at-the-bottom recipe.
 */
fun weatherGradient(weather: Weather?): List<Color> = when {
    weather == null -> listOf(Color(0xFF285B91), Color(0xFF789DC3))
    !weather.isDay -> when (weather.kind) {
        WeatherKind.Clear, WeatherKind.PartlyCloudy -> listOf(Color(0xFF0B1730), Color(0xFF2C4470))
        WeatherKind.Drizzle, WeatherKind.Rain, WeatherKind.Thunder -> listOf(Color(0xFF15192A), Color(0xFF3A4560))
        else -> listOf(Color(0xFF1C2333), Color(0xFF4A5468))
    }
    else -> when (weather.kind) {
        WeatherKind.Clear -> listOf(Color(0xFF285B91), Color(0xFF789DC3))
        WeatherKind.PartlyCloudy -> listOf(Color(0xFF3A6290), Color(0xFF8AA8CB))
        WeatherKind.Cloudy -> listOf(Color(0xFF51606F), Color(0xFF9AA6B3))
        WeatherKind.Fog -> listOf(Color(0xFF68717C), Color(0xFFADB5BE))
        WeatherKind.Drizzle, WeatherKind.Rain -> listOf(Color(0xFF3A4A5E), Color(0xFF7C8CA0))
        WeatherKind.Snow -> listOf(Color(0xFF6B84A1), Color(0xFFBFCEDF))
        WeatherKind.Thunder -> listOf(Color(0xFF2B2843), Color(0xFF66638A))
    }
}

// ---------- Animated sky (hero background + detail screen), like Apple's Weather app ----------

/** Normalised particle: position 0..1, size/speed factor 0..1, phase 0..1. */
private class Particle(val x: Float, val y: Float, val s: Float, val p: Float)

private fun particles(count: Int, seed: Int): List<Particle> {
    val r = java.util.Random(seed.toLong())
    return List(count) { Particle(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) }
}

private fun Float.wrap(m: Float) = ((this % m) + m) % m

/**
 * Today's weather as a living sky: sun glow or moon and stars, drifting clouds, rain, snow,
 * lightning, fog. Everything is drawn on one Canvas from a single clock that is read only in the
 * draw phase, so it never recomposes, and particle counts stay small for TV GPUs.
 */
@Composable
fun WeatherScene(weather: Weather?, modifier: Modifier = Modifier) {
    val kind = weather?.kind ?: WeatherKind.Clear
    val isDay = weather?.isDay ?: true
    val colors = weatherGradient(weather)
    val clock = remember { mutableFloatStateOf(0f) } // seconds
    // Falling snow and rain must move to read as weather, so the sky animates in 低性能模式 too,
    // but it redraws every other frame there and uses fewer, simpler particles.
    val lite = PerfMode.lite
    LaunchedEffect(lite) {
        val start = withFrameNanos { it }
        var frame = 0
        while (true) withFrameNanos {
            if (!lite || frame++ % 2 == 0) clock.floatValue = (it - start) / 1_000_000_000f
        }
    }
    val stars = remember { particles(70, 1) }
    val clouds = remember { List(7) { i -> softCloud(20 + i) } }
    val drops = remember { particles(170, 3) }
    val flakesFar = remember { particles(if (lite) 40 else 80, 4) }
    val flakesMid = remember { particles(if (lite) 24 else 48, 5) }
    val flakesNear = remember { particles(if (lite) 8 else 18, 6) }

    Canvas(modifier.fillMaxSize()) {
        val t = clock.floatValue
        drawRect(Brush.verticalGradient(colors))
        val clear = kind == WeatherKind.Clear || kind == WeatherKind.PartlyCloudy
        if (clear && isDay) drawSun(t, rays = if (kind == WeatherKind.Clear) 1f else 0.5f)
        if (clear && !isDay) drawNight(t, stars)
        when (kind) {
            WeatherKind.Clear -> Unit
            WeatherKind.PartlyCloudy -> drawClouds(t, clouds, count = 3, alpha = 0.7f, tone = CloudTone.White)
            WeatherKind.Fog -> drawFog(t)
            WeatherKind.Snow -> {
                drawOvercast(Color(0xFFDCE3EC), 0.35f)
                drawClouds(t, clouds, count = 6, alpha = 0.55f, tone = CloudTone.Snow)
                drawSnow(t, flakesFar, flakesMid, flakesNear, soft = !lite)
                drawGroundMist(Color.White, 0.18f)
            }
            else -> { // Cloudy, Drizzle, Rain, Thunder
                val rainy = kind != WeatherKind.Cloudy
                drawOvercast(if (rainy) Color(0xFF3B4352) else Color(0xFF6E7A88), if (rainy) 0.45f else 0.3f)
                drawClouds(t, clouds, count = 7, alpha = 0.6f, tone = if (rainy) CloudTone.Rain else CloudTone.Grey)
                when (kind) {
                    WeatherKind.Drizzle -> drawRain(t, drops, count = if (lite) 40 else 70, speed = 0.8f)
                    WeatherKind.Rain -> drawRain(t, drops, count = if (lite) 80 else 150, speed = 1.1f)
                    WeatherKind.Thunder -> {
                        drawRain(t, drops, count = if (lite) 90 else 170, speed = 1.25f)
                        drawLightning(t)
                    }
                    else -> Unit
                }
                if (rainy) drawGroundMist(Color(0xFFB8C2CF), 0.14f)
            }
        }
    }
}

/**
 * Sun in the top-right corner, half off-screen, with light shafts fanning down-left across the
 * sky. Each shaft is a thin wedge filled with a radial fade, swaying and breathing slowly.
 */
private fun DrawScope.drawSun(t: Float, rays: Float) {
    val c = Offset(size.width * 0.92f, size.height * 0.02f)
    val len = size.width * 1.25f
    if (rays > 0f) {
        val shaft = Brush.radialGradient(
            listOf(Color(0xFFFFF6D5).copy(alpha = 0.30f), Color(0xFFFFF1C4).copy(alpha = 0.10f), Color.Transparent),
            center = c, radius = len,
        )
        for (i in 0 until 9) {
            // Fan from almost straight down (100°) to almost horizontal-left (172°); y points down.
            val deg = 100f + i * 9f + 2.5f * kotlin.math.sin(t * 0.15f + i * 1.7f)
            val half = 1.2f + (i % 3) * 1.1f // shaft width in degrees
            val breathe = rays * (0.45f + 0.55f * (0.5f + 0.5f * kotlin.math.sin(t * 0.35f + i * 2.3f)))
            val a1 = Math.toRadians((deg - half).toDouble())
            val a2 = Math.toRadians((deg + half).toDouble())
            val path = Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + (len * kotlin.math.cos(a1)).toFloat(), c.y + (len * kotlin.math.sin(a1)).toFloat())
                lineTo(c.x + (len * kotlin.math.cos(a2)).toFloat(), c.y + (len * kotlin.math.sin(a2)).toFloat())
                close()
            }
            drawPath(path, shaft, alpha = breathe)
        }
    }
    val pulse = 1f + 0.04f * kotlin.math.sin(t * 0.8f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFFFF4C2).copy(alpha = 0.65f), Color(0xFFFFE08A).copy(alpha = 0.2f), Color.Transparent),
            center = c, radius = size.width * 0.42f * pulse,
        ),
        radius = size.width * 0.42f * pulse, center = c,
    )
    drawCircle(Color(0xFFFFFBEA), radius = size.minDimension * 0.09f, center = c)
}

private fun DrawScope.drawNight(t: Float, stars: List<Particle>) {
    stars.forEach { s ->
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * kotlin.math.sin(t * (0.6f + s.s * 1.6f) + s.p * 6.28f))
        drawCircle(
            Color.White.copy(alpha = 0.8f * twinkle),
            radius = 0.6f.dp.toPx() + s.s * 1.4f.dp.toPx(),
            center = Offset(s.x * size.width, s.y * size.height * 0.65f),
        )
    }
    val c = Offset(size.width * 0.8f, size.height * 0.18f)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), center = c, radius = size.width * 0.16f),
        radius = size.width * 0.16f, center = c,
    )
    drawCircle(Color(0xFFF2F4FA), radius = size.minDimension * 0.05f, center = c)
}

/**
 * One cloud in the ☁️ shape (flat bottom, small bump left, big dome in the middle, bump right),
 * 1 unit wide, built once as a single merged path so overlaps don't show as darker seams.
 */
private val unitCloud: Path by lazy {
    fun circle(cx: Float, cy: Float, r: Float) = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val base = Path().apply {
        addRoundRect(RoundRect(0f, 0.30f, 1f, 0.56f, CornerRadius(0.13f, 0.13f)))
    }
    listOf(
        circle(0.27f, 0.33f, 0.17f), // left bump
        circle(0.52f, 0.24f, 0.24f), // big dome
        circle(0.77f, 0.36f, 0.15f), // right bump
    ).fold(base) { acc, p -> Path.combine(PathOperation.Union, acc, p) }
}

/** Light from above: bright top, cooler shaded underside (in unit-cloud coordinates). */
private val lightCloud = Brush.verticalGradient(listOf(Color.White, Color(0xFFE6ECF3), Color(0xFFC9D3DF)), startY = 0f, endY = 0.56f)
private val darkCloud = Brush.verticalGradient(listOf(Color(0xFFD5DBE3), Color(0xFFA9B2BF), Color(0xFF7D8796)), startY = 0f, endY = 0.56f)

/** Clouds drifting slowly to the right and wrapping around; bigger ones are nearer and more opaque. */
// ---- Clouds: soft, volumetric (many overlapping radial puffs), drifting slowly ----

private enum class CloudTone(val core: Color, val edge: Color) {
    White(Color(0xFFFFFFFF), Color(0xFFE8EEF6)),
    Snow(Color(0xFFF4F7FB), Color(0xFFC9D3E0)),
    Grey(Color(0xFFC3CAD3), Color(0xFF8E98A5)),
    Rain(Color(0xFF8F98A6), Color(0xFF5A6373)),
}

/** One cloud: a bank of puffs (offset x/y, radius, all relative to the cloud's width). */
private class SoftCloud(val x: Float, val y: Float, val scale: Float, val speed: Float, val puffs: List<FloatArray>)

private fun softCloud(seed: Int): SoftCloud {
    val r = java.util.Random(seed.toLong())
    val n = 7 + r.nextInt(5)
    val puffs = List(n) { i ->
        val u = i.toFloat() / (n - 1) // left → right along the cloud
        // Taller in the middle, flatter at the ends, flat-ish bottom.
        val hump = kotlin.math.sin(u * Math.PI).toFloat()
        floatArrayOf(
            u - 0.5f + (r.nextFloat() - 0.5f) * 0.08f,
            -0.10f * hump + (r.nextFloat() - 0.5f) * 0.06f,
            0.14f + 0.16f * hump + r.nextFloat() * 0.05f,
        )
    }
    return SoftCloud(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), puffs)
}

private fun DrawScope.drawClouds(t: Float, clouds: List<SoftCloud>, count: Int, alpha: Float, tone: CloudTone) {
    clouds.take(count)
        .sortedBy { it.scale } // far (small) first, near (big) on top
        .forEachIndexed { i, c ->
            val w = size.width * (0.30f + 0.30f * c.scale)
            val span = size.width + w * 2
            val cx = (c.x * span + t * size.width * (0.003f + 0.007f * c.speed)).wrap(span) - w * 0.5f
            val cy = size.height * (0.06f + 0.34f * (i.toFloat() / count) + 0.06f * c.y)
            val a = (alpha * (0.6f + 0.5f * c.scale)).coerceAtMost(0.9f)
            c.puffs.forEach { (dx, dy, pr) ->
                val center = Offset(cx + dx * w, cy + dy * w)
                val radius = pr * w
                drawCircle(
                    Brush.radialGradient(
                        0f to tone.core.copy(alpha = a),
                        0.55f to tone.edge.copy(alpha = a * 0.55f),
                        1f to tone.edge.copy(alpha = 0f),
                        center = center, radius = radius,
                    ),
                    radius = radius, center = center,
                )
            }
        }
}

/** Overcast: a heavier, darker band at the top of the sky. */
private fun DrawScope.drawOvercast(color: Color, alpha: Float) {
    drawRect(Brush.verticalGradient(0f to color.copy(alpha = alpha), 0.55f to color.copy(alpha = 0f)))
}

/** Haze near the ground (snowfall / rain blur the distance). */
private fun DrawScope.drawGroundMist(color: Color, alpha: Float) {
    drawRect(Brush.verticalGradient(0.55f to color.copy(alpha = 0f), 1f to color.copy(alpha = alpha)))
}

// ---- Rain: two depths of streaks slanted by a gusting wind ----

private fun DrawScope.drawRain(t: Float, drops: List<Particle>, count: Int, speed: Float) {
    val slant = 0.18f + 0.06f * kotlin.math.sin(t * 0.3f) // wind gusts
    drops.take(count).forEach { d ->
        val near = d.s > 0.7f
        val len = size.height * (if (near) 0.07f else 0.035f) * (0.8f + 0.4f * d.p)
        val v = size.height * speed * (if (near) 1.6f else 1.0f) * (0.9f + 0.3f * d.p)
        val y = (d.y * size.height + t * v).wrap(size.height + len) - len
        val x = (d.x * size.width - y * slant).wrap(size.width + 40f) - 20f
        drawLine(
            Color.White.copy(alpha = if (near) 0.32f + 0.18f * d.p else 0.14f + 0.12f * d.p),
            start = Offset(x, y), end = Offset(x - len * slant, y + len),
            strokeWidth = (if (near) 1.8f else 1.0f).dp.toPx(), cap = StrokeCap.Round,
        )
    }
}

// ---- Snow: three depths (far: tiny, faint, slow; near: big, soft, fast), each flake swaying
// on its own rhythm while a slow gust pushes the whole layer sideways ----

private fun DrawScope.drawSnow(t: Float, far: List<Particle>, mid: List<Particle>, near: List<Particle>, soft: Boolean) {
    val gust = kotlin.math.sin(t * 0.21f) * 0.6f + kotlin.math.sin(t * 0.53f) * 0.25f
    fun layer(flakes: List<Particle>, rMin: Float, rMax: Float, fall: Float, drift: Float, sway: Float, alpha: Float, blur: Boolean) {
        val wind = size.width * drift
        flakes.forEach { f ->
            val r = (rMin + (rMax - rMin) * f.s).dp.toPx()
            val v = size.height * fall * (0.8f + 0.4f * f.p)
            val y = (f.y * size.height + t * v).wrap(size.height + r * 4) - r * 2
            val swing = kotlin.math.sin(t * (0.5f + 0.9f * f.p) + f.x * 40f) * sway.dp.toPx()
            val x = (f.x * size.width + t * wind * 0.25f + gust * wind + swing).wrap(size.width + r * 4) - r * 2
            val a = alpha * (0.75f + 0.25f * f.s)
            if (blur) {
                // Out-of-focus near flakes: soft disc fading to nothing.
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.White.copy(alpha = a),
                        0.45f to Color.White.copy(alpha = a * 0.6f),
                        1f to Color.White.copy(alpha = 0f),
                        center = Offset(x, y), radius = r * 1.6f,
                    ),
                    radius = r * 1.6f, center = Offset(x, y),
                )
            } else {
                drawCircle(Color.White.copy(alpha = a), radius = r, center = Offset(x, y))
            }
        }
    }
    layer(far, 0.7f, 1.4f, fall = 0.07f, drift = 0.02f, sway = 5f, alpha = 0.5f, blur = false)
    layer(mid, 1.5f, 2.6f, fall = 0.12f, drift = 0.035f, sway = 11f, alpha = 0.8f, blur = false)
    layer(near, 3.5f, 6.0f, fall = 0.20f, drift = 0.05f, sway = 20f, alpha = 0.85f, blur = soft)
}

/** A double flash every ~8 s. */
private fun DrawScope.drawLightning(t: Float) {
    val phase = t % 8f
    val a = when {
        phase < 0.08f -> 0.45f
        phase in 0.18f..0.26f -> 0.3f
        else -> 0f
    }
    if (a > 0f) drawRect(Color.White.copy(alpha = a))
}

private fun DrawScope.drawFog(t: Float) {
    for (i in 0 until 4) {
        val bandH = size.height * 0.16f
        val y = size.height * (0.15f + i * 0.17f)
        val shift = (t * size.width * (0.01f + i * 0.004f)).wrap(size.width)
        val brush = Brush.horizontalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent),
            startX = shift - size.width * 0.6f, endX = shift + size.width * 0.6f,
        )
        drawRect(brush, topLeft = Offset(0f, y), size = androidx.compose.ui.geometry.Size(size.width, bandH))
    }
}

/** The home-screen tile: sky gradient, big temperature, condition and city. */
@Composable
fun WeatherArtwork(weather: Weather?) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(weatherGradient(weather))),
        contentAlignment = Alignment.Center,
    ) {
        if (weather == null) {
            Text("天气", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            return@Box
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(weather.emoji, fontSize = 28.sp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text("${weather.temperature}°", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    weather.city.ifBlank { weather.description },
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Cities offered by 切换城市 (typing on a TV remote is painful, so a fixed list). null = automatic. */
private val pickableCities: List<String?> = listOf(
    null, "北京", "上海", "广州", "深圳", "杭州", "苏州", "南京",
    "成都", "重庆", "武汉", "西安", "天津", "长沙", "郑州", "青岛",
    "厦门", "福州", "合肥", "济南", "沈阳", "哈尔滨", "昆明", "三亚",
    "无锡", "宁波", "大连", "南宁", "贵阳", "香港", "澳门", "台北",
)

/**
 * Full-screen detail in the control centre's glass: now on the left (big thin temperature, three
 * figures), the next 12 hours and the next 7 days on the right. Back closes it.
 */
@Composable
fun WeatherDetailDialog(
    weather: Weather?,
    onDismiss: () -> Unit,
    city: String? = null,
    onPickCity: (String?) -> Unit = {},
) {
    var picking by remember { mutableStateOf(false) }
    val cityButton = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize()) {
            WeatherScene(weather)
            // The sky is the backdrop, not the subject: calmed down so glass and white text read on any weather.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
            // The only focusable thing on this screen: focus it so OK opens the city list.
            PillButton(
                text = city ?: "自动定位",
                locateIcon = true,
                onClick = { picking = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 48.dp, vertical = 30.dp)
                    .zIndex(1f) // above the forecast content, which is composed after it
                    // Not focusable under the city list: Up / Right from its top row used to move focus
                    // here, behind the list, where it looked lost and the arrows did nothing.
                    .focusProperties { canFocus = !picking }
                    .focusRequester(cityButton),
            )
            LaunchedEffect(picking) { if (!picking) runCatching { cityButton.requestFocus() } }
            if (picking) {
                CityPicker(
                    current = city,
                    onPick = {
                        picking = false
                        onPickCity(it)
                    },
                    onClose = { picking = false },
                )
            }
            if (weather == null) {
                Text("正在获取天气…", color = Color.White, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center))
                return@Box
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 30.dp)) {
                // Now
                Column(Modifier.width(300.dp).fillMaxSize()) {
                    Text(weather.city.ifBlank { "当前位置" }, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(26.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${weather.temperature}°", color = Color.White, fontSize = 112.sp, lineHeight = 112.sp, fontWeight = FontWeight.Thin)
                        Spacer(Modifier.width(10.dp))
                        WeatherGlyph(weather.emoji, 60.dp)
                    }
                    Text(weather.description, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                    if (weather.high != null && weather.low != null) {
                        Spacer(Modifier.height(2.dp))
                        Text("${weather.low}° / ${weather.high}°", color = Color.White.copy(alpha = 0.75f), fontSize = 17.sp)
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        weather.feelsLike?.let { Figure("体感", "$it°", Modifier.weight(1f)) }
                        weather.humidity?.let { Figure("湿度", "$it%", Modifier.weight(1f)) }
                        weather.windKmh?.let { Figure("风速", "$it", Modifier.weight(1f), unit = "km/h") }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(weather.source, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f).padding(top = 58.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Next 12 hours (Open-Meteo only; the CMA fallback has no hourly data)
                    if (weather.hourly.isNotEmpty()) Panel {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            weather.hourly.forEach { h ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    // Fixed box: "现在" (CJK) and "11:00" (digits) sit on different baselines otherwise.
                                    Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                                        Text(h.time, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 12.sp)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    WeatherGlyph(h.emoji, 22.dp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("${h.temperature}°", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    // Next 7 days: one row each, low — range bar — high on a scale shared by the week.
                    if (weather.daily.isNotEmpty()) Panel {
                        val min = weather.daily.minOf { it.low }
                        val max = weather.daily.maxOf { it.high }.coerceAtLeast(min + 1)
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            weather.daily.forEach { d ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(d.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(52.dp))
                                    WeatherGlyph(d.emoji, 22.dp)
                                    Text(
                                        d.rainChance?.takeIf { it > 0 }?.let { "$it%" }.orEmpty(),
                                        color = Color(0xFF9FD4FF), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 8.dp).width(40.dp),
                                    )
                                    Text(
                                        "${d.low}°", color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(38.dp),
                                    )
                                    RangeBar(
                                        from = (d.low - min).toFloat() / (max - min), to = (d.high - min).toFloat() / (max - min),
                                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                    )
                                    Text("${d.high}°", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Same glass as the control centre's tiles: translucent white, hairline edge, white edge on focus.
private val GlassFill = Color(0x38FFFFFF)
private val GlassFocused = Color(0x66FFFFFF)
private val GlassEdge = Color.White.copy(alpha = 0.18f)

/** A day's low-to-high span on the week's scale ([from], [to] in 0..1). */
@Composable
private fun RangeBar(from: Float, to: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.height(5.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = r)
        val x0 = size.width * from.coerceIn(0f, 1f)
        val x1 = (size.width * to.coerceIn(0f, 1f)).coerceAtLeast(x0 + size.height)
        drawRoundRect(Color.White, topLeft = Offset(x0, 0f), size = androidx.compose.ui.geometry.Size(x1 - x0, size.height), cornerRadius = r)
    }
}

/** One of the three figures under the temperature: small label, value, optional unit. */
@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .background(GlassFill, shape)
            .border(1.dp, GlassEdge, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            if (unit != null) Text(unit, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
        }
    }
}

/**
 * White glyphs for the weather kinds, drawn (the emoji from the data layer picks one): the rest
 * of the launcher uses white glyph icons, and colour emoji looked pasted on.
 */
@Composable
private fun WeatherGlyph(emoji: String, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val white = Color.White
        val stroke = s * 0.085f
        fun cloud(cx: Float, cy: Float, k: Float, color: Color = white) {
            drawCircle(color, s * 0.16f * k, Offset(cx - s * 0.17f * k, cy + s * 0.04f * k))
            drawCircle(color, s * 0.22f * k, Offset(cx + s * 0.02f * k, cy - s * 0.07f * k))
            drawCircle(color, s * 0.15f * k, Offset(cx + s * 0.22f * k, cy + s * 0.05f * k))
            drawRoundRect(
                color, topLeft = Offset(cx - s * 0.33f * k, cy + s * 0.02f * k),
                size = androidx.compose.ui.geometry.Size(s * 0.70f * k, s * 0.18f * k), cornerRadius = CornerRadius(s * 0.09f * k),
            )
        }
        fun sun(cx: Float, cy: Float, r: Float) {
            drawCircle(white, r, Offset(cx, cy))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val c = kotlin.math.cos(a).toFloat(); val sn = kotlin.math.sin(a).toFloat()
                drawLine(white, Offset(cx + c * r * 1.45f, cy + sn * r * 1.45f), Offset(cx + c * r * 1.95f, cy + sn * r * 1.95f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
        fun drops(n: Int, long: Boolean) {
            for (i in 0 until n) {
                val x = s * (0.5f + (i - (n - 1) / 2f) * 0.2f)
                drawLine(white, Offset(x + s * 0.03f, s * 0.70f), Offset(x - s * 0.03f, s * (if (long) 0.90f else 0.82f)), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
        when {
            emoji.startsWith("☀") -> sun(s / 2, s / 2, s * 0.21f)
            emoji.startsWith("🌙") -> {
                val moon = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(s * 0.5f, s * 0.5f), s * 0.36f)) }
                val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(s * 0.66f, s * 0.38f), s * 0.31f)) }
                drawPath(Path.combine(PathOperation.Difference, moon, bite), white)
            }
            emoji.startsWith("⛅") -> {
                sun(s * 0.66f, s * 0.34f, s * 0.13f)
                cloud(s * 0.44f, s * 0.62f, 0.9f)
            }
            emoji.startsWith("🌫") -> for (i in 0 until 3) {
                val y = s * (0.34f + i * 0.17f)
                drawLine(white, Offset(s * (0.16f + i * 0.05f), y), Offset(s * (0.84f - (2 - i) * 0.05f), y), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            emoji.startsWith("🌦") -> { cloud(s * 0.5f, s * 0.40f, 0.95f); drops(2, false) }
            emoji.startsWith("🌧") -> { cloud(s * 0.5f, s * 0.40f, 0.95f); drops(3, true) }
            emoji.startsWith("❄") -> {
                cloud(s * 0.5f, s * 0.40f, 0.95f)
                for (i in 0 until 3) drawCircle(white, s * 0.05f, Offset(s * (0.3f + i * 0.2f), s * (0.78f + (i % 2) * 0.08f)))
            }
            emoji.startsWith("⛈") -> {
                cloud(s * 0.5f, s * 0.38f, 0.95f)
                val bolt = Path().apply {
                    moveTo(s * 0.54f, s * 0.62f); lineTo(s * 0.40f, s * 0.80f); lineTo(s * 0.50f, s * 0.80f)
                    lineTo(s * 0.44f, s * 0.97f); lineTo(s * 0.62f, s * 0.74f); lineTo(s * 0.52f, s * 0.74f); close()
                }
                drawPath(bolt, white)
            }
            else -> cloud(s * 0.5f, s * 0.5f, 1.05f)
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    locateIcon: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        modifier = modifier.menuSound().touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(1.dp, GlassEdge), shape = shape),
            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = GlassFill,
            contentColor = Color.White,
            focusedContainerColor = GlassFocused,
            focusedContentColor = Color.White,
        ),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (locateIcon) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.tangtongda.tlauncher.R.drawable.ic8_locate),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (selected) {
                // The chosen city: blue disc, white check (the launcher's "selected" mark).
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.size(16.dp)) {
                    val w = size.minDimension
                    drawCircle(Color(0xFF0A84FF), w / 2)
                    val check = Path().apply { moveTo(w * 0.28f, w * 0.52f); lineTo(w * 0.44f, w * 0.67f); lineTo(w * 0.73f, w * 0.36f) }
                    drawPath(check, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.13f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }
        }
    }
}

/** Grid of cities over a dim layer; the current choice is focused first. Back closes it. */
@Composable
private fun CityPicker(current: String?, onPick: (String?) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(
        Modifier
            .zIndex(2f)
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f))
            .padding(horizontal = 64.dp, vertical = 40.dp),
    ) {
        Column {
            Text("城市", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(18.dp))
            pickableCities.chunked(8).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { c ->
                        PillButton(
                            text = c ?: "自动定位",
                            locateIcon = c == null,
                            selected = c == current,
                            onClick = { onPick(c) },
                            modifier = if (c == current) Modifier.focusRequester(first) else Modifier,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(GlassFill, shape)
            .border(1.dp, GlassEdge, shape)
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) { content() }
}
