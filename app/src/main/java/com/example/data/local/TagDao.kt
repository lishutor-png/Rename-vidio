package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.model.TagBackupEntry
import kotlinx.coroutines.flow.Flow

data class TagUsageProjection(
  val tagId: String,
  val totalCount: Int,
  val inspectionCount: Int,
)

data class TagImportCounts(
  val importedNewCount: Int,
  val updatedExistingCount: Int,
  val skippedDuplicateCount: Int,
  val regeneratedIdCount: Int,
)

@Dao
interface TagDao {
  @Query("SELECT * FROM tags ORDER BY updatedAtMs DESC, name COLLATE NOCASE ASC")
  fun observeAllTags(): Flow<List<TagEntity>>

  @Query("SELECT * FROM tags ORDER BY updatedAtMs DESC, name COLLATE NOCASE ASC")
  suspend fun getAllTagsOnce(): List<TagEntity>

  @Query("SELECT * FROM tags WHERE id = :tagId LIMIT 1")
  suspend fun getTagById(tagId: String): TagEntity?

  @Query("SELECT * FROM tags WHERE normalizedName = :normalizedName LIMIT 1")
  suspend fun findByNormalizedName(normalizedName: String): TagEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTag(tag: TagEntity)

  @Update
  suspend fun updateTag(tag: TagEntity)

  @Query("DELETE FROM tags WHERE id = :tagId")
  suspend fun deleteTagById(tagId: String)

  @Query(
    "SELECT * FROM video_tag_assignments " +
      "ORDER BY manualOrderIndex ASC, assignedAtMs ASC, lastKnownFileName COLLATE NOCASE ASC"
  )
  fun observeAllAssignments(): Flow<List<VideoTagAssignmentEntity>>

  @Query(
    "SELECT tagId, COUNT(*) AS totalCount, " +
      "SUM(CASE WHEN needsInspection = 1 THEN 1 ELSE 0 END) AS inspectionCount " +
      "FROM video_tag_assignments GROUP BY tagId"
  )
  fun observeTagUsageCounts(): Flow<List<TagUsageProjection>>

  @Query("SELECT * FROM video_tag_assignments WHERE treeUriString = :treeUriString")
  suspend fun getAssignmentsForTree(treeUriString: String): List<VideoTagAssignmentEntity>

  @Query(
    "SELECT * FROM video_tag_assignments " +
      "WHERE treeUriString = :treeUriString AND tagId = :tagId " +
      "ORDER BY manualOrderIndex ASC, assignedAtMs ASC, lastKnownFileName COLLATE NOCASE ASC"
  )
  suspend fun getAssignmentsForTreeAndTag(
    treeUriString: String,
    tagId: String,
  ): List<VideoTagAssignmentEntity>

  @Query("SELECT * FROM video_tag_assignments WHERE videoUriString = :videoUriString LIMIT 1")
  suspend fun getAssignmentByUri(videoUriString: String): VideoTagAssignmentEntity?

  @Query(
    "SELECT MAX(manualOrderIndex) FROM video_tag_assignments " +
      "WHERE treeUriString = :treeUriString AND tagId = :tagId"
  )
  suspend fun getMaxManualOrderForTag(treeUriString: String, tagId: String): Int?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAssignments(assignments: List<VideoTagAssignmentEntity>)

