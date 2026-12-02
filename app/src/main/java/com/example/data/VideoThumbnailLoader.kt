package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class VideoThumbnailLoader(
  private val context: Context,
) {
  private val memoryCache = object : LruCache<String, ImageBitmap>(MAX_MEMORY_ITEMS) {}
  private val decodeSemaphore = Semaphore(3)

  private val diskCacheDir: File by lazy {
    File(context.cacheDir, "video_thumbs").apply { mkdirs() }
  }

  suspend fun loadThumbnail(
    uriString: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
  ): ImageBitmap? {
    val cacheKey = buildCacheKey(uriString, sizeBytes, lastModifiedMs)
    memoryCache.get(cacheKey)?.let { return it }

    return withContext(Dispatchers.IO) {
      // Check disk cache first
      val diskFile = File(diskCacheDir, "$cacheKey.jpg")
      if (diskFile.exists() && diskFile.length() > 0L) {
        val decoded = runCatching {
          BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
        }.getOrNull()
        if (decoded != null) {
          memoryCache.put(cacheKey, decoded)
          return@withContext decoded
        }
      }

      // Decode real video frame with bounded concurrency to prevent memory spikes
      decodeSemaphore.withPermit {
        // Re-check caches in case another coroutine populated it while waiting
        memoryCache.get(cacheKey)?.let { return@withPermit it }
        if (diskFile.exists() && diskFile.length() > 0L) {
          val decoded = runCatching {
            BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
          }.getOrNull()
          if (decoded != null) {
            memoryCache.put(cacheKey, decoded)
            return@withPermit decoded
          }
        }

        val uri = Uri.parse(uriString)
        val bitmap = extractScaledBitmap(uri) ?: return@withPermit null
        saveBitmapToDisk(bitmap, diskFile)
        val imageBitmap = bitmap.asImageBitmap()
        memoryCache.put(cacheKey, imageBitmap)
        imageBitmap
      }
    }
  }

  fun migrateThumbnailCache(
    oldUriString: String,
    newUriString: String,
    sizeBytes: Long,
    oldLastModifiedMs: Long,
    newLastModifiedMs: Long,
  ) {
    if (oldUriString == newUriString && oldLastModifiedMs == newLastModifiedMs) return
    val oldKey = buildCacheKey(oldUriString, sizeBytes, oldLastModifiedMs)
    val newKey = buildCacheKey(newUriString, sizeBytes, newLastModifiedMs)

    memoryCache.remove(oldKey)?.let { cachedBitmap ->
      memoryCache.put(newKey, cachedBitmap)
    }

    runCatching {
      val oldDiskFile = File(diskCacheDir, "$oldKey.jpg")
      val newDiskFile = File(diskCacheDir, "$newKey.jpg")
      if (oldDiskFile.exists() && oldDiskFile.length() > 0L) {
        if (!newDiskFile.exists()) {
          oldDiskFile.renameTo(newDiskFile)
        } else {
          oldDiskFile.delete()
        }
      }
    }
  }

  fun clearCache() {
    memoryCache.evictAll()
    runCatching {
      diskCacheDir.listFiles()?.forEach { it.delete() }
    }
  }

  fun calculateDiskCacheBytes(): Long {
    return runCatching {
      diskCacheDir.listFiles()?.sumOf { it.length() } ?: 0L
    }.getOrDefault(0L)
  }

  private fun extractScaledBitmap(uri: Uri): Bitmap? {
    // 1. Try fast DocumentsContract thumbnail provider if supported by document provider
    val docThumb = runCatching {
      DocumentsContract.getDocumentThumbnail(
        context.contentResolver,
        uri,
        Point(THUMB_MAX_WIDTH, THUMB_MAX_HEIGHT),
        null,
      )
    }.getOrNull()

    if (docThumb != null) {
      return scaleDownIfNeeded(docThumb)
    }

    // 2. Fall back to MediaMetadataRetriever scaled frame extraction
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val rawFrame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(
          1_000_000L,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          THUMB_MAX_WIDTH,
          THUMB_MAX_HEIGHT,
        ) ?: retriever.getScaledFrameAtTime(
          0L,
          MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
          THUMB_MAX_WIDTH,
          THUMB_MAX_HEIGHT,
        )
      } else {
        retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      }
      rawFrame?.let { scaleDownIfNeeded(it) }
    } catch (_: Exception) {
      null
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= THUMB_MAX_WIDTH && height <= THUMB_MAX_HEIGHT) return bitmap

    val scale = minOf(
      THUMB_MAX_WIDTH.toFloat() / width.toFloat(),
      THUMB_MAX_HEIGHT.toFloat() / height.toFloat(),
    )
    val targetW = (width * scale).toInt().coerceAtLeast(1)
    val targetH = (height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    if (scaled !== bitmap) {
      bitmap.recycle()
    }
    return scaled
  }

  private fun saveBitmapToDisk(bitmap: Bitmap, file: File) {
    runCatching {
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
      }
    }
  }

  private fun buildCacheKey(uriString: String, sizeBytes: Long, lastModifiedMs: Long): String {
    val input = "$uriString|$sizeBytes|$lastModifiedMs"
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(32)
  }

  companion object {
    private const val MAX_MEMORY_ITEMS = 80
    private const val THUMB_MAX_WIDTH = 480
    private const val THUMB_MAX_HEIGHT = 270
  }
}
