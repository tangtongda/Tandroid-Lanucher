# Tandroid Launcher

一款从零原创的 Android TV / Google TV 桌面，界面风格参考 Apple TV。支持 Android 8.0 及以上的电视和盒子，主要测试设备是 Sony A80J（Google TV，Android 10）。

免费、开源，没有广告，不收集个人数据。使用 Kotlin 和 Google 的 Jetpack Compose for TV 界面框架开发。

## 下载安装

到 [Releases](https://github.com/tangtongda/Tandroid-Lanucher/releases) 下载最新的 `Tandroid-Launcher-X.Y.Z.apk`，用 U 盘或 adb 装到电视上：

```bash
adb connect <电视IP>:5555
adb install -r Tandroid-Launcher-X.Y.Z.apk
```

之后有新版本时，应用会自己提示更新。

- **按主页键回到 Tandroid**：Google TV 不允许第三方桌面接管主页键，第一次打开时按提示在「设置 → 无障碍」里打开 Tandroid 的主页键服务即可。它只用来判断当前前台是哪个应用，不读屏幕内容、不记录按键。
- **老电视 / 厂商锁定的电视**：有些电视（比如部分 TCL）不允许安装声明了桌面属性的应用。Releases 里标为 Pre-release 的 `-legacy` 版本就是给它们的，主页键完全靠无障碍服务。这个版本不会自动更新。

## 功能

**首页**

- 应用网格，长按可移动位置、移入系统应用文件夹、查看应用信息或卸载
- 选中应用时，背景换成和它相关的热门内容：B 站热门、YouTube 热门、音乐榜单封面、TMDB 上该平台的影视剧等
- 天气卡片，点开是本地天气详情（逐小时、7 天）
- 2 分钟不操作，图块和顶栏自动淡出，只留壁纸和时钟
- 顶栏在 VPN 运行时显示一个带绿点的火箭图标

**控制中心**（右上角按钮）

网络、蓝牙、输入源 / HDMI、最近使用、画面、声音、系统设置、主题、Tandroid 设置，统一用毛玻璃风格。

**主题**

- 壁纸：跟随选中的应用、实时天气、自选图片（U 盘或电视里），或 14 张预设壁纸
- 预设壁纸是「景深时钟」：大时钟夹在照片和前景之间，比如山峰挡住一部分数字
- 自动轮换预设壁纸，间隔 5 分钟到 1 小时可选
- 时间：多种字体样式、8 种颜色、可显示农历
- OLED 防烧屏：大时钟每分钟微移，配合自动轮换

**应用**

- **Apps**：全部应用
- **Market**：官方电视版应用的下载入口（当贝市场、云视听极光、银河奇异果、芒果 TV、QQ 音乐、网易云、酷狗、夸克网盘、Kodi、Jellyfin、Moonlight 等），按电视的 CPU 自动选 32 位或 64 位安装包；已安装的直接打开
- **Open Shelf**：一键安装并打开开源电视应用商店 [Open Shelf](https://github.com/wingedpanther/openshelf)
- **USB**：从 U 盘安装 APK

**其他**

- HDMI 设备接入时提示切换输入源
- 设置里有性能模式（自动 / 流畅优先 / 效果优先）、清理缓存、检查更新
- 老设备、内存小的电视自动用流畅优先

## 下载来源与版权

Market 只提供各应用官方或正规渠道（官网、当贝市场官网、作者在 GitHub 发布的版本）的下载入口，安装包从这些渠道实时下载，不随本项目分发。本项目不提供、不内置任何影视资源或直播源。

第三方图标、壁纸、字体和数据来源的声明见 [CREDITS.md](CREDITS.md)。本产品使用 TMDB API，但未获得 TMDB 的认可或认证。

## 开发

### 环境

- Android Studio（最新稳定版，自带 JDK 21）
- Kotlin 2.1，AGP 8.13，compileSdk / targetSdk 35，minSdk 26
- 模拟器：Device Manager → TV → *Television (1080p)*，系统镜像选 **Google TV, arm64-v8a**。键盘方向键对应遥控器方向键，回车 = 确认，Esc = 返回

### 编译

```bash
./gradlew assembleRelease    # 输出 app/build/outputs/apk/release/app-release.apk
./gradlew installRelease     # 直接装到连接的电视或模拟器
```

- 正式版开启 R8 和资源压缩，并带 baseline profile。
- Lint 把 `NewApi` 设为错误：用到 Android 8.0 之后的接口必须加版本判断，否则正式版编译失败。
- 版本号在 `app/build.gradle.kts` 的 `versionCode` / `versionName`。

### local.properties（不进 git）

| 配置 | 作用 |
|---|---|
| `tmdb.token=…` | TMDB 读取令牌，影视背景图需要 |
| `tmdb.region=HK` | 可选：匹配观看平台用的地区 |
| `tmdb.apiBase=…` / `tmdb.imageBase=…` | 可选：TMDB 反向代理 |
| `youtube.apiKey=…` | 可选：YouTube Data API v3，用于 YouTube 热门背景 |
| `weather.city=上海` | 可选：固定天气城市（也可以在天气详情里切换）；或用 `weather.lat` / `weather.lon` |
| `debug.demoApps=true` | 仅调试版：加一批假应用，测背景图来源和系统应用文件夹 |
| `debug.tvBrand=sony` | 仅调试版：假装成某个电视品牌，测文件夹 Logo |

### 分支与发布

- `main`：正式版，以 `vX.Y.Z` 发布，应用内自动更新读取这里。
- `legacy`：`main` 加两处改动（原生库压缩存放、去掉桌面属性），以预发布 `vX.Y.Z-legacy` 发布。自动更新会跳过预发布，所以普通用户不会收到它。

### 代码结构

```
app/src/main/java/com/tangtongda/tlauncher/
├── MainActivity.kt, HomeButtonService.kt   # 入口；主页键无障碍服务
├── data/   # 应用列表、背景图来源（B 站 / YouTube / Apple Music / TMDB）、天气、
│           # 壁纸设置、Market 目录与下载、HDMI、U 盘安装、自动更新、清理缓存
└── ui/     # 首页、控制中心、主题面板、天气、Market、设置、毛玻璃（Frost）、性能模式
tools/      # 预设壁纸的抠图与时钟预览脚本（Swift），界面音效生成脚本
```

预设壁纸的制作流程（取图、抠前景、放时钟、编码）见 [.claude/skills/depth-wallpaper/SKILL.md](.claude/skills/depth-wallpaper/SKILL.md)。

### 设计原则

- **少即是多**：不写解释显而易见操作的文字，标签尽量短。
- **统一的毛玻璃**：半透明白色底、细白边，聚焦时变亮加白色粗边；白色线条图标。参考 Apple TV / tvOS。
- **选中状态要明显**：列表里用蓝色圆点加白色对勾。
- 1080p 电视是 xhdpi，屏幕为 960×540dp，1dp = 2px。

### 排查问题

```bash
adb logcat -s Weather Backdrops                              # 天气、背景图为什么没出来
adb shell dumpsys gfxinfo com.tangtongda.tlauncher reset     # 清零帧统计，然后操作 10 秒
adb shell dumpsys gfxinfo com.tangtongda.tlauncher | grep -E "Total frames|Janky|percentile"
```
