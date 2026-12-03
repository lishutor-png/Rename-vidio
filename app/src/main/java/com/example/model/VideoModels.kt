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
  val loadErrorMessage: String? = null,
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

// --- Phase 5: Video Management, Grouping, Flexible Numbering, Tag Backup, Bulk Rename & Delete ---

enum class NumberingStyle(val title: String, val description: String) {
  KEEP_ORIGINAL_EPISODE(
    title = "Pertahankan Nomor Episode Asli",
    description = "Deteksi & pertahankan angka episode asli file tanpa mengisi celah; angka tak dikenal/ambigu ditandai untuk pemeriksaan.",
  ),
  SEQUENTIAL_FROM_START(
    title = "Urut dari Nomor Awal",
    description = "Nomor berurutan mulai dari angka & lebar digit pilihan Anda (contoh: 001, 002… atau 023, 024, 025).",
  ),
  PRESERVE_SAFE_NUMBER(
    title = "Nomor Tetap (Aman)",
    description = "Pertahankan nomor lama & beri nomor baru yang aman tanpa mengubah file lainnya.",
  ),
}

enum class RenameSeparator(val symbol: String, val label: String) {
  UNDERSCORE("_", "Garis Bawah (_)") ,
  SPACE(" ", "Spasi ( )"),
  DASH("-", "Tanda Hubung (-)"),
}

sealed interface GroupFilter {
  data object All : GroupFilter
  data object Ungrouped : GroupFilter
  data class ByTag(val tagId: String) : GroupFilter
}

data class BulkRenameEpisodeDraft(
  val video: VideoItem,
  val detectedEpisodeNumber: Int?,
  val manualNumberInput: String,
  val isAmbiguous: Boolean = false,
  val inspectionNote: String? = null,
  val isManuallyConfirmed: Boolean = false,
)

data class BulkRenameConfig(
  val sourceTagId: String?,
  val targetVideos: List<VideoItem>,
  val basePrefix: String,
  val separator: RenameSeparator = RenameSeparator.UNDERSCORE,
  val numberingStyle: NumberingStyle = NumberingStyle.KEEP_ORIGINAL_EPISODE,
  val startNumber: Int = 1,
  val digitWidth: Int = 3,
  val episodeDrafts: List<BulkRenameEpisodeDraft> = emptyList(),
)

sealed interface BulkRenameFlowState {
  data object Idle : BulkRenameFlowState
  data class Configuring(
    val config: BulkRenameConfig,
    val validationError: String? = null,
  ) : BulkRenameFlowState
  data class PreparingPreview(
    val title: String,
    val totalCount: Int,
  ) : BulkRenameFlowState
  data class PreviewReady(
    val config: BulkRenameConfig,
    val syntheticTag: TagItem,
    val items: List<SequentialRenumberPreviewItem>,
    val changedCount: Int,
  ) : BulkRenameFlowState
  data class Running(
    val title: String,
    val stageLabel: String,
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
  ) : BulkRenameFlowState
  data class Completed(
    val title: String,
    val outcome: RenumberFlowState.Completed,
  ) : BulkRenameFlowState
  data class ConflictDetected(
    val title: String,
    val reasons: List<String>,
  ) : BulkRenameFlowState
  data class WritePermissionRequired(
    val folderDisplayName: String,
    val reason: String,
  ) : BulkRenameFlowState
}

sealed interface IndividualRenameFlowState {
  data object Idle : IndividualRenameFlowState
  data class Editing(
    val video: VideoItem,
    val currentBaseName: String,
    val extensionWithDot: String,
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
  ) : IndividualRenameFlowState
  data class WritePermissionRequired(
    val folderDisplayName: String,
    val reason: String,
  ) : IndividualRenameFlowState
}

data class DeleteFileResult(
  val videoName: String,
  val uriString: String,
  val succeeded: Boolean,
  val errorMessage: String? = null,
)

sealed interface DeleteFlowState {
  data object Idle : DeleteFlowState
  data class Confirming(
    val videos: List<VideoItem>,
    val hasActivePlayback: Boolean,
  ) : DeleteFlowState
  data class Running(
    val currentIndex: Int,
    val totalCount: Int,
    val currentFileName: String,
  ) : DeleteFlowState
  data class Completed(
    val results: List<DeleteFileResult>,
    val successCount: Int,
    val failedCount: Int,
  ) : DeleteFlowState
  data class WritePermissionRequired(
    val folderDisplayName: String,
    val reason: String,
  ) : DeleteFlowState
}

// --- Phase 5E: Tag JSON Export / Import Models ---

enum class TagBackupDuplicatePolicy(val title: String, val description: String) {
  SKIP_DUPLICATES(
    title = "Lewati Tag Duplikat",
    description = "Pertahankan tag yang sudah ada di perangkat dan hanya tambahkan tag baru.",
  ),
  UPDATE_EXISTING(
    title = "Perbarui Informasi Tag yang Ada",
    description = "Perbarui penulisan nama & metadata tag yang cocok tanpa mengubah relasi video yang sudah ada.",
  ),
}

data class TagBackupEntry(
  val id: String,
  val name: String,
  val normalizedName: String,
  val createdAtMs: Long,
  val updatedAtMs: Long,
)

data class TagImportPreview(
  val fileName: String,
  val schemaVersion: Int,
  val exportedAtMs: Long?,
  val entries: List<TagBackupEntry>,
  val newTagCount: Int,
  val duplicateNameCount: Int,
  val idCollisionCount: Int,
  val duplicateNamesSample: List<String>,
)

data class TagImportResult(
  val importedNewCount: Int,
  val updatedExistingCount: Int,
  val skippedDuplicateCount: Int,
  val regeneratedIdCount: Int,
)

sealed interface TagBackupFlowState {
  data object Idle : TagBackupFlowState
  data object Exporting : TagBackupFlowState
  data class ExportCompleted(
    val fileName: String,
    val tagCount: Int,
  ) : TagBackupFlowState
  data object ValidatingImport : TagBackupFlowState
  data class ImportPreviewReady(
    val preview: TagImportPreview,
    val policy: TagBackupDuplicatePolicy = TagBackupDuplicatePolicy.SKIP_DUPLICATES,
  ) : TagBackupFlowState
  data object Importing : TagBackupFlowState
  data class ImportCompleted(
    val result: TagImportResult,
  ) : TagBackupFlowState
  data class Failed(
    val title: String,
    val reason: String,
  ) : TagBackupFlowState
}


