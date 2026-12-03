package com.example.data

import android.net.Uri
import com.example.model.RenameHistoryStatus
import com.example.model.RenumberBatchItemResult
import com.example.model.RenumberFlowState
import com.example.model.RenumberRecoveryEntry
import com.example.model.SequentialRenumberPreviewItem
import com.example.model.TagItem
import com.example.model.VideoItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TwoStageRenumberOutcome(
  val flowState: RenumberFlowState,
  val updatedVideosByOriginalUri: Map<String, VideoItem>,
)

class TwoStageRenumberCoordinator(
  private val videoScanner: VideoScanner,
  private val tagStore: TagStore,
  private val thumbnailLoader: VideoThumbnailLoader,
  private val preferencesStore: PreferencesStore,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  private data class StageARecord(
    val preview: SequentialRenumberPreviewItem,
    val originalVideo: VideoItem,
    val tempUriString: String,
    val tempDocId: String,
    val tempLastModifiedMs: Long,
  )

  suspend fun execute(
    treeUri: Uri,
    treeUriString: String,
    folderDisplayName: String,
    tag: TagItem,
    planItems: List<SequentialRenumberPreviewItem>,
    persistManualOrderFromPlan: Boolean = true,
    onProgress: (stageLabel: String, currentIndex: Int, totalCount: Int, currentFileName: String) -> Unit,
  ): TwoStageRenumberOutcome {
    val changedItems = planItems.filter { it.hasChange }
    val updatedByOldUri = LinkedHashMap<String, VideoItem>()

    if (changedItems.isEmpty()) {
      val orderedIds = planItems.mapNotNull { it.video.internalVideoId?.takeIf(String::isNotBlank) }
      if (orderedIds.isNotEmpty()) {
        tagStore.saveManualOrderForTag(treeUriString, tag.id, orderedIds)
      }
      val skippedResults = planItems.map { item ->
        RenumberBatchItemResult(
          originalName = item.oldName,
          targetNewName = item.newName,
          actualPhysicalName = item.oldName,
          oldNumber = item.oldNumber,
          newNumber = item.newNumber,
          succeeded = true,
        )
      }
      return TwoStageRenumberOutcome(
        flowState = RenumberFlowState.Completed(
          tagName = tag.name,
          results = skippedResults,
          recoveryEntries = emptyList(),
          successCount = 0,
          failedCount = 0,
          recoveredCount = 0,
          unrecoveredTempCount = 0,
        ),
        updatedVideosByOriginalUri = emptyMap(),
      )
    }

    // 1. Pre-validation: verify write permission and live SAF availability for all involved files
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      return TwoStageRenumberOutcome(
        flowState = RenumberFlowState.WritePermissionRequired(
          folderDisplayName = folderDisplayName,
          reason = "Izin tulis SAF untuk folder \"$folderDisplayName\" tidak tersedia. Pilih ulang folder untuk menerapkan urutan fisik.",
        ),
        updatedVideosByOriginalUri = emptyMap(),
      )
    }

    val verifiedParents = LinkedHashSet<String>()
    for (item in planItems) {
      val ext = RenameNumberingEngine.extractOriginalExtensionWithDot(item.video.name)
      if (ext.isBlank()) {
        return TwoStageRenumberOutcome(
          flowState = RenumberFlowState.ConflictDetected(
            tagName = tag.name,
            reasons = listOf("File \"${item.oldName}\" tidak memiliki ekstensi file yang valid."),
          ),
          updatedVideosByOriginalUri = emptyMap(),
        )
      }
      when (val check = videoScanner.verifyDocumentForRename(treeUri, item.video)) {
        is SafDocumentCheckResult.Ready -> {
          if (check.resolvedParentId.isNotBlank()) {
            verifiedParents.add(check.resolvedParentId)
          }
        }
        is SafDocumentCheckResult.Failed -> {
          if (check.reason == SafRenameFailureReason.WRITE_PERMISSION_DENIED) {
            return TwoStageRenumberOutcome(
              flowState = RenumberFlowState.WritePermissionRequired(
                folderDisplayName = folderDisplayName,
                reason = check.message,
              ),
              updatedVideosByOriginalUri = emptyMap(),
            )
          }
          return TwoStageRenumberOutcome(
            flowState = RenumberFlowState.ConflictDetected(
              tagName = tag.name,
              reasons = listOf(check.message),
            ),
            updatedVideosByOriginalUri = emptyMap(),
          )
        }
      }
    }

    // Re-verify sibling name conflicts right before Stage A directly against supplied planItems
    val liveSiblingsByParent = HashMap<String, List<Pair<String, String>>>()
    for (parentId in verifiedParents) {
      liveSiblingsByParent[parentId] = videoScanner.querySiblingDocumentsWithIds(treeUri, parentId)
    }
    val participatingDocIds = planItems.mapNotNullTo(HashSet()) { it.video.documentId.takeIf(String::isNotBlank) }
    val participatingNamesLower = planItems.mapTo(HashSet()) { it.video.name.lowercase() }
    val liveConflicts = ArrayList<String>()
    val seenTargetLowerByParent = HashMap<String, MutableSet<String>>()
    val reservedTempLowerByParent = HashMap<String, MutableSet<String>>()

    val activeItems = planItems.map { item ->
      val parentKey = item.video.parentDocumentId
      val liveSiblings = liveSiblingsByParent[parentKey].orEmpty()
      val seenTargets = seenTargetLowerByParent.getOrPut(parentKey) { HashSet() }
      if (!seenTargets.add(item.newName.lowercase())) {
        liveConflicts.add("Konflik nama ganda dalam batch untuk \"${item.newName}\".")
      }
      if (item.hasChange) {
        val externalConflict = liveSiblings.firstOrNull { (siblingDocId, siblingName) ->
          val isParticipating = if (siblingDocId.isNotBlank() && participatingDocIds.isNotEmpty()) {
            siblingDocId in participatingDocIds
          } else {
            siblingName.lowercase() in participatingNamesLower
          }
          !isParticipating && siblingName.equals(item.newName, ignoreCase = true)
        }
        if (externalConflict != null) {
          liveConflicts.add(
            "Konflik nama: \"${item.newName}\" sudah digunakan oleh file lain di folder (${externalConflict.second})."
          )
        }
      }

      val usedTempLower = reservedTempLowerByParent.getOrPut(parentKey) {
        liveSiblings.mapTo(HashSet()) { it.second.lowercase() }.apply {
          addAll(participatingNamesLower)
        }
      }
      var safeTempName = item.tempName
      if (safeTempName.lowercase() in usedTempLower || safeTempName.equals(item.newName, ignoreCase = true)) {
        val ext = RenameNumberingEngine.extractOriginalExtensionWithDot(item.video.name)
        var attempt = 1
        while (true) {
          val candidate = "${RenameNumberingEngine.TEMP_RENUMBER_PREFIX}safe_${item.newNumber}_$attempt$ext"
          val lower = candidate.lowercase()
          if (lower !in usedTempLower && !lower.equals(item.newName, ignoreCase = true)) {
            safeTempName = candidate
            break
          }
          attempt++
        }
      }
      usedTempLower.add(safeTempName.lowercase())
      if (safeTempName == item.tempName) item else item.copy(tempName = safeTempName)
    }

    if (liveConflicts.isNotEmpty()) {
      return TwoStageRenumberOutcome(
        flowState = RenumberFlowState.ConflictDetected(
          tagName = tag.name,
          reasons = liveConflicts,
        ),
        updatedVideosByOriginalUri = emptyMap(),
      )
    }
    val activeChangedItems = activeItems.filter { it.hasChange }
    val stageARecords = ArrayList<StageARecord>(activeChangedItems.size)
    val resultsByOldUri = LinkedHashMap<String, RenumberBatchItemResult>()

    // Unchanged items keep their verified identity
    activeItems.filterNot { it.hasChange }.forEach { unchanged ->
      resultsByOldUri[unchanged.video.uriString] = RenumberBatchItemResult(
        originalName = unchanged.oldName,
        targetNewName = unchanged.newName,
        actualPhysicalName = unchanged.oldName,
        oldNumber = unchanged.oldNumber,
        newNumber = unchanged.newNumber,
        succeeded = true,
      )
    }

    // 2. TAHAP A: Rename all changing files to unique temporary names
    for ((index, preview) in activeChangedItems.withIndex()) {
      onProgress(
        "Tahap 1/2: Menyiapkan nama sementara",
        index + 1,
        activeChangedItems.size,
        preview.oldName,
      )

      when (val tempResult = videoScanner.renameVideoDocument(treeUri, preview.video, preview.tempName)) {
        is SafRenameResult.Success -> {
          withContext(ioDispatcher) {
            thumbnailLoader.migrateThumbnailCache(
              oldUriString = preview.video.uriString,
              newUriString = tempResult.newUriString,
              sizeBytes = preview.video.sizeBytes,
              oldLastModifiedMs = preview.video.lastModifiedMs,
              newLastModifiedMs = tempResult.actualLastModifiedMs,
            )
          }
          val tempVideo = preview.video.copy(
            uriString = tempResult.newUriString,
            documentId = tempResult.newDocumentId,
            name = tempResult.actualNewName,
            lastModifiedMs = tempResult.actualLastModifiedMs,
          )
          updatedByOldUri[preview.video.uriString] = tempVideo
          stageARecords.add(
            StageARecord(
              preview = preview,
              originalVideo = preview.video,
              tempUriString = tempResult.newUriString,
              tempDocId = tempResult.newDocumentId,
              tempLastModifiedMs = tempResult.actualLastModifiedMs,
            )
          )
        }
        is SafRenameResult.Failed -> {
          tagStore.recordRenameHistory(
            oldName = preview.oldName,
            newName = preview.newName,
            oldUriString = preview.video.uriString,
            newUriString = null,
            documentId = preview.video.documentId,
            newDocumentId = null,
            treeUriString = treeUriString,
            tagId = tag.id,
            tagName = tag.name,
            status = RenameHistoryStatus.FAILED,
            errorMessage = "Tahap 1 gagal (${preview.tempName}): ${tempResult.message}",
          )
          resultsByOldUri[preview.video.uriString] = RenumberBatchItemResult(
            originalName = preview.oldName,
            targetNewName = preview.newName,
            actualPhysicalName = preview.oldName,
            oldNumber = preview.oldNumber,
            newNumber = preview.newNumber,
            succeeded = false,
            errorMessage = tempResult.message,
          )

          // Rollback all files that already moved to temporary names
          val recoveryEntries = rollbackTempRecords(
            treeUri = treeUri,
            treeUriString = treeUriString,
            tag = tag,
            recordsToRecover = stageARecords.reversed(),
            updatedByOldUri = updatedByOldUri,
            resultsByOldUri = resultsByOldUri,
            onProgress = onProgress,
          )

          val recoveredCount = recoveryEntries.count { it.recoveredToOriginal }
          val unrecoveredTempCount = recoveryEntries.count { !it.recoveredToOriginal }
          val orderedResults = activeItems.mapNotNull { resultsByOldUri[it.video.uriString] }

          return TwoStageRenumberOutcome(
            flowState = RenumberFlowState.Completed(
              tagName = tag.name,
              results = orderedResults,
              recoveryEntries = recoveryEntries,
              successCount = 0,
              failedCount = activeChangedItems.size,
              recoveredCount = recoveredCount,
              unrecoveredTempCount = unrecoveredTempCount,
              abortedReason = "Gagal pada Tahap 1 saat memindahkan \"${preview.oldName}\" ke nama sementara: ${tempResult.message}",
            ),
            updatedVideosByOriginalUri = updatedByOldUri,
          )
        }
      }
    }

    // 3. TAHAP B: Rename all temporary files to final sequential target names
    val remainingTempRecords = ArrayDeque(stageARecords)
    var successCount = 0

    for ((index, record) in stageARecords.withIndex()) {
      val preview = record.preview
      onProgress(
        "Tahap 2/2: Menerapkan nomor urut",
        index + 1,
        stageARecords.size,
        preview.newName,
      )

      val tempVideo = record.originalVideo.copy(
        uriString = record.tempUriString,
        documentId = record.tempDocId,
        name = record.preview.tempName,
        lastModifiedMs = record.tempLastModifiedMs,
      )

      when (val finalResult = videoScanner.renameVideoDocument(treeUri, tempVideo, preview.newName)) {
        is SafRenameResult.Success -> {
          remainingTempRecords.removeFirst()
          successCount++

          val finalUri = finalResult.newUriString
          val finalDocId = finalResult.newDocumentId
          val finalName = finalResult.actualNewName
          val finalLastMod = finalResult.actualLastModifiedMs

          withContext(ioDispatcher) {
            thumbnailLoader.migrateThumbnailCache(
              oldUriString = record.tempUriString,
              newUriString = finalUri,
              sizeBytes = record.originalVideo.sizeBytes,
              oldLastModifiedMs = record.tempLastModifiedMs,
              newLastModifiedMs = finalLastMod,
            )
          }
          preferencesStore.migrateProcessedUri(
            oldUriString = record.originalVideo.uriString,
            newUriString = finalUri,
            markNewProcessed = true,
          )
          val effectiveTagId = tag.id.ifBlank { record.originalVideo.assignedTagId.orEmpty() }
          tagStore.recordRenameHistory(
            oldName = preview.oldName,
            newName = finalName,
            oldUriString = record.originalVideo.uriString,
            newUriString = finalUri,
            documentId = record.originalVideo.documentId,
            newDocumentId = finalDocId,
            treeUriString = treeUriString,
            tagId = effectiveTagId,
            tagName = tag.name,
            status = RenameHistoryStatus.SUCCESS,
          )
          if (effectiveTagId.isNotBlank()) {
            tagStore.updateAssignmentAfterPhysicalRename(
              oldUriString = record.originalVideo.uriString,
              newUriString = finalUri,
              newDocumentId = finalDocId,
              treeUriString = treeUriString,
              actualNewName = finalName,
              sizeBytes = record.originalVideo.sizeBytes,
              lastModifiedMs = finalLastMod,
              tagId = effectiveTagId,
              manualOrderIndexOverride = if (persistManualOrderFromPlan) index else null,
              fallbackInternalId = record.originalVideo.internalVideoId.orEmpty(),
            )
          }

          updatedByOldUri[record.originalVideo.uriString] = record.originalVideo.copy(
            uriString = finalUri,
            documentId = finalDocId,
            name = finalName,
            formatLabel = VideoFormatValidator.extractFormatLabel(finalName, record.originalVideo.mimeType),
            lastModifiedMs = finalLastMod,
            manualOrderIndex = if (persistManualOrderFromPlan) index else record.originalVideo.manualOrderIndex,
          )
          resultsByOldUri[record.originalVideo.uriString] = RenumberBatchItemResult(
            originalName = preview.oldName,
            targetNewName = preview.newName,
            actualPhysicalName = finalName,
            oldNumber = preview.oldNumber,
            newNumber = preview.newNumber,
            succeeded = true,
          )
        }
        is SafRenameResult.Failed -> {
          tagStore.recordRenameHistory(
            oldName = preview.oldName,
            newName = preview.newName,
            oldUriString = record.originalVideo.uriString,
            newUriString = record.tempUriString,
            documentId = record.originalVideo.documentId,
            newDocumentId = record.tempDocId,
            treeUriString = treeUriString,
            tagId = tag.id,
            tagName = tag.name,
            status = RenameHistoryStatus.FAILED,
            errorMessage = "Tahap 2 gagal (${preview.newName}): ${finalResult.message}",
          )

          // Recover all remaining temp files (including the one that failed Stage 2) back to original if safe
          val recoveryEntries = rollbackTempRecords(
            treeUri = treeUri,
            treeUriString = treeUriString,
            tag = tag,
            recordsToRecover = remainingTempRecords.toList().reversed(),
            updatedByOldUri = updatedByOldUri,
            resultsByOldUri = resultsByOldUri,
            failureReasonForFirst = preview.oldName to finalResult.message,
            onProgress = onProgress,
          )

          val failedCount = stageARecords.size - successCount
          val recoveredCount = recoveryEntries.count { it.recoveredToOriginal }
          val unrecoveredTempCount = recoveryEntries.count { !it.recoveredToOriginal }
          val orderedResults = activeItems.mapNotNull { resultsByOldUri[it.video.uriString] }

          return TwoStageRenumberOutcome(
            flowState = RenumberFlowState.Completed(
              tagName = tag.name,
              results = orderedResults,
              recoveryEntries = recoveryEntries,
              successCount = successCount,
              failedCount = failedCount,
              recoveredCount = recoveredCount,
              unrecoveredTempCount = unrecoveredTempCount,
              abortedReason = "Proses berhenti pada Tahap 2 saat menerapkan \"${preview.newName}\": ${finalResult.message}",
            ),
            updatedVideosByOriginalUri = updatedByOldUri,
          )
        }
      }
    }

    // All files finalized cleanly: persist full manual order when executing Reorder mode
    if (persistManualOrderFromPlan && tag.id.isNotBlank()) {
      val finalOrderedInternalIds = activeItems.mapNotNull { item ->
        item.video.internalVideoId?.takeIf(String::isNotBlank)
      }
      if (finalOrderedInternalIds.isNotEmpty()) {
        tagStore.saveManualOrderForTag(treeUriString, tag.id, finalOrderedInternalIds)
      }
    }

    val orderedResults = activeItems.mapNotNull { resultsByOldUri[it.video.uriString] }
    return TwoStageRenumberOutcome(
      flowState = RenumberFlowState.Completed(
        tagName = tag.name,
        results = orderedResults,
        recoveryEntries = emptyList(),
        successCount = successCount,
        failedCount = 0,
        recoveredCount = 0,
        unrecoveredTempCount = 0,
      ),
      updatedVideosByOriginalUri = updatedByOldUri,
    )
  }

  private suspend fun rollbackTempRecords(
    treeUri: Uri,
    treeUriString: String,
    tag: TagItem,
    recordsToRecover: List<StageARecord>,
    updatedByOldUri: MutableMap<String, VideoItem>,
    resultsByOldUri: MutableMap<String, RenumberBatchItemResult>,
    failureReasonForFirst: Pair<String, String>? = null,
    onProgress: (stageLabel: String, currentIndex: Int, totalCount: Int, currentFileName: String) -> Unit,
  ): List<RenumberRecoveryEntry> {
    val recoveryEntries = ArrayList<RenumberRecoveryEntry>(recordsToRecover.size)

    for ((idx, rec) in recordsToRecover.withIndex()) {
      val preview = rec.preview
      onProgress(
        "Pemulihan: Mengembalikan nama file",
        idx + 1,
        recordsToRecover.size,
        preview.oldName,
      )

      val tempVideo = rec.originalVideo.copy(
        uriString = rec.tempUriString,
        documentId = rec.tempDocId,
        name = preview.tempName,
        lastModifiedMs = rec.tempLastModifiedMs,
      )

      val recoverResult = videoScanner.renameVideoDocument(treeUri, tempVideo, preview.oldName)
      when (recoverResult) {
        is SafRenameResult.Success -> {
          withContext(ioDispatcher) {
            thumbnailLoader.migrateThumbnailCache(
              oldUriString = rec.tempUriString,
              newUriString = recoverResult.newUriString,
              sizeBytes = rec.originalVideo.sizeBytes,
              oldLastModifiedMs = rec.tempLastModifiedMs,
              newLastModifiedMs = recoverResult.actualLastModifiedMs,
            )
          }
          preferencesStore.migrateProcessedUri(
            oldUriString = rec.originalVideo.uriString,
            newUriString = recoverResult.newUriString,
            markNewProcessed = rec.originalVideo.isProcessedLocal,
          )
          val effectiveTagId = tag.id.ifBlank { rec.originalVideo.assignedTagId.orEmpty() }
          if (effectiveTagId.isNotBlank()) {
            tagStore.updateAssignmentAfterPhysicalRename(
              oldUriString = rec.originalVideo.uriString,
              newUriString = recoverResult.newUriString,
              newDocumentId = recoverResult.newDocumentId,
              treeUriString = treeUriString,
              actualNewName = recoverResult.actualNewName,
              sizeBytes = rec.originalVideo.sizeBytes,
              lastModifiedMs = recoverResult.actualLastModifiedMs,
              tagId = effectiveTagId,
              manualOrderIndexOverride = null,
              fallbackInternalId = rec.originalVideo.internalVideoId.orEmpty(),
            )
          }
          updatedByOldUri[rec.originalVideo.uriString] = rec.originalVideo.copy(
            uriString = recoverResult.newUriString,
            documentId = recoverResult.newDocumentId,
            name = recoverResult.actualNewName,
            lastModifiedMs = recoverResult.actualLastModifiedMs,
          )
          recoveryEntries.add(
            RenumberRecoveryEntry(
              originalName = preview.oldName,
              tempName = preview.tempName,
              targetNewName = preview.newName,
              recoveredToOriginal = true,
              currentPhysicalName = recoverResult.actualNewName,
            )
          )
          val specificErr = if (failureReasonForFirst?.first == preview.oldName) {
            "${failureReasonForFirst.second} (Dipulihkan ke ${recoverResult.actualNewName})"
          } else {
            "Dibatalkan & dipulihkan ke nama semula"
          }
          resultsByOldUri[rec.originalVideo.uriString] = RenumberBatchItemResult(
            originalName = preview.oldName,
            targetNewName = preview.newName,
            actualPhysicalName = recoverResult.actualNewName,
            oldNumber = preview.oldNumber,
            newNumber = preview.newNumber,
            succeeded = false,
            recoveredToOriginal = true,
            errorMessage = specificErr,
          )
        }
        is SafRenameResult.Failed -> {
          // CRITICAL: Never delete temp file; sync DB to actual verified temp file URI so playback & tag stay linked!
          preferencesStore.migrateProcessedUri(
            oldUriString = rec.originalVideo.uriString,
            newUriString = rec.tempUriString,
            markNewProcessed = rec.originalVideo.isProcessedLocal,
          )
          val effectiveTagId = tag.id.ifBlank { rec.originalVideo.assignedTagId.orEmpty() }
          if (effectiveTagId.isNotBlank()) {
            tagStore.updateAssignmentAfterPhysicalRename(
              oldUriString = rec.originalVideo.uriString,
              newUriString = rec.tempUriString,
              newDocumentId = rec.tempDocId,
              treeUriString = treeUriString,
              actualNewName = preview.tempName,
              sizeBytes = rec.originalVideo.sizeBytes,
              lastModifiedMs = rec.tempLastModifiedMs,
              tagId = effectiveTagId,
              manualOrderIndexOverride = null,
              fallbackInternalId = rec.originalVideo.internalVideoId.orEmpty(),
            )
          }
          updatedByOldUri[rec.originalVideo.uriString] = rec.originalVideo.copy(
            uriString = rec.tempUriString,
            documentId = rec.tempDocId,
            name = preview.tempName,
            lastModifiedMs = rec.tempLastModifiedMs,
          )
          val recErr = recoverResult.message
          recoveryEntries.add(
            RenumberRecoveryEntry(
              originalName = preview.oldName,
              tempName = preview.tempName,
              targetNewName = preview.newName,
              recoveredToOriginal = false,
              currentPhysicalName = preview.tempName,
              errorMessage = recErr,
            )
          )
          resultsByOldUri[rec.originalVideo.uriString] = RenumberBatchItemResult(
            originalName = preview.oldName,
            targetNewName = preview.newName,
            actualPhysicalName = preview.tempName,
            oldNumber = preview.oldNumber,
            newNumber = preview.newNumber,
            succeeded = false,
            recoveredToOriginal = false,
            errorMessage = "Pemulihan gagal: file aman tersimpan sebagai \"${preview.tempName}\" ($recErr)",
          )
        }
      }
    }

    return recoveryEntries
  }
}
