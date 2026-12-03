package com.example.data

import com.example.data.local.RenameHistoryEntity
import com.example.data.local.TagDao
import com.example.data.local.TagEntity
import com.example.data.local.VideoTagAssignmentEntity
import com.example.model.RenameHistoryItem
import com.example.model.RenameHistoryStatus
import com.example.model.TagBackupDuplicatePolicy
import com.example.model.TagBackupEntry
import com.example.model.TagImportPreview
import com.example.model.TagImportResult
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.model.VideoTagAssignment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

sealed interface TagMutationResult {
  data class Success(val tag: TagItem) : TagMutationResult
  data class ValidationError(val message: String) : TagMutationResult
}

interface TagStore {
  val tagsFlow: Flow<List<TagItem>>
  val assignmentsFlow: Flow<List<VideoTagAssignment>>
  val renameHistoryFlow: Flow<List<RenameHistoryItem>>
  suspend fun createTag(rawName: String): TagMutationResult
  suspend fun renameTag(tagId: String, rawNewName: String): TagMutationResult
  suspend fun deleteTag(tagId: String)
  suspend fun assignTagToVideos(tagId: String, treeUriString: String, videos: List<VideoItem>)
  suspend fun removeTagFromVideo(videoUriString: String)
  suspend fun reconcileScannedFolder(treeUriString: String, scannedVideos: List<VideoItem>)
  suspend fun getSuccessfulRenameHistoryForTag(treeUriString: String, tagId: String): List<RenameHistoryItem>
  suspend fun updateAssignmentAfterPhysicalRename(
    oldUriString: String,
    newUriString: String,
    newDocumentId: String,
    treeUriString: String,
    actualNewName: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
    tagId: String,
    manualOrderIndexOverride: Int? = null,
    fallbackInternalId: String = "",
  )
  suspend fun saveManualOrderForTag(
    treeUriString: String,
    tagId: String,
    orderedInternalIds: List<String>,
  )
  suspend fun removeDeletedVideoMetadata(
    treeUriString: String,
    videoUriString: String,
    affectedTagId: String?,
  ) {}
  suspend fun recordRenameHistory(
    oldName: String,
    newName: String,
    oldUriString: String,
    newUriString: String?,
    documentId: String,
    newDocumentId: String?,
    treeUriString: String,
    tagId: String,
    tagName: String,
    status: RenameHistoryStatus,
    errorMessage: String? = null,
  )
  suspend fun getAllTagsSnapshot(): List<TagItem> = emptyList()
  suspend fun previewTagImport(
    fileName: String,
    schemaVersion: Int,
    exportedAtMs: Long?,
    entries: List<TagBackupEntry>,
  ): TagImportPreview = TagImportPreview(
    fileName = fileName,
    schemaVersion = schemaVersion,
    exportedAtMs = exportedAtMs,
    entries = entries,
    newTagCount = entries.size,
    duplicateNameCount = 0,
    idCollisionCount = 0,
    duplicateNamesSample = emptyList(),
  )
  suspend fun executeTagImport(
    entries: List<TagBackupEntry>,
    policy: TagBackupDuplicatePolicy,
  ): TagImportResult = TagImportResult(
    importedNewCount = 0,
    updatedExistingCount = 0,
    skippedDuplicateCount = 0,
    regeneratedIdCount = 0,
  )
}

