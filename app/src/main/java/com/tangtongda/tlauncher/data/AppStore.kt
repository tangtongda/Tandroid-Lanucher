package com.tangtongda.tlauncher.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import com.tangtongda.tlauncher.R
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * An app offered under 应用 → 推荐应用.
 *
 * Source, in order:
 * 1. A copy bundled in our own APK at `assets/store/<id>.apk` (put it there yourself; `*.apk`
 *    is git-ignored, so third-party binaries never end up in the public repo)
 * 2. The project's official download channel ([StoreSource]), matching this TV's CPU
 */
sealed interface StoreSource {
    /** Latest release on GitHub. */
    data class GitHub(val repo: String) : StoreSource
    /** Official Kodi mirrors: mirrors.kodi.tv/releases/android/<arch>/ */
    data object KodiMirror : StoreSource

    /**
     * A fixed download link: an app's official download URL, or an APK we host ourselves as an
     * asset of this repo's GitHub release (only for apps whose licence allows redistribution).
     */
    data class Url(val url: String, val sha256: String? = null) : StoreSource

    /** One build per CPU: 64-bit or 32-bit Android (many TVs run 32-bit Android on 64-bit chips). */
    data class ByAbi(val arm64: Url, val arm32: Url) : StoreSource

    /**
     * An official TV app as listed on dangbei.com (licensed TV editions, served from a mainland
     * CDN, so they download on mainland networks and install on most TVs). The download link
     * carries the version, so the newest one is read from the app's page ([page], e.g.
     * "2015/0520/2324"); [known] is the link at the time of writing, used if the page can't be read.
     */
    data class Dangbei(val page: String, val known: String) : StoreSource

    /**
     * A vendor's own "latest version" API that returns JSON with the APK link in it, e.g.
     * Quark: pan.quark.cn/api/client_version → data.tvInstallUrl. [known] if the API can't be read.
     */
    data class JsonLink(val api: String, val path: List<String>, val known: String) : StoreSource

    /**
     * Only on Google Play: the developer publishes no APK of its own (Plex stopped in 2025, and
     * those were for Plex Pass members). The card opens the app's Play Store page, and is only
     * shown on TVs that have the Play Store.
     */
    data class PlayStore(val packageName: String) : StoreSource
}

data class CatalogApp(
    val id: String,
    val name: String,
    val description: String,
    val source: StoreSource,
    /** Tried when [source] fails (unreachable, rate-limited, no matching APK). */
    val fallback: StoreSource? = null,
    /** Group on the 应用 page: 影视 / 音乐 / 电视. */
    val category: String = "影视",
    /** When a release has several flavours, prefer assets whose name matches (e.g. TVBox "java" over "python"). */
    val preferAsset: Regex? = null,
    /** Recognises the app once installed (package name or label). */
    val detect: Regex,
    val colors: List<Color>,
    /** Extra words for search: pinyin, initials, English names ("yunshitingjiguang ysjg tencent"). */
    val keywords: String = "",
    /** The app's own icon, from where we download it (dangbei.com); else gradient + initials. */
    val iconUrl: String? = null,
    /** Icon shipped in the APK (for apps whose icons live on GitHub, often unreachable in China). */
    val iconRes: Int? = null,
    /**
     * True: published by the app's own developer (official TV editions, the project's own
     * GitHub releases). False: an unofficial client or repackaged build: badged
     * as third-party in the market.
     */
    val official: Boolean = true,
) {
    /** Search on a remote: name, description, keywords; case and spaces ignored. */
    fun matches(query: String): Boolean {
        val q = query.lowercase().replace(" ", "")
        if (q.isEmpty()) return true
        return listOf(name, description, keywords, id).any { it.lowercase().replace(" ", "").contains(q) }
    }
}

