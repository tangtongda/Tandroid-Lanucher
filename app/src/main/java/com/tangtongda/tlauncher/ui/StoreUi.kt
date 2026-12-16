@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Shape
import androidx.tv.material3.Border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.tangtongda.tlauncher.data.CatalogApp
import com.tangtongda.tlauncher.data.StoreState
import com.tangtongda.tlauncher.ui.theme.TextPrimary
import com.tangtongda.tlauncher.ui.theme.TextSecondary
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap

/** Row order; anything else in the catalog goes after these. */
private val categoryOrder = listOf("应用商店", "影视", "音乐", "工具", "开源 / 第三方")

/** Apple-TV-style one-line keyboard: pinyin initials / English letters, picked with the D-pad. */
private val letterKeys = ('a'..'z').map { it.toString() } + ('0'..'9').map { it.toString() }

/**
 * 应用 → 开放市场: apps we can install for the user (official TV editions, F-Droid, GitHub).
 * Top: a search bar that's always there, and under it a row of letter keys (Apple TV style) so
 * searching needs no on-screen keyboard. Below: one horizontal row of cards per category, or the
 * search results while there's a query. Each card hides once that app is installed.
 */
@Composable
fun StoreSection(
    apps: List<CatalogApp>,
    states: Map<String, StoreState>,
    onInstall: (CatalogApp) -> Unit,
    modifier: Modifier = Modifier,
    searchHits: List<CatalogApp> = emptyList(),
    searching: Boolean = false,
    searchFailed: Boolean = false,
    onSearch: (String) -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val setQuery = { q: String -> query = q; onSearch(q) }

    Column(modifier.fillMaxWidth()) {
        SearchField(query, setQuery)
        Spacer(Modifier.height(12.dp))
        LetterKeys(
            onLetter = { setQuery(query + it) },
            onDelete = { setQuery(query.dropLast(1)) },
            onClear = { setQuery("") },
            hasText = query.isNotEmpty(),
        )
        Spacer(Modifier.height(26.dp))

        if (query.isBlank()) {
            if (apps.isEmpty()) {
                Hint("都已安装")
            } else {
                val present = apps.map { it.category }.distinct()
                (categoryOrder.filter { it in present } + present.filter { it !in categoryOrder }).forEach { category ->
                    val group = apps.filter { it.category == category }
                    SectionTitle(category)
                    CardRow(group, states, onInstall)
                }
            }
        } else {
            val local = apps.filter { it.matches(query) }
            if (local.isNotEmpty()) {
                SectionTitle("市场")
                CardRow(local, states, onInstall)
            }
            when {
                searchHits.isNotEmpty() -> {
                    SectionTitle("F-Droid")
                    CardRow(searchHits, states, onInstall)
                }
                searching -> Unit
                local.isEmpty() -> Hint(if (searchFailed) "没有找到 · F-Droid 暂时连不上" else "没有找到")
            }
        }
    }
}

@Composable
private fun LetterKeys(onLetter: (String) -> Unit, onDelete: () -> Unit, onClear: () -> Unit, hasText: Boolean) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
        items(letterKeys) { key -> Key(key.uppercase(), Modifier.width(40.dp)) { onLetter(key) } }
        item { Key("删除", Modifier.padding(start = 8.dp), enabled = hasText, onClick = onDelete) }
        item { Key("清空", enabled = hasText, onClick = onClear) }
    }
}

@Composable
private fun Key(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val context = LocalContext.current
    val click = { UiSounds.click(context); onClick() }
    Surface(
        onClick = click,
        enabled = enabled,
        modifier = modifier.height(40.dp).touchClickable(onClick = click),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = TextPrimary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = TextSecondary.copy(alpha = 0.5f),
        ),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/**
 * Search box. On a TV, a text field that has focus grabs the remote and pops up the keyboard
 * straight away, so the field only becomes editable after OK; Done / Search on the keyboard (or
 * moving away) turns it back into a button.
 */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var wasEditing by remember { mutableStateOf(false) }
    var gotFocus by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val buttonFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(28.dp)
    val placeholder = "搜索"
    val stop = {
        editing = false
        keyboard?.hide()
    }

    if (!editing) {
        val start = { editing = true; wasEditing = true; gotFocus = false }
        Surface(
            onClick = start,
            modifier = Modifier.fillMaxWidth().height(56.dp).focusRequester(buttonFocus).touchClickable(onClick = start),
            shape = ClickableSurfaceDefaults.shape(shape = shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
            border = glassBorder(shape),
            colors = glassColors(),
        ) {
            Row(Modifier.fillMaxHeight().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchGlyph(Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.width(12.dp))
                Text(
                    query.ifEmpty { placeholder },
                    color = if (query.isEmpty()) Color.White.copy(alpha = 0.55f) else Color.White,
                    fontSize = 17.sp,
                    maxLines = 1,
                )
            }
        }
        LaunchedEffect(Unit) { if (wasEditing) runCatching { buttonFocus.requestFocus() } }
    } else {
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { stop() }, onDone = { stop() }),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .focusRequester(fieldFocus)
                .onFocusChanged {
                    if (it.isFocused) gotFocus = true else if (gotFocus) editing = false
                }
                .background(GlassFocused, shape)
                .border(2.dp, Color.White, shape)
                .padding(horizontal = 18.dp),
            decorationBox = { inner ->
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    SearchGlyph(Color.White)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("搜索", color = Color.White.copy(alpha = 0.5f), fontSize = 17.sp)
                        inner()
                    }
                }
            },
        )
        LaunchedEffect(Unit) {
            runCatching { fieldFocus.requestFocus() }
            keyboard?.show()
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextSecondary, fontSize = 15.sp)
    Spacer(Modifier.height(16.dp))
}

