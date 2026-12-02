package com.example.data

import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.VideoItem
import java.util.Locale

object VideoFormatValidator {

  private val supportedExtensions = setOf(
    "mp4", "m4v", "mkv", "mov", "avi", "3gp", "3gpp", "3g2",
    "webm", "ts", "mts", "m2ts", "flv", "wmv", "mpeg", "mpg", "ogv", "vob"
  )

  private val explicitNonVideoMimePrefixes = listOf(
    "image/", "audio/", "text/", "font/", "message/"
  )

  private val knownVideoMimeTypes = setOf(
    "video/mp4",
    "video/x-matroska",
    "video/quicktime",
    "video/x-msvideo",
    "video/avi",
    "video/3gpp",
    "video/3gpp2",
    "video/webm",
    "video/mp2t",
    "video/x-flv",
    "video/x-ms-wmv",
    "video/mpeg",
    "video/ogg",
    "application/vnd.rn-realmedia",
    "application/x-matroska",
  )

  fun isHiddenName(name: String?): Boolean {
    if (name.isNullOrBlank()) return true
    val trimmed = name.trim()
    return trimmed.startsWith(".") ||
      trimmed.equals("Android", ignoreCase = true) ||
      trimmed.equals("LOST.DIR", ignoreCase = true)
  }

  fun isSupportedVideoFile(displayName: String?, mimeType: String?): Boolean {
    if (displayName.isNullOrBlank() || isHiddenName(displayName)) return false

    val normalizedMime = mimeType?.lowercase(Locale.ROOT)?.trim().orEmpty()
    if (explicitNonVideoMimePrefixes.any { normalizedMime.startsWith(it) }) {
      return false
    }

    val ext = extractExtension(displayName)
    if (normalizedMime.startsWith("video/") || normalizedMime in knownVideoMimeTypes) {
      // If extension is present and clearly non-video like .nomedia or .jpg, guard against mislabeled files
      if (ext.isNotEmpty() && ext in setOf("jpg", "jpeg", "png", "webp", "gif", "txt", "nomedia", "srt", "ass", "vtt")) {
        return false
      }
      return true
    }

    // Some SAF providers report application/octet-stream or blank MIME for MKV/AVI/MOV
    if (normalizedMime.isEmpty() || normalizedMime == "application/octet-stream" || normalizedMime == "binary/octet-stream") {
      return ext in supportedExtensions
    }

    return false
  }

  fun extractExtension(displayName: String): String {
    val dotIndex = displayName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex >= displayName.length - 1) return ""
    return displayName.substring(dotIndex + 1).lowercase(Locale.ROOT)
  }

  fun extractFormatLabel(displayName: String, mimeType: String?): String {
    val ext = extractExtension(displayName)
    if (ext.isNotEmpty()) {
      return when (ext) {
        "3gpp" -> "3GP"
        "m2ts", "mts" -> "MTS"
        else -> ext.uppercase(Locale.ROOT)
      }
    }
    val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
    return when {
      mime.contains("mp4") -> "MP4"
      mime.contains("matroska") -> "MKV"
      mime.contains("quicktime") -> "MOV"
      mime.contains("msvideo") || mime.contains("avi") -> "AVI"
      mime.contains("3gp") -> "3GP"
      mime.contains("webm") -> "WEBM"
      else -> "VIDEO"
    }
  }

  fun formatDuration(durationMs: Long?): String {
    if (durationMs == null || durationMs < 0L) return "--:--"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
      bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
      bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
      bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
      else -> "$bytes B"
    }
  }

  fun sortAndFilterVideos(
    videos: List<VideoItem>,
    searchQuery: String,
    sortConfig: SortConfig,
  ): List<VideoItem> {
    val trimmedQuery = searchQuery.trim()
    val filtered = if (trimmedQuery.isEmpty()) {
      videos
    } else {
      videos.filter { video ->
        video.name.contains(trimmedQuery, ignoreCase = true) ||
          video.formatLabel.contains(trimmedQuery, ignoreCase = true)
      }
    }

    val comparator = when (sortConfig.field) {
      SortField.NAME -> compareBy<VideoItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortField.DATE -> compareBy<VideoItem> { it.lastModifiedMs }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortField.SIZE -> compareBy<VideoItem> { it.sizeBytes }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
      SortField.DURATION -> compareBy<VideoItem> { it.durationMs ?: -1L }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }

    return if (sortConfig.direction == SortDirection.ASCENDING) {
      filtered.sortedWith(comparator)
    } else {
      filtered.sortedWith(comparator.reversed())
    }
  }
}
