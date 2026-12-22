@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tangtongda.tlauncher.BuildConfig
import com.tangtongda.tlauncher.R
import com.tangtongda.tlauncher.data.HdmiInput
import com.tangtongda.tlauncher.data.HdmiPrefs

// macOS Control Centre look: glass tiles; a module's round icon turns white (glyph blue) when
// that thing is connected / on. Focus (the TV's remote) lights the whole tile and outlines it.
private val Accent = Color(0xFF0A84FF)
private val TileFill = Color(0x38FFFFFF)
private val TileFocused = Color(0x66FFFFFF)
private val IconIdle = Color(0x2EFFFFFF)
private val Cell = 70.dp          // capsule height = round button size
private val Gap = 10.dp
private val Col = Cell * 2 + Gap  // a column holds one capsule or two round buttons

/**
 * 控制中心 (the toggles button at the top right).
 *
 * ```
 * [网络    ] [ 输入源 (HDMI)   ]
 * [蓝牙    ] [ ▢ ▢ ▢ ports     ]
 * [最近使用] (画面) (接入提示)
 * (声音) (系统设置) [TL 设置 ]
 * ```
 * Status where an app can read it; the tiles open the right system page, since changing those
 * settings needs system privileges. Round buttons have no label: the line at the bottom names
 * whatever is focused.
 */