val appCatalog = listOf(
    // A full app store for TVs without Google Play (most mainland TVs): from there people install
    // anything else. Official "always latest" link from dangbei.com (also its TCL edition); served
    // from a mainland CDN, so it downloads where GitHub doesn't. No fixed SHA-256: the file changes.
    CatalogApp(
        id = "dangbei",
        name = "当贝市场",
        description = "电视应用商店",
        source = StoreSource.Url("https://app.qingyingyong.net/update/dangbeimarket.apk"),
        category = "应用商店",
        detect = Regex("com\\.dangbeimarket"),
        colors = listOf(Color(0xFF3FD07A), Color(0xFF14945A)),
        keywords = "dangbeishichang dbsc market store shangdian",
        iconUrl = "https://img.znds.com/uploads/new/241120/170-241120145615420.png",
    ),
    CatalogApp(
        id = "ktcp",
        name = "云视听极光",
        description = "腾讯视频电视版",
        source = StoreSource.Dangbei("2015/0520/2324", "https://app.qingyingyong.net/down/20261215/txsp16158_20.6.0.1011_dangbei.apk"),
        category = "影视",
        detect = Regex("com\\.ktcp\\.video|云视听极光", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF4FA3FF), Color(0xFF2B5BD7)),
        keywords = "yunshitingjiguang ysjg tengxunshipin txsp tencent qq",
        iconUrl = "https://img.znds.com/images/20261207/62xr1cU03P6e8.png",
    ),
    CatalogApp(
        id = "gitv",
        name = "银河奇异果",
        description = "爱奇艺电视版",
        source = StoreSource.Dangbei("2014/1101/1220", "https://app.qingyingyong.net/down/20261209/aqy11642_17.0.0.224560_dangbei.apk"),
        category = "影视",
        detect = Regex("com\\.gitvdemo\\.video|奇异果", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF5BD66B), Color(0xFF1E9E45)),
        keywords = "yinheqiyiguo yhqyg aiqiyi aqy iqiyi",
        iconUrl = "https://img.znds.com/uploads/new/221117/144-22111G60112191.png",
    ),
    CatalogApp(
        id = "cibn",
        name = "CIBN酷喵",
        description = "优酷电视版",
        source = StoreSource.Dangbei("2015/0105/1420", "https://app.qingyingyong.net/down/20260920/yk10013600_14.0.1.3_dangbei.apk"),
        category = "影视",
        detect = Regex("com\\.cibn\\.tv|酷喵", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF36C6F4), Color(0xFF1676C9)),
        keywords = "kumiao km youku yk",
        iconUrl = "https://img.znds.com/images/20261204/YosKH7fMyycY4.png",
    ),
    CatalogApp(
        id = "mgtv",
        name = "芒果TV",
        description = "芒果 TV 电视版",
        source = StoreSource.Dangbei("2015/0203/1613", "https://app.qingyingyong.net/down/20260813/mgtvDBEI_7.1.701_dangbei.apk"),
        category = "影视",
        detect = Regex("com\\.hunantv|芒果", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFFFB347), Color(0xFFF07B1F)),
        keywords = "mangguo mg hunan",
        iconUrl = "https://img.znds.com/images/20261105/KP7gc9dhzVrXc.png",
    ),
    CatalogApp(
        id = "yst",
        name = "云视听小电视",
        description = "哔哩哔哩电视版",
        source = StoreSource.Dangbei("2018/0426/6289", "https://app.qingyingyong.net/down/20261021/ystxds_1.8.9_dangbei.apk"),
        category = "影视",
        detect = Regex("com\\.xiaodianshi\\.tv|小电视", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFFF7EAA), Color(0xFFE0457B)),
        keywords = "yunshitingxiaodianshi ystxds bilibili bzhan blbl",
        iconUrl = "https://img.znds.com/images/20250210/GcuEGl5KV7rdH.png",
    ),
    CatalogApp(
        id = "ysp",
        name = "央视频TV",
        description = "央视电视版",
        source = StoreSource.Dangbei("2020/0511/7493", "https://app.qingyingyong.net/down/20260903/cctvxst_7.4.7.dangbei.apk"),
        category = "影视",
        detect = Regex("yangshipin|央视频", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFF25C54), Color(0xFFB3261E)),
        keywords = "yangshipin ysp cctv yangshi zhibo",
        iconUrl = "https://img.znds.com/images/20261202/UeJ7wHbofTD0D.png",
    ),
    CatalogApp(
        id = "qqmusic",
        name = "QQ音乐",
        description = "QQ 音乐电视版",
        source = StoreSource.Dangbei("2014/0321/395", "https://app.qingyingyong.net/down/20260710/qqyy_9.2.0.6_dangbei.apk"),
        category = "音乐",
        detect = Regex("com\\.tencent\\.qqmusictv|QQ音乐", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF5ED38B), Color(0xFF1FA35A)),
        keywords = "qqyinyue qqyy music",
        iconUrl = "https://img.znds.com/images/20250709/UwrUm5FixNe4v.png",
    ),
    CatalogApp(
        id = "ncm",
        name = "网易云音乐",
        description = "网易云音乐电视版",
        source = StoreSource.Dangbei("2022/1209/8338", "https://app.qingyingyong.net/down/20260921/wyyyyy_1.2.10_dangbei.apk"),
        category = "音乐",
        detect = Regex("com\\.netease\\.cloudmusic|网易云", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFFF6B6B), Color(0xFFD6262B)),
        keywords = "wangyiyunyinyue wyy netease cloudmusic music",
        iconUrl = "https://img.znds.com/images/20250513/OzNAQ7y7zE4PL.png",
    ),
    // Kugou's own TV edition, from its download page (download.kugou.com → 酷狗音乐 TV版); the link
    // redirects to the newest APK. Kuwo has no TV edition on kuwo.cn (phone, PC and car only).
    CatalogApp(
        id = "kugou",
        name = "酷狗音乐",
        description = "酷狗音乐电视版",
        source = StoreSource.Url("https://download.kugou.com/dl/kugou_tv"),
        category = "音乐",
        detect = Regex("com\\.kugou\\.android\\.tv|酷狗", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF4FB4FF), Color(0xFF1E78E6)),
        keywords = "kugouyinyue kgyy kugou music",
        iconUrl = "https://imge.kugou.com/commendpic/20190103/20190103182938343657.png",
    ),
    CatalogApp(
        id = "kge",
        name = "全民K歌",
        description = "腾讯全民 K 歌电视版",
        source = StoreSource.Dangbei("2017/0711/5692", "https://app.qingyingyong.net/down/20261215/qmkg_6.5.2.1_dangbei.apk"),
        category = "音乐",
        detect = Regex("com\\.tencent\\.karaoketv|全民K歌", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFB48CFF), Color(0xFF7A4FE0)),
        keywords = "quanminkge qmkg karaoke ktv changge",
        iconUrl = "https://img.znds.com/uploads/new/180810/9-1PQ012015S59.png",
    ),
    CatalogApp(
        id = "bdwp",
        name = "百度网盘",
        description = "百度网盘电视版",
        source = StoreSource.Dangbei("2021/0517/7754", "https://app.qingyingyong.net/down/20261208/bdwp_1.35.0_dangbei.apk"),
        category = "工具",
        detect = Regex("com\\.baidu\\.netdisk|百度网盘", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF5AA9FF), Color(0xFF2F6FE0)),
        keywords = "baiduwangpan bdwp baidu pan netdisk",
        iconUrl = "https://img.znds.com/uploads/new/210517/9-21051GJ0031M.png",
    ),
    CatalogApp(
        id = "quark",
        name = "夸克网盘",
        description = "夸克网盘电视版",
        // Quark's own download page reads the TV build from this API.
        source = StoreSource.JsonLink(
            "https://pan.quark.cn/api/client_version",
            listOf("data", "tvInstallUrl"),
            "https://pdds.quark.cn/download/stfile/aagggeajcabeacice/QuarkCloudDrive_TV_2.9.1724_20261203163222_release.apk",
        ),
        category = "工具",
        detect = Regex("com\\.quark\\.yun\\.tv|夸克", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF6E8BFF), Color(0xFF3B4FE0)),
        keywords = "kuakewangpan kkwp quark pan",
        iconRes = R.drawable.store_quark, // quark.cn's image CDN refuses requests from apps
    ),
    // Alibaba has no TV app of its own for 阿里云盘: on TVs it's opened through partner players on
    // its open platform, 当贝播放器 being one of them.
    CatalogApp(
        id = "dbplayer",
        name = "当贝播放器",
        description = "看阿里云盘",
        source = StoreSource.Dangbei("2020/0619/7515", "https://app.qingyingyong.net/down/20230706/dbbfq_1.4.2_dangbei.apk"),
        category = "工具",
        detect = Regex("当贝播放器|com\\.dangbei\\.(media|player)", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF4FC3F7), Color(0xFF0288D1)),
        keywords = "dangbeibofangqi dbbfq aliyunpan alyp alipan aliyun",
        iconUrl = "https://jt.dangbei.net/newdangbei/softwares/dbbfq-big.png?x-oss-process=image/quality,Q_75/resize,w_256",
    ),
    CatalogApp(
        id = "plex",
        name = "Plex",
        description = "自建媒体服务器",
        source = StoreSource.PlayStore("com.plexapp.android"),
        category = "影视",
        detect = Regex("com\\.plexapp\\.android"),
        colors = listOf(Color(0xFFE5A00D), Color(0xFF1F2326)),
        keywords = "jiatingyingyuan player media server nas",
        iconUrl = "https://www.plex.tv/wp-content/themes/plex/assets/img/favicons/plex-180.png",
    ),
    CatalogApp(
        id = "bbll",
        name = "BBLL",
        description = "第三方 B 站客户端",
        source = StoreSource.GitHub("xiaye13579/BBLL"),
        fallback = StoreSource.Url(
            "https://github.com/tangtongda/Tandroid-Lanucher/releases/download/store-apps/BBLL-1.5.2.apk",
            sha256 = "fda091e6526b08dfa7c7ce30f0c1de46df27dd7a2b7bc3a48d228aa6762522f0",
        ),
        category = "开源 / 第三方",
        detect = Regex("bbll|com\\.xx\\.blbl", RegexOption.IGNORE_CASE), // package com.xx.blbl, label BBLL
        colors = listOf(Color(0xFFFF7EAA), Color(0xFFE0457B)),
        keywords = "bilibili bzhan blbl",
        official = false,
    ),
    CatalogApp(
        id = "ibilitv",
        name = "iBiliTV",
        description = "第三方 B 站客户端",
        source = StoreSource.Url(
            "https://github.com/tangtongda/Tandroid-Lanucher/releases/download/store-apps/iBiliTV.apk",
            sha256 = "73229ae195f45cdbfd4577b81962a4b4c9345a36abcd846e00dbc0647c127ef2",
        ),
        category = "开源 / 第三方",
        detect = Regex("ibili", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFF6FD3FF), Color(0xFF1E9BE0)),
        keywords = "bilibili bzhan",
        official = false,
    ),
    CatalogApp(
        id = "tvbox",
        name = "TVBox",
        description = "影视播放器",
        source = StoreSource.GitHub("j4Uq/TVBoxOSC"),
        // Each release: java / java32 / java64 / python / python32 / python64. Java is the lighter
        // build and enough for normal configs; 32/64 is picked from the TV's CPU below.
        preferAsset = Regex("-java(32|64)?\\.apk$", RegexOption.IGNORE_CASE),
        category = "开源 / 第三方",
        detect = Regex("tvbox", RegexOption.IGNORE_CASE), // e.g. com.github.tvbox.osc
        colors = listOf(Color(0xFF4FA3FF), Color(0xFF2B5BD7)),
        keywords = "yingshi box",
        official = false,
    ),
    CatalogApp(
        id = "kodi",
        name = "Kodi",
        description = "媒体中心",
        source = StoreSource.KodiMirror,
        // Our own copy of the official 21.3 builds (GPL, unmodified), for when the mirrors are slow.
        fallback = StoreSource.ByAbi(
            arm64 = StoreSource.Url(
                "https://github.com/tangtongda/Tandroid-Lanucher/releases/download/store-apps/kodi-21.3-Omega-arm64-v8a.apk",
                sha256 = "34e7526705a038fa12f70161d0c1cc38f10deb0fee305b46fbd46ff015d05b44",
            ),
            arm32 = StoreSource.Url(
                "https://github.com/tangtongda/Tandroid-Lanucher/releases/download/store-apps/kodi-21.3-Omega-armeabi-v7a.apk",
                sha256 = "12d75e895649f68f217e42c2d881a94fd3177d7b9a7937825852aed545520cc8",
            ),
        ),
        category = "开源 / 第三方",
        detect = Regex("org\\.xbmc\\.kodi"),
        colors = listOf(Color(0xFF17B2E7), Color(0xFF0E6E99)),
        keywords = "bofangqi player media",
        iconRes = R.drawable.store_kodi,
    ),
    // More open-source TV apps, straight from their GitHub releases. Just an option: where GitHub
    // can't be reached the download simply fails, and the official apps above still work.
    CatalogApp(
        id = "jellyfin",
        name = "Jellyfin",
        description = "自建媒体服务器",
        source = StoreSource.GitHub("jellyfin/jellyfin-androidtv"),
        preferAsset = Regex("-release\\.apk$", RegexOption.IGNORE_CASE), // not the -debug build
        category = "开源 / 第三方",
        detect = Regex("org\\.jellyfin"),
        colors = listOf(Color(0xFFAA5CC3), Color(0xFF00A4DC)),
        keywords = "jiatingyingyuan player media server",
        iconRes = R.drawable.store_jellyfin,
    ),
    CatalogApp(
        id = "nova",
        name = "Nova 播放器",
        description = "本地 / NAS 播放器",
        source = StoreSource.GitHub("nova-video-player/aos-AVP"),
        category = "开源 / 第三方",
        detect = Regex("org\\.courville\\.nova"),
        colors = listOf(Color(0xFF5C6BC0), Color(0xFF283593)),
        keywords = "bofangqi player nas",
        iconRes = R.drawable.store_nova,
    ),
    CatalogApp(
        id = "moonlight",
        name = "Moonlight",
        description = "电脑游戏串流",
        source = StoreSource.GitHub("moonlight-stream/moonlight-android"),
        preferAsset = Regex("nonRoot", RegexOption.IGNORE_CASE),
        category = "开源 / 第三方",
        detect = Regex("com\\.limelight"),
        colors = listOf(Color(0xFF6E7BFF), Color(0xFF3A3FB8)),
        keywords = "youxi chuanliu game stream",
        iconRes = R.drawable.store_moonlight,
    ),
    CatalogApp(
        id = "smarttube",
        name = "SmartTube",
        description = "YouTube 客户端",
        source = StoreSource.GitHub("yuliskov/SmartTube"),
        preferAsset = Regex("stable", RegexOption.IGNORE_CASE),
        category = "开源 / 第三方",
        detect = Regex("smarttube|com\\.teamsmart", RegexOption.IGNORE_CASE),
        colors = listOf(Color(0xFFFF5A5A), Color(0xFFC81E1E)),
        keywords = "youtube youguan",
        official = false,
        iconRes = R.drawable.store_smarttube,
    ),
)

