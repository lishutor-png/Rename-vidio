package com.example.model

enum class ViewMode {
  GRID,
  LIST,
}

enum class SortField(val label: String) {
  NAME("Nama"),
  DATE("Tanggal"),
  SIZE("Ukuran"),
  DURATION("Durasi"),
}

enum class SortDirection {
  ASCENDING,
  DESCENDING,
}

data class SortConfig(
  val field: SortField = SortField.NAME,
  val direction: SortDirection = SortDirection.ASCENDING,
)

data class FolderInfo(
  val treeUriString: String,
  val displayName: String,
)

enum class NumberingMode {
  PRESERVE_NUMBER,
  SEQUENTIAL_RENUMBER,
}

enum class ReorderSortOption(val label: String) {
  MANUAL("Urutan manual"),
  NAME("Urutkan nama"),
  DATE("Urutkan tanggal"),
  DURATION("Urutkan durasi"),
}

data class VideoItem(
  val uriString: String,
  val documentId: String,
  val name: String,
  val relativeFolder: String,
  val mimeType: String,
  val formatLabel: String,
  val sizeBytes: Long,
  val durationMs: Long?,
  val lastModifiedMs: Long,
  val isProcessedLocal: Boolean = false,
  val assignedTagId: String? = null,
  val assignedTagName: String? = null,
  val parentDocumentId: String = "",
  val supportsRename: Boolean = true,
  val internalVideoId: String? = null,
  val manualOrderIndex: Int? = null,
)

data class VideoSummary(
  val totalCount: Int = 0,
  val processedCount: Int = 0,
  val unprocessedCount: Int = 0,
)

data class TagItem(
  val id: String,
  val name: String,
  val createdAtMs: Long,
  val updatedAtMs: Long,
  val assignedVideoCount: Int = 0,
  val needsInspectionCount: Int = 0,
)

data class VideoTagAssignment(
  val videoUriString: String,
  val documentId: String,
  val treeUriString: String,
  val lastKnownFileName: String,
  val sizeBytes: Long,
  val lastModifiedMs: Long,
  val tagId: String,
  val assignedAtMs: Long,
  val needsInspection: Boolean = false,
  val internalId: String = "",
  val manualOrderIndex: Int = 0,
)

enum class RenameHistoryStatus {
  SUCCESS,
  FAILED,
}

data class RenameHistoryItem(
  val id: String,
  val oldName: String,
  val newName: String,
  val oldUriString: String,
  val newUriString: String?,
  val documentId: String,
  val newDocumentId: String?,
  val treeUriString: String,
  val tagId: String,
  val tagName: String,
  val timestampMs: Long,
  val status: RenameHistoryStatus,
  val errorMessage: String? = null,
)

data class RenamePreviewItem(
  val video: VideoItem,
  val oldName: String,
  val newName: String,
  val allocatedNumber: Int,
  val willSkipOrConflict: String? = null,
)

data class RenameFileResult(
  val oldName: String,
  val targetNewName: String,
  val actualNewName: String?,
  val succeeded: Boolean,
  val errorMessage: String? = null,
)

sealed interface RenameFlowState {
  data object Idle : RenameFlowState

  data class PreparingPreview(
    val tag: TagItem,
    val totalCount: Int,
  ) : RenameFlowState

  data class PreviewReady(
    val tag: TagItem,
    val items: List<RenamePreviewItem>,
  ) : RenameFlowState

  data class Running(
    val tag: TagItem,
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
  ) : RenameFlowState

  data class Completed(
    val tagName: String,
    val results: List<RenameFileResult>,
    val successCount: Int,
    val failedCount: Int,
  ) : RenameFlowState

  data class WritePermissionRequired(
    val folderDisplayName: String,
    val reason: String,
  ) : RenameFlowState
}

data class SequentialRenumberPreviewItem(
  val video: VideoItem,
  val oldName: String,
  val newName: String,
  val oldNumber: Int?,
  val newNumber: Int,
  val hasChange: Boolean,
  val tempName: String,
)

data class RenumberRecoveryEntry(
  val originalName: String,
  val tempName: String,
  val targetNewName: String,
  val recoveredToOriginal: Boolean,
  val currentPhysicalName: String,
  val errorMessage: String? = null,
)

data class RenumberBatchItemResult(
  val originalName: String,
  val targetNewName: String,
  val actualPhysicalName: String,
  val oldNumber: Int?,
  val newNumber: Int,
  val succeeded: Boolean,
  val recoveredToOriginal: Boolean = false,
  val errorMessage: String? = null,
)

sealed interface RenumberFlowState {
  data object Idle : RenumberFlowState

  data class PreparingPreview(
    val tag: TagItem,
    val totalCount: Int,
  ) : RenumberFlowState

  data class PreviewReady(
    val tag: TagItem,
    val items: List<SequentialRenumberPreviewItem>,
    val changedCount: Int,
  ) : RenumberFlowState

  data class Running(
    val tag: TagItem,
    val stageLabel: String,
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
  ) : RenumberFlowState

  data class Completed(
    val tagName: String,
    val results: List<RenumberBatchItemResult>,
    val recoveryEntries: List<RenumberRecoveryEntry>,
    val successCount: Int,
    val failedCount: Int,
    val recoveredCount: Int,
    val unrecoveredTempCount: Int,
    val abortedReason: String? = null,
  ) : RenumberFlowState

  data class WritePermissionRequired(
    val folderDisplayName: String,
    val reason: String,
  ) : RenumberFlowState

  data class ConflictDetected(
    val tagName: String,
    val reasons: List<String>,
  ) : RenumberFlowState
}

sealed interface ScanStatus {
  data object NoFolder : ScanStatus
  data class Scanning(val discoveredCount: Int) : ScanStatus
  data object Ready : ScanStatus
  data class Error(val message: String) : ScanStatus
}
