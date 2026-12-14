package com.joao.lume.data.settings

import android.content.Context
import android.os.StatFs
import coil3.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageUsageSnapshot(
    val imageCacheBytes: Long = 0L,
    val customCoversBytes: Long = 0L,
    val customCoversCount: Int = 0,
    val artistImagesBytes: Long = 0L,
    val artistImagesCount: Int = 0,
    val tempFilesBytes: Long = 0L,
    val tagBackupsBytes: Long = 0L,
    val tagBackupsCount: Int = 0,
    val databaseBytes: Long = 0L,
    val availableDeviceBytes: Long = 0L
) {
    val totalAppBytes: Long
        get() = imageCacheBytes + customCoversBytes + artistImagesBytes + tempFilesBytes + tagBackupsBytes + databaseBytes
}

/**
 * Manages app cache, custom covers, artist images, and temporary files.
 * Strictly operates ONLY inside app-private directories (cacheDir / filesDir).
 * NEVER touches or deletes user's original music files.
 */
class StorageManagerHelper(
    private val context: Context,
    private val imageLoader: ImageLoader
) {
    val coilCacheDir: File get() = File(context.cacheDir, "coil_art_cache")
    val enrichedCoversDir: File get() = File(context.filesDir, "enriched_covers")
    val customCoversDir: File get() = File(context.filesDir, "custom_covers")
    val artistImagesDir: File get() = File(context.filesDir, "artist_images")
    val tagBackupsDir: File get() = File(context.filesDir, "tag_backups")
    val tempDir: File get() = File(context.cacheDir, "lume_tmp")

    suspend fun inspectStorage(): StorageUsageSnapshot = withContext(Dispatchers.IO) {
        val imageCacheBytes = directorySize(coilCacheDir)
        val enrichedStats = directoryStats(enrichedCoversDir)
        val customStats = directoryStats(customCoversDir)
        val artistStats = directoryStats(artistImagesDir)
        val tempBytes = directorySize(tempDir) + otherCacheFilesSize()
        val backupStats = directoryStats(tagBackupsDir)
        val dbBytes = databaseSize()
        val availableBytes = availableDeviceSpace()

        StorageUsageSnapshot(
            imageCacheBytes = imageCacheBytes,
            customCoversBytes = enrichedStats.first + customStats.first,
            customCoversCount = enrichedStats.second + customStats.second,
            artistImagesBytes = artistStats.first,
            artistImagesCount = artistStats.second,
            tempFilesBytes = tempBytes,
            tagBackupsBytes = backupStats.first,
            tagBackupsCount = backupStats.second,
            databaseBytes = dbBytes,
            availableDeviceBytes = availableBytes
        )
    }

    suspend fun clearImageCache(): Long = withContext(Dispatchers.IO) {
        val before = directorySize(coilCacheDir)
        try {
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
        } catch (_: Throwable) {
            // Fallback to direct cache dir cleanup
        }
        deleteDirectoryContents(coilCacheDir)
        before
    }

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        val before = directorySize(tempDir) + otherCacheFilesSize()
        deleteDirectoryContents(tempDir)
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.isFile && child.name.endsWith(".tmp")) {
                child.delete()
            }
        }
        before
    }

    suspend fun clearTagBackups(): Long = withContext(Dispatchers.IO) {
        val before = directorySize(tagBackupsDir)
        deleteDirectoryContents(tagBackupsDir)
        before
    }

    suspend fun clearCustomCovers(): Long = withContext(Dispatchers.IO) {
        val before = directorySize(customCoversDir) + directorySize(enrichedCoversDir)
        deleteDirectoryContents(customCoversDir)
        deleteDirectoryContents(enrichedCoversDir)
        before
    }

    private fun databaseSize(): Long {
        val dbFile = context.getDatabasePath("lume_music.db")
        val walFile = File("${dbFile.path}-wal")
        val shmFile = File("${dbFile.path}-shm")
        return listOf(dbFile, walFile, shmFile).sumOf { if (it.exists()) it.length() else 0L }
    }

    private fun otherCacheFilesSize(): Long {
        return context.cacheDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun availableDeviceSpace(): Long {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            0L
        }
    }

    private fun directorySize(dir: File): Long = directoryStats(dir).first

    private fun directoryStats(dir: File): Pair<Long, Int> {
        if (!dir.exists()) return 0L to 0
        var total = 0L
        var count = 0
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                total += file.length()
                count++
            }
        }
        return total to count
    }

    private fun deleteDirectoryContents(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                child.deleteRecursively()
            } else {
                child.delete()
            }
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            var value = bytes.toDouble()
            var unitIdx = 0
            while (value >= 1024.0 && unitIdx < units.lastIndex) {
                value /= 1024.0
                unitIdx++
            }
            return if (unitIdx <= 1) {
                "${value.toLong()} ${units[unitIdx]}"
            } else {
                String.format(java.util.Locale.US, "%.1f %s", value, units[unitIdx])
            }
        }
    }
}
