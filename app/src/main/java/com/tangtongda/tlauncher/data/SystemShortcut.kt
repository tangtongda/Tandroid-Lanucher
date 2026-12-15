package com.tangtongda.tlauncher.data

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.tangtongda.tlauncher.R

/**
 * Built-in tiles that open system screens. On Google TV the Settings app is not a
 * LEANBACK_LAUNCHER activity, so it never shows up in the normal app list.
 * Icons: Icons8 PNGs (credited in CREDITS.md) and a local vector for Settings.
 */
data class SystemShortcut(
    val id: String,
    val label: String,
    @DrawableRes val iconRes: Int,
    val action: String,
    val gradient: List<Color>,
    /** Single-colour (white) glyph that gets painted with [gradient]; false = full-colour artwork, shown as is. */
    val tinted: Boolean = true,
)

/** Pseudo action: open Tandroid's own settings panel (handled in HomeRoute). */
const val ACTION_LAUNCHER_SETTINGS = "com.tangtongda.tlauncher.action.LAUNCHER_SETTINGS"

/** Pseudo action: open the TV's original home screen (handled by AppRepository, not an Intent action). */
const val ACTION_STOCK_HOME = "com.tangtongda.tlauncher.action.STOCK_HOME"

/** Pseudo actions: open the 应用 / 媒体 pages of the launcher (handled in HomeContent). */
const val ACTION_OPEN_APPS = "com.tangtongda.tlauncher.action.OPEN_APPS"
const val ACTION_OPEN_MEDIA = "com.tangtongda.tlauncher.action.OPEN_MEDIA"

/**
 * Built-in tiles, Apple-TV style: the whole tile in the app's colour (top → bottom gradient)
 * with a white glyph floating in the middle.
 */
val defaultShortcuts = listOf(
    SystemShortcut(
        id = "apps", label = "应用", iconRes = R.drawable.ic8_apps,
        action = ACTION_OPEN_APPS, // 全部应用 / 推荐应用 / 从 USB 设备安装
        gradient = listOf(Color(0xFF3DB5FF), Color(0xFF0A6CFF)), // blue, like App Store
    ),
    SystemShortcut(
        id = "media", label = "媒体", iconRes = R.drawable.ic_sys_media,
        action = ACTION_OPEN_MEDIA, // videos, music and photos on USB drives
        gradient = listOf(Color(0xFFFF9F43), Color(0xFFFF2D55)), // orange → pink
    ),
    SystemShortcut(
        id = "settings", label = "设置", iconRes = R.drawable.ic_sys_settings,
        action = ACTION_LAUNCHER_SETTINGS, // Tandroid 设置
        gradient = listOf(Color(0xFF9A9AA0), Color(0xFF4A4A4F)), // grey, like Apple's Settings
    ),
)
