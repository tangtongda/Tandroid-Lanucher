package com.tangtongda.tlauncher.data

import android.content.Context
import android.os.Environment
import com.tangtongda.tlauncher.TLauncherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tandroid 设置 → 清理缓存: everything we can fetch again. Cached images (backdrops, icons),
 * downloaded and USB-staged APKs, and whatever else sits in the cache folders. Settings, the
 * tile order and the custom wallpaper (filesDir) are not touched.
 */
object Cleanup {

    private fun dirs(context: Context): List<File> = listOfNotNull(
        context.cacheDir,
        context.externalCacheDir,
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
    )

    suspend fun size(context: Context): Long = withContext(Dispatchers.IO) {
        dirs(context).sumOf { dir -> dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        // The image cache is open in OkHttp: empty it through OkHttp, don't pull files from under it.
        val images = (context.applicationContext as? TLauncherApp)?.imageCache
        runCatching { images?.evictAll() }
        dirs(context).forEach { dir ->
            dir.listFiles()?.filter { it != images?.directory }?.forEach { it.deleteRecursively() }
        }
    }

    /** "128 MB", "0.4 MB", "0 MB". */
    fun format(bytes: Long): String {
        val mb = bytes / 1_048_576f
        return if (mb >= 10 || mb < 0.05f) "${mb.toInt()} MB" else "%.1f MB".format(mb)
    }
}
