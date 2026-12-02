package com.example

import com.example.data.VideoFormatValidator
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFormatValidatorTest {

  @Test
  fun `accepts supported video formats and MIME types`() {
    assertTrue(VideoFormatValidator.isSupportedVideoFile("clip.mp4", "video/mp4"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("movie.mkv", "video/x-matroska"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("camera.mov", "video/quicktime"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("archive.avi", "video/x-msvideo"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("mobile.3gp", "video/3gpp"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("web.webm", "video/webm"))
    assertTrue(VideoFormatValidator.isSupportedVideoFile("fallback.mkv", "application/octet-stream"))
  }

  @Test
  fun `rejects hidden files, hidden folders, and non-video files`() {
    assertTrue(VideoFormatValidator.isHiddenName(".thumbnails"))
    assertTrue(VideoFormatValidator.isHiddenName(".trash"))
    assertTrue(VideoFormatValidator.isHiddenName(".secret.mp4"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile(".hidden.mp4", "video/mp4"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile(".nomedia", "application/octet-stream"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile("photo.jpg", "image/jpeg"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile("song.mp3", "audio/mpeg"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile("notes.txt", "text/plain"))
    assertFalse(VideoFormatValidator.isSupportedVideoFile("poster.png", "video/mp4"))
  }

  @Test
  fun `formats duration and file size accurately`() {
    assertEquals("--:--", VideoFormatValidator.formatDuration(null))
    assertEquals("00:45", VideoFormatValidator.formatDuration(45_000L))
    assertEquals("04:05", VideoFormatValidator.formatDuration(245_000L))
    assertEquals("1:02:03", VideoFormatValidator.formatDuration(3_723_000L))

    assertEquals("0 B", VideoFormatValidator.formatFileSize(0L))
    assertEquals("512 B", VideoFormatValidator.formatFileSize(512L))
    assertEquals("2.5 MB", VideoFormatValidator.formatFileSize((2.5 * 1024 * 1024).toLong()))
  }

  @Test
  fun `search and sort by name, date, size, and duration work without modifying names`() {
    val videos = listOf(
      sampleVideo("1", "zebra.mp4", size = 100L, duration = 30_000L, mod = 1000L),
      sampleVideo("2", "alpha.mkv", size = 500L, duration = 10_000L, mod = 3000L),
      sampleVideo("3", "beta.mov", size = 250L, duration = 60_000L, mod = 2000L),
    )

    val byNameAsc = VideoFormatValidator.sortAndFilterVideos(
      videos,
      "",
      SortConfig(SortField.NAME, SortDirection.ASCENDING),
    )
    assertEquals(listOf("alpha.mkv", "beta.mov", "zebra.mp4"), byNameAsc.map { it.name })

    val bySizeDesc = VideoFormatValidator.sortAndFilterVideos(
      videos,
      "",
      SortConfig(SortField.SIZE, SortDirection.DESCENDING),
    )
    assertEquals(listOf("alpha.mkv", "beta.mov", "zebra.mp4"), bySizeDesc.map { it.name })

    val byDurationDesc = VideoFormatValidator.sortAndFilterVideos(
      videos,
      "",
      SortConfig(SortField.DURATION, SortDirection.DESCENDING),
    )
    assertEquals(listOf("beta.mov", "zebra.mp4", "alpha.mkv"), byDurationDesc.map { it.name })

    val byDateDesc = VideoFormatValidator.sortAndFilterVideos(
      videos,
      "",
      SortConfig(SortField.DATE, SortDirection.DESCENDING),
    )
    assertEquals(listOf("alpha.mkv", "beta.mov", "zebra.mp4"), byDateDesc.map { it.name })

    val filtered = VideoFormatValidator.sortAndFilterVideos(
      videos,
      "mkv",
      SortConfig(SortField.NAME, SortDirection.ASCENDING),
    )
    assertEquals(listOf("alpha.mkv"), filtered.map { it.name })
  }

  private fun sampleVideo(
    id: String,
    name: String,
    size: Long,
    duration: Long,
    mod: Long,
  ) = VideoItem(
    uriString = "content://test/$id",
    documentId = id,
    name = name,
    relativeFolder = "",
    mimeType = "video/mp4",
    formatLabel = VideoFormatValidator.extractFormatLabel(name, "video/mp4"),
    sizeBytes = size,
    durationMs = duration,
    lastModifiedMs = mod,
  )
}
