package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.DataStorePreferencesRepository
import com.example.data.PreferencesStore
import com.example.data.RenameNumberingEngine
import com.example.data.RoomTagRepository
import com.example.data.SafDeleteResult
import com.example.data.SafDiagnostics
import com.example.data.SafFolderValidationResult
import com.example.data.SafRenameResult
import com.example.data.SafVideoScannerRepository
import com.example.data.ScanEvent
import com.example.data.TagBackupParseResult
import com.example.data.TagBackupSerializer
import com.example.data.TagMutationResult
import com.example.data.TagStore
import com.example.data.TwoStageRenumberCoordinator
import com.example.data.VideoFormatValidator
import com.example.data.VideoScanner
import com.example.data.VideoThumbnailLoader
import com.example.data.local.LishDatabase
import com.example.model.BulkRenameConfig
import com.example.model.BulkRenameEpisodeDraft
import com.example.model.BulkRenameFlowState
import com.example.model.DeleteFileResult
import com.example.model.DeleteFlowState
import com.example.model.FolderInfo
import com.example.model.GroupFilter
import com.example.model.IndividualRenameFlowState
import com.example.model.NumberingMode
import com.example.model.NumberingStyle
import com.example.model.RenameFileResult
import com.example.model.RenameFlowState
import com.example.model.RenameHistoryStatus
import com.example.model.RenumberFlowState
import com.example.model.ReorderSortOption
import com.example.model.ScanStatus
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.TagBackupDuplicatePolicy
import com.example.model.TagBackupFlowState
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.model.VideoSummary
import com.example.model.VideoTagAssignment
import com.example.model.ViewMode
import com.example.ui.components.SafPlaybackCheckResult
import com.example.ui.components.validateSafVideoUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class MainUiState(
  val folderInfo: FolderInfo? = null,
  val scanStatus: ScanStatus = ScanStatus.NoFolder,
  val displayedVideos: List<VideoItem> = emptyList(),
  val totalFoundCount: Int = 0,
  val summary: VideoSummary = VideoSummary(),
  val viewMode: ViewMode = ViewMode.LIST,
  val sortConfig: SortConfig = SortConfig(SortField.NAME, SortDirection.ASCENDING),
  val searchQuery: String = "",
  val cacheSizeBytes: Long = 0L,
  val bannerMessage: String? = null,
  // Phase 2: Persistent Tag Management & Multi-Select
  val allTags: List<TagItem> = emptyList(),
  val filteredTags: List<TagItem> = emptyList(),
  val tagSearchQuery: String = "",
  val activeTagId: String? = null,
  val selectedVideoUris: Set<String> = emptySet(),
  val inspectedMissingAssignments: List<VideoTagAssignment> = emptyList(),
  // Phase 3: Physical File Renamer
  val hasWritePermission: Boolean = true,
  val renameFlowState: RenameFlowState = RenameFlowState.Idle,
  // Phase 4: Smart Drag & Drop Reordering & Sequential Renumbering
  val numberingMode: NumberingMode = NumberingMode.PRESERVE_NUMBER,
  val reorderSelectedTagId: String? = null,
  val reorderSortOption: ReorderSortOption = ReorderSortOption.MANUAL,
  val reorderVideos: List<VideoItem> = emptyList(),
  val hasUnsavedReorderChanges: Boolean = false,
  val renumberFlowState: RenumberFlowState = RenumberFlowState.Idle,
  val sequentialGapPromptTag: TagItem? = null,
  // Phase 5: Video Management, Grouping Filter, Compact Preview, Individual/Bulk Rename & Delete
  val selectedGroupFilter: GroupFilter = GroupFilter.All,
  val groupVideoCounts: Map<String, Int> = emptyMap(),
  val ungroupedVideoCount: Int = 0,
  val homePreviewVideoKey: String? = null,
  val homePreviewVideo: VideoItem? = null,
  val reorderPreviewVideoKey: String? = null,
  val deleteFlowState: DeleteFlowState = DeleteFlowState.Idle,
  val individualRenameState: IndividualRenameFlowState = IndividualRenameFlowState.Idle,
  val bulkRenameFlowState: BulkRenameFlowState = BulkRenameFlowState.Idle,
  val tagBackupFlowState: TagBackupFlowState = TagBackupFlowState.Idle,
)

private data class FolderScanBundle(
  val prefs: AppPreferences,
  val rawVideos: List<VideoItem>,
  val scanStatus: ScanStatus,
  val searchQuery: String,
  val bannerMessage: String?,
  val cacheSizeBytes: Long,
)

private data class TagBundle(
  val allTags: List<TagItem>,
  val assignments: List<VideoTagAssignment>,
  val tagSearchQuery: String,
  val activeTagId: String?,
  val selectedVideoUris: Set<String>,
)

private data class RenameBundle(
  val hasWritePermission: Boolean,
  val renameFlowState: RenameFlowState,
)

private data class ReorderBundle(
  val selectedTagId: String?,
  val sortOption: ReorderSortOption,
  val workingOrderByTag: Map<String, List<String>>,
  val renumberFlowState: RenumberFlowState,
  val dismissedGapTags: Set<String>,
)

private data class Phase5Bundle(
  val selectedGroupFilter: GroupFilter,
  val homePreviewVideoKey: String?,
  val reorderPreviewVideoKey: String?,
  val deleteFlowState: DeleteFlowState,
  val individualRenameState: IndividualRenameFlowState,
  val bulkRenameFlowState: BulkRenameFlowState,
  val tagBackupFlowState: TagBackupFlowState,
)