/**
 * Open Shelf (github.com/wingedpanther/openshelf, GPL-3.0): an app store for open-source Android
 * TV apps on GitHub. Not a card in the market but its own entry on the 应用 page: pressing it
 * installs the author's latest release, then opens it; from there people browse, install and
 * update the open-source apps themselves.
 */
const val OPEN_SHELF_PACKAGE = "io.github.wingedpanther.openshelf"

val openShelf = CatalogApp(
    id = "openshelf",
    name = "Open Shelf",
    description = "开源电视应用商店",
    source = StoreSource.GitHub("wingedpanther/openshelf"),
    category = "应用商店",
    detect = Regex(Regex.escape(OPEN_SHELF_PACKAGE)),
    colors = listOf(Color(0xFF8B8CFF), Color(0xFF4B4FD6)),
    iconRes = R.drawable.store_openshelf,
)

/**
 * GitHub release downloads redirect to githubusercontent.com, which is often unreachable or very
 * slow on mainland networks. These public "GitHub file proxies" fetch the same file for you; the
 * SHA-256 check after download catches any proxy that serves something else. Tried in order,
 * after the direct link. Replace with your own (e.g. a Cloudflare Worker gh-proxy) for reliability.
 */
val githubProxies = listOf(
    "https://ghfast.top/",
    "https://gh-proxy.com/",
)

