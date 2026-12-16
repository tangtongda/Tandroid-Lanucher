package com.tangtongda.tlauncher.data

import android.os.Build
import com.tangtongda.tlauncher.BuildConfig

/**
 * 系统应用 folder: the TV maker's pre-installed extras (国行 Sony ships 视频, 音乐, 相册, 应用中心,
 * 乐播投屏, 生活空间装饰, BRAVIA 通知, 帮助…). They're system apps that aren't a recognisable
 * service, so they go into one folder tile instead of crowding the home grid.
 *
 * Stays on the home grid even if pre-installed: real services (Netflix, YouTube, 奇异果, 云视听极光,
 * B站, Spotify…), the Play Store, and the TV's own Settings. The user can move any app in or out
 * from the long-press menu; that choice wins.
 */
private val brandedService = Regex(
    "netflix|disney|amazonvideo|primevideo|prime video|hbo|wbd\\.stream|appletv|apple tv|youtube|" +
        "iqiyi|qiyi|gitv|爱奇艺|奇异果|ktcp|qqlive|wetv|腾讯视频|云视听|youku|优酷|酷喵|hunantv|mgtv|芒果|" +
        "bili|哔哩|bbll|spotify|cloudmusic|网易云|qqmusic|kugou|酷狗|tidal|plex|kodi|xbmc|jellyfin|vlc",
    RegexOption.IGNORE_CASE,
)

private val keepOnHome = setOf(
    "com.android.vending", // Google Play Store
    "com.google.android.tvrecommendations",
)

fun isFolderCandidate(app: AppInfo, settingsPackage: String?): Boolean =
    app.isSystem &&
        app.packageName != settingsPackage &&
        app.packageName !in keepOnHome &&
        !brandedService.containsMatchIn(app.packageName) &&
        !brandedService.containsMatchIn(app.label)

/** The TV's brand: display name ("SONY", "Hisense"…) and the key of its logo image, if we have one. */
data class TvBrand(val name: String, val logoKey: String?)

/**
 * The TV's brand. Build.MANUFACTURER first (a Nexus 5X says LGE, a Bravia says Sony), then the
 * other build fields: some ROMs leave MANUFACTURER as "unknown" (seen on a 雷鸟 / FFALCON TV, which
 * then showed an "Unknown" folder). If none of them names a brand, the maker's own system apps
 * give it away (com.tcl.*, com.hisense.*, …). Debug builds can fake it with `debug.tvBrand=sony`
 * (etc.) in local.properties, to check every logo on the emulator.
 */
fun tvBrand(context: android.content.Context? = null): TvBrand {
    val fake = if (BuildConfig.DEBUG) BuildConfig.DEBUG_TV_BRAND.trim() else ""
    val fields = if (fake.isNotBlank()) listOf(fake) else listOf(
        Build.MANUFACTURER, Build.BRAND, Build.PRODUCT, Build.MODEL, Build.DEVICE, Build.FINGERPRINT,
    ).map { it.orEmpty().trim() }.filter { it.isNotBlank() && !it.equals("unknown", true) }
    val name = fields.firstNotNullOfOrNull { knownBrand(it) }
        ?: context?.let { brandFromPackages(it) }
        ?: fields.firstOrNull()?.takeIf { it.length <= 12 && !it.contains('/') }?.replaceFirstChar { it.uppercase() }
        ?: "TV"
    return TvBrand(name, logoKeys[name])
}

/** Brand from the maker's pre-installed packages, when the build fields don't say. */
private fun brandFromPackages(context: android.content.Context): String? {
    val prefixes = listOf(
        "com.ffalcon." to "FFALCON", "com.tcl." to "TCL", "com.hisense." to "Hisense", "com.jamdeo." to "Hisense",
        "com.sony.dtv." to "SONY", "com.xiaomi." to "Xiaomi", "com.mitv." to "Xiaomi", "com.skyworth." to "Skyworth",
        "com.coocaa." to "Skyworth", "com.changhong." to "CHANGHONG", "com.konka." to "KONKA", "com.tpv." to "PHILIPS",
        "com.sharp." to "SHARP", "com.lge." to "LG", "com.samsung." to "SAMSUNG",
    )
    val installed = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getInstalledApplications(0)
            .filter { (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 }
            .map { it.packageName }
    }.getOrDefault(emptyList())
    return prefixes.firstOrNull { (prefix, _) -> installed.any { it.startsWith(prefix) } }?.second
}

/** res/drawable/banner_brand_<key>.png */
private val logoKeys = mapOf(
    "SONY" to "sony", "Hisense" to "hisense", "TCL" to "tcl", "Xiaomi" to "xiaomi",
    "PHILIPS" to "philips", "SHARP" to "sharp", "Skyworth" to "skyworth", "Google TV" to "google",
    "SAMSUNG" to "samsung", "LG" to "lg", "FFALCON" to "ffalcon",
)

/** A known TV brand named in [raw], or null. */
private fun knownBrand(raw: String): String? = when {
    raw.contains("ffalcon", true) || raw.contains("thunderbird", true) || raw.contains("雷鸟") -> "FFALCON"
    raw.contains("sony", true) -> "SONY"
    raw.contains("hisense", true) -> "Hisense"
    raw.contains("tcl", true) -> "TCL"
    raw.contains("xiaomi", true) || raw.contains("mitv", true) -> "Xiaomi"
    raw.contains("philips", true) || raw.contains("tpv", true) -> "PHILIPS"
    raw.contains("sharp", true) -> "SHARP"
    raw.contains("skyworth", true) || raw.contains("coocaa", true) -> "Skyworth"
    raw.contains("changhong", true) -> "CHANGHONG"
    raw.contains("konka", true) -> "KONKA"
    raw.contains("google", true) -> "Google TV"
    raw.contains("samsung", true) -> "SAMSUNG"
    raw.equals("lg", true) || raw.contains("lge", true) || raw.contains("lg electronics", true) -> "LG"
    else -> null
}
