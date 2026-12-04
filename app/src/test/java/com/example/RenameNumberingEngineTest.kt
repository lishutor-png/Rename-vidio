package com.example

import com.example.data.RenameNumberingEngine
import com.example.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameNumberingEngineTest {

  private fun video(
    id: String,
    name: String,
    parentDocId: String = "dir_root",
  ): VideoItem {
    val ext = name.substringAfterLast('.', "mp4").uppercase()
    return VideoItem(
      uriString = "content://auth/tree/root/document/$id",
      documentId = id,
      name = name,
      relativeFolder = "",
      mimeType = "video/$ext",
      formatLabel = ext,
      sizeBytes = 10_000L,
      durationMs = 5_000L,
      lastModifiedMs = 1_000L,
      parentDocumentId = parentDocId,
    )
  }

  @Test
  fun `single mp4 and mkv preserve original extensions and format TAG_001`() {
    val mp4Plan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Dokumentasi",
      selectedVideos = listOf(video("1", "VID_20260101.mp4")),
      allExistingFolderNames = emptyList(),
    )
    assertEquals(1, mp4Plan.size)
    assertEquals("Dokumentasi_001.mp4", mp4Plan.first().newName)

    val mkvPlan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Tutorial",
      selectedVideos = listOf(video("2", "Rekaman_Layar.MKV")),
      allExistingFolderNames = emptyList(),
    )
    assertEquals("Tutorial_001.MKV", mkvPlan.first().newName)
  }

  @Test
  fun `gap numbering fills smallest available safe number instead of count plus one`() {
    val existing = listOf(
      "Dokumentasi_001.mp4",
      "Dokumentasi_002.mp4",
      "Dokumentasi_004.mp4",
    )
    val plan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Dokumentasi",
      selectedVideos = listOf(
        video("a", "raw_a.mp4"),
        video("b", "raw_b.mov"),
      ),
      allExistingFolderNames = existing,
    )
    assertEquals(listOf("Dokumentasi_003.mp4", "Dokumentasi_005.mov"), plan.map { it.newName })
    assertEquals(listOf(3, 5), plan.map { it.allocatedNumber })
  }

  @Test
  fun `each tag maintains independent numbering sequence`() {
    val existing = listOf(
      "Dokumentasi_001.mp4",
      "Dokumentasi_002.mp4",
    )
    val plan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Praktik",
      selectedVideos = listOf(
        video("1", "latihan.mov"),
        video("2", "latihan_2.webm"),
      ),
      allExistingFolderNames = existing,
    )
    assertEquals(listOf("Praktik_001.mov", "Praktik_002.webm"), plan.map { it.newName })
  }

  @Test
  fun `numbers expand beyond 999 cleanly to 1000 and above`() {
    assertEquals("001", RenameNumberingEngine.formatSequenceNumber(1))
    assertEquals("099", RenameNumberingEngine.formatSequenceNumber(99))
    assertEquals("999", RenameNumberingEngine.formatSequenceNumber(999))
    assertEquals("1000", RenameNumberingEngine.formatSequenceNumber(1000))
    assertEquals("1234", RenameNumberingEngine.formatSequenceNumber(1234))

    val existing = (1..999).map { "Arsip_${RenameNumberingEngine.formatSequenceNumber(it)}.mp4" }
    val plan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Arsip",
      selectedVideos = listOf(video("1000", "new_clip.mp4")),
      allExistingFolderNames = existing,
    )
    assertEquals("Arsip_1000.mp4", plan.first().newName)
  }

  @Test
  fun `numbering respects local history and non-video sibling conflicts case insensitively`() {
    val siblingsByParent = mapOf(
      "dir_root" to setOf("tutorial_001.txt", "Tutorial_002.mp4"),
    )
    val historyNames = listOf("Tutorial_003.mkv")

    val plan = RenameNumberingEngine.buildPreviewPlan(
      tagName = "Tutorial",
      selectedVideos = listOf(video("1", "intro.mp4", "dir_root")),
      allExistingFolderNames = listOf("intro.mp4"),
      siblingNamesByParent = siblingsByParent,
      historyNewNamesForTag = historyNames,
    )

    assertEquals("Tutorial_004.mp4", plan.first().newName)
    assertTrue(RenameNumberingEngine.hasNameConflict("TUTORIAL_002.MP4", siblingsByParent["dir_root"]!!))
    assertFalse(RenameNumberingEngine.hasNameConflict("Tutorial_004.mp4", siblingsByParent["dir_root"]!!))
    assertNull(RenameNumberingEngine.extractUsedNumberForTag("OtherTag_001.mp4", "Tutorial"))
    assertEquals(12, RenameNumberingEngine.extractUsedNumberForTag("tutorial_012.avi", "Tutorial"))
  }

  @Test
  fun `episode number extraction handles standard separators leading zeros and 5 digit episodes`() {
    assertEquals(2, RenameNumberingEngine.extractEpisodeNumber("Episode_002.mp4"))
    assertEquals(5, RenameNumberingEngine.extractEpisodeNumber("Episode-005.mp4"))
    assertEquals(23, RenameNumberingEngine.extractEpisodeNumber("Episode 023.mp4"))
    assertEquals(1, RenameNumberingEngine.extractEpisodeNumber("Seri_1.mkv"))
    assertEquals(12345, RenameNumberingEngine.extractEpisodeNumber("Seri_12345.mp4"))
  }

  @Test
  fun `trailing episode regex safely parses multi-number filenames without PatternSyntaxException`() {
    val under = RenameNumberingEngine.inspectEpisodeNumber("Seri_2025_002.mp4")
    assertEquals(2, under.detectedNumber)
    assertTrue(under.isAmbiguous)

    val dash = RenameNumberingEngine.inspectEpisodeNumber("Clip-01-005.mkv")
    assertEquals(5, dash.detectedNumber)
    assertTrue(dash.isAmbiguous)

    val space = RenameNumberingEngine.inspectEpisodeNumber("Video 10 023 1080p.mp4")
    assertEquals(23, space.detectedNumber)
    assertTrue(space.isAmbiguous)
  }

  @Test
  fun `extensions and non-numbered names do not crash or misidentify extensions as episodes`() {
    assertNull(RenameNumberingEngine.extractEpisodeNumber("Video_Liburan.mp4"))
    assertNull(RenameNumberingEngine.extractEpisodeNumber("Rekaman.3gp"))
    assertNull(RenameNumberingEngine.extractEpisodeNumber("Movie_1080p_x264.mp4"))

    val missing = RenameNumberingEngine.inspectEpisodeNumber("Clip_Tanpa_Nomor.mkv")
    assertNull(missing.detectedNumber)
    assertFalse(missing.isAmbiguous)
  }

  @Test
  fun `bulk rename detects duplicate resolved episode numbers in same folder`() {
    val config = com.example.model.BulkRenameConfig(
      sourceTagId = null,
      basePrefix = "Seri",
      numberingStyle = com.example.model.NumberingStyle.KEEP_ORIGINAL_EPISODE,
      targetVideos = listOf(
        video("a", "Episode_002.mp4"),
        video("b", "Seri_2.mp4"),
      ),
    )
    val plan = RenameNumberingEngine.buildFlexibleBulkRenamePlan(config)
    assertTrue(plan.conflicts.any { it.contains("ganda", ignoreCase = true) })
  }
}
