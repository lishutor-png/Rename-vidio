package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Point
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

sealed interface ThumbnailLoadOutcome {
  data class Loaded(val bitmap: ImageBitmap) : ThumbnailLoadOutcome
  data class Failed(val shortReason: String) : ThumbnailLoadOutcome
}

class VideoThumbnailLoader(
  private val context: Context,
) {
  private val maxCacheKb: Int = run {
    val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(32 * 1024)
    (maxMemKb / 10).coerceIn(8 * 1024, 24 * 1024)
  }

  private val memoryCache = object : LruCache<String, ImageBitmap>(maxCacheKb) {
    override fun sizeOf(key: String, value: ImageBitmap): Int {
      val kb = (value.width.toLong() * value.height.toLong() * 4L) / 1024L
      return kb.toInt().coerceAtLeast(1)
    }
  }

  private val decodeSemaphore = Semaphore(2)

  private val diskCacheDir: File by lazy {
    File(context.cacheDir, "video_thumbs").apply { mkdirs() }
  }

  suspend fun loadThumbnail(
    uriString: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
  ): ImageBitmap? {
    return when (val outcome = loadThumbnailOutcome(uriString, sizeBytes, lastModifiedMs)) {
      is ThumbnailLoadOutcome.Loaded -> outcome.bitmap
      is ThumbnailLoadOutcome.Failed -> null
    }
  }

  suspend fun loadThumbnailOutcome(
    uriString: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
  ): ThumbnailLoadOutcome {
    if (uriString.isBlank()) {
      return ThumbnailLoadOutcome.Failed("URI tidak valid")
    }
    if (sizeBytes <= 0L) {
      return ThumbnailLoadOutcome.Failed("File kosong (0 B)")
    }

    val cacheKey = buildCacheKey(uriString, sizeBytes, lastModifiedMs)
    memoryCache.get(cacheKey)?.let { return ThumbnailLoadOutcome.Loaded(it) }

    return withContext(Dispatchers.IO) {
      try {
        val diskFile = File(diskCacheDir, "$cacheKey.jpg")
        decodeDiskFile(diskFile)?.let { decoded ->
          memoryCache.put(cacheKey, decoded)
          return@withContext ThumbnailLoadOutcome.Loaded(decoded)
        }

        // Decode real video frame with bounded concurrency to prevent memory spikes
        decodeSemaphore.withPermit {
          memoryCache.get(cacheKey)?.let { return@withPermit ThumbnailLoadOutcome.Loaded(it) }
          decodeDiskFile(diskFile)?.let { decoded ->
            memoryCache.put(cacheKey, decoded)
            return@withPermit ThumbnailLoadOutcome.Loaded(decoded)
          }

          val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withPermit ThumbnailLoadOutcome.Failed("Format URI tidak valid")

          when (val extracted = extractScaledBitmapSafe(uri)) {
            is BitmapExtractResult.Success -> {
              saveBitmapToDiskAtomic(extracted.bitmap, diskFile)
              val imageBitmap = extracted.bitmap.asImageBitmap()
              memoryCache.put(cacheKey, imageBitmap)
              ThumbnailLoadOutcome.Loaded(imageBitmap)
            }
            is BitmapExtractResult.Error -> {
              ThumbnailLoadOutcome.Failed(extracted.shortReason)
            }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (oom: OutOfMemoryError) {
        SafDiagnostics.logError("9_THUMB_OOM", "uri=$uriString", oom)
        memoryCache.trimToSize(maxCacheKb / 2)
        ThumbnailLoadOutcome.Failed("Memori terbatas")
      } catch (se: SecurityException) {
        SafDiagnostics.logError("9_THUMB_SECURITY_EX", "uri=$uriString", se)
        ThumbnailLoadOutcome.Failed("Izin akses ditolak")
      } catch (ioe: IOException) {
        SafDiagnostics.logError("9_THUMB_IO_EX", "uri=$uriString", ioe)
        ThumbnailLoadOutcome.Failed("File tidak dapat dibaca")
      } catch (t: Throwable) {
        SafDiagnostics.logError("9_THUMB_EX", "uri=$uriString", t)
        ThumbnailLoadOutcome.Failed("Pratinjau gagal (${t.javaClass.simpleName})")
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

  private fun decodeDiskFile(diskFile: File): ImageBitmap? {
    if (!diskFile.exists() || diskFile.length() <= 0L) return null
    return try {
      val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
      }
      BitmapFactory.decodeFile(diskFile.absolutePath, opts)?.asImageBitmap()
    } catch (_: OutOfMemoryError) {
      memoryCache.trimToSize(maxCacheKb / 2)
      null
    } catch (_: Throwable) {
      runCatching { diskFile.delete() }
      null
    }
  }

  private sealed interface BitmapExtractResult {
    data class Success(val bitmap: Bitmap) : BitmapExtractResult
    data class Error(val shortReason: String) : BitmapExtractResult
  }

  private fun extractScaledBitmapSafe(uri: Uri): BitmapExtractResult {
    // 0. Validate file descriptor accessibility & non-zero size before decoding
    if (!uri.scheme.equals("file", ignoreCase = true)) {
      try {
        val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
        if (afd == null) {
          return BitmapExtractResult.Error("File tidak dapat diakses")
        }
        val len = afd.length
        afd.close()
        if (len == 0L) {
          return BitmapExtractResult.Error("File kosong (0 B)")
        }
      } catch (_: SecurityException) {
        return BitmapExtractResult.Error("Izin akses file ditolak")
      } catch (_: FileNotFoundException) {
        return BitmapExtractResult.Error("File tidak ditemukan")
      } catch (_: IOException) {
        return BitmapExtractResult.Error("Gagal membaca file")
      } catch (_: Throwable) {
        return BitmapExtractResult.Error("File tidak didukung")
      }
    }

    // 1. Try fast DocumentsContract thumbnail provider safely (including scaleDownIfNeeded inside try!)
    val docThumbResult = try {
      DocumentsContract.getDocumentThumbnail(
        context.contentResolver,
        uri,
        Point(THUMB_MAX_WIDTH, THUMB_MAX_HEIGHT),
        null,
      )?.let { raw -> scaleDownToCompactSoftwareBitmap(raw) }
    } catch (_: OutOfMemoryError) {
      memoryCache.trimToSize(maxCacheKb / 2)
      null
    } catch (_: Throwable) {
      null
    }

    if (docThumbResult != null) {
      return BitmapExtractResult.Success(docThumbResult)
    }

    // 2. Fall back to MediaMetadataRetriever scaled frame extraction
    val retriever = MediaMetadataRetriever()
    return try {
      var dataSourceSet = false
      if (!uri.scheme.equals("file", ignoreCase = true)) {
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
          pfd.use { descriptor ->
            retriever.setDataSource(descriptor.fileDescriptor)
          }
          dataSourceSet = true
        }
      }
      if (!dataSourceSet) {
        retriever.setDataSource(context, uri)
      }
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

      val compact = rawFrame?.let { scaleDownToCompactSoftwareBitmap(it) }
      if (compact != null) {
        BitmapExtractResult.Success(compact)
      } else {
        BitmapExtractResult.Error("Thumbnail tidak tersedia")
      }
    } catch (se: SecurityException) {
      SafDiagnostics.logError("9_THUMB_RETRIEVER_SEC", "uri=$uri", se)
      BitmapExtractResult.Error("Izin baca ditolak")
    } catch (oom: OutOfMemoryError) {
      SafDiagnostics.logError("9_THUMB_RETRIEVER_OOM", "uri=$uri", oom)
      memoryCache.trimToSize(maxCacheKb / 2)
      BitmapExtractResult.Error("Memori tidak cukup")
    } catch (t: Throwable) {
      SafDiagnostics.logError("9_THUMB_RETRIEVER_EX", "uri=$uri", t)
      BitmapExtractResult.Error("Frame gagal (${t.javaClass.simpleName})")
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun scaleDownToCompactSoftwareBitmap(bitmap: Bitmap): Bitmap? {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null

    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      bitmap.config == Bitmap.Config.HARDWARE
    val width = bitmap.width
    val height = bitmap.height
    val needsScale = width > THUMB_MAX_WIDTH || height > THUMB_MAX_HEIGHT

    if (!needsScale && !isHardware) {
      return bitmap
    }

    val scale = minOf(
      1f,
      THUMB_MAX_WIDTH.toFloat() / width.toFloat(),
      THUMB_MAX_HEIGHT.toFloat() / height.toFloat(),
    )
    val targetW = (width * scale).toInt().coerceAtLeast(1)
    val targetH = (height * scale).toInt().coerceAtLeast(1)

    return try {
      if (isHardware) {
        // Copy hardware bitmap to software RGB_565 safely before scaling/saving
        val softCopy = bitmap.copy(Bitmap.Config.RGB_565, false) ?: return null
        if (softCopy.width <= THUMB_MAX_WIDTH && softCopy.height <= THUMB_MAX_HEIGHT) {
          softCopy
        } else {
          val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
          Canvas(out).drawBitmap(
            softCopy,
            Rect(0, 0, softCopy.width, softCopy.height),
            Rect(0, 0, targetW, targetH),
            null,
          )
          out
        }
      } else {
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
        Canvas(out).drawBitmap(
          bitmap,
          Rect(0, 0, width, height),
          Rect(0, 0, targetW, targetH),
          null,
        )
        out
      }
    } catch (_: OutOfMemoryError) {
      memoryCache.trimToSize(maxCacheKb / 2)
      null
    } catch (_: Throwable) {
      null
    }
  }

  private fun saveBitmapToDiskAtomic(bitmap: Bitmap, file: File) {
    if (bitmap.isRecycled) return
    val tmpFile = File(diskCacheDir, "${file.name}.tmp")
    runCatching {
      FileOutputStream(tmpFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
      }
      if (!tmpFile.renameTo(file)) {
        tmpFile.delete()
      }
    }.onFailure {
      runCatching { tmpFile.delete() }
    }
  }

  private fun buildCacheKey(uriString: String, sizeBytes: Long, lastModifiedMs: Long): String {
    val input = "$uriString|$sizeBytes|$lastModifiedMs"
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(32)
  }

  companion object {
    private const val THUMB_MAX_WIDTH = 360
    private const val THUMB_MAX_HEIGHT = 202
  }
}
