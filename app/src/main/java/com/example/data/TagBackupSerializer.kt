package com.example.data

import com.example.model.TagBackupEntry
import com.example.model.TagItem
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

sealed interface TagBackupParseResult {
  data class Success(
    val schemaVersion: Int,
    val exportedAtMs: Long?,
    val entries: List<TagBackupEntry>,
  ) : TagBackupParseResult

  data class Error(val message: String) : TagBackupParseResult
}

object TagBackupSerializer {
  const val CURRENT_SCHEMA_VERSION = 1
  const val BACKUP_TYPE = "lish_name_vidio_tags"
  const val APP_NAME = "Lish Name Vidio"

  fun encodeTagsToJson(
    tags: List<TagItem>,
    exportedAtMs: Long = System.currentTimeMillis(),
  ): String {
    val tagsArray = JSONArray()
    tags.forEach { tag ->
      val cleanedName = TagValidator.normalizeInput(tag.name)
      val normalizedName = cleanedName.lowercase(Locale.ROOT)
      tagsArray.put(
        JSONObject().apply {
          put("id", tag.id)
          put("name", cleanedName)
          put("normalizedName", normalizedName)
          put("createdAtMs", tag.createdAtMs)
          put("updatedAtMs", tag.updatedAtMs)
        }
      )
    }

    val root = JSONObject().apply {
      put("schemaVersion", CURRENT_SCHEMA_VERSION)
      put("backupType", BACKUP_TYPE)
      put("appName", APP_NAME)
      put("exportedAtMs", exportedAtMs)
      put("scopeNote", "tag_only")
      put("tagCount", tags.size)
      put("tags", tagsArray)
    }
    return root.toString(2)
  }

  fun parseAndValidate(
    rawJson: String,
    fallbackNowMs: Long = System.currentTimeMillis(),
  ): TagBackupParseResult {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) {
      return TagBackupParseResult.Error("File JSON kosong dan tidak berisi data tag.")
    }

    val root = try {
      JSONObject(trimmed)
    } catch (e: JSONException) {
      return TagBackupParseResult.Error(
        "Format file bukan JSON yang valid (${e.message ?: "kesalahan sintaks"})."
      )
    }

    if (root.has("backupType")) {
      val type = root.optString("backupType", "").trim()
      if (type != BACKUP_TYPE) {
        return TagBackupParseResult.Error(
          "File ini bukan backup tag Lish Name Vidio (backupType=\"$type\")."
        )
      }
    }

    if (!root.has("schemaVersion")) {
      return TagBackupParseResult.Error(
        "Field wajib \"schemaVersion\" tidak ditemukan di file backup."
      )
    }
    val schemaVersion = root.optInt("schemaVersion", -1)
    if (schemaVersion != CURRENT_SCHEMA_VERSION) {
      return TagBackupParseResult.Error(
        "Versi skema backup ($schemaVersion) tidak didukung. Versi yang didukung: $CURRENT_SCHEMA_VERSION."
      )
    }

    val tagsArray = root.optJSONArray("tags")
      ?: return TagBackupParseResult.Error("Struktur JSON tidak valid: array \"tags\" tidak ditemukan.")

    val exportedAtMs = if (root.has("exportedAtMs") && !root.isNull("exportedAtMs")) {
      root.optLong("exportedAtMs", 0L).takeIf { it > 0L }
    } else {
      null
    }

    val entries = ArrayList<TagBackupEntry>(tagsArray.length())
    val seenNormalizedInFile = HashSet<String>()

    for (index in 0 until tagsArray.length()) {
      val obj = tagsArray.optJSONObject(index)
        ?: return TagBackupParseResult.Error(
          "Entri tag ke-${index + 1} bukan objek JSON yang valid."
        )

      if (!obj.has("name") || obj.isNull("name")) {
        return TagBackupParseResult.Error(
          "Entri tag ke-${index + 1} tidak memiliki field \"name\"."
        )
      }
      val rawName = obj.optString("name", "")
      val validated = when (val check = TagValidator.validate(rawName, emptyList())) {
        is TagValidationResult.Invalid -> {
          return TagBackupParseResult.Error(
            "Tag ke-${index + 1} tidak valid: ${check.errorMessage}"
          )
        }
        is TagValidationResult.Valid -> check
      }

      if (!seenNormalizedInFile.add(validated.normalizedKey)) {
        return TagBackupParseResult.Error(
          "File backup mengandung nama tag duplikat: \"${validated.cleanedName}\"."
        )
      }

      val rawId = obj.optString("id", "").trim()
      val createdAt = obj.optLong("createdAtMs", fallbackNowMs).takeIf { it > 0L } ?: fallbackNowMs
      val updatedAt = obj.optLong("updatedAtMs", createdAt).takeIf { it > 0L } ?: createdAt

      entries.add(
        TagBackupEntry(
          id = rawId,
          name = validated.cleanedName,
          normalizedName = validated.normalizedKey,
          createdAtMs = createdAt,
          updatedAtMs = maxOf(createdAt, updatedAt),
        )
      )
    }

    if (entries.isEmpty()) {
      return TagBackupParseResult.Error("File backup valid tetapi tidak berisi tag apa pun (0 tag).")
    }

    return TagBackupParseResult.Success(
      schemaVersion = schemaVersion,
      exportedAtMs = exportedAtMs,
      entries = entries,
    )
  }
}