  @Query("DELETE FROM video_tag_assignments WHERE videoUriString = :videoUriString")
  suspend fun deleteAssignmentByUri(videoUriString: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRenameHistory(entry: RenameHistoryEntity)

  @Query("SELECT * FROM rename_history ORDER BY timestampMs DESC")
  fun observeAllRenameHistory(): Flow<List<RenameHistoryEntity>>

  @Query("SELECT * FROM rename_history WHERE treeUriString = :treeUriString ORDER BY timestampMs DESC")
  suspend fun getRenameHistoryForTree(treeUriString: String): List<RenameHistoryEntity>

  @Query(
    "SELECT * FROM rename_history " +
      "WHERE treeUriString = :treeUriString AND tagId = :tagId AND status = 'SUCCESS' " +
      "ORDER BY timestampMs DESC"
  )
  suspend fun getSuccessfulRenameHistoryForTag(
    treeUriString: String,
    tagId: String,
  ): List<RenameHistoryEntity>

  @Transaction
  suspend fun updateManualOrderForTag(
    treeUriString: String,
    tagId: String,
    orderedInternalIds: List<String>,
  ) {
    val existing = getAssignmentsForTreeAndTag(treeUriString, tagId)
    if (existing.isEmpty()) return

    val positionByInternalId = orderedInternalIds
      .withIndex()
      .associate { (index, internalId) -> internalId to index }

    val orderedList = ArrayList<VideoTagAssignmentEntity>(existing.size)
    val unmatched = ArrayList<VideoTagAssignmentEntity>()

    existing.forEach { entity ->
      if (entity.internalId in positionByInternalId) {
        orderedList.add(entity)
      } else {
        unmatched.add(entity)
      }
    }

    val sortedMatched = orderedList.sortedBy { positionByInternalId[it.internalId] ?: Int.MAX_VALUE }
    val finalCombined = sortedMatched + unmatched
    val updated = finalCombined.mapIndexed { index, entity ->
      entity.copy(manualOrderIndex = index)
    }
    upsertAssignments(updated)
  }

  @Transaction
  suspend fun compactManualOrderForTag(
    treeUriString: String,
    tagId: String,
  ) {
    val remaining = getAssignmentsForTreeAndTag(treeUriString, tagId)
    if (remaining.isEmpty()) return
    val compacted = remaining.mapIndexed { index, entity ->
      entity.copy(manualOrderIndex = index)
    }
    upsertAssignments(compacted)
  }

  @Transaction
  suspend fun updateAssignmentAfterPhysicalRename(
    oldUriString: String,
    newUriString: String,
    newDocumentId: String,
    treeUriString: String,
    actualNewName: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
    tagId: String,
    assignedAtMs: Long,
    manualOrderIndexOverride: Int? = null,
    fallbackInternalId: String = "",
  ) {
    val previous = getAssignmentByUri(oldUriString)
    val preservedInternalId = previous?.internalId?.takeIf { it.isNotBlank() }
      ?: fallbackInternalId.takeIf { it.isNotBlank() }
      ?: java.util.UUID.randomUUID().toString()
    val resolvedOrderIndex = manualOrderIndexOverride
      ?: previous?.manualOrderIndex
      ?: ((getMaxManualOrderForTag(treeUriString, tagId) ?: -1) + 1)

    if (oldUriString != newUriString) {
      deleteAssignmentByUri(oldUriString)
    }
    upsertAssignments(
      listOf(
        VideoTagAssignmentEntity(
          videoUriString = newUriString,
          documentId = newDocumentId,
          treeUriString = treeUriString,
          lastKnownFileName = actualNewName,
          sizeBytes = sizeBytes,
          lastModifiedMs = lastModifiedMs,
          tagId = tagId,
          assignedAtMs = previous?.assignedAtMs ?: assignedAtMs,
          needsInspection = false,
          internalId = preservedInternalId,
          manualOrderIndex = resolvedOrderIndex,
        )
      )
    )
  }

  @Transaction
  suspend fun reconcileTreeAssignments(
    treeUriString: String,
    scannedByUri: Map<String, Pair<String, Long>>, // uri -> (fileName, lastModified)
    scannedByDocId: Map<String, String>, // documentId -> uri
  ) {
    val existing = getAssignmentsForTree(treeUriString)
    if (existing.isEmpty()) return

    val successHistoryByOldUri = getRenameHistoryForTree(treeUriString)
      .filter { it.status == "SUCCESS" && !it.newUriString.isNullOrBlank() }
      .associateBy { it.oldUriString }

    val updated = ArrayList<VideoTagAssignmentEntity>(existing.size)
    val urisToDelete = ArrayList<String>()

    for (assignment in existing) {
      val ensuredInternalId = assignment.internalId.ifBlank { java.util.UUID.randomUUID().toString() }
      val historyTargetUri = successHistoryByOldUri[assignment.videoUriString]?.newUriString
      val matchedUri = when {
        assignment.videoUriString in scannedByUri -> assignment.videoUriString
        assignment.documentId.isNotBlank() && assignment.documentId in scannedByDocId ->
          scannedByDocId[assignment.documentId]
        historyTargetUri != null && historyTargetUri in scannedByUri -> historyTargetUri
        else -> null
      }

      if (matchedUri != null) {
        val (currentName, currentMod) = scannedByUri[matchedUri]!!
        if (matchedUri != assignment.videoUriString) {
          urisToDelete.add(assignment.videoUriString)
        }
        updated.add(
          assignment.copy(
            videoUriString = matchedUri,
            lastKnownFileName = currentName,
            lastModifiedMs = currentMod,
            needsInspection = false,
            internalId = ensuredInternalId,
          )
        )
      } else {
        // File no longer found in latest scan: keep metadata intact and mark for inspection
        updated.add(
          assignment.copy(
            needsInspection = true,
            internalId = ensuredInternalId,
          )
        )
      }
    }

    urisToDelete.forEach { oldUri ->
      deleteAssignmentByUri(oldUri)
    }
    upsertAssignments(updated)
  }

  @Transaction
  suspend fun importTagsAtomic(
    entries: List<TagBackupEntry>,
    updateExisting: Boolean,
    nowMs: Long,
  ): TagImportCounts {
    var importedNewCount = 0
    var updatedExistingCount = 0
    var skippedDuplicateCount = 0
    var regeneratedIdCount = 0

    for (entry in entries) {
      val existingByName = findByNormalizedName(entry.normalizedName)
      if (existingByName != null) {
        if (!updateExisting) {
          skippedDuplicateCount++
        } else {
          // Use @Update (never REPLACE) so existing video_tag_assignments FK links stay intact
          updateTag(
            existingByName.copy(
              name = entry.name,
              normalizedName = entry.normalizedName,
              createdAtMs = minOf(existingByName.createdAtMs, entry.createdAtMs),
              updatedAtMs = maxOf(entry.updatedAtMs, nowMs),
            )
          )
          updatedExistingCount++
        }
      } else {
        var resolvedId = entry.id.trim()
        if (resolvedId.isBlank() || getTagById(resolvedId) != null) {
          var candidate = java.util.UUID.randomUUID().toString()
          while (getTagById(candidate) != null) {
            candidate = java.util.UUID.randomUUID().toString()
          }
          resolvedId = candidate
          regeneratedIdCount++
        }
        insertTag(
          TagEntity(
            id = resolvedId,
            name = entry.name,
            normalizedName = entry.normalizedName,
            createdAtMs = entry.createdAtMs,
            updatedAtMs = entry.updatedAtMs,
          )
        )
        importedNewCount++
      }
    }

    return TagImportCounts(
      importedNewCount = importedNewCount,
      updatedExistingCount = updatedExistingCount,
      skippedDuplicateCount = skippedDuplicateCount,
      regeneratedIdCount = regeneratedIdCount,
    )
  }
}
