@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.tangtongda.tlauncher.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.tangtongda.tlauncher.data.Cleanup
import com.tangtongda.tlauncher.BuildConfig
import com.tangtongda.tlauncher.data.SelfUpdate
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal enum class SettingsPage { Main, About, Disclaimer }

private sealed interface CheckState {
    data object Idle : CheckState
    data object Checking : CheckState
    data object UpToDate : CheckState
    data class Failed(val message: String) : CheckState
}

/** Which page of Tandroid 设置 is showing; Back steps from a sub-page to the list first. */
internal class SettingsNav {
    var page by mutableStateOf(SettingsPage.Main)

    /** True if it went back a page; false if already on the list (the caller closes the panel). */
    fun back(): Boolean {
        if (page == SettingsPage.Main) return false
        page = SettingsPage.Main
        return true
    }
}

/**
 * Tandroid 设置 opened from the home screen's 设置 tile: the same frosted-glass panel as in the
 * control centre, on the left over a fully blurred home screen.
 */
@Composable
fun LauncherSettingsDialog(onDismiss: () -> Unit) {
    val nav = remember { SettingsNav() }
    Dialog(
        onDismissRequest = { if (!nav.back()) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        FrostedWindow()
        Box(Modifier.fillMaxSize()) {
            FrostBackground(dim = 0.45f)
            LauncherSettingsPanel(nav, onDismiss, Modifier.align(Alignment.Center))
        }
    }
}

/**
 * Overlay window setup: no system dim (the frosted background, [FrostBackground], does the
 * darkening). The blur itself is our own snapshot ([Frost]), since window blur only exists on
 * some Android 12+ devices.
 */
@Composable
internal fun FrostedWindow(@Suppress("UNUSED_PARAMETER") blur: Int = 0) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f)
    }
}

/**
 * Tandroid 设置 itself (Home button, HDMI, performance, update check, about, disclaimer, system
 * settings), laid out directly on the frosted background: centred in the free space left of the
 * control centre, or centred on screen when opened from the 设置 tile.
 */
@Composable
internal fun LauncherSettingsPanel(nav: SettingsNav, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // No panel of its own: the rows sit straight on the frosted background, like Apple's.
    Column(modifier.width(420.dp).heightIn(max = 470.dp)) {
        when (nav.page) {
            SettingsPage.Main -> MainPage(
                onAbout = { nav.page = SettingsPage.About },
                onDisclaimer = { nav.page = SettingsPage.Disclaimer },
                onUpdateFound = { release ->
                    UpdateOffer.release = release // the update prompt takes it from here
                    onDismiss()
                },
                onSystemSettings = {
                    context.startSafely(Intent(Settings.ACTION_SETTINGS))
                    onDismiss()
                },
            )
            SettingsPage.About -> AboutPage()
            SettingsPage.Disclaimer -> DisclaimerPage()
        }
    }
}

