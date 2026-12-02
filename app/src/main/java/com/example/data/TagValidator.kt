package com.example.data

import com.example.model.TagItem
import java.util.Locale

sealed interface TagValidationResult {
  data class Valid(val cleanedName: String, val normalizedKey: String) : TagValidationResult
  data class Invalid(val errorMessage: String) : TagValidationResult
}

object TagValidator {
  const val MAX_TAG_LENGTH = 40

  private val illegalFilenameChars = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

  fun normalizeInput(raw: String): String {
    return raw.trim().replace(Regex("\\s+"), " ")
  }

  fun toCaseInsensitiveKey(cleanedName: String): String {
    return cleanedName.lowercase(Locale.ROOT)
  }

  fun validate(
    rawInput: String,
    existingTags: List<TagItem>,
    excludingTagId: String? = null,
  ): TagValidationResult {
    val cleaned = normalizeInput(rawInput)
    if (cleaned.isEmpty()) {
      return TagValidationResult.Invalid("Nama tag tidak boleh kosong.")
    }

    if (cleaned.length > MAX_TAG_LENGTH) {
      return TagValidationResult.Invalid("Nama tag maksimal $MAX_TAG_LENGTH karakter.")
    }

    if (cleaned == "." || cleaned == "..") {
      return TagValidationResult.Invalid("Nama tag tidak valid untuk nama file Android.")
    }

    val hasIllegalChar = cleaned.any { ch ->
      ch in illegalFilenameChars || ch.code < 32 || ch == '\u007F'
    }
    if (hasIllegalChar) {
      return TagValidationResult.Invalid(
        "Karakter / \\ : * ? \" < > | dan karakter kontrol tidak diizinkan."
      )
    }

    val normalizedKey = toCaseInsensitiveKey(cleaned)
    val isDuplicate = existingTags.any { existing ->
      existing.id != excludingTagId && toCaseInsensitiveKey(existing.name) == normalizedKey
    }
    if (isDuplicate) {
      return TagValidationResult.Invalid(
        "Nama tag \"$cleaned\" sudah ada. Gunakan nama tag yang berbeda."
      )
    }

    return TagValidationResult.Valid(cleanedName = cleaned, normalizedKey = normalizedKey)
  }
}