@Composable
fun ControlCenterDialog(
    online: Boolean,
    ports: List<Pair<HdmiInput, Boolean>>,
    onSystem: (action: String) -> Unit,
    onInput: (HdmiInput) -> Unit,
    onLiveTv: () -> Unit,
    onLauncherSettings: () -> Unit,
    onDismiss: () -> Unit,
    onRecents: () -> Unit = {},
) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val go: (() -> Unit) -> () -> Unit = { action -> { onDismiss(); action() } }
    val audio = remember { audioOutput(context) }
    val bluetoothOn = remember { bluetoothEnabled(context) }
    val hdmiPrefs = remember { HdmiPrefs(context) }
    var hdmiPrompt by remember { mutableStateOf(hdmiPrefs.enabled) }
    var hint by remember { mutableStateOf("") }
    // Tandroid 设置 opens in a glass panel on the left, inside the control centre.
    val settingsNav = remember { SettingsNav() }
    var settingsOpen by remember { mutableStateOf(false) }
    var settingsWasOpen by remember { mutableStateOf(false) }
    // 背景 opens in the same place.
    val wallpaperNav = remember { WallpaperNav() }
    var wallpaperOpen by remember { mutableStateOf(false) }
    var wallpaperWasOpen by remember { mutableStateOf(false) }
    val wallpaperFocus = remember { FocusRequester() }
    val tlFocus = remember { FocusRequester() }
    val hintOn: (String) -> Modifier = { text -> Modifier.onFocusChanged { if (it.isFocused) hint = text } }

    Dialog(
        onDismissRequest = {
            // Back: settings sub-page → settings list → close settings → close the control centre.
            when {
                wallpaperOpen -> if (!wallpaperNav.back()) wallpaperOpen = false
                settingsOpen -> if (!settingsNav.back()) settingsOpen = false
                else -> onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Frosted glass: the system blurs what's behind the window (Android 12+, not in 低性能模式),
        // fully once settings are open; older TVs get the dim alone.
        FrostedWindow()
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
        LaunchedEffect(wallpaperOpen) {
            if (wallpaperOpen) wallpaperWasOpen = true
            else if (wallpaperWasOpen && !settingsOpen) runCatching { wallpaperFocus.requestFocus() } // back to the 背景 button
        }
        LaunchedEffect(settingsOpen) {
            if (settingsOpen) settingsWasOpen = true
            else if (settingsWasOpen) runCatching { tlFocus.requestFocus() } // back to the TL tile
        }
        Box(Modifier.fillMaxSize()) {
            // The blurred home screen; a little darker once settings are open. With 背景 open,
            // the wallpaper itself (dimmed for the panel's text): each choice shows at once.
            if (wallpaperOpen && wallpaperActive) {
                // No clock (it would sit under the panel's text), darker on the panel's side.
                WallpaperLayer(clock = false, weather = WallpaperWeather.current)
                Box(
                    Modifier.fillMaxSize().background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.62f),
                            0.55f to Color.Black.copy(alpha = 0.55f),
                            1f to Color.Black.copy(alpha = 0.3f),
                        ),
                    ),
                )
            } else {
                FrostBackground(dim = if (settingsOpen || wallpaperOpen) 0.45f else 0.25f)
            }
            if (wallpaperOpen) {
                Box(
                    Modifier.fillMaxSize().padding(end = Col * 2 + Gap + 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    WallpaperPanel(wallpaperNav)
                }
            }
            if (settingsOpen) {
                // Centred in the free space to the left of the control centre.
                Box(
                    Modifier.fillMaxSize().padding(end = Col * 2 + Gap + 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LauncherSettingsPanel(settingsNav, onDismiss = onDismiss)
                }
            }
        Box(
            Modifier.fillMaxSize().padding(top = 64.dp, end = 40.dp),
            contentAlignment = Alignment.TopEnd,
        ) {
            Column(Modifier.width(Col * 2 + Gap), verticalArrangement = Arrangement.spacedBy(Gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                        Capsule(
                            R.drawable.ic_cc_wifi, "网络", if (online) "已连接" else "未连接", active = online,
                            modifier = Modifier.focusRequester(first).then(hintOn("")),
                            onClick = go { onSystem(Settings.ACTION_WIFI_SETTINGS) },
                        )
                        Capsule(
                            R.drawable.ic_cc_bluetooth, "蓝牙",
                            when (bluetoothOn) { true -> "已打开"; false -> "已关闭"; null -> "设备与遥控器" },
                            active = bluetoothOn == true,
                            modifier = hintOn(""),
                            onClick = go { onSystem(Settings.ACTION_BLUETOOTH_SETTINGS) },
                        )
                    }
                    InputTile(
                        ports = ports,
                        onPortFocused = { input, connected ->
                            hint = "${input.label}${if (connected) " · 已连接" else ""}"
                        },
                        onPort = { input -> go { onInput(input) }() },
                        onLiveTv = go(onLiveTv),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    // 最近使用 matters more than sound settings: it gets the capsule.
                    Capsule(
                        R.drawable.ic_cc_recents, "最近使用", "查看后台应用", active = false,
                        modifier = hintOn(""),
                        onClick = go(onRecents),
                    )
                    RoundButton(R.drawable.ic_cc_display, "画面", active = false, modifier = hintOn("画面：显示与画质设置")) {
                        go { onSystem(Settings.ACTION_DISPLAY_SETTINGS) }()
                    }
                    RoundButton(R.drawable.ic_cc_sound, "声音", active = false, modifier = hintOn("声音：$audio")) {
                        go { onSystem(Settings.ACTION_SOUND_SETTINGS) }()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                    // 背景: more used than 声音, so it sits on the bottom row next to 系统设置.
                    RoundButton(
                        R.drawable.ic_cc_wallpaper, "主题", active = wallpaperActive,
                        modifier = Modifier.focusRequester(wallpaperFocus).then(hintOn("主题")),
                    ) {
                        settingsOpen = false
                        wallpaperOpen = true
                    }
                    RoundButton(R.drawable.ic_sys_settings, "系统设置", active = false, modifier = hintOn("系统设置：电视的全部设置")) {
                        go { onSystem(Settings.ACTION_SETTINGS) }()
                    }
                    // Tandroid 设置 last (bottom right).
                    Capsule(
                        icon = null, badge = "TL", title = "Tandroid", subtitle = "设置",
                        active = false, modifier = Modifier.focusRequester(tlFocus).then(hintOn("")),
                        onClick = {
                            wallpaperOpen = false
                            settingsOpen = true
                        },
                    )
                }
                Text(
                    hint.ifEmpty { "Tandroid Launcher ${BuildConfig.VERSION_NAME}" },
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp),
                )
            }
        }
        }
    }
}

/** Glass tile shared by every module: lighter fill and a white outline while focused. */
@Composable
private fun GlassTile(
    shape: Shape,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.menuSound().touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = shape),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TileFill,
            contentColor = Color.White,
            focusedContainerColor = TileFocused,
            focusedContentColor = Color.White,
        ),
    ) { content() }
}

