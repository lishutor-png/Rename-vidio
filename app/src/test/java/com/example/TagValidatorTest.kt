package com.example

import com.example.data.TagValidationResult
import com.example.data.TagValidator
import com.example.model.TagItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagValidatorTest {

  private val sampleExisting = listOf(
    TagItem(id = "id-1", name = "Liburan", createdAtMs = 100L, updatedAtMs = 100L),
    TagItem(id = "id-2", name = "Kuliah", createdAtMs = 200L, updatedAtMs = 200L),
  )

  @Test
  fun `rejects empty and whitespace-only tag names`() {
    assertTrue(TagValidator.validate("", sampleExisting) is TagValidationResult.Invalid)
    assertTrue(TagValidator.validate("   \t  ", sampleExisting) is TagValidationResult.Invalid)
  }

  @Test
  fun `trims leading and trailing whitespace`() {
    val result = TagValidator.validate("   Vlog   Gunung   ", sampleExisting)
    assertTrue(result is TagValidationResult.Valid)
    assertEquals("Vlog Gunung", (result as TagValidationResult.Valid).cleanedName)
  }

  @Test
  fun `rejects case-insensitive duplicates`() {
    assertTrue(TagValidator.validate("liburan", sampleExisting) is TagValidationResult.Invalid)
    assertTrue(TagValidator.validate("  LIBURAN ", sampleExisting) is TagValidationResult.Invalid)
    assertTrue(TagValidator.validate("kUlIaH", sampleExisting) is TagValidationResult.Invalid)
  }

  @Test
  fun `allows renaming a tag to different casing of itself while blocking other duplicates`() {
    val selfRename = TagValidator.validate("liburan", sampleExisting, excludingTagId = "id-1")
    assertTrue(selfRename is TagValidationResult.Valid)
    assertEquals("liburan", (selfRename as TagValidationResult.Valid).cleanedName)

    val conflictWithOther = TagValidator.validate("KULIAH", sampleExisting, excludingTagId = "id-1")
    assertTrue(conflictWithOther is TagValidationResult.Invalid)
  }

  @Test
  fun `rejects illegal Android filename characters and excessive length`() {
    val illegalSamples = listOf(
      "tag/slash",
      "tag\\backslash",
      "tag:colon",
      "tag*star",
      "tag?query",
      "tag\"quote",
      "tag<lt",
      "tag>gt",
      "tag|pipe",
      "tag\u0000ctrl",
      ".",
      "..",
    )
    illegalSamples.forEach { sample ->
      val result = TagValidator.validate(sample, emptyList())
      assertTrue("Expected invalid for $sample", result is TagValidationResult.Invalid)
    }

    val tooLong = "a".repeat(TagValidator.MAX_TAG_LENGTH + 1)
    assertTrue(TagValidator.validate(tooLong, emptyList()) is TagValidationResult.Invalid)

    val exactMax = "a".repeat(TagValidator.MAX_TAG_LENGTH)
    assertTrue(TagValidator.validate(exactMax, emptyList()) is TagValidationResult.Valid)
  }
}
