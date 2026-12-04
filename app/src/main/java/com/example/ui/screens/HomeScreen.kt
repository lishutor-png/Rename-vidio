package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SafDiagnostics
import com.example.data.TagMutationResult
import com.example.data.VideoThumbnailLoader
import com.example.model.BulkRenameConfig
import com.example.model.BulkRenameFlowState
import com.example.model.DeleteFlowState
import com.example.model.GroupFilter
import com.example.model.IndividualRenameFlowState
import com.example.model.NumberingMode
import com.example.model.RenameFlowState
import com.example.model.ScanStatus
import com.example.model.SortField
import com.example.model.VideoItem
import com.example.model.ViewMode
import com.example.ui.MainUiState
import com.example.ui.components.BulkRenameHostDialogs
import com.example.ui.components.CompactInlineVideoPreviewCard
import com.example.ui.components.CreateOrEditTagDialog
import com.example.ui.components.DeleteConfirmationDialog
import com.example.ui.components.DeleteProgressDialog
import com.example.ui.components.DeleteResultDialog
import com.example.ui.components.DeleteWritePermissionDialog
import com.example.ui.components.EmptySearchStateCard
import com.example.ui.components.EmptyVideosStateCard
import com.example.ui.components.FolderInfoCard
import com.example.ui.components.IndividualRenameDialog
import com.example.ui.components.IndividualRenameWritePermissionDialog
import com.example.ui.components.LishHeaderBar
import com.example.ui.components.NoFolderEmptyState
import com.example.ui.components.RenamePreparingDialog
import com.example.ui.components.RenamePreviewDialog
import com.example.ui.components.RenameProgressDialog
import com.example.ui.components.RenameResultDialog
import com.example.ui.components.ScanErrorStateCard
import com.example.ui.components.ScanningStateCard
import com.example.ui.components.SearchSortToolbar
import com.example.ui.components.TagPickerBottomSheet
import com.example.ui.components.VideoGridCard
import com.example.ui.components.VideoListRow
import com.example.ui.components.VideoSummaryRow
import com.example.ui.components.WritePermissionRequiredDialog
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.GoldenAmberContainer
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

private const val HOME_VIDEO_PAGE_SIZE = 40

private enum class TagPickerPurpose {
  TAG_ONLY,
  RENAME_PHYSICAL,
}