class RoomTagRepository(
  private val tagDao: TagDao,
  private val clock: () -> Long = { System.currentTimeMillis() },
) : TagStore {

  override val tagsFlow: Flow<List<TagItem>> = combine(
    tagDao.observeAllTags(),
    tagDao.observeTagUsageCounts(),
  ) { entities, usageCounts ->
    val countMap = usageCounts.associateBy { it.tagId }
    entities.map { entity ->
      val usage = countMap[entity.id]
      TagItem(
        id = entity.id,
        name = entity.name,
        createdAtMs = entity.createdAtMs,
        updatedAtMs = entity.updatedAtMs,
        assignedVideoCount = usage?.totalCount ?: 0,
        needsInspectionCount = usage?.inspectionCount ?: 0,
      )
    }
  }

  override val assignmentsFlow: Flow<List<VideoTagAssignment>> =
    tagDao.observeAllAssignments().map { list ->
      list.map { entity ->
        VideoTagAssignment(
          videoUriString = entity.videoUriString,
          documentId = entity.documentId,
          treeUriString = entity.treeUriString,
          lastKnownFileName = entity.lastKnownFileName,
          sizeBytes = entity.sizeBytes,
          lastModifiedMs = entity.lastModifiedMs,
          tagId = entity.tagId,
          assignedAtMs = entity.assignedAtMs,
          needsInspection = entity.needsInspection,
          internalId = entity.internalId.ifBlank { entity.documentId.ifBlank { entity.videoUriString } },
          manualOrderIndex = entity.manualOrderIndex,
        )
      }
    }

  override val renameHistoryFlow: Flow<List<RenameHistoryItem>> =
    tagDao.observeAllRenameHistory().map { list ->
      list.map { it.toDomainModel() }
    }

  override suspend fun createTag(rawName: String): TagMutationResult {
    val existing = tagDao.getAllTagsOnce().map {
      TagItem(it.id, it.name, it.createdAtMs, it.updatedAtMs)
    }
    return when (val check = TagValidator.validate(rawName, existing)) {
      is TagValidationResult.Invalid -> TagMutationResult.ValidationError(check.errorMessage)
      is TagValidationResult.Valid -> {
        val now = clock()
        val entity = TagEntity(
          id = UUID.randomUUID().toString(),
          name = check.cleanedName,
          normalizedName = check.normalizedKey,
          createdAtMs = now,
          updatedAtMs = now,
        )
        tagDao.insertTag(entity)
        TagMutationResult.Success(
          TagItem(
            id = entity.id,
            name = entity.name,
            createdAtMs = entity.createdAtMs,
            updatedAtMs = entity.updatedAtMs,
          )
        )
      }
    }
  }

  override suspend fun renameTag(tagId: String, rawNewName: String): TagMutationResult {
    val current = tagDao.getTagById(tagId)
      ?: return TagMutationResult.ValidationError("Tag tidak ditemukan.")
    val existing = tagDao.getAllTagsOnce().map {
      TagItem(it.id, it.name, it.createdAtMs, it.updatedAtMs)
    }
    return when (val check = TagValidator.validate(rawNewName, existing, excludingTagId = tagId)) {
      is TagValidationResult.Invalid -> TagMutationResult.ValidationError(check.errorMessage)
      is TagValidationResult.Valid -> {
        val now = clock()
        val updated = current.copy(
          name = check.cleanedName,
          normalizedName = check.normalizedKey,
          updatedAtMs = now,
        )
        tagDao.updateTag(updated)
        TagMutationResult.Success(
          TagItem(
            id = updated.id,
            name = updated.name,
            createdAtMs = updated.createdAtMs,
            updatedAtMs = updated.updatedAtMs,
          )
        )
      }
    }
  }

  override suspend fun deleteTag(tagId: String) {
    tagDao.deleteTagById(tagId)
  }

  override suspend fun assignTagToVideos(
    tagId: String,
    treeUriString: String,
    videos: List<VideoItem>,
  ) {
    if (videos.isEmpty()) return
    val tag = tagDao.getTagById(tagId) ?: return
    val now = clock()
    val existingByUri = tagDao.getAssignmentsForTree(treeUriString).associateBy { it.videoUriString }
    var nextOrder = (tagDao.getMaxManualOrderForTag(treeUriString, tagId) ?: -1) + 1

    val entities = videos.map { video ->
      val prev = existingByUri[video.uriString]
      val stableInternalId = prev?.internalId?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString()
      val orderIndex = if (prev != null && prev.tagId == tag.id) {
        prev.manualOrderIndex
      } else {
        nextOrder++
      }

      VideoTagAssignmentEntity(
        videoUriString = video.uriString,
        documentId = video.documentId,
        treeUriString = treeUriString,
        lastKnownFileName = video.name,
        sizeBytes = video.sizeBytes,
        lastModifiedMs = video.lastModifiedMs,
        tagId = tag.id,
        assignedAtMs = prev?.assignedAtMs ?: now,
        needsInspection = false,
        internalId = stableInternalId,
        manualOrderIndex = orderIndex,
      )
    }
    tagDao.upsertAssignments(entities)
  }

  override suspend fun removeTagFromVideo(videoUriString: String) {
    tagDao.deleteAssignmentByUri(videoUriString)
  }

  override suspend fun reconcileScannedFolder(
    treeUriString: String,
    scannedVideos: List<VideoItem>,
  ) {
    val byUri = scannedVideos.associate { it.uriString to (it.name to it.lastModifiedMs) }
    val byDocId = scannedVideos
      .filter { it.documentId.isNotBlank() }
      .associate { it.documentId to it.uriString }
    tagDao.reconcileTreeAssignments(
      treeUriString = treeUriString,
      scannedByUri = byUri,
      scannedByDocId = byDocId,
    )
  }

  override suspend fun getSuccessfulRenameHistoryForTag(
    treeUriString: String,
    tagId: String,
  ): List<RenameHistoryItem> {
    return tagDao.getSuccessfulRenameHistoryForTag(treeUriString, tagId)
      .map { it.toDomainModel() }
  }

  override suspend fun updateAssignmentAfterPhysicalRename(
    oldUriString: String,
    newUriString: String,
    newDocumentId: String,
    treeUriString: String,
    actualNewName: String,
    sizeBytes: Long,
    lastModifiedMs: Long,
    tagId: String,
    manualOrderIndexOverride: Int?,
    fallbackInternalId: String,
  ) {
    if (tagDao.getTagById(tagId) == null) return
    tagDao.updateAssignmentAfterPhysicalRename(
      oldUriString = oldUriString,
      newUriString = newUriString,
      newDocumentId = newDocumentId,
      treeUriString = treeUriString,
      actualNewName = actualNewName,
      sizeBytes = sizeBytes,
      lastModifiedMs = lastModifiedMs,
      tagId = tagId,
      assignedAtMs = clock(),
      manualOrderIndexOverride = manualOrderIndexOverride,
      fallbackInternalId = fallbackInternalId,
    )
  }

  override suspend fun saveManualOrderForTag(
    treeUriString: String,
    tagId: String,
    orderedInternalIds: List<String>,
  ) {
    tagDao.updateManualOrderForTag(
      treeUriString = treeUriString,
      tagId = tagId,
      orderedInternalIds = orderedInternalIds,
    )
  }

  override suspend fun removeDeletedVideoMetadata(
    treeUriString: String,
    videoUriString: String,
    affectedTagId: String?,
  ) {
    tagDao.deleteAssignmentByUri(videoUriString)
    if (!affectedTagId.isNullOrBlank()) {
      tagDao.compactManualOrderForTag(treeUriString, affectedTagId)
    }
  }

  override suspend fun recordRenameHistory(
    oldName: String,
    newName: String,
    oldUriString: String,
    newUriString: String?,
    documentId: String,
    newDocumentId: String?,
    treeUriString: String,
    tagId: String,
    tagName: String,
    status: RenameHistoryStatus,
    errorMessage: String?,
  ) {
    tagDao.insertRenameHistory(
      RenameHistoryEntity(
        id = UUID.randomUUID().toString(),
        oldName = oldName,
        newName = newName,
        oldUriString = oldUriString,
        newUriString = newUriString,
        documentId = documentId,
        newDocumentId = newDocumentId,
        treeUriString = treeUriString,
        tagId = tagId,
        tagName = tagName,
        timestampMs = clock(),
        status = status.name,
        errorMessage = errorMessage,
      )
    )
  }

  private fun RenameHistoryEntity.toDomainModel(): RenameHistoryItem {
    val parsedStatus = runCatching { RenameHistoryStatus.valueOf(status) }
      .getOrDefault(RenameHistoryStatus.FAILED)
    return RenameHistoryItem(
      id = id,
      oldName = oldName,
      newName = newName,
      oldUriString = oldUriString,
      newUriString = newUriString,
      documentId = documentId,
      newDocumentId = newDocumentId,
      treeUriString = treeUriString,
      tagId = tagId,
      tagName = tagName,
      timestampMs = timestampMs,
      status = parsedStatus,
      errorMessage = errorMessage,
    )
  }

  override suspend fun getAllTagsSnapshot(): List<TagItem> {
    return tagDao.getAllTagsOnce().map { entity ->
      TagItem(
        id = entity.id,
        name = entity.name,
        createdAtMs = entity.createdAtMs,
        updatedAtMs = entity.updatedAtMs,
      )
    }
  }

  override suspend fun previewTagImport(
    fileName: String,
    schemaVersion: Int,
    exportedAtMs: Long?,
    entries: List<TagBackupEntry>,
  ): TagImportPreview {
    val existing = tagDao.getAllTagsOnce()
    val byNormalizedName = existing.associateBy { it.normalizedName }
    val byId = existing.associateBy { it.id }

    var newCount = 0
    var duplicateCount = 0
    var idCollisionCount = 0
    val duplicateNames = ArrayList<String>()

    for (entry in entries) {
      val nameMatch = byNormalizedName[entry.normalizedName]
      if (nameMatch != null) {
        duplicateCount++
        if (duplicateNames.size < 6) {
          duplicateNames.add(entry.name)
        }
      } else {
        newCount++
        if (entry.id.isNotBlank() && byId.containsKey(entry.id)) {
          idCollisionCount++
        }
      }
    }

    return TagImportPreview(
      fileName = fileName,
      schemaVersion = schemaVersion,
      exportedAtMs = exportedAtMs,
      entries = entries,
      newTagCount = newCount,
      duplicateNameCount = duplicateCount,
      idCollisionCount = idCollisionCount,
      duplicateNamesSample = duplicateNames,
    )
  }

  override suspend fun executeTagImport(
    entries: List<TagBackupEntry>,
    policy: TagBackupDuplicatePolicy,
  ): TagImportResult {
    val counts = tagDao.importTagsAtomic(
      entries = entries,
      updateExisting = policy == TagBackupDuplicatePolicy.UPDATE_EXISTING,
      nowMs = clock(),
    )
    return TagImportResult(
      importedNewCount = counts.importedNewCount,
      updatedExistingCount = counts.updatedExistingCount,
      skippedDuplicateCount = counts.skippedDuplicateCount,
      regeneratedIdCount = counts.regeneratedIdCount,
    )
  }
}