/** The round icon of a module: white disc with a blue glyph when active, glass disc otherwise. */
@Composable
private fun StatusDisc(size: Dp, active: Boolean, content: @Composable (tint: Color) -> Unit) {
    Box(
        Modifier.size(size).background(if (active) Color.White else IconIdle, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content(if (active) Accent else Color.White) }
}

@Composable
private fun Capsule(
    icon: Int?,
    title: String,
    subtitle: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: () -> Unit,
) {
    GlassTile(RoundedCornerShape(50), modifier.width(Col).height(Cell), onClick) {
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (badge != null) {
                // Tandroid's own mark: "TL" in a disc like the other modules' icons.
                StatusDisc(40.dp, active) { tint ->
                    Text(badge, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            } else if (icon != null) {
                StatusDisc(40.dp, active) { tint ->
                    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Icon-only round button (its name shows in the hint line when focused). */
@Composable
private fun RoundButton(icon: Int, label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassTile(CircleShape, modifier.size(Cell), onClick) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            StatusDisc(40.dp, active) { tint ->
                Icon(painterResource(icon), contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * 输入源: an "HDMI" disc and title, then one small round button per port. A port with a device
 * on it is white (like an active module); OK switches to it.
 */
@Composable
private fun InputTile(
    ports: List<Pair<HdmiInput, Boolean>>,
    onPortFocused: (HdmiInput, Boolean) -> Unit,
    onPort: (HdmiInput) -> Unit,
    onLiveTv: () -> Unit,
) {
    val anyConnected = ports.any { it.second }
    Column(
        Modifier
            .width(Col)
            .height(Cell * 2 + Gap)
            .background(TileFill, RoundedCornerShape(28.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDisc(40.dp, anyConnected) { tint ->
                Text("HDMI", color = tint, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("输入源", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        ports.isEmpty() -> "直播"
                        anyConnected -> "${ports.count { it.second }} 个设备已连接"
                        else -> "无设备连接"
                    },
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ports.isEmpty()) {
                // No HDMI list (emulator, some boxes): one button to the TV's input app.
                PortButton(connected = false, label = "信号源", onFocused = {}, onClick = onLiveTv)
            } else {
                ports.take(4).forEach { (input, connected) ->
                    PortButton(connected, input.label, onFocused = { onPortFocused(input, connected) }) { onPort(input) }
                }
            }
        }
    }
}

@Composable
private fun PortButton(connected: Boolean, label: String, onFocused: () -> Unit, onClick: () -> Unit) {
    GlassTile(CircleShape, Modifier.size(26.dp).onFocusChanged { if (it.isFocused) onFocused() }, onClick) {
        Box(
            Modifier.fillMaxSize().background(if (connected) Color.White else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_input_hdmi),
                contentDescription = label,
                tint = if (connected) Accent else Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** Bluetooth on/off, or null if this device has none / won't say. */
@android.annotation.SuppressLint("MissingPermission") // BLUETOOTH (normal) up to Android 11; no permission needed after
private fun bluetoothEnabled(context: Context): Boolean? = runCatching {
    context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.isEnabled
}.getOrNull()

/** Where sound most likely goes: Bluetooth > HDMI ARC/eARC (sound bar) > TV speakers. */
private fun audioOutput(context: Context): String {
    val am = context.getSystemService(AudioManager::class.java) ?: return "音频输出"
    val types = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type } }.getOrDefault(emptyList())
    val output = when {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP in types -> "蓝牙音频"
        AudioDeviceInfo.TYPE_HDMI_ARC in types || HDMI_EARC in types -> "外接音响（ARC）"
        AudioDeviceInfo.TYPE_USB_DEVICE in types || AudioDeviceInfo.TYPE_USB_HEADSET in types -> "USB 音频"
        else -> "电视扬声器"
    }
    if (am.isVolumeFixed) return output // volume is handled by the sound bar / receiver
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val now = am.getStreamVolume(AudioManager.STREAM_MUSIC)
    return "$output · ${now * 100 / max}%"
}

private const val HDMI_EARC = 29 // AudioDeviceInfo.TYPE_HDMI_EARC, Android 12+