@Composable
fun HomeScreen(
  uiState: MainUiState,
  thumbnailLoader: VideoThumbnailLoader,
  gridState: LazyGridState,
  listState: LazyListState,
  onPickFolder: () -> Unit,
  onRefreshFolder: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSortFieldSelected: (SortField) -> Unit,
  onViewModeSelected: (ViewMode) -> Unit,
  onPlayVideo: (VideoItem) -> Unit,
  onToggleLocalStatus: (VideoItem) -> Unit,
  onToggleVideoSelection: (VideoItem) -> Unit,
  onSelectAllVideos: () -> Unit,
  onClearVideoSelection: () -> Unit,
  onApplyTagToVideos: (String, Set<String>) -> Unit,
  onRemoveTagFromVideos: (Set<String>) -> Unit,
  onPrepareRenameWithTag: (String, Set<String>) -> Unit = { _, _ -> },
  onConfirmRename: () -> Unit = {},
  onDismissRenameFlow: () -> Unit = {},
  onCreateTag: suspend (String) -> TagMutationResult,
  onSelectNumberingMode: (NumberingMode) -> Unit = {},
  onOpenReorderForTag: (String) -> Unit = {},
  onDismissGapPrompt: (String) -> Unit = {},
  onClearCache: () -> Unit,
  onResetLocalStatus: () -> Unit,
  onDismissBanner: () -> Unit,
  modifier: Modifier = Modifier,
  onPreviewVideo: (VideoItem) -> Unit = onPlayVideo,
  onClearHomePreview: () -> Unit = {},
  onSelectGroupFilter: (GroupFilter) -> Unit = {},
  onSelectAllInGroup: (String) -> Unit = {},
  onOpenIndividualRename: (VideoItem) -> Unit = {},
  onExecuteIndividualRename: (String) -> Unit = {},
  onDismissIndividualRename: () -> Unit = {},
  onOpenBulkRenameSelection: (List<VideoItem>, String?) -> Unit = { _, _ -> },
  onOpenBulkRenameForGroup: (String) -> Unit = {},
  onSelectBulkRenameSourceTag: (String?) -> Unit = {},
  onUpdateBulkRenameConfig: ((BulkRenameConfig) -> BulkRenameConfig) -> Unit = {},
  onPrepareBulkRenamePreview: () -> Unit = {},
  onBackToBulkRenameConfig: () -> Unit = {},
  onConfirmBulkRename: () -> Unit = {},
  onDismissBulkRenameFlow: () -> Unit = {},
  onRequestDeleteVideos: (List<VideoItem>) -> Unit = {},
  onConfirmDeleteVideos: () -> Unit = {},
  onDismissDeleteFlow: () -> Unit = {},
  onSelectAllFolderVideos: () -> Unit = onSelectAllVideos,
  onBulkRenameCurrentSelection: (() -> Unit)? = null,
  onDeleteCurrentSelection: (() -> Unit)? = null,
) {
  var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
  var pickerTargetUris by remember { mutableStateOf<Set<String>?>(null) }
  var pickerPurpose by remember { mutableStateOf(TagPickerPurpose.TAG_ONLY) }
  var showCreateTagFromPicker by remember { mutableStateOf(false) }
  var showCreateGroupDialog by remember { mutableStateOf(false) }
  var isHomePreviewCollapsed by rememberSaveable { mutableStateOf(false) }

  val paginationResetKey = remember(
    uiState.folderInfo?.treeUriString,
    uiState.selectedGroupFilter,
    uiState.searchQuery,
    uiState.sortConfig,
  ) {
    val filterKey = when (val f = uiState.selectedGroupFilter) {
      GroupFilter.All -> "all"
      GroupFilter.Ungrouped -> "ungrouped"
      is GroupFilter.ByTag -> "tag:${f.tagId}"
    }
    "${uiState.folderInfo?.treeUriString.orEmpty()}|$filterKey|${uiState.searchQuery}|${uiState.sortConfig.field.name}|${uiState.sortConfig.direction.name}"
  }
  var visibleVideoLimit by rememberSaveable(paginationResetKey) {
    mutableIntStateOf(HOME_VIDEO_PAGE_SIZE)
  }
  val pagedVideos = remember(uiState.displayedVideos, visibleVideoLimit) {
    uiState.displayedVideos.take(visibleVideoLimit)
  }
  val hasMorePagedVideos = pagedVideos.size < uiState.displayedVideos.size

  LaunchedEffect(
    uiState.folderInfo?.treeUriString,
    uiState.scanStatus,
    uiState.displayedVideos.size,
    uiState.viewMode,
  ) {
    SafDiagnostics.markStage(
      "8_COMPOSE_HOME_STATE",
      "hasFolder=${uiState.folderInfo != null} status=${uiState.scanStatus::class.simpleName} totalFound=${uiState.totalFoundCount} displayed=${uiState.displayedVideos.size} paged=${pagedVideos.size} viewMode=${uiState.viewMode}",
    )
    if (uiState.scanStatus is ScanStatus.Error) {
      SafDiagnostics.logWarn("8_COMPOSE_ERROR_SHOWN", uiState.scanStatus.message)
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(NavyVoid),
    contentAlignment = Alignment.TopCenter,
  ) {
    val gridColumns = when {
      maxWidth >= 900.dp -> 4
      maxWidth >= 600.dp -> 3
      else -> 2
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 1040.dp),
    ) {
      LishHeaderBar(
        onSettingsClick = { showSettingsSheet = true },
      )

      if (uiState.bannerMessage != null) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
          shape = RoundedCornerShape(12.dp),
          color = ElectricBlueContainer,
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.4f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = uiState.bannerMessage,
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissBanner,
              modifier = Modifier.size(32.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Tutup pesan",
                tint = TextWhite,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }

      val gapPromptTag = uiState.sequentialGapPromptTag
      if (gapPromptTag != null) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("sequential_gap_prompt_card"),
          shape = RoundedCornerShape(12.dp),
          color = NavyCardElevated,
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Ada celah nomor pada tag \"${gapPromptTag.name}\". Rapikan nomor secara aman?",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = { onOpenReorderForTag(gapPromptTag.id) },
              modifier = Modifier.testTag("open_reorder_for_gap_button"),
            ) {
              Text("Atur Urutan", color = GoldenAmber, fontWeight = FontWeight.Bold)
            }
            IconButton(
              onClick = { onDismissGapPrompt(gapPromptTag.id) },
              modifier = Modifier.size(32.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Tutup saran perapian nomor",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }
      }

      // Compact inline preview anchored cleanly above the video list when a video is tapped
      if (uiState.homePreviewVideo != null && uiState.folderInfo != null) {
        CompactInlineVideoPreviewCard(
          selectedVideo = uiState.homePreviewVideo,
          activeFolderTreeUriString = uiState.folderInfo.treeUriString,
          onClearPreview = {
            isHomePreviewCollapsed = false
            onClearHomePreview()
          },
          onOpenFullscreen = onPlayVideo,
          showEmptyHintCard = false,
          isCollapsed = isHomePreviewCollapsed,
          onToggleCollapsed = { isHomePreviewCollapsed = !isHomePreviewCollapsed },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
      }

      // Multi-select bulk management action bar
      AnimatedVisibility(visible = uiState.selectedVideoUris.isNotEmpty()) {
        val isBusy = uiState.renameFlowState is RenameFlowState.Running ||
          uiState.renameFlowState is RenameFlowState.PreparingPreview ||
          uiState.bulkRenameFlowState is BulkRenameFlowState.Running ||
          uiState.bulkRenameFlowState is BulkRenameFlowState.PreparingPreview ||
          uiState.deleteFlowState is DeleteFlowState.Running
        val selectedVideos = remember(uiState.displayedVideos, uiState.selectedVideoUris) {
          uiState.displayedVideos.filter { it.uriString in uiState.selectedVideoUris }
        }
        val activeFilterTagId = (uiState.selectedGroupFilter as? GroupFilter.ByTag)?.tagId ?: uiState.activeTagId
        val isFilterScopeActive = uiState.searchQuery.isNotBlank() ||
          uiState.selectedGroupFilter !is GroupFilter.All

        MultiSelectActionBar(
          selectedCount = uiState.selectedVideoUris.size,
          totalVisibleCount = uiState.displayedVideos.size,
          totalFolderCount = uiState.totalFoundCount,
          isFilterScopeActive = isFilterScopeActive,
          isBusy = isBusy,
          onSelectAll = onSelectAllVideos,
          onSelectAllFolder = onSelectAllFolderVideos,
          onClearSelection = onClearVideoSelection,
          onPickTag = {
            pickerPurpose = TagPickerPurpose.TAG_ONLY
            pickerTargetUris = uiState.selectedVideoUris
          },
          onBulkRenameClick = {
            if (onBulkRenameCurrentSelection != null) {
              onBulkRenameCurrentSelection()
            } else {
              onOpenBulkRenameSelection(selectedVideos, activeFilterTagId)
            }
          },
          onDeleteSelectedClick = {
            if (onDeleteCurrentSelection != null) {
              onDeleteCurrentSelection()
            } else {
              onRequestDeleteVideos(selectedVideos)
            }
          },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
      }

      // Main Content Area (occupies remaining majority of screen height)
      when {
        uiState.folderInfo == null && uiState.scanStatus is ScanStatus.NoFolder -> {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            DashboardOverviewSection(
              uiState = uiState,
              showSearchToolbar = false,
              onPickFolder = onPickFolder,
              onRefreshFolder = onRefreshFolder,
              onSearchQueryChanged = onSearchQueryChanged,
              onSortFieldSelected = onSortFieldSelected,
              onViewModeSelected = onViewModeSelected,
              onSelectGroupFilter = onSelectGroupFilter,
              onCreateNewGroup = { showCreateGroupDialog = true },
              onSelectAllInGroup = onSelectAllInGroup,
              onBulkRenameGroup = onOpenBulkRenameForGroup,
            )
            NoFolderEmptyState(onPickFolder = onPickFolder)
            Spacer(modifier = Modifier.height(16.dp))
          }
        }
        uiState.scanStatus is ScanStatus.Scanning && uiState.totalFoundCount == 0 -> {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DashboardOverviewSection(
              uiState = uiState,
              showSearchToolbar = false,
              onPickFolder = onPickFolder,
              onRefreshFolder = onRefreshFolder,
              onSearchQueryChanged = onSearchQueryChanged,
              onSortFieldSelected = onSortFieldSelected,
              onViewModeSelected = onViewModeSelected,
              onSelectGroupFilter = onSelectGroupFilter,
              onCreateNewGroup = { showCreateGroupDialog = true },
              onSelectAllInGroup = onSelectAllInGroup,
              onBulkRenameGroup = onOpenBulkRenameForGroup,
            )
            ScanningStateCard(discoveredCount = uiState.scanStatus.discoveredCount)
          }
        }
        uiState.scanStatus is ScanStatus.Error -> {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DashboardOverviewSection(
              uiState = uiState,
              showSearchToolbar = false,
              onPickFolder = onPickFolder,
              onRefreshFolder = onRefreshFolder,
              onSearchQueryChanged = onSearchQueryChanged,
              onSortFieldSelected = onSortFieldSelected,
              onViewModeSelected = onViewModeSelected,
              onSelectGroupFilter = onSelectGroupFilter,
              onCreateNewGroup = { showCreateGroupDialog = true },
              onSelectAllInGroup = onSelectAllInGroup,
              onBulkRenameGroup = onOpenBulkRenameForGroup,
            )
            ScanErrorStateCard(
              message = uiState.scanStatus.message,
              onPickFolder = onPickFolder,
            )
          }
        }
        uiState.totalFoundCount == 0 && uiState.scanStatus is ScanStatus.Ready -> {
          Column(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DashboardOverviewSection(
              uiState = uiState,
              showSearchToolbar = false,
              onPickFolder = onPickFolder,
              onRefreshFolder = onRefreshFolder,
              onSearchQueryChanged = onSearchQueryChanged,
              onSortFieldSelected = onSortFieldSelected,
              onViewModeSelected = onViewModeSelected,
              onSelectGroupFilter = onSelectGroupFilter,
              onCreateNewGroup = { showCreateGroupDialog = true },
              onSelectAllInGroup = onSelectAllInGroup,
              onBulkRenameGroup = onOpenBulkRenameForGroup,
            )
            EmptyVideosStateCard(onChangeFolder = onPickFolder)
          }
        }
        uiState.viewMode == ViewMode.GRID -> {
          val shouldLoadMoreGrid by remember(pagedVideos.size, uiState.displayedVideos.size) {
            derivedStateOf {
              val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
              pagedVideos.size < uiState.displayedVideos.size && lastVisible >= (pagedVideos.size - 4).coerceAtLeast(0)
            }
          }
          LaunchedEffect(shouldLoadMoreGrid, pagedVideos.size, uiState.displayedVideos.size) {
            if (shouldLoadMoreGrid) {
              visibleVideoLimit = (visibleVideoLimit + HOME_VIDEO_PAGE_SIZE)
                .coerceAtMost(uiState.displayedVideos.size)
            }
          }

          LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            state = gridState,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("video_grid"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(
              span = { GridItemSpan(maxLineSpan) },
              key = "dashboard_header",
            ) {
              DashboardOverviewSection(
                uiState = uiState,
                showSearchToolbar = true,
                onPickFolder = onPickFolder,
                onRefreshFolder = onRefreshFolder,
                onSearchQueryChanged = onSearchQueryChanged,
                onSortFieldSelected = onSortFieldSelected,
                onViewModeSelected = onViewModeSelected,
                onSelectGroupFilter = onSelectGroupFilter,
                onCreateNewGroup = { showCreateGroupDialog = true },
                onSelectAllInGroup = onSelectAllInGroup,
                onBulkRenameGroup = onOpenBulkRenameForGroup,
                onQuickSelectAllDisplayed = onSelectAllVideos,
                onQuickClearSelection = onClearVideoSelection,
              )
            }

            if (uiState.displayedVideos.isEmpty()) {
              item(
                span = { GridItemSpan(maxLineSpan) },
                key = "empty_filtered",
              ) {
                if (uiState.searchQuery.isNotBlank()) {
                  EmptySearchStateCard(
                    searchQuery = uiState.searchQuery,
                    onClearSearch = { onSearchQueryChanged("") },
                  )
                } else {
                  EmptyGroupFilterCard(
                    onShowAll = { onSelectGroupFilter(GroupFilter.All) },
                  )
                }
              }
            } else {
              items(
                items = pagedVideos,
                key = { it.uriString },
              ) { video ->
                val isPreviewing = uiState.homePreviewVideo?.uriString == video.uriString
                VideoGridCard(
                  video = video,
                  isSelected = video.uriString in uiState.selectedVideoUris,
                  thumbnailLoader = thumbnailLoader,
                  isPreviewing = isPreviewing,
                  onToggleSelection = { onToggleVideoSelection(video) },
                  onQuickPickTag = {
                    pickerPurpose = TagPickerPurpose.TAG_ONLY
                    pickerTargetUris = setOf(video.uriString)
                  },
                  onPlayClick = {
                    isHomePreviewCollapsed = false
                    onPreviewVideo(video)
                  },
                  onToggleLocalStatus = { onToggleLocalStatus(video) },
                  onRenameClick = { onOpenIndividualRename(video) },
                  onDeleteClick = { onRequestDeleteVideos(listOf(video)) },
                )
              }

              if (hasMorePagedVideos) {
                item(
                  span = { GridItemSpan(maxLineSpan) },
                  key = "load_more_grid_footer",
                ) {
                  LoadMoreVideosFooter(
                    loadedCount = pagedVideos.size,
                    totalCount = uiState.displayedVideos.size,
                    onLoadMore = {
                      visibleVideoLimit = (visibleVideoLimit + HOME_VIDEO_PAGE_SIZE)
                        .coerceAtMost(uiState.displayedVideos.size)
                    },
                  )
                }
              }
            }
          }
        }
        else -> {
          val shouldLoadMoreList by remember(pagedVideos.size, uiState.displayedVideos.size) {
            derivedStateOf {
              val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
              pagedVideos.size < uiState.displayedVideos.size && lastVisible >= (pagedVideos.size - 4).coerceAtLeast(0)
            }
          }
          LaunchedEffect(shouldLoadMoreList, pagedVideos.size, uiState.displayedVideos.size) {
            if (shouldLoadMoreList) {
              visibleVideoLimit = (visibleVideoLimit + HOME_VIDEO_PAGE_SIZE)
                .coerceAtMost(uiState.displayedVideos.size)
            }
          }

          LazyColumn(
            state = listState,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
              .testTag("video_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            item(key = "dashboard_header") {
              DashboardOverviewSection(
                uiState = uiState,
                showSearchToolbar = true,
                onPickFolder = onPickFolder,
                onRefreshFolder = onRefreshFolder,
                onSearchQueryChanged = onSearchQueryChanged,
                onSortFieldSelected = onSortFieldSelected,
                onViewModeSelected = onViewModeSelected,
                onSelectGroupFilter = onSelectGroupFilter,
                onCreateNewGroup = { showCreateGroupDialog = true },
                onSelectAllInGroup = onSelectAllInGroup,
                onBulkRenameGroup = onOpenBulkRenameForGroup,
                onQuickSelectAllDisplayed = onSelectAllVideos,
                onQuickClearSelection = onClearVideoSelection,
              )
            }

            if (uiState.displayedVideos.isEmpty()) {
              item(key = "empty_filtered") {
                if (uiState.searchQuery.isNotBlank()) {
                  EmptySearchStateCard(
                    searchQuery = uiState.searchQuery,
                    onClearSearch = { onSearchQueryChanged("") },
                  )
                } else {
                  EmptyGroupFilterCard(
                    onShowAll = { onSelectGroupFilter(GroupFilter.All) },
                  )
                }
              }
            } else {
              items(
                items = pagedVideos,
                key = { it.uriString },
              ) { video ->
                val isPreviewing = uiState.homePreviewVideo?.uriString == video.uriString
                VideoListRow(
                  video = video,
                  isSelected = video.uriString in uiState.selectedVideoUris,
                  thumbnailLoader = thumbnailLoader,
                  isPreviewing = isPreviewing,
                  onToggleSelection = { onToggleVideoSelection(video) },
                  onQuickPickTag = {
                    pickerPurpose = TagPickerPurpose.TAG_ONLY
                    pickerTargetUris = setOf(video.uriString)
                  },
                  onPlayClick = {
                    isHomePreviewCollapsed = false
                    onPreviewVideo(video)
                  },
                  onToggleLocalStatus = { onToggleLocalStatus(video) },
                  onRenameClick = { onOpenIndividualRename(video) },
                  onDeleteClick = { onRequestDeleteVideos(listOf(video)) },
                )
              }

              if (hasMorePagedVideos) {
                item(key = "load_more_list_footer") {
                  LoadMoreVideosFooter(
                    loadedCount = pagedVideos.size,
                    totalCount = uiState.displayedVideos.size,
                    onLoadMore = {
                      visibleVideoLimit = (visibleVideoLimit + HOME_VIDEO_PAGE_SIZE)
                        .coerceAtMost(uiState.displayedVideos.size)
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  if (showSettingsSheet) {
    SettingsBottomSheet(
      folderInfo = uiState.folderInfo,
      cacheSizeBytes = uiState.cacheSizeBytes,
      processedCount = uiState.summary.processedCount,
      numberingMode = uiState.numberingMode,
      onSelectNumberingMode = onSelectNumberingMode,
      onClearCache = onClearCache,
      onResetLocalStatus = onResetLocalStatus,
      onDismiss = { showSettingsSheet = false },
    )
  }

  val activePickerUris = pickerTargetUris
  if (activePickerUris != null && activePickerUris.isNotEmpty()) {
    val hasAnyTag = uiState.displayedVideos.any {
      it.uriString in activePickerUris && it.assignedTagId != null
    }
    val isRenameMode = pickerPurpose == TagPickerPurpose.RENAME_PHYSICAL
    TagPickerBottomSheet(
      tags = uiState.allTags,
      initialSelectedTagId = uiState.activeTagId,
      targetVideoCount = activePickerUris.size,
      hasAnyExistingTagOnSelection = hasAnyTag,
      titleText = if (isRenameMode) {
        "Pilih Tag untuk Rename"
      } else {
        stringResource(R.string.action_pick_tag)
      },
      subtitleText = if (isRenameMode) {
        "Pilih 1 tag untuk ${activePickerUris.size} video. Format hasil: TAG_001.EXT"
      } else {
        null
      },
      confirmButtonText = if (isRenameMode) {
        "Lihat Pratinjau"
      } else {
        stringResource(R.string.action_apply_tag)
      },
      allowRemoveTag = !isRenameMode && hasAnyTag,
      onApplyTag = { tagId ->
        val targets = activePickerUris
        pickerTargetUris = null
        if (isRenameMode) {
          onPrepareRenameWithTag(tagId, targets)
        } else {
          onApplyTagToVideos(tagId, targets)
        }
      },
      onRemoveTagAssignment = {
        onRemoveTagFromVideos(activePickerUris)
        pickerTargetUris = null
      },
      onCreateNewTagClick = { showCreateTagFromPicker = true },
      onDismiss = { pickerTargetUris = null },
    )
  }

  if (showCreateTagFromPicker || showCreateGroupDialog) {
    CreateOrEditTagDialog(
      initialName = "",
      isEditMode = false,
      onDismiss = {
        showCreateTagFromPicker = false
        showCreateGroupDialog = false
      },
      onSubmit = { rawName -> onCreateTag(rawName) },
    )
  }

  // Legacy Phase 3 rename dialogs preserved
  when (val renameState = uiState.renameFlowState) {
    RenameFlowState.Idle -> Unit
    is RenameFlowState.PreparingPreview -> {
      RenamePreparingDialog(
        state = renameState,
        onDismiss = onDismissRenameFlow,
      )
    }
    is RenameFlowState.PreviewReady -> {
      RenamePreviewDialog(
        state = renameState,
        onConfirmRename = onConfirmRename,
        onDismiss = onDismissRenameFlow,
      )
    }
    is RenameFlowState.Running -> {
      RenameProgressDialog(state = renameState)
    }
    is RenameFlowState.Completed -> {
      RenameResultDialog(
        state = renameState,
        onDismiss = onDismissRenameFlow,
      )
    }
    is RenameFlowState.WritePermissionRequired -> {
      WritePermissionRequiredDialog(
        state = renameState,
        onChooseFolderAgain = onPickFolder,
        onDismiss = onDismissRenameFlow,
      )
    }
  }

  // Phase 5: Individual Rename Dialog
  when (val indState = uiState.individualRenameState) {
    IndividualRenameFlowState.Idle -> Unit
    is IndividualRenameFlowState.Editing -> {
      IndividualRenameDialog(
        state = indState,
        onConfirmRename = onExecuteIndividualRename,
        onDismiss = onDismissIndividualRename,
      )
    }
    is IndividualRenameFlowState.WritePermissionRequired -> {
      IndividualRenameWritePermissionDialog(
        state = indState,
        onChooseFolderAgain = onPickFolder,
        onDismiss = onDismissIndividualRename,
      )
    }
  }

  // Phase 5: Bulk Rename & Flexible Numbering Host Dialogs
  BulkRenameHostDialogs(
    state = uiState.bulkRenameFlowState,
    allTags = uiState.allTags,
    onSelectSourceTag = onSelectBulkRenameSourceTag,
    onUpdateConfig = onUpdateBulkRenameConfig,
    onPreparePreview = onPrepareBulkRenamePreview,
    onBackToConfig = onBackToBulkRenameConfig,
    onConfirmApply = onConfirmBulkRename,
    onChooseFolderAgain = onPickFolder,
    onDismiss = onDismissBulkRenameFlow,
  )

  // Phase 5: Physical SAF Delete Host Dialogs
  when (val delState = uiState.deleteFlowState) {
    DeleteFlowState.Idle -> Unit
    is DeleteFlowState.Confirming -> {
      DeleteConfirmationDialog(
        state = delState,
        onConfirmDelete = onConfirmDeleteVideos,
        onDismiss = onDismissDeleteFlow,
      )
    }
    is DeleteFlowState.Running -> {
      DeleteProgressDialog(state = delState)
    }
    is DeleteFlowState.Completed -> {
      DeleteResultDialog(
        state = delState,
        onDismiss = onDismissDeleteFlow,
      )
    }
    is DeleteFlowState.WritePermissionRequired -> {
      DeleteWritePermissionDialog(
        state = delState,
        onChooseFolderAgain = onPickFolder,
        onDismiss = onDismissDeleteFlow,
      )
    }
  }
}

@Composable
private fun MultiSelectActionBar(
  selectedCount: Int,
  totalVisibleCount: Int,
  totalFolderCount: Int,
  isFilterScopeActive: Boolean,
  isBusy: Boolean,
  onSelectAll: () -> Unit,
  onSelectAllFolder: () -> Unit,
  onClearSelection: () -> Unit,
  onPickTag: () -> Unit,
  onBulkRenameClick: () -> Unit,
  onDeleteSelectedClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("multi_select_bar"),
    shape = RoundedCornerShape(16.dp),
    color = NavyCardElevated,
    border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.55f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "$selectedCount dipilih",
          style = MaterialTheme.typography.titleSmall,
          color = GoldenAmber,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.testTag("selected_count_text"),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (selectedCount < totalVisibleCount) {
            TextButton(
              onClick = onSelectAll,
              modifier = Modifier
                .height(36.dp)
                .testTag("select_all_button"),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.DoneAll,
                contentDescription = null,
                tint = ElectricBlueBright,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (isFilterScopeActive) "Pilih Hasil ($totalVisibleCount)" else stringResource(R.string.action_select_all),
                style = MaterialTheme.typography.labelMedium,
                color = ElectricBlueBright,
              )
            }
          }

          OutlinedButton(
            onClick = onClearSelection,
            modifier = Modifier
              .height(36.dp)
              .testTag("clear_selection_button"),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, NavyBorder),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Text(
              text = stringResource(R.string.action_clear_selection),
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
          }
        }
      }

      if (isFilterScopeActive && selectedCount <= totalVisibleCount && totalVisibleCount < totalFolderCount) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = GoldenAmberContainer.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.45f)),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("filtered_selection_scope_banner"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Hanya hasil filter/pencarian dipilih ($selectedCount dari $totalFolderCount video folder)",
              style = MaterialTheme.typography.labelSmall,
              color = TextWhite,
              modifier = Modifier.weight(1f),
            )
            if (selectedCount < totalFolderCount) {
              TextButton(
                onClick = onSelectAllFolder,
                modifier = Modifier
                  .height(32.dp)
                  .testTag("select_all_folder_button"),
                contentPadding = PaddingValues(horizontal = 6.dp),
              ) {
                Text(
                  text = "Semua Folder ($totalFolderCount)",
                  style = MaterialTheme.typography.labelSmall,
                  color = GoldenAmber,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onPickTag,
          enabled = !isBusy,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("open_tag_picker_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = NavySurface,
            contentColor = ElectricBlueBright,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Label,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Kelompok",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
          )
        }

        Button(
          onClick = onBulkRenameClick,
          enabled = !isBusy,
          modifier = Modifier
            .weight(1.25f)
            .height(48.dp)
            .testTag("rename_selected_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.DriveFileRenameOutline,
            contentDescription = null,
            tint = GoldenAmber,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.action_bulk_rename),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }

        OutlinedButton(
          onClick = onDeleteSelectedClick,
          enabled = !isBusy,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("delete_selected_button"),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = ErrorContainerDark.copy(alpha = 0.75f),
            contentColor = ErrorCoral,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteForever,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "${stringResource(R.string.action_delete)} ($selectedCount)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun DashboardOverviewSection(
  uiState: MainUiState,
  showSearchToolbar: Boolean,
  onPickFolder: () -> Unit,
  onRefreshFolder: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSortFieldSelected: (SortField) -> Unit,
  onViewModeSelected: (ViewMode) -> Unit,
  onSelectGroupFilter: (GroupFilter) -> Unit,
  onCreateNewGroup: () -> Unit,
  onSelectAllInGroup: (String) -> Unit,
  onBulkRenameGroup: (String) -> Unit,
  onQuickSelectAllDisplayed: () -> Unit = {},
  onQuickClearSelection: () -> Unit = {},
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    FolderInfoCard(
      folderInfo = uiState.folderInfo,
      totalFoundCount = uiState.totalFoundCount,
      scanStatus = uiState.scanStatus,
      onPickFolder = onPickFolder,
      onRefreshFolder = onRefreshFolder,
    )

    VideoSummaryRow(summary = uiState.summary)

    if (showSearchToolbar && uiState.folderInfo != null) {
      SearchSortToolbar(
        searchQuery = uiState.searchQuery,
        onSearchQueryChanged = onSearchQueryChanged,
        sortConfig = uiState.sortConfig,
        onSortFieldSelected = onSortFieldSelected,
        viewMode = uiState.viewMode,
        onViewModeSelected = onViewModeSelected,
      )

      QuickGroupFilterBar(
        uiState = uiState,
        onSelectGroupFilter = onSelectGroupFilter,
        onCreateNewGroup = onCreateNewGroup,
        onSelectAllInGroup = onSelectAllInGroup,
        onBulkRenameGroup = onBulkRenameGroup,
      )

      if (uiState.displayedVideos.isNotEmpty()) {
        val isFilterActive = uiState.searchQuery.isNotBlank() ||
          uiState.selectedGroupFilter !is GroupFilter.All
        val displayedCount = uiState.displayedVideos.size
        val displayedSelectedCount = uiState.displayedVideos.count {
          it.uriString in uiState.selectedVideoUris
        }
        val allDisplayedSelected = displayedSelectedCount == displayedCount

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, NavyBorder),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("selection_scope_strip"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = if (isFilterActive) {
                "Hasil filter: $displayedCount dari ${uiState.totalFoundCount} video"
              } else {
                "$displayedCount video dalam folder"
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (isFilterActive) GoldenAmber else TextSecondary,
              modifier = Modifier.weight(1f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )

            Row(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (!allDisplayedSelected) {
                TextButton(
                  onClick = onQuickSelectAllDisplayed,
                  modifier = Modifier
                    .height(34.dp)
                    .testTag("quick_select_all_button"),
                  contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.DoneAll,
                    contentDescription = null,
                    tint = ElectricBlueBright,
                    modifier = Modifier.size(15.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = if (isFilterActive) "Pilih Hasil ($displayedCount)" else "Pilih Semua ($displayedCount)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlueBright,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }

              if (uiState.selectedVideoUris.isNotEmpty()) {
                TextButton(
                  onClick = onQuickClearSelection,
                  modifier = Modifier
                    .height(34.dp)
                    .testTag("quick_clear_selection_button"),
                  contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                  Text(
                    text = "Batalkan (${uiState.selectedVideoUris.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldenAmber,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (uiState.scanStatus is ScanStatus.Scanning && uiState.totalFoundCount > 0) {
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .height(3.dp),
        color = GoldenAmber,
        trackColor = NavyBorder,
      )
    }
  }
}

@Composable
private fun QuickGroupFilterBar(
  uiState: MainUiState,
  onSelectGroupFilter: (GroupFilter) -> Unit,
  onCreateNewGroup: () -> Unit,
  onSelectAllInGroup: (String) -> Unit,
  onBulkRenameGroup: (String) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    LazyRow(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("quick_group_filter_row"),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "filter_all") {
        val selected = uiState.selectedGroupFilter is GroupFilter.All
        FilterChip(
          selected = selected,
          onClick = { onSelectGroupFilter(GroupFilter.All) },
          modifier = Modifier.testTag("group_filter_all"),
          label = {
            Text("Semua (${uiState.totalFoundCount})", style = MaterialTheme.typography.labelSmall)
          },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = NavyCard,
            labelColor = TextSecondary,
            selectedContainerColor = ElectricBlueContainer,
            selectedLabelColor = ElectricBlueBright,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = NavyBorder,
            selectedBorderColor = ElectricBlueBright,
          ),
        )
      }

      item(key = "filter_ungrouped") {
        val selected = uiState.selectedGroupFilter is GroupFilter.Ungrouped
        FilterChip(
          selected = selected,
          onClick = { onSelectGroupFilter(GroupFilter.Ungrouped) },
          modifier = Modifier.testTag("group_filter_ungrouped"),
          label = {
            Text(
              "Tanpa Kelompok (${uiState.ungroupedVideoCount})",
              style = MaterialTheme.typography.labelSmall,
            )
          },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = NavyCard,
            labelColor = TextSecondary,
            selectedContainerColor = ElectricBlueContainer,
            selectedLabelColor = ElectricBlueBright,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = NavyBorder,
            selectedBorderColor = ElectricBlueBright,
          ),
        )
      }

      items(uiState.allTags, key = { it.id }) { tag ->
        val selected = (uiState.selectedGroupFilter as? GroupFilter.ByTag)?.tagId == tag.id
        val folderCount = uiState.groupVideoCounts[tag.id] ?: 0
        FilterChip(
          selected = selected,
          onClick = { onSelectGroupFilter(GroupFilter.ByTag(tag.id)) },
          modifier = Modifier.testTag("group_filter_tag_${tag.id}"),
          label = {
            Text("${tag.name} ($folderCount)", style = MaterialTheme.typography.labelSmall)
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Label,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
          },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = NavyCard,
            labelColor = TextSecondary,
            iconColor = ElectricBlueBright,
            selectedContainerColor = GoldenAmberContainer,
            selectedLabelColor = GoldenAmber,
            selectedLeadingIconColor = GoldenAmber,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = NavyBorder,
            selectedBorderColor = GoldenAmber,
          ),
        )
      }

      item(key = "add_new_group") {
        FilterChip(
          selected = false,
          onClick = onCreateNewGroup,
          modifier = Modifier.testTag("quick_add_group_button"),
          label = {
            Text(
              text = stringResource(R.string.action_new_group),
              style = MaterialTheme.typography.labelSmall,
              color = GoldenAmber,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Add,
              contentDescription = null,
              tint = GoldenAmber,
              modifier = Modifier.size(14.dp),
            )
          },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = NavySurface,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = false,
            borderColor = GoldenAmber.copy(alpha = 0.55f),
          ),
        )
      }
    }

    val activeByTag = uiState.selectedGroupFilter as? GroupFilter.ByTag
    if (activeByTag != null) {
      val groupCount = uiState.groupVideoCounts[activeByTag.tagId] ?: 0
      if (groupCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { onSelectAllInGroup(activeByTag.tagId) },
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .testTag("select_all_in_group_button"),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.SelectAll,
              contentDescription = null,
              tint = ElectricBlueBright,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.action_select_group_videos),
              style = MaterialTheme.typography.labelSmall,
              color = ElectricBlueBright,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Button(
            onClick = { onBulkRenameGroup(activeByTag.tagId) },
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .testTag("bulk_rename_group_button"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ElectricBlueContainer,
              contentColor = GoldenAmber,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.DriveFileRenameOutline,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Rename Massal ($groupCount)",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyGroupFilterCard(
  onShowAll: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 8.dp)
      .testTag("empty_group_filter_card"),
    shape = RoundedCornerShape(18.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.FilterListOff,
        contentDescription = null,
        tint = GoldenAmber,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = "Belum ada video di filter kelompok ini",
        style = MaterialTheme.typography.titleSmall,
        color = TextWhite,
      )
      OutlinedButton(
        onClick = onShowAll,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.6f)),
      ) {
        Text("Tampilkan Semua Video", color = ElectricBlueBright)
      }
    }
  }
}

@Composable
private fun LoadMoreVideosFooter(
  loadedCount: Int,
  totalCount: Int,
  onLoadMore: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .testTag("load_more_videos_footer"),
    shape = RoundedCornerShape(14.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Menampilkan $loadedCount dari $totalCount video",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
      TextButton(
        onClick = onLoadMore,
        modifier = Modifier.height(36.dp),
      ) {
        Text(
          text = "Muat lebih banyak",
          style = MaterialTheme.typography.labelMedium,
          color = GoldenAmber,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}