@Composable
private fun MainPage(
    onAbout: () -> Unit,
    onDisclaimer: () -> Unit,
    onUpdateFound: (SelfUpdate.Release) -> Unit,
    onSystemSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updater = remember { SelfUpdate(context.applicationContext) }
    var homeOk by remember { mutableStateOf(DefaultHome.homeButtonOk(context)) }
    var check by remember { mutableStateOf<CheckState>(CheckState.Idle) }
    LifecycleResumeEffect(Unit) {
        homeOk = DefaultHome.homeButtonOk(context) // back from the 无障碍 page
        onPauseOrDispose { }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Text("Tandroid 设置", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
    Spacer(Modifier.height(12.dp))
    // Scrolls when the list is taller than the screen; focus moving down brings rows into view.
    // The list scrolls, and a scroll area clips: leave room around the rows so the focused one
    // (slightly enlarged, white outline) isn't cut off at the edges.
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val tv = remember { DefaultHome.viaService(context) }
        SettingsRow(
            title = if (tv) "主页键" else "设为默认桌面",
            subtitle = when {
                homeOk -> "已开启：按主页键会回到 Tandroid"
                tv -> "未开启：在「无障碍」里开启「Tandroid Launcher 主页键」"
                else -> "未设置"
            },
            subtitleColor = if (homeOk) Color(0xFF8FE3A8) else Color(0xFFFFD27F),
            modifier = Modifier.focusRequester(first),
        ) {
            context.startSafely(Intent(if (tv) Settings.ACTION_ACCESSIBILITY_SETTINGS else Settings.ACTION_HOME_SETTINGS))
        }
        val hdmi = remember { com.tangtongda.tlauncher.data.HdmiPrefs(context) }
        var hdmiOn by remember { mutableStateOf(hdmi.enabled) }
        var hdmiIgnored by remember { mutableStateOf(hdmi.ignored.size) }
        SettingsRow(
            title = "HDMI 接入提示",
            subtitle = if (hdmiOn) "已开启：设备接入时询问是否切换（音响等 ARC 设备不提示）"
            else "已关闭",
            subtitleColor = if (hdmiOn) Color(0xFF8FE3A8) else Color.White.copy(alpha = 0.6f),
        ) {
            hdmiOn = !hdmiOn
            hdmi.enabled = hdmiOn
        }
        if (hdmiIgnored > 0) {
            SettingsRow(
                title = "恢复不再提示的设备",
                subtitle = "已有 $hdmiIgnored 个 HDMI 输入设为不再提示",
            ) {
                hdmi.clearIgnored()
                hdmiIgnored = 0
            }
        }
        val perfSetting = PerfMode.setting
        SettingsRow(
            title = "性能模式：${perfSetting.label}",
            subtitle = when (perfSetting) {
                PerfMode.Setting.Auto ->
                    if (PerfMode.lowEndDevice) "本机内存较小，已简化背景和动画"
                    else "本机性能足够，使用完整效果"
                PerfMode.Setting.Lite -> "不显示背景大图，天气和页面切换不播放动画"
                PerfMode.Setting.Full -> "始终使用背景大图和动画"
            },
        ) {
            val all = PerfMode.Setting.entries
            PerfMode.set(context, all[(all.indexOf(perfSetting) + 1) % all.size])
        }
        var cacheBytes by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(Unit) { cacheBytes = Cleanup.size(context) }
        SettingsRow(
            title = "清理缓存",
            subtitle = cacheBytes?.let { "图片和安装包 · ${Cleanup.format(it)}" } ?: "图片和安装包",
        ) {
            scope.launch {
                Cleanup.clear(context)
                cacheBytes = Cleanup.size(context)
            }
        }
        SettingsRow(
            title = "检查更新",
            subtitle = when (val c = check) {
                CheckState.Idle -> "当前版本 ${BuildConfig.VERSION_NAME}"
                CheckState.Checking -> "正在检查…"
                CheckState.UpToDate -> "已是最新版本 ${BuildConfig.VERSION_NAME}"
                is CheckState.Failed -> c.message
            },
            subtitleColor = if (check is CheckState.Failed) Color(0xFFFF8A80) else Color.White.copy(alpha = 0.6f),
        ) {
            if (check == CheckState.Checking) return@SettingsRow
            check = CheckState.Checking
            scope.launch {
                check = when (val r = updater.checkNow()) {
                    is SelfUpdate.CheckResult.Available -> { onUpdateFound(r.release); CheckState.Idle }
                    SelfUpdate.CheckResult.UpToDate -> CheckState.UpToDate
                    is SelfUpdate.CheckResult.Failed -> CheckState.Failed(r.message)
                }
            }
        }
        SettingsRow(title = "关于", subtitle = "版本、构建日期、设备信息", onClick = onAbout)
        SettingsRow(title = "免责声明", subtitle = "第三方应用、商标与数据来源", onClick = onDisclaimer)
        SettingsRow(title = "系统设置", subtitle = "打开电视自带的设置", onClick = onSystemSettings)
    }
}

@Composable
private fun AboutPage() {
    val context = LocalContext.current
    val installed = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(info.lastUpdateTime))
        }.getOrDefault("—")
    }
    PageHeader("关于")
    // Big gradient badge with the name, then a plain key/value list.
    Box(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(18.dp),
    ) {
        Column {
            Text("Tandroid Launcher", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("为电视设计的简洁桌面", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
    }
    Spacer(Modifier.height(18.dp))
    // Focusable so the remote has something to land on (Back closes the page).
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.focusRequester(focus).focusable(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InfoLine("版本", "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
        InfoLine("构建日期", BuildConfig.BUILD_DATE)
        InfoLine("本机安装 / 更新", installed)
        InfoLine("设备", "${Build.MANUFACTURER} ${Build.MODEL}")
        InfoLine("系统", "Android ${Build.VERSION.RELEASE} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}")
        InfoLine("项目主页", "github.com/tangtongda/Tandroid-Lanucher")
        InfoLine("作者", "tangtongda")
    }
}

@Composable
private fun DisclaimerPage() {
    PageHeader("免责声明")
    val paragraphs = listOf(
        "Tandroid Launcher 是个人开发的开源桌面，免费使用，按“现状”提供，不对使用中出现的任何问题承担责任。",
        "「Market」只提供各应用官方或正规渠道（官网、当贝市场官网、作者在 GitHub 发布的版本）的下载入口，" +
            "安装包的版权和责任归原作者所有。本应用不提供、不内置任何影视资源或直播源。",
        "「Open Shelf」是 wingedpanther 开发的开源电视应用商店（GPL-3.0），从作者的 GitHub 发布页下载安装；" +
            "其中的应用由 Open Shelf 提供，与本项目无关。",
        "界面中出现的电视品牌、游戏主机、应用名称和图标是其各自所有者的商标，仅用于识别，与本项目无关联、未获背书。",
        "图标来自 Icons8（icons8.com）。时间样式中的 Saira Stencil One、Orbitron 字体按 SIL OFL 1.1 使用，Roboto Slab 按 Apache 2.0 使用。天气数据来自中国气象局和 Open-Meteo；影视背景图和信息来自 TMDB。" +
            "This product uses the TMDB API but is not endorsed or certified by TMDB.",
        "「主页键」无障碍服务只用于检测当前在前台的应用，以便按主页键时回到本桌面；不读取屏幕内容、不记录按键、不上传任何数据。",
        "本应用只联网获取天气、背景图和版本更新信息，不收集、不上传个人数据。",
    )
    val scroll = rememberScrollState()
    Column(Modifier.verticalScroll(scroll).padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        paragraphs.forEachIndexed { i, text -> FocusParagraph(text, requestFocus = i == 0) }
    }
}

/** A paragraph the D-pad can step through, so a long page scrolls with ↑/↓. */
@Composable
private fun FocusParagraph(text: String, requestFocus: Boolean) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    if (requestFocus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    Text(
        text,
        color = Color.White.copy(alpha = if (focused) 0.95f else 0.7f),
        fontSize = 14.sp,
        lineHeight = 22.sp,
        modifier = Modifier
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .background(if (focused) Color.White.copy(alpha = 0.06f) else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun PageHeader(title: String) {
    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
    Text("按返回键回到设置", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, modifier = Modifier.width(110.dp))
        Text(value, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    subtitleColor: Color = Color.White.copy(alpha = 0.6f),
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().menuSound().onFocusChanged { focused = it.isFocused }.touchClickable(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        // Same glass as the control centre: focus lightens the row and outlines it in white.
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)), shape = RoundedCornerShape(16.dp)),
            focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = RoundedCornerShape(16.dp)),
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.10f),
            contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.28f),
            focusedContentColor = Color.White,
        ),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 12.sp, color = subtitleColor, maxLines = 2)
        }
    }
}

private fun Context.startSafely(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
