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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Label
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TagMutationResult
import com.example.data.VideoThumbnailLoader
import com.example.model.NumberingMode
import com.example.model.RenameFlowState
import com.example.model.ScanStatus
import com.example.model.SortField
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.model.ViewMode
import com.example.ui.MainUiState
import com.example.ui.components.CreateOrEditTagDialog
import com.example.ui.components.EmptySearchStateCard
import com.example.ui.components.EmptyVideosStateCard
import com.example.ui.components.FolderInfoCard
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
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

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
) {
  var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
  var pickerTargetUris by remember { mutableStateOf<Set<String>?>(null) }
  var pickerPurpose by remember { mutableStateOf(TagPickerPurpose.TAG_ONLY) }
  var showCreateTagFromPicker by remember { mutableStateOf(false) }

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

      // Multi-select action bar (Phase 2 + Phase 3 Rename)
      AnimatedVisibility(visible = uiState.selectedVideoUris.isNotEmpty()) {
        val isRenameBusy = uiState.renameFlowState is RenameFlowState.Running ||
          uiState.renameFlowState is RenameFlowState.PreparingPreview
        MultiSelectActionBar(
          selectedCount = uiState.selectedVideoUris.size,
          totalVisibleCount = uiState.displayedVideos.size,
          isRenameBusy = isRenameBusy,
          onSelectAll = onSelectAllVideos,
          onClearSelection = onClearVideoSelection,
          onPickTag = {
            pickerPurpose = TagPickerPurpose.TAG_ONLY
            pickerTargetUris = uiState.selectedVideoUris
          },
          onRenameClick = {
            pickerPurpose = TagPickerPurpose.RENAME_PHYSICAL
            pickerTargetUris = uiState.selectedVideoUris
          },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
      }

      // Main Content Area
      when {
        uiState.folderInfo == null && uiState.scanStatus is ScanStatus.NoFolder -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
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
            )
            NoFolderEmptyState(onPickFolder = onPickFolder)
            Spacer(modifier = Modifier.height(16.dp))
          }
        }
        uiState.scanStatus is ScanStatus.Scanning && uiState.totalFoundCount == 0 -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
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
            )
            ScanningStateCard(discoveredCount = uiState.scanStatus.discoveredCount)
          }
        }
        uiState.scanStatus is ScanStatus.Error -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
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
              .fillMaxSize()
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
            )
            EmptyVideosStateCard(onChangeFolder = onPickFolder)
          }
        }
        uiState.viewMode == ViewMode.GRID -> {
          LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            state = gridState,
            modifier = Modifier
              .fillMaxSize()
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
              )
            }

            if (uiState.displayedVideos.isEmpty() && uiState.searchQuery.isNotBlank()) {
              item(
                span = { GridItemSpan(maxLineSpan) },
                key = "empty_search",
              ) {
                EmptySearchStateCard(
                  searchQuery = uiState.searchQuery,
                  onClearSearch = { onSearchQueryChanged("") },
                )
              }
            } else {
              items(
                items = uiState.displayedVideos,
                key = { it.uriString },
              ) { video ->
                VideoGridCard(
                  video = video,
                  isSelected = video.uriString in uiState.selectedVideoUris,
                  thumbnailLoader = thumbnailLoader,
                  onToggleSelection = { onToggleVideoSelection(video) },
                  onQuickPickTag = {
                    pickerPurpose = TagPickerPurpose.TAG_ONLY
                    pickerTargetUris = setOf(video.uriString)
                  },
                  onPlayClick = { onPlayVideo(video) },
                  onToggleLocalStatus = { onToggleLocalStatus(video) },
                )
              }
            }
          }
        }
        else -> {
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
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
              )
            }

            if (uiState.displayedVideos.isEmpty() && uiState.searchQuery.isNotBlank()) {
              item(key = "empty_search") {
                EmptySearchStateCard(
                  searchQuery = uiState.searchQuery,
                  onClearSearch = { onSearchQueryChanged("") },
                )
              }
            } else {
              items(
                items = uiState.displayedVideos,
                key = { it.uriString },
              ) { video ->
                VideoListRow(
                  video = video,
                  isSelected = video.uriString in uiState.selectedVideoUris,
                  thumbnailLoader = thumbnailLoader,
                  onToggleSelection = { onToggleVideoSelection(video) },
                  onQuickPickTag = {
                    pickerPurpose = TagPickerPurpose.TAG_ONLY
                    pickerTargetUris = setOf(video.uriString)
                  },
                  onPlayClick = { onPlayVideo(video) },
                  onToggleLocalStatus = { onToggleLocalStatus(video) },
                )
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

  if (showCreateTagFromPicker) {
    CreateOrEditTagDialog(
      initialName = "",
      isEditMode = false,
      onDismiss = { showCreateTagFromPicker = false },
      onSubmit = { rawName -> onCreateTag(rawName) },
    )
  }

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
}

@Composable
private fun MultiSelectActionBar(
  selectedCount: Int,
  totalVisibleCount: Int,
  isRenameBusy: Boolean,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onPickTag: () -> Unit,
  onRenameClick: () -> Unit,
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
                text = stringResource(R.string.action_select_all),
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onPickTag,
          enabled = !isRenameBusy,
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
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Label,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.action_pick_tag),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Button(
          onClick = onRenameClick,
          enabled = !isRenameBusy,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("rename_selected_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.DriveFileRenameOutline,
            contentDescription = null,
            tint = GoldenAmber,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "${stringResource(R.string.action_rename)} ($selectedCount)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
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
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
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
