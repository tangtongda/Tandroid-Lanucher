package com.tangtongda.tlauncher.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 低性能模式: simpler visuals for old / low-memory TVs and boxes (typically Android 8/9 with
 * 1–2 GB RAM), where full-screen artwork and animations stutter.
 *
 * When on: no backdrop pictures (colour gradient only), the weather sky is a still picture, and
 * page switches don't animate. Everything else works the same.
 *
 * Setting (设置 → 性能模式): auto (default: on only for low-memory devices), always on, always off.
 */
object PerfMode {
    enum class Setting(val label: String) { Auto("自动"), Lite("流畅优先"), Full("效果优先") }

    /** Read by the UI; changes recompose. */
    var lite by mutableStateOf(false)
        private set

    var setting by mutableStateOf(Setting.Auto)
        private set

    /** Whether this device counts as low-end (what Auto follows). */
    var lowEndDevice = false
        private set

    fun init(context: Context) {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { info -> runCatching { am?.getMemoryInfo(info) } }
        // TVs reserve a big slice of RAM for video decoding, so totalMem under-reports: a Sony A80J
        // (Android 10) shows ~2.07 GB. Only old systems (Android 8/9) with that little memory are
        // treated as low-end; on Android 10+ just truly tiny devices are.
        val total = mem.totalMem
        val old = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
        lowEndDevice = am?.isLowRamDevice == true ||
            (total in 1 until TINY_RAM_BYTES) ||
            (old && total in 1 until LOW_RAM_BYTES)
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        setting = Setting.entries.firstOrNull { it.name == saved } ?: Setting.Auto
        apply()
    }

    fun set(context: Context, value: Setting) {
        setting = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
        apply()
    }

    private fun apply() {
        lite = when (setting) {
            Setting.Auto -> lowEndDevice
            Setting.Lite -> true
            Setting.Full -> false
        }
    }

    private const val PREFS = "perf"
    private const val KEY = "mode"
    private const val LOW_RAM_BYTES = 2_200_000_000L // "2 GB" boxes report a bit under 2 GiB
    private const val TINY_RAM_BYTES = 1_500_000_000L // 1–1.5 GB devices, any Android version
}