class MainViewModel(
  private val preferencesStore: PreferencesStore,
  private val videoScanner: VideoScanner,
  val thumbnailLoader: VideoThumbnailLoader,
  private val tagStore: TagStore,
  private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val appContext: Context? = null,
) : ViewModel() {

  private val rawVideosFlow = MutableStateFlow<List<VideoItem>>(emptyList())
  private val scanStatusFlow = MutableStateFlow<ScanStatus>(ScanStatus.NoFolder)
  private val searchQueryFlow = MutableStateFlow("")
  private val bannerMessageFlow = MutableStateFlow<String?>(null)
  private val cacheSizeBytesFlow = MutableStateFlow(thumbnailLoader.calculateDiskCacheBytes())

  private val tagSearchQueryFlow = MutableStateFlow("")
  private val activeTagIdFlow = MutableStateFlow<String?>(null)
  private val selectedVideoUrisFlow = MutableStateFlow<Set<String>>(emptySet())

  private val hasWritePermissionFlow = MutableStateFlow(true)
  private val renameFlowStateFlow = MutableStateFlow<RenameFlowState>(RenameFlowState.Idle)

  // Phase 4 state flows
  private val reorderSelectedTagIdFlow = MutableStateFlow<String?>(null)
  private val reorderSortOptionFlow = MutableStateFlow(ReorderSortOption.MANUAL)
  private val workingOrderByTagFlow = MutableStateFlow<Map<String, List<String>>>(emptyMap())
  private val renumberFlowStateFlow = MutableStateFlow<RenumberFlowState>(RenumberFlowState.Idle)
  private val dismissedGapTagsFlow = MutableStateFlow<Set<String>>(emptySet())

  // Phase 5 state flows
  private val selectedGroupFilterFlow = MutableStateFlow<GroupFilter>(GroupFilter.All)
  private val homePreviewVideoKeyFlow = MutableStateFlow<String?>(null)
  private val reorderPreviewVideoKeyFlow = MutableStateFlow<String?>(null)
  private val deleteFlowStateFlow = MutableStateFlow<DeleteFlowState>(DeleteFlowState.Idle)
  private val individualRenameStateFlow = MutableStateFlow<IndividualRenameFlowState>(IndividualRenameFlowState.Idle)
  private val bulkRenameFlowStateFlow = MutableStateFlow<BulkRenameFlowState>(BulkRenameFlowState.Idle)
  private val tagBackupFlowStateFlow = MutableStateFlow<TagBackupFlowState>(TagBackupFlowState.Idle)

  private var restoreJob: Job? = null
  private var folderSelectionJob: Job? = null
  private var scanJob: Job? = null
  private var renameJob: Job? = null
  private var deleteJob: Job? = null
  private var lastSelectionKey: String? = null

  private val twoStageCoordinator by lazy {
    TwoStageRenumberCoordinator(
      videoScanner = videoScanner,
      tagStore = tagStore,
      thumbnailLoader = thumbnailLoader,
      preferencesStore = preferencesStore,
      ioDispatcher = ioDispatcher,
    )
  }

  private val folderBundleFlow = combine(
    preferencesStore.preferencesFlow,
    rawVideosFlow,
    scanStatusFlow,
    searchQueryFlow,
    bannerMessageFlow,
    cacheSizeBytesFlow,
  ) { values ->
    @Suppress("UNCHECKED_CAST")
    FolderScanBundle(
      prefs = values[0] as AppPreferences,
      rawVideos = values[1] as List<VideoItem>,
      scanStatus = values[2] as ScanStatus,
      searchQuery = values[3] as String,
      bannerMessage = values[4] as String?,
      cacheSizeBytes = values[5] as Long,
    )
  }

  private val tagBundleFlow = combine(
    tagStore.tagsFlow,
    tagStore.assignmentsFlow,
    tagSearchQueryFlow,
    activeTagIdFlow,
    selectedVideoUrisFlow,
  ) { allTags, assignments, tagSearchQuery, activeTagId, selectedVideoUris ->
    TagBundle(
      allTags = allTags,
      assignments = assignments,
      tagSearchQuery = tagSearchQuery,
      activeTagId = activeTagId,
      selectedVideoUris = selectedVideoUris,
    )
  }

  private val renameBundleFlow = combine(
    hasWritePermissionFlow,
    renameFlowStateFlow,
  ) { hasWrite, renameState ->
    RenameBundle(
      hasWritePermission = hasWrite,
      renameFlowState = renameState,
    )
  }

  private val reorderBundleFlow = combine(
    reorderSelectedTagIdFlow,
    reorderSortOptionFlow,
    workingOrderByTagFlow,
    renumberFlowStateFlow,
    dismissedGapTagsFlow,
  ) { selectedTagId, sortOption, workingOrder, renumberState, dismissedGapTags ->
    ReorderBundle(
      selectedTagId = selectedTagId,
      sortOption = sortOption,
      workingOrderByTag = workingOrder,
      renumberFlowState = renumberState,
      dismissedGapTags = dismissedGapTags,
    )
  }

  private val phase5BundleFlow = combine(
    selectedGroupFilterFlow,
    homePreviewVideoKeyFlow,
    reorderPreviewVideoKeyFlow,
    deleteFlowStateFlow,
    individualRenameStateFlow,
    bulkRenameFlowStateFlow,
    tagBackupFlowStateFlow,
  ) { values ->
    Phase5Bundle(
      selectedGroupFilter = values[0] as GroupFilter,
      homePreviewVideoKey = values[1] as String?,
      reorderPreviewVideoKey = values[2] as String?,
      deleteFlowState = values[3] as DeleteFlowState,
      individualRenameState = values[4] as IndividualRenameFlowState,
      bulkRenameFlowState = values[5] as BulkRenameFlowState,
      tagBackupFlowState = values[6] as TagBackupFlowState,
    )
  }

  val uiState: StateFlow<MainUiState> = combine(
    folderBundleFlow,
    tagBundleFlow,
    renameBundleFlow,
    reorderBundleFlow,
    phase5BundleFlow,
  ) { folderBundle, tagBundle, renameBundle, reorderBundle, phase5Bundle ->
    val prefs = folderBundle.prefs
    val processedSet = prefs.processedUris
    val tagById = tagBundle.allTags.associateBy { it.id }
    val assignmentByUri = tagBundle.assignments.associateBy { it.videoUriString }

    val mergedVideos = folderBundle.rawVideos.map { item ->
      val assignment = assignmentByUri[item.uriString]
      val tag = assignment?.let { tagById[it.tagId] }
      val resolvedInternalId = assignment?.internalId?.takeIf(String::isNotBlank)
        ?: item.internalVideoId?.takeIf(String::isNotBlank)
        ?: item.documentId.ifBlank { item.uriString }
      item.copy(
        isProcessedLocal = item.uriString in processedSet,
        assignedTagId = tag?.id,
        assignedTagName = tag?.name,
        internalVideoId = resolvedInternalId,
        manualOrderIndex = assignment?.manualOrderIndex,
      )
    }

    val groupVideoCounts = HashMap<String, Int>()
    var ungroupedVideoCount = 0
    for (video in mergedVideos) {
      val tagId = video.assignedTagId
      if (tagId.isNullOrBlank()) {
        ungroupedVideoCount++
      } else {
        groupVideoCounts[tagId] = (groupVideoCounts[tagId] ?: 0) + 1
      }
    }

    val resolvedGroupFilter = when (val filter = phase5Bundle.selectedGroupFilter) {
      is GroupFilter.ByTag -> if (tagById.containsKey(filter.tagId)) filter else GroupFilter.All
      else -> filter
    }

    val groupFilteredVideos = when (resolvedGroupFilter) {
      GroupFilter.All -> mergedVideos
      GroupFilter.Ungrouped -> mergedVideos.filter { it.assignedTagId.isNullOrBlank() }
      is GroupFilter.ByTag -> mergedVideos.filter { it.assignedTagId == resolvedGroupFilter.tagId }
    }

    val processedCount = mergedVideos.count { it.isProcessedLocal }
    val totalCount = mergedVideos.size
    val summary = VideoSummary(
      totalCount = totalCount,
      processedCount = processedCount,
      unprocessedCount = (totalCount - processedCount).coerceAtLeast(0),
    )

    val displayed = VideoFormatValidator.sortAndFilterVideos(
      videos = groupFilteredVideos,
      searchQuery = folderBundle.searchQuery,
      sortConfig = prefs.sortConfig,
    )

    val trimmedTagQuery = tagBundle.tagSearchQuery.trim()
    val filteredTags = if (trimmedTagQuery.isEmpty()) {
      tagBundle.allTags
    } else {
      tagBundle.allTags.filter { it.name.contains(trimmedTagQuery, ignoreCase = true) }
    }

    val validActiveTagId = tagBundle.activeTagId?.takeIf { id ->
      tagBundle.allTags.any { it.id == id }
    }

    val currentVideoUriSet = mergedVideos.mapTo(HashSet()) { it.uriString }
    val validSelectedUris = tagBundle.selectedVideoUris.filterTo(LinkedHashSet()) {
      it in currentVideoUriSet
    }

    val missingAssignments = tagBundle.assignments.filter { it.needsInspection }

    val resolvedHomePreviewVideo = phase5Bundle.homePreviewVideoKey?.let { key ->
      mergedVideos.firstOrNull { stablePreviewKey(it) == key || it.uriString == key }
    }

    // Phase 4: Reorder computation per selected tag
    val resolvedReorderTagId = reorderBundle.selectedTagId?.takeIf { id ->
      tagBundle.allTags.any { it.id == id }
    } ?: validActiveTagId ?: tagBundle.allTags.firstOrNull { tag ->
      mergedVideos.any { it.assignedTagId == tag.id }
    }?.id ?: tagBundle.allTags.firstOrNull()?.id

    val savedTagVideos = if (resolvedReorderTagId != null) {
      mergedVideos
        .filter { it.assignedTagId == resolvedReorderTagId }
        .sortedWith(
          compareBy<VideoItem> { it.manualOrderIndex ?: Int.MAX_VALUE }
            .thenBy { assignmentByUri[it.uriString]?.assignedAtMs ?: Long.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
    } else {
      emptyList()
    }

    val savedOrderInternalIds = savedTagVideos.mapNotNull { it.internalVideoId }
    val workingOrderIds = resolvedReorderTagId?.let { reorderBundle.workingOrderByTag[it] }

    val reorderVideos = when (reorderBundle.sortOption) {
      ReorderSortOption.MANUAL -> {
        if (workingOrderIds.isNullOrEmpty()) {
          savedTagVideos
        } else {
          val posMap = workingOrderIds.withIndex().associate { (i, id) -> id to i }
          savedTagVideos.sortedWith(
            compareBy<VideoItem> { posMap[it.internalVideoId] ?: Int.MAX_VALUE }
              .thenBy { it.manualOrderIndex ?: Int.MAX_VALUE }
              .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
          )
        }
      }
      ReorderSortOption.NAME -> {
        savedTagVideos.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
      }
      ReorderSortOption.DATE -> {
        savedTagVideos.sortedWith(
          compareByDescending<VideoItem> { it.lastModifiedMs }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
      }
      ReorderSortOption.DURATION -> {
        savedTagVideos.sortedWith(
          compareByDescending<VideoItem> { it.durationMs ?: -1L }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
      }
    }

    val currentReorderIds = reorderVideos.mapNotNull { it.internalVideoId }
    val hasUnsavedReorder = resolvedReorderTagId != null &&
      reorderVideos.isNotEmpty() &&
      currentReorderIds != savedOrderInternalIds

    // Detect sequential numbering gap after external deletion ONLY when in SEQUENTIAL_RENUMBER mode
    val sequentialGapTag = if (prefs.numberingMode == NumberingMode.SEQUENTIAL_RENUMBER) {
      val currentFolderUri = prefs.lastFolder?.treeUriString
      tagBundle.allTags.firstOrNull { tag ->
        tag.id !in reorderBundle.dismissedGapTags &&
          tagBundle.assignments.any {
            it.tagId == tag.id &&
              it.needsInspection &&
              (currentFolderUri == null || it.treeUriString == currentFolderUri)
          } &&
          RenameNumberingEngine.detectSequentialGapForTag(
            tagName = tag.name,
            taggedVideos = mergedVideos.filter { it.assignedTagId == tag.id },
          )
      }
    } else {
      null
    }

    MainUiState(
      folderInfo = prefs.lastFolder,
      scanStatus = folderBundle.scanStatus,
      displayedVideos = displayed,
      totalFoundCount = totalCount,
      summary = summary,
      viewMode = prefs.viewMode,
      sortConfig = prefs.sortConfig,
      searchQuery = folderBundle.searchQuery,
      cacheSizeBytes = folderBundle.cacheSizeBytes,
      bannerMessage = folderBundle.bannerMessage,
      allTags = tagBundle.allTags,
      filteredTags = filteredTags,
      tagSearchQuery = tagBundle.tagSearchQuery,
      activeTagId = validActiveTagId,
      selectedVideoUris = validSelectedUris,
      inspectedMissingAssignments = missingAssignments,
      hasWritePermission = renameBundle.hasWritePermission,
      renameFlowState = renameBundle.renameFlowState,
      numberingMode = prefs.numberingMode,
      reorderSelectedTagId = resolvedReorderTagId,
      reorderSortOption = reorderBundle.sortOption,
      reorderVideos = reorderVideos,
      hasUnsavedReorderChanges = hasUnsavedReorder,
      renumberFlowState = reorderBundle.renumberFlowState,
      sequentialGapPromptTag = sequentialGapTag,
      selectedGroupFilter = resolvedGroupFilter,
      groupVideoCounts = groupVideoCounts,
      ungroupedVideoCount = ungroupedVideoCount,
      homePreviewVideoKey = resolvedHomePreviewVideo?.let { stablePreviewKey(it) },
      homePreviewVideo = resolvedHomePreviewVideo,
      reorderPreviewVideoKey = phase5Bundle.reorderPreviewVideoKey,
      deleteFlowState = phase5Bundle.deleteFlowState,
      individualRenameState = phase5Bundle.individualRenameState,
      bulkRenameFlowState = phase5Bundle.bulkRenameFlowState,
      tagBackupFlowState = phase5Bundle.tagBackupFlowState,
    )
  }
    .catch { err ->
      if (err is CancellationException) throw err
      SafDiagnostics.logError("UI_STATE_COMBINE_EX", "Unhandled exception in uiState combine", err)
      val diagMsg = SafDiagnostics.formatDiagnosticError(
        "UI_STATE_COMBINE_EX",
        "Terjadi kesalahan saat memproses daftar video di UI.",
        err,
      )
      emit(
        MainUiState(
          scanStatus = ScanStatus.Error(diagMsg),
          bannerMessage = diagMsg,
        )
      )
    }
    .flowOn(defaultDispatcher)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = MainUiState(),
    )

  init {
    restoreLastFolderIfAvailable()
  }

  private fun stablePreviewKey(video: VideoItem): String {
    return video.internalVideoId?.takeIf(String::isNotBlank)
      ?: video.documentId.ifBlank { video.uriString }
  }

  private fun isAnyBatchRenameBusy(): Boolean {
    return renameJob?.isActive == true ||
      deleteJob?.isActive == true ||
      renameFlowStateFlow.value is RenameFlowState.Running ||
      renameFlowStateFlow.value is RenameFlowState.PreparingPreview ||
      renumberFlowStateFlow.value is RenumberFlowState.Running ||
      renumberFlowStateFlow.value is RenumberFlowState.PreparingPreview ||
      bulkRenameFlowStateFlow.value is BulkRenameFlowState.Running ||
      bulkRenameFlowStateFlow.value is BulkRenameFlowState.PreparingPreview
  }

  private fun restoreLastFolderIfAvailable() {
    restoreJob?.cancel()
    restoreJob = viewModelScope.launch {
      val prefs = runCatching { preferencesStore.preferencesFlow.first() }.getOrNull()
      val savedFolder = prefs?.lastFolder ?: return@launch
      val uri = runCatching { Uri.parse(savedFolder.treeUriString) }.getOrNull()
      if (uri == null || uri == Uri.EMPTY || savedFolder.treeUriString.isBlank()) {
        hasWritePermissionFlow.value = false
        scanStatusFlow.value = ScanStatus.Error(
          "Akses folder \"${savedFolder.displayName}\" perlu diperiksa. Pilih ulang folder tanpa menghapus data."
        )
        bannerMessageFlow.value =
          "Akses folder \"${savedFolder.displayName}\" perlu diperiksa."
        return@launch
      }

      val (hasRead, canWrite) = withContext(ioDispatcher) {
        val read = runCatching { videoScanner.hasPersistedReadPermission(uri) }.getOrDefault(false)
        val write = if (read) {
          runCatching { videoScanner.hasPersistedWritePermission(uri) }.getOrDefault(false)
        } else {
          false
        }
        read to write
      }

      if (hasRead) {
        hasWritePermissionFlow.value = canWrite
        if (!canWrite) {
          bannerMessageFlow.value =
            "Folder \"${savedFolder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar fitur Rename & Hapus aktif."
        }
        startScanningFolder(uri)
      } else {
        hasWritePermissionFlow.value = false
        // Preserve saved folder & user metadata; prompt user to check SAF permission instead of clearing data
        scanStatusFlow.value = ScanStatus.Error(
          "Akses folder \"${savedFolder.displayName}\" perlu diperiksa karena izin SAF tidak aktif atau dicabut. Pilih ulang folder untuk memulihkan akses."
        )
        bannerMessageFlow.value =
          "Akses folder \"${savedFolder.displayName}\" perlu diperiksa. Data & tag Anda tetap aman."
      }
    }
  }

  fun reportLastSessionDiagnosticCrash(summary: String) {
    SafDiagnostics.logWarn("PREVIOUS_SESSION_CRASH", summary)
    bannerMessageFlow.value = summary
    if (scanStatusFlow.value is ScanStatus.NoFolder) {
      scanStatusFlow.value = ScanStatus.Error(summary)
    }
  }

  fun reportFolderPickerError(message: String) {
    SafDiagnostics.logWarn("PICKER_ERROR", message)
    scanStatusFlow.value = ScanStatus.Error(message)
    bannerMessageFlow.value = message
  }

  @JvmOverloads
  fun onFolderSelected(treeUri: Uri, grantedFlags: Int? = null) {
    val selectionKey = "${treeUri}_${grantedFlags ?: -1}"
    if (folderSelectionJob?.isActive == true && lastSelectionKey == selectionKey) {
      SafDiagnostics.logWarn("3_VM_DUPLICATE_IGNORED", "selectionKey=$selectionKey")
      return
    }
    lastSelectionKey = selectionKey

    SafDiagnostics.markStage(
      "3_VM_FOLDER_SELECTED",
      "uriReceived=true uri=$treeUri scheme=${treeUri.scheme} authority=${treeUri.authority} grantedFlags=${grantedFlags?.let { "0x${it.toString(16)}" } ?: "null"}",
    )

    // Cancel any startup restore or previous selection/scan so there are never competing scans
    restoreJob?.cancel()
    folderSelectionJob?.cancel()
    scanJob?.cancel()

    folderSelectionJob = viewModelScope.launch {
      try {
        if (treeUri == Uri.EMPTY || treeUri.toString().isBlank()) {
          reportFolderPickerError(
            SafDiagnostics.formatDiagnosticError(
              "3_VM_URI_EMPTY",
              "URI folder kosong atau tidak valid. Silakan pilih folder video lagi.",
            )
          )
          return@launch
        }

        val validation = withContext(ioDispatcher) {
          runCatching {
            videoScanner.validateFolderAccess(treeUri, grantedFlags)
          }.getOrElse { error ->
            if (error is CancellationException) throw error
            SafDiagnostics.logError("4_VALIDATE_EXCEPTION", "uri=$treeUri", error)
            SafFolderValidationResult.Invalid(
              SafDiagnostics.formatDiagnosticError(
                "4_VALIDATE_EXCEPTION",
                "Gagal memvalidasi akses folder.",
                error,
              )
            )
          }
        }

        when (validation) {
          is SafFolderValidationResult.Invalid -> {
            SafDiagnostics.logWarn("4_VALIDATE_REJECTED", validation.message)
            scanStatusFlow.value = ScanStatus.Error(validation.message)
            bannerMessageFlow.value = validation.message
            return@launch
          }
          is SafFolderValidationResult.Valid -> {
            SafDiagnostics.markStage(
              "4_VALIDATE_ACCEPTED",
              "folderName=${validation.folderName} persistedRead=${validation.hasPersistedRead} persistedWrite=${validation.hasPersistedWrite}",
            )
            bannerMessageFlow.value = null
            selectedVideoUrisFlow.value = emptySet()
            renameFlowStateFlow.value = RenameFlowState.Idle
            renumberFlowStateFlow.value = RenumberFlowState.Idle
            bulkRenameFlowStateFlow.value = BulkRenameFlowState.Idle
            individualRenameStateFlow.value = IndividualRenameFlowState.Idle
            deleteFlowStateFlow.value = DeleteFlowState.Idle
            homePreviewVideoKeyFlow.value = null
            reorderPreviewVideoKeyFlow.value = null
            selectedGroupFilterFlow.value = GroupFilter.All
            workingOrderByTagFlow.value = emptyMap()
            dismissedGapTagsFlow.value = emptySet()

            hasWritePermissionFlow.value = validation.hasPersistedWrite
            if (!validation.hasPersistedRead) {
              bannerMessageFlow.value =
                "Izin permanen tidak diberikan oleh penyedia; folder dibuka untuk sesi saat ini."
            } else if (!validation.hasPersistedWrite) {
              bannerMessageFlow.value =
                "Folder dibuka dalam mode baca saja karena penyedia penyimpanan tidak memberi izin tulis."
            }

            SafDiagnostics.markStage("5_SAVE_PREFS_START", "folderName=${validation.folderName}")
            runCatching {
              preferencesStore.saveLastFolder(treeUri.toString(), validation.folderName)
            }.onSuccess {
              SafDiagnostics.markStage("5_SAVE_PREFS_END", "saved=true")
            }.onFailure { err ->
              SafDiagnostics.logError("5_SAVE_PREFS_ERR", "uri=$treeUri", err)
              bannerMessageFlow.value = SafDiagnostics.formatDiagnosticError(
                "5_SAVE_PREFS_ERR",
                "Gagal menyimpan preferensi folder.",
                err,
              )
            }

            startScanningFolder(treeUri)
          }
        }
      } catch (ce: CancellationException) {
        SafDiagnostics.logWarn("3_VM_SELECTION_CANCELLED", "uri=$treeUri")
        throw ce
      } catch (t: Throwable) {
        SafDiagnostics.logError("3_VM_SELECTION_UNEXPECTED_EX", "uri=$treeUri", t)
        val diag = SafDiagnostics.formatDiagnosticError(
          "3_VM_SELECTION_UNEXPECTED_EX",
          "Terjadi exception saat memproses folder terpilih.",
          t,
        )
        scanStatusFlow.value = ScanStatus.Error(diag)
        bannerMessageFlow.value = diag
      }
    }
  }

  fun rescanCurrentFolder() {
    val currentUriStr = uiState.value.folderInfo?.treeUriString ?: return
    val parsedUri = runCatching { Uri.parse(currentUriStr) }.getOrNull()
    if (parsedUri == null) {
      scanStatusFlow.value = ScanStatus.Error("URI folder tersimpan tidak valid. Silakan pilih ulang folder.")
      return
    }
    bannerMessageFlow.value = null
    startScanningFolder(parsedUri)
  }

  private fun startScanningFolder(treeUri: Uri) {
    scanJob?.cancel()
    scanJob = viewModelScope.launch {
      SafDiagnostics.markStage("6_VM_SCAN_LAUNCH", "uri=$treeUri")
      rawVideosFlow.value = emptyList()
      scanStatusFlow.value = ScanStatus.Scanning(0)

      videoScanner.scanFolder(treeUri)
        .catch { error ->
          if (error is CancellationException) throw error
          SafDiagnostics.logError("6_VM_SCAN_FLOW_CATCH", "uri=$treeUri", error)
          val diag = SafDiagnostics.formatDiagnosticError(
            "6_VM_SCAN_FLOW_CATCH",
            "Akses folder bermasalah saat pemindaian.",
            error,
          )
          scanStatusFlow.value = ScanStatus.Error(diag)
          bannerMessageFlow.value = diag
        }
        .collect { event ->
          when (event) {
            is ScanEvent.Progress -> {
              SafDiagnostics.markStage("7_VM_SCAN_PROGRESS", "count=${event.discoveredCount}")
              scanStatusFlow.value = ScanStatus.Scanning(event.discoveredCount)
            }
            is ScanEvent.PartialBatch -> {
              SafDiagnostics.markStage("7_VM_SCAN_PARTIAL", "count=${event.videos.size}")
              rawVideosFlow.value = event.videos
            }
            is ScanEvent.Completed -> {
              SafDiagnostics.markStage("8_VM_SCAN_COMPLETED", "count=${event.videos.size}")
              rawVideosFlow.value = event.videos
              scanStatusFlow.value = ScanStatus.Ready
              cacheSizeBytesFlow.value = withContext(ioDispatcher) {
                runCatching { thumbnailLoader.calculateDiskCacheBytes() }.getOrDefault(0L)
              }
              SafDiagnostics.markStage("8B_RECONCILE_START", "count=${event.videos.size}")
              runCatching {
                tagStore.reconcileScannedFolder(treeUri.toString(), event.videos)
              }.onSuccess {
                SafDiagnostics.markStage("8C_RECONCILE_END", "ok=true")
              }.onFailure { err ->
                SafDiagnostics.logError("8C_RECONCILE_ERR", "uri=$treeUri", err)
                bannerMessageFlow.value = SafDiagnostics.formatDiagnosticError(
                  "8C_RECONCILE_ERR",
                  "Daftar video dimuat, namun sinkronisasi tag gagal.",
                  err,
                )
              }
            }
            is ScanEvent.Failed -> {
              SafDiagnostics.logWarn("7_VM_SCAN_FAILED_EVENT", event.message)
              scanStatusFlow.value = ScanStatus.Error(event.message)
              bannerMessageFlow.value = event.message
            }
          }
        }
    }
  }

  fun onSearchQueryChanged(query: String) {
    searchQueryFlow.value = query
  }

  fun onViewModeSelected(viewMode: ViewMode) {
    viewModelScope.launch {
      preferencesStore.saveViewMode(viewMode)
    }
  }

  fun onSortFieldSelected(field: SortField) {
    viewModelScope.launch {
      val current = uiState.value.sortConfig
      val nextConfig = if (current.field == field) {
        current.copy(
          direction = if (current.direction == SortDirection.ASCENDING) {
            SortDirection.DESCENDING
          } else {
            SortDirection.ASCENDING
          }
        )
      } else {
        val defaultDir = when (field) {
          SortField.NAME -> SortDirection.ASCENDING
          SortField.DATE, SortField.SIZE, SortField.DURATION -> SortDirection.DESCENDING
        }
        SortConfig(field = field, direction = defaultDir)
      }
      preferencesStore.saveSortConfig(nextConfig)
    }
  }

  fun toggleLocalProcessedStatus(uriString: String) {
    viewModelScope.launch {
      preferencesStore.toggleProcessedUri(uriString)
    }
  }

  fun resetLocalProcessedStatuses() {
    viewModelScope.launch {
      preferencesStore.clearProcessedUris()
      bannerMessageFlow.value = "Status lokal sementara berhasil direset."
    }
  }

  fun clearThumbnailAndDurationCache() {
    viewModelScope.launch(ioDispatcher) {
      thumbnailLoader.clearCache()
      videoScanner.clearDurationCache()
      cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
      bannerMessageFlow.value = "Cache thumbnail & durasi berhasil dibersihkan."
    }
  }

  fun dismissBanner() {
    bannerMessageFlow.value = null
  }

  // --- Phase 5: Group Filter & Inline Preview Management ---

  fun setGroupFilter(filter: GroupFilter) {
    selectedGroupFilterFlow.value = filter
    if (filter is GroupFilter.ByTag) {
      activeTagIdFlow.value = filter.tagId
    }
  }

  fun selectAllVideosInGroup(tagId: String) {
    val assignments = tagStore.assignmentsFlow
    viewModelScope.launch {
      val assignedUris = assignments.first()
        .filter { it.tagId == tagId }
        .mapTo(HashSet()) { it.videoUriString }
      val targetUris = rawVideosFlow.value
        .filter { it.uriString in assignedUris }
        .mapTo(LinkedHashSet()) { it.uriString }
      selectedVideoUrisFlow.value = targetUris
      selectedGroupFilterFlow.value = GroupFilter.ByTag(tagId)
      activeTagIdFlow.value = tagId
    }
  }

  private fun resolveLatestVideo(video: VideoItem): VideoItem {
    val currentList = rawVideosFlow.value
    return currentList.firstOrNull { it.uriString == video.uriString }
      ?: currentList.firstOrNull { video.documentId.isNotBlank() && it.documentId == video.documentId }
      ?: currentList.firstOrNull { !video.internalVideoId.isNullOrBlank() && it.internalVideoId == video.internalVideoId }
      ?: video
  }

  fun setHomePreviewVideo(video: VideoItem?) {
    if (video == null) {
      homePreviewVideoKeyFlow.value = null
      return
    }
    val latest = resolveLatestVideo(video)
    val context = appContext
    if (context == null) {
      homePreviewVideoKeyFlow.value = stablePreviewKey(latest)
      return
    }
    viewModelScope.launch {
      val check = withContext(ioDispatcher) {
        validateSafVideoUri(
          context = context,
          rawUriString = latest.uriString,
          activeFolderTreeUriString = uiState.value.folderInfo?.treeUriString,
          documentId = latest.documentId,
        )
      }
      when (check) {
        is SafPlaybackCheckResult.Ready -> {
          val resolvedUri = check.playableUri.toString()
          if (resolvedUri != latest.uriString || latest.loadErrorMessage != null) {
            rawVideosFlow.value = rawVideosFlow.value.map { item ->
              if (item.uriString == latest.uriString) {
                item.copy(uriString = resolvedUri, loadErrorMessage = null)
              } else {
                item
              }
            }
          }
          homePreviewVideoKeyFlow.value = stablePreviewKey(latest)
        }
        is SafPlaybackCheckResult.Error -> {
          rawVideosFlow.value = rawVideosFlow.value.map { item ->
            if (item.uriString == latest.uriString) {
              item.copy(loadErrorMessage = check.message)
            } else {
              item
            }
          }
          bannerMessageFlow.value = "${latest.name}: ${check.message}"
        }
      }
    }
  }

  fun setReorderPreviewVideo(video: VideoItem?) {
    if (video == null) {
      reorderPreviewVideoKeyFlow.value = null
      return
    }
    val latest = resolveLatestVideo(video)
    val context = appContext
    if (context == null) {
      reorderPreviewVideoKeyFlow.value = stablePreviewKey(latest)
      return
    }
    viewModelScope.launch {
      val check = withContext(ioDispatcher) {
        validateSafVideoUri(
          context = context,
          rawUriString = latest.uriString,
          activeFolderTreeUriString = uiState.value.folderInfo?.treeUriString,
          documentId = latest.documentId,
        )
      }
      when (check) {
        is SafPlaybackCheckResult.Ready -> {
          val resolvedUri = check.playableUri.toString()
          if (resolvedUri != latest.uriString || latest.loadErrorMessage != null) {
            rawVideosFlow.value = rawVideosFlow.value.map { item ->
              if (item.uriString == latest.uriString) {
                item.copy(uriString = resolvedUri, loadErrorMessage = null)
              } else {
                item
              }
            }
          }
          reorderPreviewVideoKeyFlow.value = stablePreviewKey(latest)
        }
        is SafPlaybackCheckResult.Error -> {
          rawVideosFlow.value = rawVideosFlow.value.map { item ->
            if (item.uriString == latest.uriString) {
              item.copy(loadErrorMessage = check.message)
            } else {
              item
            }
          }
          bannerMessageFlow.value = "${latest.name}: ${check.message}"
        }
      }
    }
  }

  fun requestOpenPlayer(
    video: VideoItem,
    onReady: (VideoItem) -> Unit,
  ) {
    val latest = resolveLatestVideo(video)
    val context = appContext
    if (context == null) {
      homePreviewVideoKeyFlow.value = null
      reorderPreviewVideoKeyFlow.value = null
      onReady(latest)
      return
    }

    viewModelScope.launch {
      val check = withContext(ioDispatcher) {
        validateSafVideoUri(
          context = context,
          rawUriString = latest.uriString,
          activeFolderTreeUriString = uiState.value.folderInfo?.treeUriString,
          documentId = latest.documentId,
        )
      }
      when (check) {
        is SafPlaybackCheckResult.Ready -> {
          // Stop any active inline preview player before navigating to fullscreen player
          homePreviewVideoKeyFlow.value = null
          reorderPreviewVideoKeyFlow.value = null
          val resolvedUri = check.playableUri.toString()
          val playableVideo = latest.copy(uriString = resolvedUri, loadErrorMessage = null)
          if (resolvedUri != latest.uriString || latest.loadErrorMessage != null) {
            rawVideosFlow.value = rawVideosFlow.value.map { item ->
              if (item.uriString == latest.uriString) playableVideo else item
            }
          }
          onReady(playableVideo)
        }
        is SafPlaybackCheckResult.Error -> {
          rawVideosFlow.value = rawVideosFlow.value.map { item ->
            if (item.uriString == latest.uriString) {
              item.copy(loadErrorMessage = check.message)
            } else {
              item
            }
          }
          bannerMessageFlow.value = "${latest.name}: ${check.message}"
        }
      }
    }
  }

  // --- Phase 2: Tag Manager & Multi-Select Actions ---

  fun onTagSearchQueryChanged(query: String) {
    tagSearchQueryFlow.value = query
  }

  fun toggleActiveTagSelection(tagId: String) {
    activeTagIdFlow.value = if (activeTagIdFlow.value == tagId) null else tagId
  }

  fun setActiveTagId(tagId: String?) {
    activeTagIdFlow.value = tagId
    if (tagId != null) {
      selectedGroupFilterFlow.value = GroupFilter.ByTag(tagId)
    }
  }

  suspend fun createTag(rawName: String): TagMutationResult {
    val result = tagStore.createTag(rawName)
    if (result is TagMutationResult.Success) {
      activeTagIdFlow.value = result.tag.id
    }
    return result
  }

  suspend fun renameTag(tagId: String, rawNewName: String): TagMutationResult {
    return tagStore.renameTag(tagId, rawNewName)
  }

  fun deleteTag(tagId: String) {
    viewModelScope.launch {
      if (activeTagIdFlow.value == tagId) {
        activeTagIdFlow.value = null
      }
      if ((selectedGroupFilterFlow.value as? GroupFilter.ByTag)?.tagId == tagId) {
        selectedGroupFilterFlow.value = GroupFilter.All
      }
      tagStore.deleteTag(tagId)
      bannerMessageFlow.value = "Tag dihapus. File video dan nama file asli tetap aman."
    }
  }

  fun toggleVideoSelection(videoUriString: String) {
    val current = selectedVideoUrisFlow.value
    selectedVideoUrisFlow.value = if (videoUriString in current) {
      current - videoUriString
    } else {
      current + videoUriString
    }
  }

  fun selectAllDisplayedVideos() {
    selectedVideoUrisFlow.value = uiState.value.displayedVideos.mapTo(LinkedHashSet()) { it.uriString }
  }

  fun selectAllFolderVideos() {
    selectedVideoUrisFlow.value = rawVideosFlow.value.mapTo(LinkedHashSet()) { it.uriString }
  }

  fun clearVideoSelection() {
    selectedVideoUrisFlow.value = emptySet()
  }

  // --- Phase 5E: Tag Backup Export & Import (JSON via SAF + Room Transaction) ---

  fun exportTagsToSafUri(uri: Uri) {
    val context = appContext
    if (context == null) {
      tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
        title = "Ekspor Tag Gagal",
        reason = "Konteks aplikasi tidak tersedia untuk mengakses SAF.",
      )
      return
    }

    tagBackupFlowStateFlow.value = TagBackupFlowState.Exporting
    viewModelScope.launch {
      val snapshot = tagStore.getAllTagsSnapshot()
      if (snapshot.isEmpty()) {
        tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
          title = "Ekspor Tag Gagal",
          reason = "Belum ada tag tersimpan untuk diekspor.",
        )
        return@launch
      }

      val writeResult = withContext(ioDispatcher) {
        runCatching {
          val json = TagBackupSerializer.encodeTagsToJson(snapshot)
          val outputStream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Penyedia penyimpanan SAF menolak penulisan ke file ini.")
          outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(json)
            writer.flush()
          }
          resolveSafDisplayName(context, uri)
        }
      }

      writeResult.fold(
        onSuccess = { fileName ->
          tagBackupFlowStateFlow.value = TagBackupFlowState.ExportCompleted(
            fileName = fileName,
            tagCount = snapshot.size,
          )
          bannerMessageFlow.value = "Berhasil mengekspor ${snapshot.size} tag ke \"$fileName\"."
        },
        onFailure = { error ->
          tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
            title = "Ekspor Tag Gagal",
            reason = error.localizedMessage ?: "Gagal menulis file backup JSON melalui SAF.",
          )
        },
      )
    }
  }

  fun inspectImportTagsSafUri(uri: Uri) {
    val context = appContext
    if (context == null) {
      tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
        title = "Impor Tag Gagal",
        reason = "Konteks aplikasi tidak tersedia untuk membaca SAF.",
      )
      return
    }

    tagBackupFlowStateFlow.value = TagBackupFlowState.ValidatingImport
    viewModelScope.launch {
      val readResult = withContext(ioDispatcher) {
        runCatching {
          val fileName = resolveSafDisplayName(context, uri)
          val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("File backup tidak dapat dibuka dari penyedia SAF.")
          val rawText = inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val content = reader.readText()
            if (content.length > 5_000_000) {
              throw IllegalArgumentException("Ukuran file JSON terlalu besar (maksimal 5 MB).")
            }
            content
          }
          fileName to rawText
        }
      }

      readResult.fold(
        onSuccess = { (fileName, rawJson) ->
          inspectImportTagsJson(fileName = fileName, rawJson = rawJson)
        },
        onFailure = { error ->
          tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
            title = "Impor Tag Dibatalkan",
            reason = error.localizedMessage ?: "Gagal membaca file backup JSON.",
          )
        },
      )
    }
  }

  fun inspectImportTagsJson(fileName: String, rawJson: String) {
    tagBackupFlowStateFlow.value = TagBackupFlowState.ValidatingImport
    viewModelScope.launch {
      val parsed = withContext(defaultDispatcher) {
        TagBackupSerializer.parseAndValidate(rawJson)
      }
      when (parsed) {
        is TagBackupParseResult.Error -> {
          tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
            title = "File Backup Tidak Valid",
            reason = "${parsed.message} Tag yang sudah ada tetap aman dan tidak diubah.",
          )
        }
        is TagBackupParseResult.Success -> {
          val preview = tagStore.previewTagImport(
            fileName = fileName,
            schemaVersion = parsed.schemaVersion,
            exportedAtMs = parsed.exportedAtMs,
            entries = parsed.entries,
          )
          tagBackupFlowStateFlow.value = TagBackupFlowState.ImportPreviewReady(
            preview = preview,
            policy = TagBackupDuplicatePolicy.SKIP_DUPLICATES,
          )
        }
      }
    }
  }

  fun setTagImportDuplicatePolicy(policy: TagBackupDuplicatePolicy) {
    val current = tagBackupFlowStateFlow.value as? TagBackupFlowState.ImportPreviewReady ?: return
    tagBackupFlowStateFlow.value = current.copy(policy = policy)
  }

  fun confirmTagImport() {
    val ready = tagBackupFlowStateFlow.value as? TagBackupFlowState.ImportPreviewReady ?: return
    tagBackupFlowStateFlow.value = TagBackupFlowState.Importing
    viewModelScope.launch {
      val importResult = runCatching {
        tagStore.executeTagImport(
          entries = ready.preview.entries,
          policy = ready.policy,
        )
      }
      importResult.fold(
        onSuccess = { result ->
          tagBackupFlowStateFlow.value = TagBackupFlowState.ImportCompleted(result)
          bannerMessageFlow.value =
            "Impor tag selesai: ${result.importedNewCount} baru, ${result.updatedExistingCount} diperbarui, ${result.skippedDuplicateCount} dilewati."
        },
        onFailure = { error ->
          tagBackupFlowStateFlow.value = TagBackupFlowState.Failed(
            title = "Impor Tag Gagal",
            reason = "Transaksi Room dibatalkan (${error.localizedMessage ?: "kesalahan database"}). Tag yang sudah ada tetap dipertahankan.",
          )
        },
      )
    }
  }

  fun dismissTagBackupFlow() {
    val state = tagBackupFlowStateFlow.value
    if (state is TagBackupFlowState.Exporting ||
      state is TagBackupFlowState.ValidatingImport ||
      state is TagBackupFlowState.Importing
    ) {
      return
    }
    tagBackupFlowStateFlow.value = TagBackupFlowState.Idle
  }

  private fun resolveSafDisplayName(context: Context, uri: Uri): String {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val name = cursor.getString(idx)
              if (!name.isNullOrBlank()) return name
            }
          }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: "backup_tag.json"
  }

  fun applyTagToVideos(tagId: String, targetVideoUris: Set<String>) {
    val treeUri = uiState.value.folderInfo?.treeUriString ?: return
    val videosByUri = rawVideosFlow.value.associateBy { it.uriString }
    val targetVideos = targetVideoUris.mapNotNull { videosByUri[it] }
    if (targetVideos.isEmpty()) return

    val tagName = uiState.value.allTags.firstOrNull { it.id == tagId }?.name
    viewModelScope.launch {
      tagStore.assignTagToVideos(
        tagId = tagId,
        treeUriString = treeUri,
        videos = targetVideos,
      )
      activeTagIdFlow.value = tagId
      selectedVideoUrisFlow.value = emptySet()
      if (tagName != null) {
        bannerMessageFlow.value =
          "Kelompok/tag \"$tagName\" diterapkan ke ${targetVideos.size} video (nama file asli tidak diubah)."
      }
    }
  }

  fun removeTagFromVideos(targetVideoUris: Set<String>) {
    if (targetVideoUris.isEmpty()) return
    viewModelScope.launch {
      targetVideoUris.forEach { uri ->
        tagStore.removeTagFromVideo(uri)
      }
      selectedVideoUrisFlow.value = emptySet()
      bannerMessageFlow.value = "Kelompok/tag pada ${targetVideoUris.size} video dihapus."
    }
  }

  fun clearMissingInspectionAssignment(videoUriString: String) {
    viewModelScope.launch {
      tagStore.removeTagFromVideo(videoUriString)
    }
  }

  // --- Phase 3: Automatic Physical File Renamer ---

  fun prepareRenameWithTag(tagId: String, targetVideoUris: Set<String>) {
    if (isAnyBatchRenameBusy()) return

    val folder = uiState.value.folderInfo ?: return
    val tag = uiState.value.allTags.firstOrNull { it.id == tagId } ?: return

    val orderedTargets = uiState.value.displayedVideos.filter { it.uriString in targetVideoUris }
    val fallbackTargets = if (orderedTargets.isNotEmpty()) {
      orderedTargets
    } else {
      rawVideosFlow.value.filter { it.uriString in targetVideoUris }
    }
    if (fallbackTargets.isEmpty()) return

    val treeUri = Uri.parse(folder.treeUriString)
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      renameFlowStateFlow.value = RenameFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Silakan pilih ulang folder melalui tombol GANTI FOLDER untuk mengaktifkan rename fisik.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    renameFlowStateFlow.value = RenameFlowState.PreparingPreview(
      tag = tag,
      totalCount = fallbackTargets.size,
    )

    viewModelScope.launch {
      val siblingNamesByParent = HashMap<String, Set<String>>()
      val distinctParents = fallbackTargets.map { it.parentDocumentId }.distinct()
      for (parentId in distinctParents) {
        siblingNamesByParent[parentId] = videoScanner.querySiblingFileNames(treeUri, parentId)
      }

      val allCurrentVideos = rawVideosFlow.value
      val currentUriSet = allCurrentVideos.mapTo(HashSet()) { it.uriString }
      val allExistingNames = HashSet<String>().apply {
        allCurrentVideos.forEach { add(it.name) }
        siblingNamesByParent.values.forEach { addAll(it) }
      }

      val activeHistoryNames = tagStore
        .getSuccessfulRenameHistoryForTag(folder.treeUriString, tag.id)
        .filter { entry ->
          val targetUri = entry.newUriString
          targetUri != null && (targetUri in currentUriSet || entry.newName in allExistingNames)
        }
        .map { it.newName }

      val previewItems = withContext(defaultDispatcher) {
        RenameNumberingEngine.buildPreviewPlan(
          tagName = tag.name,
          selectedVideos = fallbackTargets,
          allExistingFolderNames = allExistingNames,
          siblingNamesByParent = siblingNamesByParent,
          historyNewNamesForTag = activeHistoryNames,
        )
      }

      renameFlowStateFlow.value = RenameFlowState.PreviewReady(
        tag = tag,
        items = previewItems,
      )
    }
  }

  fun dismissRenameFlow() {
    if (renameFlowStateFlow.value is RenameFlowState.Running) return
    renameFlowStateFlow.value = RenameFlowState.Idle
  }

  fun confirmAndExecuteRename() {
    val previewState = renameFlowStateFlow.value as? RenameFlowState.PreviewReady ?: return
    if (renameJob?.isActive == true) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    val tag = previewState.tag
    val items = previewState.items

    renameJob = viewModelScope.launch {
      val targetKeys = items.flatMapTo(HashSet()) { listOf(stablePreviewKey(it.video), it.video.uriString) }
      var stopped = false
      if (homePreviewVideoKeyFlow.value != null && homePreviewVideoKeyFlow.value in targetKeys) {
        homePreviewVideoKeyFlow.value = null
        stopped = true
      }
      if (reorderPreviewVideoKeyFlow.value != null && reorderPreviewVideoKeyFlow.value in targetKeys) {
        reorderPreviewVideoKeyFlow.value = null
        stopped = true
      }
      if (stopped) {
        delay(120L)
      }
      val results = ArrayList<RenameFileResult>(items.size)
      var successCount = 0
      var failedCount = 0

      for ((index, preview) in items.withIndex()) {
        renameFlowStateFlow.value = RenameFlowState.Running(
          tag = tag,
          currentIndex = index + 1,
          totalCount = items.size,
          currentFileName = preview.oldName,
        )

        when (
          val safResult = videoScanner.renameVideoDocument(
            treeUri = treeUri,
            video = preview.video,
            targetDisplayName = preview.newName,
          )
        ) {
          is SafRenameResult.Success -> {
            successCount++
            val oldUri = preview.video.uriString
            val newUri = safResult.newUriString
            val actualNewName = safResult.actualNewName
            val actualLastMod = safResult.actualLastModifiedMs

            withContext(ioDispatcher) {
              thumbnailLoader.migrateThumbnailCache(
                oldUriString = oldUri,
                newUriString = newUri,
                sizeBytes = preview.video.sizeBytes,
                oldLastModifiedMs = preview.video.lastModifiedMs,
                newLastModifiedMs = actualLastMod,
              )
            }
            preferencesStore.migrateProcessedUri(
              oldUriString = oldUri,
              newUriString = newUri,
              markNewProcessed = true,
            )

            tagStore.recordRenameHistory(
              oldName = preview.oldName,
              newName = actualNewName,
              oldUriString = oldUri,
              newUriString = newUri,
              documentId = preview.video.documentId,
              newDocumentId = safResult.newDocumentId,
              treeUriString = folder.treeUriString,
              tagId = tag.id,
              tagName = tag.name,
              status = RenameHistoryStatus.SUCCESS,
            )
            tagStore.updateAssignmentAfterPhysicalRename(
              oldUriString = oldUri,
              newUriString = newUri,
              newDocumentId = safResult.newDocumentId,
              treeUriString = folder.treeUriString,
              actualNewName = actualNewName,
              sizeBytes = preview.video.sizeBytes,
              lastModifiedMs = actualLastMod,
              tagId = tag.id,
            )

            rawVideosFlow.value = rawVideosFlow.value.map { video ->
              if (video.uriString == oldUri) {
                video.copy(
                  uriString = newUri,
                  documentId = safResult.newDocumentId,
                  name = actualNewName,
                  formatLabel = VideoFormatValidator.extractFormatLabel(actualNewName, video.mimeType),
                  lastModifiedMs = actualLastMod,
                )
              } else {
                video
              }
            }

            results.add(
              RenameFileResult(
                oldName = preview.oldName,
                targetNewName = preview.newName,
                actualNewName = actualNewName,
                succeeded = true,
              )
            )
          }
          is SafRenameResult.Failed -> {
            failedCount++
            tagStore.recordRenameHistory(
              oldName = preview.oldName,
              newName = preview.newName,
              oldUriString = preview.video.uriString,
              newUriString = null,
              documentId = preview.video.documentId,
              newDocumentId = null,
              treeUriString = folder.treeUriString,
              tagId = tag.id,
              tagName = tag.name,
              status = RenameHistoryStatus.FAILED,
              errorMessage = safResult.message,
            )
            results.add(
              RenameFileResult(
                oldName = preview.oldName,
                targetNewName = preview.newName,
                actualNewName = null,
                succeeded = false,
                errorMessage = safResult.message,
              )
            )
          }
        }
      }

      selectedVideoUrisFlow.value = emptySet()
      activeTagIdFlow.value = tag.id
      cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
      tagStore.reconcileScannedFolder(folder.treeUriString, rawVideosFlow.value)

      renameFlowStateFlow.value = RenameFlowState.Completed(
        tagName = tag.name,
        results = results,
        successCount = successCount,
        failedCount = failedCount,
      )
    }
  }

  // --- Phase 5: Physical SAF Video Deletion ---

  fun requestDeleteCurrentSelection() {
    val selectedSet = selectedVideoUrisFlow.value
    if (selectedSet.isEmpty()) return
    val ordered = uiState.value.displayedVideos.filter { it.uriString in selectedSet }
    val resolved = if (ordered.size == selectedSet.size) {
      ordered
    } else {
      val inViewUris = ordered.mapTo(HashSet()) { it.uriString }
      val offFilter = rawVideosFlow.value.filter { it.uriString in selectedSet && it.uriString !in inViewUris }
      ordered + offFilter
    }
    requestDeleteVideos(resolved)
  }

  fun requestDeleteVideos(videos: List<VideoItem>) {
    if (videos.isEmpty() || isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      deleteFlowStateFlow.value = DeleteFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar penghapusan file fisik diizinkan.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    val activePreviewKeys = setOfNotNull(
      homePreviewVideoKeyFlow.value,
      reorderPreviewVideoKeyFlow.value,
    )
    val touchesActivePlayback = videos.any { video ->
      stablePreviewKey(video) in activePreviewKeys || video.uriString in activePreviewKeys
    }

    deleteFlowStateFlow.value = DeleteFlowState.Confirming(
      videos = videos,
      hasActivePlayback = touchesActivePlayback,
    )
  }

  fun dismissDeleteFlow() {
    if (deleteFlowStateFlow.value is DeleteFlowState.Running) return
    deleteFlowStateFlow.value = DeleteFlowState.Idle
  }

  fun confirmDeleteVideos() {
    val confirming = deleteFlowStateFlow.value as? DeleteFlowState.Confirming ?: return
    if (deleteJob?.isActive == true || isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    val targets = confirming.videos

    deleteJob = viewModelScope.launch {
      // Stop playback/preview BEFORE deleting physical file descriptors
      val targetKeys = targets.flatMapTo(HashSet()) { listOf(stablePreviewKey(it), it.uriString) }
      var stoppedPreview = false
      if (homePreviewVideoKeyFlow.value != null && homePreviewVideoKeyFlow.value in targetKeys) {
        homePreviewVideoKeyFlow.value = null
        stoppedPreview = true
      }
      if (reorderPreviewVideoKeyFlow.value != null && reorderPreviewVideoKeyFlow.value in targetKeys) {
        reorderPreviewVideoKeyFlow.value = null
        stoppedPreview = true
      }
      if (stoppedPreview) {
        delay(150L)
      }

      val results = ArrayList<DeleteFileResult>(targets.size)
      val deletedUris = HashSet<String>()
      val deletedInternalIds = HashSet<String>()
      var successCount = 0
      var failedCount = 0

      for ((index, video) in targets.withIndex()) {
        deleteFlowStateFlow.value = DeleteFlowState.Running(
          currentIndex = index + 1,
          totalCount = targets.size,
          currentFileName = video.name,
        )

        when (val safResult = videoScanner.deleteVideoDocument(treeUri, video)) {
          SafDeleteResult.Success -> {
            successCount++
            deletedUris.add(video.uriString)
            video.internalVideoId?.takeIf(String::isNotBlank)?.let { deletedInternalIds.add(it) }

            tagStore.removeDeletedVideoMetadata(
              treeUriString = folder.treeUriString,
              videoUriString = video.uriString,
              affectedTagId = video.assignedTagId,
            )
            results.add(
              DeleteFileResult(
                videoName = video.name,
                uriString = video.uriString,
                succeeded = true,
              )
            )
          }
          is SafDeleteResult.Failed -> {
            failedCount++
            if (safResult.reason == com.example.data.SafRenameFailureReason.WRITE_PERMISSION_DENIED) {
              hasWritePermissionFlow.value = false
            }
            results.add(
              DeleteFileResult(
                videoName = video.name,
                uriString = video.uriString,
                succeeded = false,
                errorMessage = safResult.message,
              )
            )
          }
        }
      }

      if (deletedUris.isNotEmpty()) {
        preferencesStore.removeProcessedUris(deletedUris)
        selectedVideoUrisFlow.value = selectedVideoUrisFlow.value - deletedUris
        rawVideosFlow.value = rawVideosFlow.value.filterNot { it.uriString in deletedUris }
        if (deletedInternalIds.isNotEmpty()) {
          workingOrderByTagFlow.value = workingOrderByTagFlow.value.mapValues { (_, ids) ->
            ids.filterNot { it in deletedInternalIds }
          }
        }
      }

      cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
      deleteFlowStateFlow.value = DeleteFlowState.Completed(
        results = results,
        successCount = successCount,
        failedCount = failedCount,
      )
    }
  }

  // --- Phase 5: Quick Individual Rename ---

  fun openIndividualRename(video: VideoItem) {
    if (isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      individualRenameStateFlow.value = IndividualRenameFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar nama video dapat diubah.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    val extWithDot = RenameNumberingEngine.extractOriginalExtensionWithDot(video.name)
    val baseName = if (extWithDot.isNotEmpty()) {
      video.name.removeSuffix(extWithDot)
    } else {
      video.name
    }

    individualRenameStateFlow.value = IndividualRenameFlowState.Editing(
      video = video,
      currentBaseName = baseName,
      extensionWithDot = extWithDot,
      errorMessage = null,
      isSubmitting = false,
    )
  }

  fun dismissIndividualRename() {
    val current = individualRenameStateFlow.value
    if (current is IndividualRenameFlowState.Editing && current.isSubmitting) return
    individualRenameStateFlow.value = IndividualRenameFlowState.Idle
  }

  fun executeIndividualRename(rawNewBaseName: String) {
    val editing = individualRenameStateFlow.value as? IndividualRenameFlowState.Editing ?: return
    if (editing.isSubmitting || isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)

    val validationError = RenameNumberingEngine.validateBaseName(rawNewBaseName)
    if (validationError != null) {
      individualRenameStateFlow.value = editing.copy(errorMessage = validationError)
      return
    }

    val cleanedBase = com.example.data.TagValidator.normalizeInput(rawNewBaseName)
    val targetFileName = "$cleanedBase${editing.extensionWithDot}"
    if (targetFileName == editing.video.name) {
      individualRenameStateFlow.value = editing.copy(
        errorMessage = "Nama baru sama dengan nama file saat ini."
      )
      return
    }

    individualRenameStateFlow.value = editing.copy(
      errorMessage = null,
      isSubmitting = true,
    )

    viewModelScope.launch {
      val parentId = editing.video.parentDocumentId
      val siblingDocs = videoScanner.querySiblingDocumentsWithIds(treeUri, parentId)
      val hasCollision = siblingDocs.any { (docId, siblingName) ->
        docId != editing.video.documentId &&
          siblingName.equals(targetFileName, ignoreCase = true)
      }
      if (hasCollision) {
        individualRenameStateFlow.value = editing.copy(
          errorMessage = "Konflik nama: \"$targetFileName\" sudah digunakan di folder yang sama.",
          isSubmitting = false,
        )
        return@launch
      }

      when (
        val safResult = videoScanner.renameVideoDocument(
          treeUri = treeUri,
          video = editing.video,
          targetDisplayName = targetFileName,
        )
      ) {
        is SafRenameResult.Success -> {
          val oldUri = editing.video.uriString
          val newUri = safResult.newUriString
          val actualNewName = safResult.actualNewName
          val actualLastMod = safResult.actualLastModifiedMs

          withContext(ioDispatcher) {
            thumbnailLoader.migrateThumbnailCache(
              oldUriString = oldUri,
              newUriString = newUri,
              sizeBytes = editing.video.sizeBytes,
              oldLastModifiedMs = editing.video.lastModifiedMs,
              newLastModifiedMs = actualLastMod,
            )
          }
          preferencesStore.migrateProcessedUri(
            oldUriString = oldUri,
            newUriString = newUri,
            markNewProcessed = editing.video.isProcessedLocal,
          )

          val effectiveTagId = editing.video.assignedTagId.orEmpty()
          val effectiveTagName = editing.video.assignedTagName ?: "Rename Individual"
          tagStore.recordRenameHistory(
            oldName = editing.video.name,
            newName = actualNewName,
            oldUriString = oldUri,
            newUriString = newUri,
            documentId = editing.video.documentId,
            newDocumentId = safResult.newDocumentId,
            treeUriString = folder.treeUriString,
            tagId = effectiveTagId,
            tagName = effectiveTagName,
            status = RenameHistoryStatus.SUCCESS,
          )
          if (effectiveTagId.isNotBlank()) {
            tagStore.updateAssignmentAfterPhysicalRename(
              oldUriString = oldUri,
              newUriString = newUri,
              newDocumentId = safResult.newDocumentId,
              treeUriString = folder.treeUriString,
              actualNewName = actualNewName,
              sizeBytes = editing.video.sizeBytes,
              lastModifiedMs = actualLastMod,
              tagId = effectiveTagId,
              fallbackInternalId = editing.video.internalVideoId.orEmpty(),
            )
          }

          val updatedVideo = editing.video.copy(
            uriString = newUri,
            documentId = safResult.newDocumentId,
            name = actualNewName,
            formatLabel = VideoFormatValidator.extractFormatLabel(actualNewName, editing.video.mimeType),
            lastModifiedMs = actualLastMod,
          )
          rawVideosFlow.value = rawVideosFlow.value.map { video ->
            if (video.uriString == oldUri) updatedVideo else video
          }
          if (homePreviewVideoKeyFlow.value == oldUri) {
            homePreviewVideoKeyFlow.value = stablePreviewKey(updatedVideo)
          }
          if (reorderPreviewVideoKeyFlow.value == oldUri) {
            reorderPreviewVideoKeyFlow.value = stablePreviewKey(updatedVideo)
          }
          if (oldUri in selectedVideoUrisFlow.value) {
            selectedVideoUrisFlow.value = (selectedVideoUrisFlow.value - oldUri) + newUri
          }

          cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
          individualRenameStateFlow.value = IndividualRenameFlowState.Idle
          bannerMessageFlow.value = "Berhasil mengubah nama menjadi \"$actualNewName\"."
        }
        is SafRenameResult.Failed -> {
          if (safResult.reason == com.example.data.SafRenameFailureReason.WRITE_PERMISSION_DENIED) {
            hasWritePermissionFlow.value = false
          }
          tagStore.recordRenameHistory(
            oldName = editing.video.name,
            newName = targetFileName,
            oldUriString = editing.video.uriString,
            newUriString = null,
            documentId = editing.video.documentId,
            newDocumentId = null,
            treeUriString = folder.treeUriString,
            tagId = editing.video.assignedTagId.orEmpty(),
            tagName = editing.video.assignedTagName ?: "Rename Individual",
            status = RenameHistoryStatus.FAILED,
            errorMessage = safResult.message,
          )
          individualRenameStateFlow.value = editing.copy(
            errorMessage = safResult.message,
            isSubmitting = false,
          )
        }
      }
    }
  }

  // --- Phase 5: Flexible Bulk Rename ---

  fun openBulkRenameForCurrentSelection(suggestedTagId: String? = null) {
    val selectedSet = selectedVideoUrisFlow.value
    if (selectedSet.isEmpty()) return
    val ordered = uiState.value.displayedVideos.filter { it.uriString in selectedSet }
    val resolved = if (ordered.size == selectedSet.size) {
      ordered
    } else {
      val inViewUris = ordered.mapTo(HashSet()) { it.uriString }
      val offFilter = rawVideosFlow.value.filter { it.uriString in selectedSet && it.uriString !in inViewUris }
      ordered + offFilter
    }
    val effectiveTagId = suggestedTagId
      ?: (uiState.value.selectedGroupFilter as? GroupFilter.ByTag)?.tagId
      ?: uiState.value.activeTagId
    openBulkRenameForVideos(videos = resolved, suggestedTagId = effectiveTagId)
  }

  fun openBulkRenameForVideos(
    videos: List<VideoItem>,
    suggestedTagId: String? = null,
  ) {
    if (isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      bulkRenameFlowStateFlow.value = BulkRenameFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar Rename Massal aktif.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    val resolvedVideos = if (videos.isNotEmpty()) {
      videos
    } else if (!suggestedTagId.isNullOrBlank()) {
      uiState.value.displayedVideos.filter { it.assignedTagId == suggestedTagId }
    } else {
      uiState.value.displayedVideos
    }

    val resolvedTag = suggestedTagId?.let { id -> uiState.value.allTags.firstOrNull { it.id == id } }
      ?: resolvedVideos.mapNotNull { it.assignedTagId }.distinct().singleOrNull()?.let { id ->
        uiState.value.allTags.firstOrNull { it.id == id }
      }
      ?: (uiState.value.selectedGroupFilter as? GroupFilter.ByTag)?.tagId?.let { id ->
        uiState.value.allTags.firstOrNull { it.id == id }
      }

    val defaultPrefix = resolvedTag?.name ?: "Video"
    val drafts = resolvedVideos.map { video ->
      val inspection = RenameNumberingEngine.inspectEpisodeNumber(video.name)
      BulkRenameEpisodeDraft(
        video = video,
        detectedEpisodeNumber = inspection.detectedNumber,
        manualNumberInput = inspection.detectedNumber?.toString().orEmpty(),
        isAmbiguous = inspection.isAmbiguous,
        inspectionNote = inspection.note,
        isManuallyConfirmed = !inspection.isAmbiguous && inspection.detectedNumber != null,
      )
    }

    bulkRenameFlowStateFlow.value = BulkRenameFlowState.Configuring(
      config = BulkRenameConfig(
        sourceTagId = resolvedTag?.id,
        targetVideos = resolvedVideos,
        basePrefix = defaultPrefix,
        episodeDrafts = drafts,
      ),
    )
  }

  fun openBulkRenameForGroup(tagId: String) {
    viewModelScope.launch {
      val assignedUris = tagStore.assignmentsFlow.first()
        .filter { it.tagId == tagId }
        .associateBy { it.videoUriString }
      val targetVideos = rawVideosFlow.value
        .filter { it.uriString in assignedUris }
        .sortedWith(
          compareBy<VideoItem> { assignedUris[it.uriString]?.manualOrderIndex ?: Int.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
      if (targetVideos.isEmpty()) {
        bannerMessageFlow.value = "Belum ada video di kelompok ini untuk di-rename massal."
        return@launch
      }
      selectedVideoUrisFlow.value = targetVideos.mapTo(LinkedHashSet()) { it.uriString }
      openBulkRenameForVideos(
        videos = targetVideos,
        suggestedTagId = tagId,
      )
    }
  }

  fun selectBulkRenameSourceTag(tagId: String?) {
    val configuring = bulkRenameFlowStateFlow.value as? BulkRenameFlowState.Configuring ?: return
    val currentConfig = configuring.config
    val tag = tagId?.let { id -> uiState.value.allTags.firstOrNull { it.id == id } }
    if (tag == null) {
      bulkRenameFlowStateFlow.value = configuring.copy(
        config = currentConfig.copy(sourceTagId = null),
        validationError = null,
      )
      return
    }

    viewModelScope.launch {
      val assignedMap = tagStore.assignmentsFlow.first()
        .filter { it.tagId == tag.id }
        .associateBy { it.videoUriString }
      val groupVideos = rawVideosFlow.value
        .filter { it.uriString in assignedMap }
        .sortedWith(
          compareBy<VideoItem> { assignedMap[it.uriString]?.manualOrderIndex ?: Int.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )

      val targetList = if (groupVideos.isNotEmpty()) groupVideos else currentConfig.targetVideos
      val drafts = targetList.map { video ->
        val inspection = RenameNumberingEngine.inspectEpisodeNumber(video.name)
        BulkRenameEpisodeDraft(
          video = video,
          detectedEpisodeNumber = inspection.detectedNumber,
          manualNumberInput = inspection.detectedNumber?.toString().orEmpty(),
          isAmbiguous = inspection.isAmbiguous,
          inspectionNote = inspection.note,
          isManuallyConfirmed = !inspection.isAmbiguous && inspection.detectedNumber != null,
        )
      }
      bulkRenameFlowStateFlow.value = BulkRenameFlowState.Configuring(
        config = currentConfig.copy(
          sourceTagId = tag.id,
          targetVideos = targetList,
          basePrefix = tag.name,
          episodeDrafts = drafts,
        ),
        validationError = if (groupVideos.isEmpty()) {
          "Kelompok \"${tag.name}\" belum memiliki video. Menampilkan pilihan video sebelumnya."
        } else {
          null
        },
      )
    }
  }

  fun updateBulkRenameConfig(transform: (BulkRenameConfig) -> BulkRenameConfig) {
    val configuring = bulkRenameFlowStateFlow.value as? BulkRenameFlowState.Configuring ?: return
    bulkRenameFlowStateFlow.value = configuring.copy(
      config = transform(configuring.config),
      validationError = null,
    )
  }

  fun prepareBulkRenamePreview() {
    val configuring = bulkRenameFlowStateFlow.value as? BulkRenameFlowState.Configuring ?: return
    if (isAnyBatchRenameBusy()) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    val config = configuring.config

    if (config.targetVideos.isEmpty()) {
      bulkRenameFlowStateFlow.value = configuring.copy(
        validationError = "Pilih minimal 1 video terlebih dahulu."
      )
      return
    }

    val prefixErr = RenameNumberingEngine.validateBaseName(config.basePrefix)
    if (prefixErr != null) {
      bulkRenameFlowStateFlow.value = configuring.copy(validationError = prefixErr)
      return
    }

    if (config.numberingStyle == NumberingStyle.KEEP_ORIGINAL_EPISODE) {
      val unresolved = config.episodeDrafts.firstOrNull { draft ->
        val parsed = draft.manualNumberInput.trim().toIntOrNull()
        parsed == null || parsed < 1
      }
      if (unresolved != null) {
        bulkRenameFlowStateFlow.value = configuring.copy(
          validationError = "Nomor episode untuk \"${unresolved.video.name}\" belum diisi dengan angka >= 1."
        )
        return
      }
      val unconfirmedAmbiguous = config.episodeDrafts.firstOrNull { draft ->
        draft.isAmbiguous && !draft.isManuallyConfirmed
      }
      if (unconfirmedAmbiguous != null) {
        bulkRenameFlowStateFlow.value = configuring.copy(
          validationError = "Nomor episode untuk \"${unconfirmedAmbiguous.video.name}\" bersifat ambigu. Periksa angkanya lalu tekan Sesuai atau ubah manual."
        )
        return
      }
      val seenNumbers = HashSet<Int>()
      for (draft in config.episodeDrafts) {
        val num = draft.manualNumberInput.trim().toInt()
        if (!seenNumbers.add(num)) {
          bulkRenameFlowStateFlow.value = configuring.copy(
            validationError = "Nomor episode $num muncul lebih dari satu kali. Pastikan tiap video punya nomor unik."
          )
          return
        }
      }
    }

    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      bulkRenameFlowStateFlow.value = BulkRenameFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar Rename Massal aktif.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    val title = com.example.data.TagValidator.normalizeInput(config.basePrefix)
    bulkRenameFlowStateFlow.value = BulkRenameFlowState.PreparingPreview(
      title = title,
      totalCount = config.targetVideos.size,
    )

    viewModelScope.launch {
      val preCheckReasons = ArrayList<String>()
      val parentIds = LinkedHashSet<String>()
      for (video in config.targetVideos) {
        val ext = RenameNumberingEngine.extractOriginalExtensionWithDot(video.name)
        if (ext.isBlank()) {
          preCheckReasons.add("File \"${video.name}\" tidak memiliki ekstensi yang valid.")
          continue
        }
        when (val check = videoScanner.verifyDocumentForRename(treeUri, video)) {
          is com.example.data.SafDocumentCheckResult.Ready -> {
            if (check.resolvedParentId.isNotBlank()) {
              parentIds.add(check.resolvedParentId)
            }
          }
          is com.example.data.SafDocumentCheckResult.Failed -> {
            if (check.reason == com.example.data.SafRenameFailureReason.WRITE_PERMISSION_DENIED) {
              hasWritePermissionFlow.value = false
              bulkRenameFlowStateFlow.value = BulkRenameFlowState.WritePermissionRequired(
                folderDisplayName = folder.displayName,
                reason = check.message,
              )
              return@launch
            }
            preCheckReasons.add(check.message)
          }
        }
      }

      if (preCheckReasons.isNotEmpty()) {
        bulkRenameFlowStateFlow.value = BulkRenameFlowState.ConflictDetected(
          title = title,
          reasons = preCheckReasons,
        )
        return@launch
      }

      val siblingDocsByParent = HashMap<String, List<Pair<String, String>>>()
      for (parentId in parentIds) {
        siblingDocsByParent[parentId] = videoScanner.querySiblingDocumentsWithIds(treeUri, parentId)
      }

      val token = UUID.randomUUID().toString().replace("-", "").take(6)
      val plan = withContext(defaultDispatcher) {
        RenameNumberingEngine.buildFlexibleBulkRenamePlan(
          config = config,
          siblingDocsByParent = siblingDocsByParent,
          batchToken = token,
        )
      }

      if (plan.conflicts.isNotEmpty()) {
        bulkRenameFlowStateFlow.value = BulkRenameFlowState.ConflictDetected(
          title = title,
          reasons = plan.conflicts,
        )
        return@launch
      }

      if (plan.changedCount == 0) {
        bulkRenameFlowStateFlow.value = BulkRenameFlowState.Configuring(
          config = config,
          validationError = "Semua video yang dipilih sudah memiliki nama yang sesuai format tersebut.",
        )
        return@launch
      }

      val syntheticTag = config.sourceTagId?.let { id ->
        uiState.value.allTags.firstOrNull { it.id == id }
      }?.copy(name = title) ?: TagItem(
        id = "",
        name = title,
        createdAtMs = 0L,
        updatedAtMs = 0L,
      )

      bulkRenameFlowStateFlow.value = BulkRenameFlowState.PreviewReady(
        config = config,
        syntheticTag = syntheticTag,
        items = plan.items,
        changedCount = plan.changedCount,
      )
    }
  }

  fun backToBulkRenameConfig() {
    val preview = bulkRenameFlowStateFlow.value as? BulkRenameFlowState.PreviewReady ?: return
    bulkRenameFlowStateFlow.value = BulkRenameFlowState.Configuring(config = preview.config)
  }

  fun confirmBulkRename() {
    val preview = bulkRenameFlowStateFlow.value as? BulkRenameFlowState.PreviewReady ?: return
    if (renameJob?.isActive == true) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    val syntheticTag = preview.syntheticTag

    renameJob = viewModelScope.launch {
      // Stop preview if any previewed video is being renamed
      val targetKeys = preview.items.flatMapTo(HashSet()) {
        listOf(stablePreviewKey(it.video), it.video.uriString)
      }
      if (homePreviewVideoKeyFlow.value != null && homePreviewVideoKeyFlow.value in targetKeys) {
        homePreviewVideoKeyFlow.value = null
        delay(120L)
      }

      val outcome = twoStageCoordinator.execute(
        treeUri = treeUri,
        treeUriString = folder.treeUriString,
        folderDisplayName = folder.displayName,
        tag = syntheticTag,
        planItems = preview.items,
        persistManualOrderFromPlan = false,
      ) { stageLabel, currentIndex, totalCount, fileName ->
        bulkRenameFlowStateFlow.value = BulkRenameFlowState.Running(
          title = syntheticTag.name,
          stageLabel = stageLabel,
          currentIndex = currentIndex,
          totalCount = totalCount,
          currentFileName = fileName,
        )
      }

      if (outcome.updatedVideosByOriginalUri.isNotEmpty()) {
        rawVideosFlow.value = rawVideosFlow.value.map { video ->
          outcome.updatedVideosByOriginalUri[video.uriString] ?: video
        }
      }

      selectedVideoUrisFlow.value = emptySet()
      cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
      tagStore.reconcileScannedFolder(folder.treeUriString, rawVideosFlow.value)

      when (val resultState = outcome.flowState) {
        is RenumberFlowState.Completed -> {
          bulkRenameFlowStateFlow.value = BulkRenameFlowState.Completed(
            title = syntheticTag.name,
            outcome = resultState,
          )
        }
        is RenumberFlowState.ConflictDetected -> {
          bulkRenameFlowStateFlow.value = BulkRenameFlowState.ConflictDetected(
            title = syntheticTag.name,
            reasons = resultState.reasons,
          )
        }
        is RenumberFlowState.WritePermissionRequired -> {
          bulkRenameFlowStateFlow.value = BulkRenameFlowState.WritePermissionRequired(
            folderDisplayName = resultState.folderDisplayName,
            reason = resultState.reason,
          )
        }
        else -> {
          bulkRenameFlowStateFlow.value = BulkRenameFlowState.Idle
        }
      }
    }
  }

  fun dismissBulkRenameFlow() {
    if (bulkRenameFlowStateFlow.value is BulkRenameFlowState.Running) return
    bulkRenameFlowStateFlow.value = BulkRenameFlowState.Idle
  }

  // --- Phase 4: Smart Drag & Drop Reordering & Two-Stage Sequential Renumbering ---

  fun setNumberingMode(mode: NumberingMode) {
    viewModelScope.launch {
      preferencesStore.saveNumberingMode(mode)
      bannerMessageFlow.value = when (mode) {
        NumberingMode.PRESERVE_NUMBER ->
          "Mode penomoran: Nomor Tetap (Preserve Number). Mengubah urutan hanya mengubah tampilan."
        NumberingMode.SEQUENTIAL_RENUMBER ->
          "Mode penomoran: Nomor Berurutan (Sequential Renumber). Terapkan Urutan tersedia setelah konfirmasi."
      }
    }
  }

  fun selectReorderTag(tagId: String) {
    reorderSelectedTagIdFlow.value = tagId
    activeTagIdFlow.value = tagId
  }

  fun selectReorderSortOption(option: ReorderSortOption) {
    reorderSortOptionFlow.value = option
  }

  fun moveReorderItem(fromIndex: Int, toIndex: Int) {
    val tagId = uiState.value.reorderSelectedTagId ?: return
    val currentVideos = uiState.value.reorderVideos
    if (fromIndex !in currentVideos.indices || toIndex !in currentVideos.indices || fromIndex == toIndex) {
      return
    }

    val mutableIds = currentVideos.mapNotNull { it.internalVideoId }.toMutableList()
    if (mutableIds.size != currentVideos.size) return

    val moved = mutableIds.removeAt(fromIndex)
    mutableIds.add(toIndex, moved)

    workingOrderByTagFlow.value = workingOrderByTagFlow.value + (tagId to mutableIds)
    reorderSortOptionFlow.value = ReorderSortOption.MANUAL
  }

  fun resetReorderToInitial() {
    val tagId = uiState.value.reorderSelectedTagId ?: return
    val hasUnsaved = uiState.value.hasUnsavedReorderChanges

    if (hasUnsaved) {
      workingOrderByTagFlow.value = workingOrderByTagFlow.value - tagId
      reorderSortOptionFlow.value = ReorderSortOption.MANUAL
      bannerMessageFlow.value = "Urutan tampilan dikembalikan ke urutan awal tersimpan (tanpa mengubah nama file)."
    } else {
      val currentVideos = uiState.value.reorderVideos
      if (currentVideos.isNotEmpty()) {
        val originalOrderIds = currentVideos
          .sortedBy { it.name.lowercase() }
          .mapNotNull { it.internalVideoId }
        if (originalOrderIds.isNotEmpty()) {
          workingOrderByTagFlow.value = workingOrderByTagFlow.value + (tagId to originalOrderIds)
        }
      }
      reorderSortOptionFlow.value = ReorderSortOption.MANUAL
      bannerMessageFlow.value = "Urutan tampilan dikembalikan ke tampilan awal."
    }
  }

  fun saveCurrentReorder() {
    val folder = uiState.value.folderInfo ?: return
    val tagId = uiState.value.reorderSelectedTagId ?: return
    val tagName = uiState.value.allTags.firstOrNull { it.id == tagId }?.name ?: "Tag"
    val orderedIds = uiState.value.reorderVideos.mapNotNull { it.internalVideoId?.takeIf(String::isNotBlank) }
    if (orderedIds.isEmpty()) return

    viewModelScope.launch {
      tagStore.saveManualOrderForTag(
        treeUriString = folder.treeUriString,
        tagId = tagId,
        orderedInternalIds = orderedIds,
      )
      workingOrderByTagFlow.value = workingOrderByTagFlow.value - tagId
      reorderSortOptionFlow.value = ReorderSortOption.MANUAL
      bannerMessageFlow.value =
        "Urutan manual tag \"$tagName\" (${orderedIds.size} video) disimpan secara lokal. Nama file fisik tidak diubah."
    }
  }

  fun prepareSequentialRenumberPreview() {
    if (isAnyBatchRenameBusy()) return

    val folder = uiState.value.folderInfo ?: return
    val tagId = uiState.value.reorderSelectedTagId ?: return
    val tag = uiState.value.allTags.firstOrNull { it.id == tagId } ?: return
    val orderedVideos = uiState.value.reorderVideos
    if (orderedVideos.isEmpty()) return

    val treeUri = Uri.parse(folder.treeUriString)
    if (!videoScanner.hasPersistedWritePermission(treeUri)) {
      hasWritePermissionFlow.value = false
      renumberFlowStateFlow.value = RenumberFlowState.WritePermissionRequired(
        folderDisplayName = folder.displayName,
        reason = "Folder \"${folder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar perubahan nomor fisik dapat diterapkan.",
      )
      return
    }
    hasWritePermissionFlow.value = true

    renumberFlowStateFlow.value = RenumberFlowState.PreparingPreview(
      tag = tag,
      totalCount = orderedVideos.size,
    )

    viewModelScope.launch {
      val preCheckReasons = ArrayList<String>()
      val parentIds = LinkedHashSet<String>()
      for (video in orderedVideos) {
        val ext = RenameNumberingEngine.extractOriginalExtensionWithDot(video.name)
        if (ext.isBlank()) {
          preCheckReasons.add("File \"${video.name}\" tidak memiliki ekstensi yang valid.")
          continue
        }
        when (val check = videoScanner.verifyDocumentForRename(treeUri, video)) {
          is com.example.data.SafDocumentCheckResult.Ready -> {
            if (check.resolvedParentId.isNotBlank()) {
              parentIds.add(check.resolvedParentId)
            }
          }
          is com.example.data.SafDocumentCheckResult.Failed -> {
            if (check.reason == com.example.data.SafRenameFailureReason.WRITE_PERMISSION_DENIED) {
              hasWritePermissionFlow.value = false
              renumberFlowStateFlow.value = RenumberFlowState.WritePermissionRequired(
                folderDisplayName = folder.displayName,
                reason = check.message,
              )
              return@launch
            }
            preCheckReasons.add(check.message)
          }
        }
      }

      if (preCheckReasons.isNotEmpty()) {
        renumberFlowStateFlow.value = RenumberFlowState.ConflictDetected(
          tagName = tag.name,
          reasons = preCheckReasons,
        )
        return@launch
      }

      val siblingDocsByParent = HashMap<String, List<Pair<String, String>>>()
      for (parentId in parentIds) {
        siblingDocsByParent[parentId] = videoScanner.querySiblingDocumentsWithIds(treeUri, parentId)
      }

      val token = UUID.randomUUID().toString().replace("-", "").take(6)
      val plan = withContext(defaultDispatcher) {
        RenameNumberingEngine.buildSequentialRenumberPlan(
          tagName = tag.name,
          orderedVideos = orderedVideos,
          siblingDocsByParent = siblingDocsByParent,
          batchToken = token,
        )
      }

      if (plan.conflicts.isNotEmpty()) {
        renumberFlowStateFlow.value = RenumberFlowState.ConflictDetected(
          tagName = tag.name,
          reasons = plan.conflicts,
        )
        return@launch
      }

      if (plan.changedCount == 0) {
        val orderedIds = orderedVideos.mapNotNull { it.internalVideoId?.takeIf(String::isNotBlank) }
        if (orderedIds.isNotEmpty()) {
          tagStore.saveManualOrderForTag(folder.treeUriString, tag.id, orderedIds)
          workingOrderByTagFlow.value = workingOrderByTagFlow.value - tag.id
        }
        renumberFlowStateFlow.value = RenumberFlowState.Idle
        bannerMessageFlow.value =
          "Semua file pada tag \"${tag.name}\" sudah sesuai urutan (${orderedVideos.size} file). Tidak ada perubahan nama yang diperlukan."
        return@launch
      }

      renumberFlowStateFlow.value = RenumberFlowState.PreviewReady(
        tag = tag,
        items = plan.items,
        changedCount = plan.changedCount,
      )
    }
  }

  fun confirmAndExecuteSequentialRenumber() {
    val previewState = renumberFlowStateFlow.value as? RenumberFlowState.PreviewReady ?: return
    if (renameJob?.isActive == true) return
    val folder = uiState.value.folderInfo ?: return
    val treeUri = Uri.parse(folder.treeUriString)
    val tag = previewState.tag

    renameJob = viewModelScope.launch {
      val targetKeys = previewState.items.flatMapTo(HashSet()) {
        listOf(stablePreviewKey(it.video), it.video.uriString)
      }
      if (reorderPreviewVideoKeyFlow.value != null && reorderPreviewVideoKeyFlow.value in targetKeys) {
        reorderPreviewVideoKeyFlow.value = null
        delay(120L)
      }

      val outcome = twoStageCoordinator.execute(
        treeUri = treeUri,
        treeUriString = folder.treeUriString,
        folderDisplayName = folder.displayName,
        tag = tag,
        planItems = previewState.items,
      ) { stageLabel, currentIndex, totalCount, fileName ->
        renumberFlowStateFlow.value = RenumberFlowState.Running(
          tag = tag,
          stageLabel = stageLabel,
          currentIndex = currentIndex,
          totalCount = totalCount,
          currentFileName = fileName,
        )
      }

      if (outcome.updatedVideosByOriginalUri.isNotEmpty()) {
        rawVideosFlow.value = rawVideosFlow.value.map { video ->
          outcome.updatedVideosByOriginalUri[video.uriString] ?: video
        }
      }

      val completed = outcome.flowState as? RenumberFlowState.Completed
      if (completed != null && completed.abortedReason == null) {
        workingOrderByTagFlow.value = workingOrderByTagFlow.value - tag.id
        dismissedGapTagsFlow.value = dismissedGapTagsFlow.value + tag.id
      }

      cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
      tagStore.reconcileScannedFolder(folder.treeUriString, rawVideosFlow.value)
      renumberFlowStateFlow.value = outcome.flowState
    }
  }

  fun dismissRenumberFlow() {
    if (renumberFlowStateFlow.value is RenumberFlowState.Running) return
    renumberFlowStateFlow.value = RenumberFlowState.Idle
  }

  fun dismissSequentialGapPrompt(tagId: String) {
    dismissedGapTagsFlow.value = dismissedGapTagsFlow.value + tagId
  }

  companion object {
    fun provideFactory(application: Application): ViewModelProvider.Factory {
      return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          val database = LishDatabase.getInstance(application)
          return MainViewModel(
            preferencesStore = DataStorePreferencesRepository(application),
            videoScanner = SafVideoScannerRepository(application),
            thumbnailLoader = VideoThumbnailLoader(application),
            tagStore = RoomTagRepository(database.tagDao()),
            appContext = application.applicationContext,
          ) as T
        }
      }
    }
  }
}