/** The direct URL first, then the same URL through each proxy (GitHub links only). */
fun downloadCandidates(url: String): List<String> =
    if (url.startsWith("https://github.com/")) listOf(url) + githubProxies.map { it + url } else listOf(url)

sealed interface StoreState {
    data object Idle : StoreState
    data object Resolving : StoreState
    /** [progress] 0..1, or -1 while the size isn't known yet (connecting, redirecting). */
    data class Downloading(val progress: Float, val bytes: Long = 0) : StoreState
    data object Installing : StoreState
    /** Android 8+: the user has to allow "install unknown apps" for this launcher once. */
    data object NeedsPermission : StoreState
    data class Failed(val message: String) : StoreState
}

class AppStoreRepository(private val context: Context) {

    private data class Asset(val name: String, val url: String, val sha256: String?)

    /** Download URL and expected SHA-256 (if published) of the newest build for this TV's CPU. */
    suspend fun resolve(app: CatalogApp, source: StoreSource = app.source): Pair<String, String?> = when (source) {
        is StoreSource.GitHub -> resolveGitHub(source.repo, app.preferAsset)
        StoreSource.KodiMirror -> resolveKodi()
        is StoreSource.Url -> source.url to source.sha256
        is StoreSource.ByAbi -> {
            val pick = if (Build.SUPPORTED_ABIS.firstOrNull()?.contains("64") == true) source.arm64 else source.arm32
            pick.url to pick.sha256
        }
        is StoreSource.Dangbei -> resolveDangbei(source) to null
        is StoreSource.JsonLink -> resolveJsonLink(source) to null
        is StoreSource.PlayStore -> error("请在 Google Play 安装")
    }

