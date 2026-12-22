<div align="center">

# Tandroid Launcher

**一款为电视打造的原创桌面：Apple TV 般的观感，Android TV 的自由。**

[![Release](https://img.shields.io/github/v/release/tangtongda/Tandroid-Lanucher?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC&color=0A84FF)](https://github.com/tangtongda/Tandroid-Lanucher/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/tangtongda/Tandroid-Lanucher/total?label=%E4%B8%8B%E8%BD%BD&color=34C759)](https://github.com/tangtongda/Tandroid-Lanucher/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#兼容性)
[![License](https://img.shields.io/github/license/tangtongda/Tandroid-Lanucher?label=%E8%AE%B8%E5%8F%AF%E8%AF%81)](LICENSE)

[下载](#下载安装) · [功能](#功能) · [截图](#截图) · [常见问题](#常见问题) · [从源码构建](#从源码构建)

<img src="docs/screenshots/depth.webp" alt="景深时钟：东京塔挡在时间数字前面" width="100%">

</div>

## 亮点

- 🏔️ **景深时钟壁纸**：14 张精选壁纸，大时钟夹在照片和前景之间，山峰、塔尖会挡住一部分数字。
- 🪟 **毛玻璃控制中心**：网络、蓝牙、输入源、最近使用、画面、声音、主题，一个按键全部到手。
- 🎬 **会变的背景**：选中哪个应用，背景就换成它的热门内容（B 站、YouTube、音乐榜单、影视平台）。
- 🛒 **只接官方渠道的 Market**：腾讯视频、爱奇艺、芒果 TV、QQ 音乐等官方电视版，自动选对 32 / 64 位安装包。
- 🖥️ **为 OLED 着想**：时钟每分钟微移，壁纸自动轮换，2 分钟无操作只留壁纸和时钟。
- 🔒 **干净**：免费、开源、无广告，不收集任何个人数据。

## 截图

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/home.webp" alt="首页"><p align="center">首页</p></td>
    <td width="50%"><img src="docs/screenshots/control.webp" alt="控制中心"><p align="center">控制中心</p></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/theme.webp" alt="主题：预设壁纸与自动轮换"><p align="center">主题：预设壁纸与自动轮换</p></td>
    <td><img src="docs/screenshots/clock.webp" alt="时间样式与颜色"><p align="center">时间样式与颜色</p></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/apps.webp" alt="全部应用"><p align="center">全部应用</p></td>
    <td><img src="docs/screenshots/market.webp" alt="Market"><p align="center">Market</p></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/weather.webp" alt="天气"><p align="center">天气</p></td>
    <td></td>
  </tr>
</table>

## 功能

| | |
|---|---|
| **首页** | 应用网格，长按移动、隐藏到系统应用文件夹、查看信息或卸载；天气卡片；VPN 运行时顶栏显示提示 |
| **主题** | 壁纸可选跟随应用、实时天气、自选图片或预设景深壁纸；自动轮换（5 分钟至 1 小时）；10 种时间字体、8 种颜色、农历 |
| **控制中心** | 网络、蓝牙、输入源 / HDMI、最近使用、画面、声音、系统设置、Tandroid 设置 |
| **应用** | Apps 全部应用 · Market 官方应用下载 · [Open Shelf](https://github.com/wingedpanther/openshelf) 开源应用商店 · USB 从 U 盘安装 |
| **天气** | 逐小时预报、7 天温度区间，数据来自中国气象局与 Open-Meteo |
| **系统** | HDMI 接入提示、性能模式（老电视自动流畅优先）、清理缓存、应用内自动更新 |

## 下载安装

1. 在 [Releases](https://github.com/tangtongda/Tandroid-Lanucher/releases/latest) 下载最新的 `Tandroid-Launcher-X.Y.Z.apk`。
2. 用 U 盘拷到电视上安装，或用 adb：
   ```bash
   adb install -r Tandroid-Launcher-X.Y.Z.apk
   ```
3. 打开 Tandroid，按提示设为默认桌面；Google TV 上按提示打开「主页键」无障碍服务。

之后有新版本，应用会自己提示更新。

### 兼容性

| 设备 | 用哪个版本 |
|---|---|
| Android TV / Google TV，Android 8.0 及以上 | 正式版 `vX.Y.Z` |
| 不允许安装第三方桌面的电视（如部分 TCL） | 预发布版 `vX.Y.Z-legacy`，主页键改由无障碍服务接管；不会自动更新 |

主要测试设备：Sony A80J（Google TV，Android 10）、Android 8.0 模拟器。

## 常见问题

<details>
<summary><b>为什么要开无障碍服务？会读我的屏幕吗？</b></summary>

Google TV 不允许第三方桌面接管主页键。Tandroid 的无障碍服务只用来判断当前前台是哪个应用，以便按主页键时回到 Tandroid；不读取屏幕内容、不记录按键、不上传任何数据。
</details>

<details>
<summary><b>Market 里有影视资源吗？</b></summary>

没有。Market 只提供各应用官方或正规渠道（官网、当贝市场官网、作者的 GitHub 发布页）的下载入口，安装包实时从这些渠道下载，不随本项目分发。本项目不提供、不内置任何影视资源或直播源。
</details>

<details>
<summary><b>GitHub 上的应用下载很慢或失败？</b></summary>

国内网络访问 GitHub 不稳定。Market 会同时尝试直连和几个镜像，自动选能用的那个；仍然失败时稍后重试即可。
</details>

<details>
<summary><b>老电视上卡顿？</b></summary>

在「设置 → 性能模式」选「流畅优先」，会关掉毛玻璃等耗性能的效果。内存小的电视默认就是这个模式。
</details>

## 从源码构建

需要 Android Studio（最新稳定版，自带 JDK 21）。

```bash
git clone https://github.com/tangtongda/Tandroid-Lanucher.git
cd Tandroid-Lanucher
./gradlew assembleRelease   # 输出 app/build/outputs/apk/release/app-release.apk
```

<details>
<summary><b>可选配置 <code>local.properties</code></b></summary>

| 配置 | 作用 |
|---|---|
| `tmdb.token` | TMDB 读取令牌，影视背景图需要 |
| `tmdb.region` | 匹配观看平台用的地区，默认 `HK` |
| `youtube.apiKey` | YouTube Data API v3，用于 YouTube 热门背景 |
| `weather.city` / `weather.lat` / `weather.lon` | 固定天气位置 |
| `debug.demoApps` / `debug.tvBrand` | 仅调试版：假应用列表、模拟电视品牌 |

不配置也能编译运行，只是相关背景图会退回到应用自己的横幅。
</details>

**技术栈**：Kotlin 2.1 · Jetpack Compose for TV · minSdk 26 / targetSdk 35 · R8 + Baseline Profile

**分支**：`main` 是正式版；`legacy` 在 `main` 基础上去掉桌面声明、压缩存放原生库，发布为预发布版。

预设壁纸的制作流程（取图、抠前景、放时钟）见 [depth-wallpaper](.claude/skills/depth-wallpaper/SKILL.md)。

## 参与

欢迎通过 [Issues](https://github.com/tangtongda/Tandroid-Lanucher/issues) 反馈问题或建议，也欢迎 Pull Request。界面遵循三条原则：少即是多、统一的毛玻璃风格、选中状态一眼可见。

## Credits & License

Full attributions for icons, wallpapers, fonts and data sources are listed in [CREDITS.md](CREDITS.md). This product uses the TMDB API but is not endorsed or certified by TMDB.

Tandroid Launcher is released under the [GNU General Public License v3.0](LICENSE).