/** One horizontal row of cards; it scrolls sideways as focus moves (like Apple TV shelves). */
@Composable
private fun CardRow(apps: List<CatalogApp>, states: Map<String, StoreState>, onInstall: (CatalogApp) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        // Room for the focused card to grow without being clipped.
        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
    ) {
        items(apps, key = { it.id }) { app ->
            StoreCard(app, states[app.id] ?: StoreState.Idle, Modifier.width(150.dp)) { onInstall(app) }
        }
    }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun StoreCard(app: CatalogApp, state: StoreState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = glassBorder(shape),
        colors = glassColors(),
    ) {
        // Big icon on top, name and one short line under it. While installing, the status
        // takes the description's place, so the card never changes size.
        Column(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app)
            Spacer(Modifier.height(10.dp))
            Text(app.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            if (state == StoreState.Idle) {
                Text(app.description, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
            } else {
                StatusLine(state)
            }
        }
    }
}

@Composable
private fun StatusLine(state: StoreState) {
    val (text, color) = when (state) {
        StoreState.Idle -> return
        StoreState.Resolving -> "获取中…" to Color.White.copy(alpha = 0.8f)
        is StoreState.Downloading -> when {
            state.progress >= 0f -> "下载中 ${(state.progress * 100).toInt()}%"
            state.bytes > 0 -> "已下载 ${"%.1f".format(state.bytes / 1_048_576f)} MB"
            else -> "连接中…"
        } to Color.White.copy(alpha = 0.8f)
        StoreState.Installing -> "安装中…" to Color.White.copy(alpha = 0.8f)
        StoreState.NeedsPermission -> "请允许安装未知应用" to Color(0xFFFFD27F)
        is StoreState.Failed -> state.message to Color(0xFFFF8A80)
    }
    if (state is StoreState.Downloading) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(2.dp))) {
            Box(Modifier.fillMaxWidth(state.progress.coerceIn(0f, 1f)).height(3.dp).background(Color.White, RoundedCornerShape(2.dp)))
        }
        Spacer(Modifier.height(4.dp))
    }
    Text(text, color = color, fontSize = 11.sp, maxLines = 1)
}

/** Magnifying glass, drawn (no icon library needed). */
@Composable
private fun SearchGlyph(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.minDimension
        val stroke = w * 0.13f
        val r = w * 0.32f
        val c = Offset(w * 0.42f, w * 0.42f)
        drawCircle(color, radius = r, center = c, style = Stroke(width = stroke))
        val d = r * 0.72f
        drawLine(color, Offset(c.x + d, c.y + d), Offset(w * 0.92f, w * 0.92f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/**
 * The app's icon: shipped in the APK, or loaded from where we download the app (Coil caches it);
 * gradient square with the initials until it arrives or if it can't be loaded. A small badge in
 * the corner tells official sources (green shield) from third-party builds (amber "!").
 */
@Composable
private fun AppIcon(app: CatalogApp) {
    var loaded by remember(app.iconUrl) { mutableStateOf(false) }
    val shape = RoundedCornerShape(17.dp)
    Box(Modifier.size(80.dp)) {
        Box(Modifier.size(76.dp).clip(shape), contentAlignment = Alignment.Center) {
            when {
                app.iconRes != null -> Image(
                    painterResource(app.iconRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                else -> {
                    if (!loaded) {
                        Box(Modifier.matchParentSize().background(Brush.linearGradient(app.colors)), contentAlignment = Alignment.Center) {
                            Text(app.name.take(2), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    if (app.iconUrl != null) {
                        AsyncImage(
                            model = app.iconUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onSuccess = { loaded = true },
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
        }
        TrustBadge(app.official, Modifier.align(Alignment.BottomEnd))
    }
}

/** Official source: green disc with a white shield. Third-party build: amber disc with "!". */
@Composable
private fun TrustBadge(official: Boolean, modifier: Modifier) {
    Canvas(modifier.size(22.dp)) {
        val w = size.minDimension
        drawCircle(Color(0xFF15181D), radius = w / 2)                       // ring against the icon
        drawCircle(if (official) Color(0xFF34C759) else Color(0xFFFF9F0A), radius = w / 2 - w * 0.1f)
        val stroke = w * 0.12f
        if (official) {
            // White shield ("safe source"), not a check mark, which reads as "installed".
            val shield = Path().apply {
                moveTo(w * 0.50f, w * 0.24f)
                lineTo(w * 0.71f, w * 0.32f)
                lineTo(w * 0.71f, w * 0.48f)
                cubicTo(w * 0.71f, w * 0.62f, w * 0.62f, w * 0.71f, w * 0.50f, w * 0.77f)
                cubicTo(w * 0.38f, w * 0.71f, w * 0.29f, w * 0.62f, w * 0.29f, w * 0.48f)
                lineTo(w * 0.29f, w * 0.32f)
                close()
            }
            drawPath(shield, Color.White)
        } else {
            drawLine(Color.White, Offset(w / 2, w * 0.28f), Offset(w / 2, w * 0.56f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = stroke * 0.6f, center = Offset(w / 2, w * 0.72f))
        }
    }
}

// Same glass as the control centre's tiles: translucent white, hairline edge, white edge on focus.
private val GlassFill = Color(0x38FFFFFF)
private val GlassFocused = Color(0x66FFFFFF)

@Composable
private fun glassColors() = ClickableSurfaceDefaults.colors(
    containerColor = GlassFill,
    contentColor = Color.White,
    focusedContainerColor = GlassFocused,
    focusedContentColor = Color.White,
)

@Composable
private fun glassBorder(shape: Shape) = ClickableSurfaceDefaults.border(
    border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), shape = shape),
    focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
)