    val hasPlayStore: Boolean by lazy {
        runCatching { context.packageManager.getPackageInfo("com.android.vending", 0) }.isSuccess
    }

    /** Opens the app's page in the Play Store (the TV one handles market:// links). */
    fun openPlayStore(packageName: String): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                .setPackage("com.android.vending")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    private suspend fun resolveJsonLink(source: StoreSource.JsonLink): String = withContext(Dispatchers.IO) {
        runCatching {
            var node: Any? = JSONObject(httpGet(source.api))
            source.path.forEach { key -> node = (node as? JSONObject)?.opt(key) }
            (node as? String)?.takeIf { it.startsWith("https://") }
        }.getOrNull() ?: source.known
    }

    /** Newest download link on the app's dangbei.com page; the known one if the page can't be read. */
    private suspend fun resolveDangbei(source: StoreSource.Dangbei): String = withContext(Dispatchers.IO) {
        runCatching {
            val html = httpGet("https://www.dangbei.com/app/tv/${source.page}.html")
            dangbeiApk.findAll(html).map { it.value }.firstOrNull { "dangbei_market" !in it }
        }.getOrNull() ?: source.known
    }

    private val dangbeiApk = Regex("""https://app\.qingyingyong\.net/down/[^"'\s<>]+\.apk""")

