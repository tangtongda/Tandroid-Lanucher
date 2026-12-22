@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tangtongda.tlauncher.data.AppInfo
import com.tangtongda.tlauncher.data.RecentApps

/**
 * 最近使用: an iPhone-style app switcher. Cards in a row, most recent first: the app's icon and
 * name above its TV banner. OK opens the app, ↑ (like swiping a card up) ends its background
 * process and removes it, Back closes the switcher.
 *
 * Android gives launchers no screenshots of other apps, so a card shows the app's banner.
 */
@Composable
fun RecentsDialog(
    apps: List<AppInfo>,
    source: RecentApps.Source,
    onOpen: (AppInfo) -> Unit,
    onClose: (AppInfo) -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var shown by remember(apps) { mutableStateOf(apps) }
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FrostedWindow()
        LaunchedEffect(shown.isNotEmpty()) { runCatching { first.requestFocus() } }
        Box(Modifier.fillMaxSize()) {
            FrostBackground(dim = 0.3f)
            Column(Modifier.fillMaxSize().padding(top = 48.dp, bottom = 36.dp)) {
                Row(Modifier.padding(horizontal = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("最近使用", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                when {
                    // iPhone-style stack: big cards overlapping, later ones on top; the focused
                    // card comes to the front at full size, the others sit back a little.
                    shown.isNotEmpty() -> LazyRow(
                        contentPadding = PaddingValues(horizontal = 72.dp),
                        horizontalArrangement = Arrangement.spacedBy((-150).dp),
                    ) {
                        itemsIndexed(shown, key = { _, app -> app.packageName }) { i, app ->
                            RecentCard(
                                app,
                                index = i,
                                modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier)
                                    .onPreviewKeyEvent { e ->
                                        // ↑ = swipe the card away.
                                        if (e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP &&
                                            e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                                        ) {
                                            onClose(app)
                                            shown = shown - app
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                onClick = { onOpen(app) },
                            )
                        }
                    }
                    source == RecentApps.Source.None -> Column(Modifier.padding(horizontal = 56.dp)) {
                        Text(
                            "要显示最近使用的应用，需要开启「Tandroid Launcher 主页键」（推荐，同时接管主页键），" +
                                "或者授予「使用情况访问权限」。",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Pill("开启主页键服务", Modifier.focusRequester(first)) {
                                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                            Pill("使用情况访问权限") {
                                runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    .onFailure {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    }
                            }
                        }
                    }
                    else -> Text(
                        "还没有最近使用的应用。打开过的应用会出现在这里。",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 56.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                // ↑ on a card closes that app, so 全部关闭 sits below the cards (reach it with ↓).
                Row(Modifier.fillMaxWidth().padding(horizontal = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (shown.isNotEmpty()) "OK 打开 · ↑ 关闭应用 · ↓ 全部关闭 · 返回 退出" else "返回 退出",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    if (shown.isNotEmpty()) {
                        Pill("全部关闭") {
                            onCloseAll()
                            shown = emptyList()
                        }
                    }
                }
            }
        }
    }
}

/** Icon + name above a big 16:9 card with the app's banner, like the iPhone switcher. */
@Composable
private fun RecentCard(app: AppInfo, index: Int, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val icon = rememberBitmap(app.icon)
    val scale by androidx.compose.animation.core.animateFloatAsState(if (focused) 1f else 0.9f, label = "cardScale")
    Column(
        Modifier
            .width(420.dp)
            .zIndex(if (focused) 1000f else index.toFloat())
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(30.dp)) }
            Spacer(Modifier.width(10.dp))
            Text(
                app.label,
                color = Color.White.copy(alpha = if (focused) 1f else 0.7f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            onClick = onClick,
            modifier = modifier.menuSound()
                .width(420.dp)
                .height(236.dp)
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .onFocusChanged { focused = it.isFocused }
                .touchClickable(onClick = onClick),
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(26.dp)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)), shape = RoundedCornerShape(26.dp)),
                focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.9f)), shape = RoundedCornerShape(26.dp)),
            ),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF2A2E36), focusedContainerColor = Color(0xFF2A2E36)),
        ) {
            AppArtwork(app)
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.menuSound().touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x33FFFFFF),
            contentColor = Color.White,
            focusedContainerColor = Color(0x66FFFFFF),
            focusedContentColor = Color.White,
        ),
    ) {
        Text(text, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
    }
}
