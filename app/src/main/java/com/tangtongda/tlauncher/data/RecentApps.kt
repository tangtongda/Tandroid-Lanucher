package com.tangtongda.tlauncher.data

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process

/**
 * 最近使用 (the control centre's app switcher).
 *
 * Android doesn't let a launcher list other apps' tasks or take their screenshots, so the list
 * comes from what we can see:
 * 1. The Home-button accessibility service, when on: it already sees every app that comes to the
 *    front, and records it here (no extra permission).
 * 2. Otherwise 使用情况访问权限 (usage access), if the user granted it.
 * "Closing" an app ends its background process (KILL_BACKGROUND_PROCESSES, what Android allows
 * for apps that aren't in front) and drops it from the list.
 */
object RecentApps {
    private const val PREFS = "recents"
    private const val KEY = "list"
    private const val MAX = 20

    enum class Source { Service, UsageStats, None }

    /** Called by the accessibility service when [pkg] comes to the front. */
    fun record(context: Context, pkg: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = load(prefs.getString(KEY, null))
        if (current.firstOrNull()?.first == pkg) return // still the same app: nothing to write
        val list = current.filterNot { it.first == pkg }
        val updated = (listOf(pkg to System.currentTimeMillis()) + list).take(MAX)
        prefs.edit().putString(KEY, updated.joinToString(",") { "${it.first}:${it.second}" }).apply()
    }

    fun source(context: Context, serviceOn: Boolean): Source = when {
        serviceOn -> Source.Service
        hasUsageAccess(context) -> Source.UsageStats
        else -> Source.None
    }

    /** Package names, most recent first. */
    fun packages(context: Context, serviceOn: Boolean): List<String> = when (source(context, serviceOn)) {
        Source.Service -> load(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)).map { it.first }
        Source.UsageStats -> fromUsageStats(context)
        Source.None -> emptyList()
    }

    /** End the app's background process and forget it. */
    fun close(context: Context, pkg: String) {
        runCatching { context.getSystemService(ActivityManager::class.java)?.killBackgroundProcesses(pkg) }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = load(prefs.getString(KEY, null)).filterNot { it.first == pkg }
        prefs.edit().putString(KEY, list.joinToString(",") { "${it.first}:${it.second}" }).apply()
        hidden += pkg // usage stats would still list it until it's used again
    }

    /** Apps closed this session (hidden from the usage-stats list too). */
    private val hidden = mutableSetOf<String>()

    private fun load(raw: String?): List<Pair<String, Long>> =
        raw.orEmpty().split(',').mapNotNull { item ->
            val i = item.lastIndexOf(':')
            if (i <= 0) null else item.substring(0, i) to (item.substring(i + 1).toLongOrNull() ?: 0L)
        }

    private fun fromUsageStats(context: Context): List<String> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val now = System.currentTimeMillis()
        return runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 3600_000L, now)
                .filter { it.lastTimeUsed > 0 && it.totalTimeInForeground > 0 && it.packageName !in hidden }
                .sortedByDescending { it.lastTimeUsed }
                .map { it.packageName }
                .distinct()
                .take(MAX)
        }.getOrDefault(emptyList())
    }

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