    /**
     * Kodi publishes APKs per architecture on its official mirror. Pick the folder for the TV's
     * primary ABI (many TVs, the A80J included, run a 32-bit userland → "arm"), then the newest
     * stable version in the listing. The mirror (mirrorbits) answers `?sha256` with the checksum.
     */
    private suspend fun resolveKodi(): Pair<String, String?> = withContext(Dispatchers.IO) {
        val primary = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        val (dir, abi) = when {
            primary.startsWith("arm64") -> "arm64-v8a" to "arm64-v8a"
            primary.startsWith("x86_64") -> "x86_64" to "x86_64"
            else -> "arm" to "armeabi-v7a"
        }
        val base = "https://mirrors.kodi.tv/releases/android/$dir/"
        val html = httpGet(base, mapOf("User-Agent" to "Tandroid-Launcher"))
        val re = Regex("""kodi-(\d+(?:\.\d+)*)-([A-Za-z]+)-${Regex.escape(abi)}\.apk""")
        val newest = re.findAll(html)
            .map { it.value to it.groupValues[1].split('.').map(String::toInt) }
            .distinctBy { it.first }
            .maxWithOrNull { a, b -> compareVersions(a.second, b.second) }
            ?.first ?: error("没有找到安装包")
        val url = base + newest
        url to fetchShortHash("$url?sha256")
    }

