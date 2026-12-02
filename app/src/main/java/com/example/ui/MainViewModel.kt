package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.DataStorePreferencesRepository
import com.example.data.PreferencesStore
import com.example.data.RenameNumberingEngine
import com.example.data.RoomTagRepository
import com.example.data.SafRenameResult
import com.example.data.SafVideoScannerRepository
import com.example.data.ScanEvent
import com.example.data.TagMutationResult
import com.example.data.TagStore
import com.example.data.TwoStageRenumberCoordinator
import com.example.data.VideoFormatValidator
import com.example.data.VideoScanner
import com.example.data.VideoThumbnailLoader
import com.example.data.local.LishDatabase
import com.example.model.FolderInfo
import com.example.model.NumberingMode
import com.example.model.RenameFileResult
import com.example.model.RenameFlowState
import com.example.model.RenameHistoryStatus
import com.example.model.RenumberFlowState
import com.example.model.ReorderSortOption
import com.example.model.ScanStatus
import com.example.model.SortConfig
import com.example.model.SortDirection
import com.example.model.SortField
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.model.VideoSummary
import com.example.model.VideoTagAssignment
import com.example.model.ViewMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
  val viewMode: ViewMode = ViewMode.GRID,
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

class MainViewModel(
  private val preferencesStore: PreferencesStore,
  private val videoScanner: VideoScanner,
  val thumbnailLoader: VideoThumbnailLoader,
  private val tagStore: TagStore,
  private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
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

  private var scanJob: Job? = null
  private var renameJob: Job? = null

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

  val uiState: StateFlow<MainUiState> = combine(
    folderBundleFlow,
    tagBundleFlow,
    renameBundleFlow,
    reorderBundleFlow,
  ) { folderBundle, tagBundle, renameBundle, reorderBundle ->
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

    val processedCount = mergedVideos.count { it.isProcessedLocal }
    val totalCount = mergedVideos.size
    val summary = VideoSummary(
      totalCount = totalCount,
      processedCount = processedCount,
      unprocessedCount = (totalCount - processedCount).coerceAtLeast(0),
    )

    val displayed = VideoFormatValidator.sortAndFilterVideos(
      videos = mergedVideos,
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

  private fun restoreLastFolderIfAvailable() {
    viewModelScope.launch {
      val prefs = preferencesStore.preferencesFlow.first()
      val savedFolder = prefs.lastFolder ?: return@launch
      val uri = Uri.parse(savedFolder.treeUriString)
      if (videoScanner.hasPersistedReadPermission(uri)) {
        val canWrite = videoScanner.hasPersistedWritePermission(uri)
        hasWritePermissionFlow.value = canWrite
        if (!canWrite) {
          bannerMessageFlow.value =
            "Folder \"${savedFolder.displayName}\" belum memiliki izin tulis SAF. Pilih ulang folder agar fitur Rename aktif."
        }
        startScanningFolder(uri)
      } else {
        hasWritePermissionFlow.value = false
        scanStatusFlow.value = ScanStatus.NoFolder
        preferencesStore.clearLastFolder()
        bannerMessageFlow.value =
          "Izin akses untuk folder \"${savedFolder.displayName}\" sudah kedaluwarsa. Silakan pilih folder lagi."
      }
    }
  }

  fun onFolderSelected(treeUri: Uri) {
    viewModelScope.launch {
      bannerMessageFlow.value = null
      selectedVideoUrisFlow.value = emptySet()
      renameFlowStateFlow.value = RenameFlowState.Idle
      renumberFlowStateFlow.value = RenumberFlowState.Idle
      workingOrderByTagFlow.value = emptyMap()
      dismissedGapTagsFlow.value = emptySet()
      val writeGranted = videoScanner.takePersistableReadWritePermission(treeUri)
      val hasRead = videoScanner.hasPersistedReadPermission(treeUri)
      val hasWrite = writeGranted || videoScanner.hasPersistedWritePermission(treeUri)
      hasWritePermissionFlow.value = hasWrite

      if (!hasRead) {
        bannerMessageFlow.value = "Gagal menyimpan izin akses permanen untuk folder ini."
      } else if (!hasWrite) {
        bannerMessageFlow.value =
          "Folder dibuka dalam mode baca saja karena penyedia penyimpanan tidak memberi izin tulis."
      }

      val folderName = videoScanner.resolveFolderName(treeUri)
      preferencesStore.saveLastFolder(treeUri.toString(), folderName)
      startScanningFolder(treeUri)
    }
  }

  fun rescanCurrentFolder() {
    val currentUriStr = uiState.value.folderInfo?.treeUriString ?: return
    bannerMessageFlow.value = null
    startScanningFolder(Uri.parse(currentUriStr))
  }

  private fun startScanningFolder(treeUri: Uri) {
    scanJob?.cancel()
    scanJob = viewModelScope.launch {
      rawVideosFlow.value = emptyList()
      scanStatusFlow.value = ScanStatus.Scanning(0)

      videoScanner.scanFolder(treeUri).collect { event ->
        when (event) {
          is ScanEvent.Progress -> {
            scanStatusFlow.value = ScanStatus.Scanning(event.discoveredCount)
          }
          is ScanEvent.PartialBatch -> {
            rawVideosFlow.value = event.videos
          }
          is ScanEvent.Completed -> {
            rawVideosFlow.value = event.videos
            scanStatusFlow.value = ScanStatus.Ready
            cacheSizeBytesFlow.value = thumbnailLoader.calculateDiskCacheBytes()
            tagStore.reconcileScannedFolder(treeUri.toString(), event.videos)
          }
          is ScanEvent.Failed -> {
            scanStatusFlow.value = ScanStatus.Error(event.message)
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

  // --- Phase 2: Tag Manager & Multi-Select Actions ---

  fun onTagSearchQueryChanged(query: String) {
    tagSearchQueryFlow.value = query
  }

  fun toggleActiveTagSelection(tagId: String) {
    activeTagIdFlow.value = if (activeTagIdFlow.value == tagId) null else tagId
  }

  fun setActiveTagId(tagId: String?) {
    activeTagIdFlow.value = tagId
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

  fun clearVideoSelection() {
    selectedVideoUrisFlow.value = emptySet()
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
          "Tag \"$tagName\" diterapkan ke ${targetVideos.size} video (file asli tidak diubah)."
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
      bannerMessageFlow.value = "Penandaan tag pada ${targetVideoUris.size} video dihapus."
    }
  }

  fun clearMissingInspectionAssignment(videoUriString: String) {
    viewModelScope.launch {
      tagStore.removeTagFromVideo(videoUriString)
    }
  }

  // --- Phase 3: Automatic Physical File Renamer ---

  fun prepareRenameWithTag(tagId: String, targetVideoUris: Set<String>) {
    val currentFlowState = renameFlowStateFlow.value
    val renumberState = renumberFlowStateFlow.value
    if (renameJob?.isActive == true ||
      currentFlowState is RenameFlowState.Running ||
      currentFlowState is RenameFlowState.PreparingPreview ||
      renumberState is RenumberFlowState.Running ||
      renumberState is RenumberFlowState.PreparingPreview
    ) {
      return
    }

    val folder = uiState.value.folderInfo ?: return
    val tag = uiState.value.allTags.firstOrNull { it.id == tagId } ?: return

    // Preserve visible list/grid ordering so sequential numbers match what user sees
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

      // Only respect history entries whose renamed file is still active in the folder/tree,
      // allowing safe gap reuse (e.g. 001, 002, 004 -> 003) when a file was removed externally.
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

            // Update local thumbnail & duration/processed state cleanly AFTER physical rename succeeds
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

            // Record history and migrate Room tag assignment ONLY after physical rename succeeded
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

            // Update in-memory list immediately with verified SAF metadata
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
    if (renameJob?.isActive == true ||
      renameFlowStateFlow.value is RenameFlowState.Running ||
      renumberFlowStateFlow.value is RenumberFlowState.Running ||
      renumberFlowStateFlow.value is RenumberFlowState.PreparingPreview
    ) {
      return
    }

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
          ) as T
        }
      }
    }
  }
}
