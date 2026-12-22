# 致谢与第三方资源声明

Tandroid Launcher 是个人、非商业项目。以下资源归各自所有者所有，按其许可使用。

## 图标

- HDMI 输入弹窗中的 PlayStation、Xbox、macOS、Windows 图标来自 [Icons8](https://icons8.com)（免费许可，需署名）：
  - PlayStation icon by [Icons8](https://icons8.com)
  - Xbox icon by [Icons8](https://icons8.com)
  - macOS icon by [Icons8](https://icons8.com)
  - Windows 11 icon by [Icons8](https://icons8.com)

  文件：`app/src/main/res/drawable/ic_input_*.png`（已统一处理为白色）。

- 系统快捷方式与天气定位的图标（应用管理、网络、原桌面、定位）来自 [Icons8](https://icons8.com)（免费许可，需署名）。
  文件：`app/src/main/res/drawable/ic8_*.png`。

- 顶栏的 VPN 图标（火箭发射）来自 [Icons8](https://icons8.com)（免费许可，需署名），显示时着色为白色。
  文件：`app/src/main/res/drawable-nodpi/ic_nav_vpn.png`。

- 「系统应用」文件夹使用的电视品牌标志（Sony、Hisense、TCL、FFALCON 雷鸟、Xiaomi、Samsung、LG、Philips、Sharp、Skyworth、Google）
  为各公司的注册商标，仅用于在对应品牌的电视上标识其预装应用，不代表与这些公司有任何关联。
  文件：`app/src/main/res/drawable/banner_brand_*.png`。

- 其余图标（设置、HDMI 接口、游戏手柄、媒体库等）为本项目自绘。

## 音效

- 界面音效（`app/src/main/res/raw/ui_*.wav`）为本项目原创合成，未使用任何采样素材，
  由 `tools/make_sounds.py` 生成，可自由修改。

- 「U 盘安装」图标（`ic_sys_usb.xml`）及控制中心图标（`ic_cc_*.xml`）、媒体图标（`ic_sys_media.xml`）：[Material Icons](https://fonts.google.com/icons)，Apache License 2.0。控制中心按钮图标（`ic_nav_control.xml`）为本项目原创。

## 字体

- 时间样式里的三种字体随应用分发，只保留数字和冒号（`app/src/main/res/font/clock_*.ttf`，子集由 [Google Fonts](https://fonts.google.com) 提供）：
  方衬 [Roboto Slab](https://fonts.google.com/specimen/Roboto+Slab)（Apache License 2.0）、
  模板 [Saira Stencil One](https://fonts.google.com/specimen/Saira+Stencil+One)（SIL Open Font License 1.1）、
  科技 [Orbitron](https://fonts.google.com/specimen/Orbitron)（SIL Open Font License 1.1）。
  其余样式用的是电视系统自带的字体。

## 数据与内容

- 影视背景图与元数据：[TMDB](https://www.themoviedb.org)。This product uses the TMDB API but is not endorsed or certified by TMDB.
- 天气：[Open-Meteo](https://open-meteo.com)（CC BY 4.0，"Weather data by Open-Meteo.com"）、[中国气象局](https://weather.cma.cn)。
- 音乐背景：Apple Music 公开排行榜（[Apple Marketing Tools RSS](https://rss.applemarketingtools.com)）。
- B 站热门 / 影视榜：[哔哩哔哩](https://www.bilibili.com) 公开接口。

## 开放市场

- 官方电视版应用的下载地址与图标来自 [当贝市场官网](https://www.dangbei.com/app/)；夸克网盘电视版来自 [夸克网盘官网](https://pan.quark.cn)；酷狗音乐电视版来自 [酷狗官网下载页](https://download.kugou.com)。Plex 只跳转到它在 Google Play 的页面，图标来自 [plex.tv](https://www.plex.tv)。安装包均从上述官方渠道实时下载，不随本项目分发。
- 开源应用来自作者的 GitHub Releases。Jellyfin、Moonlight、Nova、SmartTube、Kodi 的图标取自各自开源仓库，版权归原项目所有，仅用于识别应用。
- 「应用 → Open Shelf」安装并打开 [Open Shelf](https://github.com/wingedpanther/openshelf)（作者 wingedpanther，GPL-3.0），安装包从其 GitHub Releases 实时下载，不随本项目分发，未使用其代码与应用目录。图标（`store_openshelf.webp`）取自该仓库，版权归原项目所有，仅用于识别应用。
- 应用名称与图标是其各自所有者的商标，仅用于识别。

## 内置 / 推荐应用

- BBLL（第三方哔哩哔哩 TV 客户端，[xiaye13579/BBLL](https://github.com/xiaye13579/BBLL)）：安装包不随仓库分发（`*.apk` 已忽略）。
- Kodi：从 [Kodi 官方镜像](https://kodi.tv/download) 下载安装。

## 预设背景

`res/drawable-nodpi/bg_preset*.webp`：来自 [Unsplash](https://unsplash.com)，[Unsplash License](https://unsplash.com/license)（可免费商用，无需署名）。已裁切为 16:9，并为景深效果抠出前景层。

- 法罗：https://images.unsplash.com/photo-1506457469115-39b5cced7b7a
- 羊群：https://images.unsplash.com/photo-1610962427218-1d6878a96662
- 雪峰：https://unsplash.com/photos/9wg5jCEPBsw
- 星夜：https://unsplash.com/photos/v7daTKlZzaw
- 沙丘：https://unsplash.com/photos/PWf-Dr2qpOo
- 海岸：https://unsplash.com/photos/jwZLcNmoBik
- Tokyo：https://images.unsplash.com/photo-1604928141064-207cea6f571f
- 镰仓：https://images.unsplash.com/photo-1703159506204-90a456211c20
- 湖畔：https://images.unsplash.com/photo-1501785888041-af3ef285b470
- Shibuya：https://images.unsplash.com/photo-1542051841857-5f90071e7989
- 东京塔、极光、小镇、Osaka：Unsplash（原图链接未记录）