    /** Reads at most 1 KB, so a mirror that ignored `?sha256` and sent the APK can't flood memory. */
    private fun fetchShortHash(url: String): String? = runCatching {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("User-Agent", "Tandroid-Launcher")
            if (conn.responseCode !in 200..299) return@runCatching null
            val buf = ByteArray(1024)
            val n = conn.inputStream.use { it.read(buf) }.coerceAtLeast(0)
            Regex("^[0-9a-fA-F]{64}").find(String(buf, 0, n).trim())?.value
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** Latest GitHub release APK for this device's ABI: prefer an exact ABI match, then universal, then any APK. */
    private suspend fun resolveGitHub(repo: String, prefer: Regex?): Pair<String, String?> = withContext(Dispatchers.IO) {
        val headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Tandroid-Launcher")
        // "latest" skips pre-releases and 404s when a repo only has those: then take the newest
        // release (of the last few) that actually has an APK attached.
        val release = runCatching { JSONObject(httpGet("https://api.github.com/repos/$repo/releases/latest", headers)) }
            .getOrNull()
            ?.takeIf { r -> r.optJSONArray("assets")?.let { a -> (0 until a.length()).any { a.getJSONObject(it).optString("name").endsWith(".apk", true) } } == true }
            ?: org.json.JSONArray(httpGet("https://api.github.com/repos/$repo/releases?per_page=10", headers)).let { list ->
                (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { r ->
                    r.optJSONArray("assets")?.let { a -> (0 until a.length()).any { a.getJSONObject(it).optString("name").endsWith(".apk", true) } } == true
                }
            }
            ?: error("没有找到安装包")
        val assets = release.optJSONArray("assets") ?: error("没有找到安装包")
        val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
            .map {
                Asset(
                    name = it.optString("name"),
                    url = it.optString("browser_download_url"),
                    sha256 = it.optString("digest").takeIf { d -> d.startsWith("sha256:") }?.removePrefix("sha256:"),
                )
            }
        if (apks.isEmpty()) error("没有找到安装包")
        val pool = prefer?.let { re -> apks.filter { re.containsMatchIn(it.name) } }?.ifEmpty { null } ?: apks
        val pick = pickForDevice(pool)
        pick.url to pick.sha256
    }

    /**
     * The APK that fits this TV's CPU. Many TVs (the A80J included) run 32-bit Android even on a
     * 64-bit chip; SUPPORTED_ABIS then lists only 32-bit ABIs, and a 64-bit APK would fail to install.
     *
     * 1. exact ABI in the name ("arm64-v8a", "armeabi-v7a")
     * 2. bitness in the name: "64"/"arm64"/"aarch64" or "32"/"armeabi"/"armv7"/"arm32"
     * 3. a universal build (no CPU marker at all), which runs everywhere
     * 4. anything
     */
    private fun pickForDevice(apks: List<Asset>): Asset {
        val abis = Build.SUPPORTED_ABIS.toList() // e.g. [armeabi-v7a, armeabi]
        val is64 = abis.firstOrNull()?.contains("64") == true
        val mark64 = Regex("arm64|aarch64|x86_64|(?<![0-9])64(?![0-9])", RegexOption.IGNORE_CASE)
        val mark32 = Regex("armeabi|armv7|arm32|(?<![0-9])32(?![0-9])", RegexOption.IGNORE_CASE)
        return abis.firstNotNullOfOrNull { abi -> apks.firstOrNull { it.name.contains(abi, ignoreCase = true) } }
            ?: apks.firstOrNull { (if (is64) mark64 else mark32).containsMatchIn(it.name) }
            ?: apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.firstOrNull { !mark64.containsMatchIn(it.name) && !mark32.containsMatchIn(it.name) }
            ?: apks.first()
    }

    /**
     * Which of [urls] to download from, best first. [urls] is the direct link followed by the
     * same file through each GitHub proxy. Each is asked for its first byte, all at once, so a
     * dead proxy (or GitHub itself on a mainland network) costs a moment here instead of a stall
     * in DownloadManager. A single URL isn't probed.
     *
     * - The direct link wins as soon as it answers (within 3 s): no third party in between.
     * - Otherwise the first proxy to answer; the wait ends there, not at the slowest one.
     * - Ones that answered later, or are still silent, follow as fallbacks; ones that failed
     *   (or sent a proxy's HTML error page) are dropped. Empty when nothing answers within 6 s.
     */
    suspend fun reachable(urls: List<String>): List<String> {
        if (urls.size < 2) return urls
        val direct = urls.first()
        val answered = java.util.concurrent.ConcurrentHashMap<String, Long>() // url → ms it took
        val failed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val start = System.currentTimeMillis()
        urls.forEach { url ->
            scope.launch {
                val ok = runCatching {
                    val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    try {
                        conn.connectTimeout = 5_000
                        conn.readTimeout = 5_000
                        conn.setRequestProperty("User-Agent", "Tandroid-Launcher")
                        conn.setRequestProperty("Range", "bytes=0-0")
                        conn.responseCode in 200..299 && conn.contentType?.startsWith("text/html") != true
                    } finally {
                        conn.disconnect()
                    }
                }.getOrDefault(false)
                if (ok) answered[url] = System.currentTimeMillis() - start else failed += url
            }
        }
        while (true) {
            val waited = System.currentTimeMillis() - start
            val directOut = direct in failed || waited > 3_000
            if (answered.containsKey(direct)) break
            if (directOut && answered.isNotEmpty()) break
            if (answered.size + failed.size == urls.size || waited > 6_000) break
            delay(50)
        }
        scope.cancel() // probes still waiting on a socket end at their own timeout
        val ok = answered.entries.sortedBy { it.value }.map { it.key }
        val silent = urls.filter { !answered.containsKey(it) && it !in failed }
        return if (ok.isEmpty()) emptyList() else (listOf(direct).filter { it in ok } + ok + silent).distinct()
    }

    /**
     * Deletes downloaded APKs we no longer need: the ones for [installedIds] (just installed),
     * and anything older than an hour (abandoned or failed installs). TVs have little storage,
     * and a few of these add up to hundreds of MB.
     */
    suspend fun cleanDownloads(installedIds: Collection<String> = emptyList()) = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return@withContext
        val old = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles { f -> f.isFile && f.name.endsWith(".apk", ignoreCase = true) }?.forEach { f ->
            if (f.name.removeSuffix(".apk") in installedIds || f.lastModified() < old) f.delete()
        }
    }

    /** Download with the system DownloadManager into app-private storage, reporting 0..1 progress. */
    suspend fun download(
        app: CatalogApp,
        url: String,
        firstByteTimeoutMs: Long = 30_000,
        onProgress: (progress: Float, bytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: error("存储空间不可用")
        val file = File(dir, "${app.id}.apk").apply { delete() }
        val dm = context.getSystemService(DownloadManager::class.java)
        val id = dm.enqueue( // Kodi is ~80 MB, so this goes through DownloadManager rather than a plain GET
            DownloadManager.Request(Uri.parse(url))
                .setTitle(app.name)
                .setDestinationUri(Uri.fromFile(file))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE),
        )
        onProgress(-1f, 0) // queued: show "connecting" right away, not "looking for the latest version"
        // Give up when nothing arrives for a while (pending forever, stalled CDN…), so the next
        // source can be tried instead of the card sitting on one state indefinitely.
        var lastBytes = -1L
        var lastChange = System.currentTimeMillis()
        try {
            while (true) {
                dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                    if (!c.moveToFirst()) error("下载被取消")
                    val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f, done)
                    if (done != lastBytes) {
                        lastBytes = done
                        lastChange = System.currentTimeMillis()
                    }
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> return@withContext file
                        DownloadManager.STATUS_FAILED -> error("下载失败")
                    }
                    val stalledFor = System.currentTimeMillis() - lastChange
                    // The system couldn't connect at all and parked the download for a retry
                    // (blocked host, dead proxy…): don't sit out the 30 s, go to the next source.
                    val refused = status == DownloadManager.STATUS_PAUSED && done == 0L &&
                        c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)) == DownloadManager.PAUSED_WAITING_TO_RETRY
                    if (refused && stalledFor > 4_000) error("连接失败")
                    if (stalledFor > (if (done == 0L) firstByteTimeoutMs else 60_000)) error("下载超时")
                }
                delay(500)
            }
        } catch (e: Throwable) {
            dm.remove(id) // cancel the system download too
            throw e
        }
        @Suppress("UNREACHABLE_CODE")
        file
    }

    /**
     * Can this device run the APK? An APK with native code ships it per CPU under lib/<abi>/; if
     * none of those folders matches this device (e.g. a 32-bit-only build on a 64-bit-only
     * emulator) the system installer would refuse it, so we skip to the next source instead.
     * APKs without native code run anywhere.
     */
    suspend fun fitsDevice(file: File): Boolean = withContext(Dispatchers.IO) {
        val abis = runCatching {
            java.util.zip.ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("lib/") && it.count { c -> c == '/' } >= 2 }
                    .map { it.split('/')[1] }
                    .toSet()
            }
        }.getOrDefault(emptySet())
        abis.isEmpty() || Build.SUPPORTED_ABIS.any { it in abis }
    }

    /** Compare against the SHA-256 GitHub publishes for the asset, when it does. */
    suspend fun verify(file: File, expectedSha256: String?): Boolean = withContext(Dispatchers.IO) {
        if (expectedSha256 == null) return@withContext true
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }.equals(expectedSha256, ignoreCase = true)
    }

    /** True when a copy ships inside our APK (assets/store/<id>.apk). */
    fun hasBundled(app: CatalogApp): Boolean =
        runCatching { context.assets.list("store")?.contains("${app.id}.apk") == true }.getOrDefault(false)

    /** Copies the bundled APK out of our assets so the system installer can read it. */
    suspend fun extractBundled(app: CatalogApp): File = withContext(Dispatchers.IO) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: error("存储空间不可用")
        val file = File(dir, "${app.id}.apk")
        context.assets.open("store/${app.id}.apk").use { input -> file.outputStream().use { input.copyTo(it) } }
        file
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows this launcher to install apps. */
    fun openInstallPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Hands the APK to the system installer (the user confirms there). */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
