package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.RenameNumberingEngine
import com.example.data.VideoFormatValidator
import com.example.data.VideoThumbnailLoader
import com.example.model.NumberingMode
import com.example.model.RenumberFlowState
import com.example.model.ReorderSortOption
import com.example.model.TagItem
import com.example.model.VideoItem
import com.example.ui.MainUiState
import com.example.ui.components.PreserveModePromptDialog
import com.example.ui.components.QuickReorderVideoPreviewCard
import com.example.ui.components.RenumberConflictDialog
import com.example.ui.components.RenumberPreparingDialog
import com.example.ui.components.RenumberPreviewDialog
import com.example.ui.components.RenumberProgressDialog
import com.example.ui.components.RenumberResultDialog
import com.example.ui.components.RenumberWritePermissionDialog
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.GoldenAmberContainer
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReorderScreen(
  uiState: MainUiState,
  thumbnailLoader: VideoThumbnailLoader,
  onSelectTag: (String) -> Unit,
  onSelectNumberingMode: (NumberingMode) -> Unit,
  onSelectSortOption: (ReorderSortOption) -> Unit,
  onMoveItem: (Int, Int) -> Unit,
  onResetToInitial: () -> Unit,
  onSaveOrder: () -> Unit,
  onPrepareSequentialRenumber: () -> Unit,
  onConfirmSequentialRenumber: () -> Unit,
  onDismissRenumberFlow: () -> Unit,
  onPickFolder: () -> Unit,
  onPlayVideo: (VideoItem) -> Unit,
  onGoToTagsTab: () -> Unit,
  onGoToVideosTab: () -> Unit,
  onDismissBanner: () -> Unit,
  modifier: Modifier = Modifier,
  onSetPreviewVideo: ((VideoItem?) -> Unit)? = null,
) {
  var showPreserveModePrompt by remember { mutableStateOf(false) }
  var localPreviewVideoKey by remember { mutableStateOf<String?>(null) }
  var showOptionsWhilePreviewing by remember { mutableStateOf(false) }
  val listState = rememberLazyListState()
  var draggingKey by remember { mutableStateOf<String?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }

  val currentVideos by rememberUpdatedState(uiState.reorderVideos)
  val currentSelectedTag = remember(uiState.allTags, uiState.reorderSelectedTagId) {
    uiState.allTags.firstOrNull { it.id == uiState.reorderSelectedTagId }
  }
  val activePreviewKey = if (onSetPreviewVideo != null) {
    uiState.reorderPreviewVideoKey
  } else {
    localPreviewVideoKey
  }
  val selectedPreviewVideo = remember(uiState.reorderVideos, activePreviewKey) {
    val activeKey = activePreviewKey ?: return@remember null
    uiState.reorderVideos.firstOrNull { reorderItemPreviewKey(it) == activeKey }
  }

  // Gentle auto-scroll when user drags near top/bottom edges of the LazyColumn
  LaunchedEffect(draggingKey, dragOffsetY) {
    val activeKey = draggingKey ?: return@LaunchedEffect
    while (draggingKey == activeKey) {
      val visibleItems = listState.layoutInfo.visibleItemsInfo
      val draggedInfo = visibleItems.firstOrNull { it.key == activeKey }
      if (draggedInfo != null) {
        val startOffset = listState.layoutInfo.viewportStartOffset
        val endOffset = listState.layoutInfo.viewportEndOffset
        val itemTop = draggedInfo.offset + dragOffsetY
        val itemBottom = itemTop + draggedInfo.size
        val threshold = 90f
        val scrollDelta = when {
          itemTop < startOffset + threshold -> -18f
          itemBottom > endOffset - threshold -> 18f
          else -> 0f
        }
        if (scrollDelta != 0f) {
          listState.scrollBy(scrollDelta)
        }
      }
      delay(16L)
    }
  }

  val handleDragDelta: (String, Float) -> Unit = { itemKey, deltaY ->
    dragOffsetY += deltaY
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val draggedInfo = visibleItems.firstOrNull { it.key == itemKey }
    if (draggedInfo != null) {
      val draggedCenter = draggedInfo.offset + (draggedInfo.size / 2f) + dragOffsetY
      val targetInfo = visibleItems.firstOrNull { other ->
        other.key != itemKey &&
          draggedCenter >= other.offset.toFloat() &&
          draggedCenter <= (other.offset + other.size).toFloat()
      }
      if (targetInfo != null) {
        val fromIndex = draggedInfo.index
        val toIndex = targetInfo.index
        if (fromIndex in currentVideos.indices && toIndex in currentVideos.indices && fromIndex != toIndex) {
          dragOffsetY -= (targetInfo.offset - draggedInfo.offset)
          onMoveItem(fromIndex, toIndex)
        }
      }
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(NavyVoid),
    contentAlignment = Alignment.TopCenter,
  ) {
    val compactPreviewScreen = maxHeight < 680.dp && selectedPreviewVideo != null
    val showExpandedReorderOptions = !compactPreviewScreen || showOptionsWhilePreviewing

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 1040.dp)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Compact Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.nav_reorder),
            style = MaterialTheme.typography.headlineSmall,
            color = TextWhite,
            modifier = Modifier.testTag("reorder_screen_title"),
          )
          if (selectedPreviewVideo == null) {
            Text(
              text = "Tekan & tahan atau seret ikon pegangan untuk mengatur posisi",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }
      }

      if (uiState.bannerMessage != null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = ElectricBlueContainer,
          border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 6.dp),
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

      // Quick Preview Player anchored at the top when folder & tags are active
      if (uiState.folderInfo != null && uiState.allTags.isNotEmpty() && uiState.reorderVideos.isNotEmpty()) {
        QuickReorderVideoPreviewCard(
          selectedVideo = selectedPreviewVideo,
          activeFolderTreeUriString = uiState.folderInfo.treeUriString,
          onClearPreview = {
            if (onSetPreviewVideo != null) {
              onSetPreviewVideo(null)
            } else {
              localPreviewVideoKey = null
            }
            showOptionsWhilePreviewing = false
          },
          onOpenFullscreen = onPlayVideo,
        )
      }

      if (compactPreviewScreen) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { showOptionsWhilePreviewing = !showOptionsWhilePreviewing }
            .testTag("toggle_reorder_options_bar"),
          shape = RoundedCornerShape(12.dp),
          color = NavyCard,
          border = BorderStroke(1.dp, NavyBorder),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            val modeText = if (uiState.numberingMode == NumberingMode.SEQUENTIAL_RENUMBER) {
              "Nomor Berurutan"
            } else {
              "Nomor Tetap"
            }
            Text(
              text = "Tag: ${currentSelectedTag?.name.orEmpty()} • $modeText",
              style = MaterialTheme.typography.labelMedium,
              color = GoldenAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = if (showOptionsWhilePreviewing) {
                Icons.Filled.ExpandLess
              } else {
                Icons.Filled.ExpandMore
              },
              contentDescription = if (showOptionsWhilePreviewing) {
                "Sembunyikan pengaturan urutan"
              } else {
                "Tampilkan pengaturan urutan"
              },
              tint = ElectricBlueBright,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (showExpandedReorderOptions) {
        // Two Numbering Modes Quick Switcher
        NumberingModeCompactSelector(
          numberingMode = uiState.numberingMode,
          onSelectMode = onSelectNumberingMode,
        )
      }

      when {
        uiState.folderInfo == null -> {
          ReorderEmptyStateCard(
            title = "Belum Ada Folder Aktif",
            description = "Pilih folder video terlebih dahulu pada tab Video agar daftar video per tag dapat diurutkan.",
            buttonText = "Buka Tab Video",
            onClick = onGoToVideosTab,
          )
        }
        uiState.allTags.isEmpty() -> {
          ReorderEmptyStateCard(
            title = "Belum Ada Tag Tersimpan",
            description = "Buat tag di Tag Manager dan tandai video terlebih dahulu sebelum mengatur urutan.",
            buttonText = "Buka Tag Manager",
            onClick = onGoToTagsTab,
          )
        }
        else -> {
          if (showExpandedReorderOptions) {
            // Tag Selector Chips
            LazyRow(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("reorder_tag_selector"),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(uiState.allTags, key = { it.id }) { tag ->
                val isSelected = tag.id == uiState.reorderSelectedTagId
                FilterChip(
                  selected = isSelected,
                  onClick = { onSelectTag(tag.id) },
                  modifier = Modifier.testTag("reorder_tag_chip_${tag.id}"),
                  label = {
                    Text(
                      text = "${tag.name} (${tag.assignedVideoCount})",
                      style = MaterialTheme.typography.labelMedium,
                    )
                  },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Filled.Label,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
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
                    selected = isSelected,
                    borderColor = NavyBorder,
                    selectedBorderColor = GoldenAmber,
                  ),
                )
              }
            }

            // Sort Preset Row + Reset Initial Order
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                items(ReorderSortOption.entries) { option ->
                  val isSelected = uiState.reorderSortOption == option
                  val tagName = when (option) {
                    ReorderSortOption.MANUAL -> "sort_preset_manual"
                    ReorderSortOption.NAME -> "sort_preset_name"
                    ReorderSortOption.DATE -> "sort_preset_date"
                    ReorderSortOption.DURATION -> "sort_preset_duration"
                  }
                  FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSortOption(option) },
                    modifier = Modifier.testTag(tagName),
                    label = {
                      Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelSmall,
                      )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                      containerColor = NavySurface,
                      labelColor = TextSecondary,
                      selectedContainerColor = ElectricBlueContainer,
                      selectedLabelColor = ElectricBlueBright,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                      enabled = true,
                      selected = isSelected,
                      borderColor = NavyBorder,
                      selectedBorderColor = ElectricBlueBright,
                    ),
                  )
                }
              }

              if (uiState.reorderVideos.isNotEmpty()) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = if (uiState.hasUnsavedReorderChanges) {
                      "Urutan tampilan belum disimpan (${uiState.reorderVideos.size} video)"
                    } else {
                      "${uiState.reorderVideos.size} video pada tag \"${currentSelectedTag?.name.orEmpty()}\""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (uiState.hasUnsavedReorderChanges) GoldenAmber else TextSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )

                  TextButton(
                    onClick = onResetToInitial,
                    modifier = Modifier
                      .height(34.dp)
                      .testTag("reset_initial_order_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Restore,
                      contentDescription = null,
                      tint = ElectricBlueBright,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = stringResource(R.string.action_reset_initial_order),
                      style = MaterialTheme.typography.labelSmall,
                      color = ElectricBlueBright,
                    )
                  }
                }
              }
            }
          }

          // Active Drag Position Visual Indicator
          val activeDraggingIndex = draggingKey?.let { key ->
            uiState.reorderVideos.indexOfFirst { (it.internalVideoId ?: it.uriString) == key }
          }?.takeIf { it >= 0 }

          AnimatedVisibility(visible = activeDraggingIndex != null) {
            val posText = activeDraggingIndex?.let {
              "#${RenameNumberingEngine.formatSequenceNumber(it + 1)}"
            }.orEmpty()
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("dragging_position_indicator"),
              shape = RoundedCornerShape(10.dp),
              color = GoldenAmberContainer,
              border = BorderStroke(1.dp, GoldenAmber),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.SwapVert,
                  contentDescription = null,
                  tint = GoldenAmber,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Memindahkan ke posisi $posText",
                  style = MaterialTheme.typography.labelLarge,
                  color = GoldenAmber,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }

          if (uiState.reorderVideos.isEmpty()) {
            ReorderEmptyStateCard(
              title = "Belum Ada Video di Tag \"${currentSelectedTag?.name.orEmpty()}\"",
              description = "Pilih satu atau beberapa video di tab Video lalu tekan Pilih Tag atau Rename agar video masuk ke daftar tag ini.",
              buttonText = "Pilih Video",
              onClick = onGoToVideosTab,
            )
          } else {
            LazyColumn(
              state = listState,
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("reorder_video_list"),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(bottom = 8.dp),
            ) {
              itemsIndexed(
                items = uiState.reorderVideos,
                key = { _, video -> video.internalVideoId ?: video.uriString },
              ) { index, video ->
                val itemKey = video.internalVideoId ?: video.uriString
                val isDragging = draggingKey == itemKey
                val tagName = currentSelectedTag?.name.orEmpty()
                val targetNamePreview = if (
                  uiState.numberingMode == NumberingMode.SEQUENTIAL_RENUMBER && tagName.isNotBlank()
                ) {
                  RenameNumberingEngine.buildTargetFileName(tagName, index + 1, video.name)
                } else {
                  null
                }

                val itemModifier = if (isDragging) {
                  Modifier
                    .zIndex(1f)
                    .graphicsLayer {
                      translationY = dragOffsetY
                      scaleX = 1.02f
                      scaleY = 1.02f
                    }
                } else {
                  Modifier.animateItem()
                }

                val previewKey = reorderItemPreviewKey(video)
                val isPreviewing = activePreviewKey == previewKey
                ReorderVideoRow(
                  video = video,
                  positionNumber = index + 1,
                  totalCount = uiState.reorderVideos.size,
                  isDragging = isDragging,
                  isPreviewing = isPreviewing,
                  targetNamePreview = targetNamePreview,
                  thumbnailLoader = thumbnailLoader,
                  onPreviewClick = {
                    if (onSetPreviewVideo != null) {
                      onSetPreviewVideo(video)
                    } else {
                      localPreviewVideoKey = previewKey
                    }
                  },
                  onMoveUp = { onMoveItem(index, index - 1) },
                  onMoveDown = { onMoveItem(index, index + 1) },
                  onDragStart = {
                    draggingKey = itemKey
                    dragOffsetY = 0f
                  },
                  onDragDelta = { deltaY -> handleDragDelta(itemKey, deltaY) },
                  onDragEnd = {
                    draggingKey = null
                    dragOffsetY = 0f
                  },
                  modifier = itemModifier,
                )
              }
            }

            // Bottom One-Handed Action Row: Simpan Urutan & Terapkan Urutan
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp, top = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onSaveOrder,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("save_order_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = NavyCard,
                  contentColor = ElectricBlueBright,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Save,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.action_save_order),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                )
              }

              Button(
                onClick = {
                  if (uiState.numberingMode == NumberingMode.SEQUENTIAL_RENUMBER) {
                    onPrepareSequentialRenumber()
                  } else {
                    showPreserveModePrompt = true
                  }
                },
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("apply_order_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (uiState.numberingMode == NumberingMode.SEQUENTIAL_RENUMBER) {
                    ElectricBlue
                  } else {
                    NavyCardElevated
                  },
                  contentColor = TextWhite,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.SwapVert,
                  contentDescription = null,
                  tint = GoldenAmber,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.action_apply_order),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showPreserveModePrompt) {
    PreserveModePromptDialog(
      onSwitchToSequentialAndPreview = {
        showPreserveModePrompt = false
        onSelectNumberingMode(NumberingMode.SEQUENTIAL_RENUMBER)
        onPrepareSequentialRenumber()
      },
      onDismiss = { showPreserveModePrompt = false },
    )
  }

  when (val flowState = uiState.renumberFlowState) {
    RenumberFlowState.Idle -> Unit
    is RenumberFlowState.PreparingPreview -> {
      RenumberPreparingDialog(
        state = flowState,
        onDismiss = onDismissRenumberFlow,
      )
    }
    is RenumberFlowState.PreviewReady -> {
      RenumberPreviewDialog(
        state = flowState,
        onBackToEditor = onDismissRenumberFlow,
        onCancelFlow = onDismissRenumberFlow,
        onConfirmApply = onConfirmSequentialRenumber,
      )
    }
    is RenumberFlowState.Running -> {
      RenumberProgressDialog(state = flowState)
    }
    is RenumberFlowState.Completed -> {
      RenumberResultDialog(
        state = flowState,
        onDismiss = onDismissRenumberFlow,
      )
    }
    is RenumberFlowState.ConflictDetected -> {
      RenumberConflictDialog(
        state = flowState,
        onDismiss = onDismissRenumberFlow,
      )
    }
    is RenumberFlowState.WritePermissionRequired -> {
      RenumberWritePermissionDialog(
        state = flowState,
        onChooseFolderAgain = onPickFolder,
        onDismiss = onDismissRenumberFlow,
      )
    }
  }
}

@Composable
private fun NumberingModeCompactSelector(
  numberingMode: NumberingMode,
  onSelectMode: (NumberingMode) -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("numbering_mode_card"),
    shape = RoundedCornerShape(14.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ModeOptionPill(
          selected = numberingMode == NumberingMode.PRESERVE_NUMBER,
          title = "Nomor Tetap",
          subtitle = "Urut tampilan saja",
          onClick = { onSelectMode(NumberingMode.PRESERVE_NUMBER) },
          modifier = Modifier
            .weight(1f)
            .testTag("mode_preserve_button"),
        )
        ModeOptionPill(
          selected = numberingMode == NumberingMode.SEQUENTIAL_RENUMBER,
          title = "Nomor Berurutan",
          subtitle = "001, 002, 003…",
          onClick = { onSelectMode(NumberingMode.SEQUENTIAL_RENUMBER) },
          modifier = Modifier
            .weight(1f)
            .testTag("mode_sequential_button"),
        )
      }
    }
  }
}

@Composable
private fun ModeOptionPill(
  selected: Boolean,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(12.dp),
    color = if (selected) ElectricBlueContainer else NavySurface,
    border = BorderStroke(1.dp, if (selected) GoldenAmber else NavyBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (selected) {
        Icon(
          imageVector = Icons.Filled.Check,
          contentDescription = null,
          tint = GoldenAmber,
          modifier = Modifier.size(16.dp),
        )
      }
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = if (selected) TextWhite else TextSecondary,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = if (selected) GoldenAmber else TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ReorderVideoRow(
  video: VideoItem,
  positionNumber: Int,
  totalCount: Int,
  isDragging: Boolean,
  isPreviewing: Boolean,
  targetNamePreview: String?,
  thumbnailLoader: VideoThumbnailLoader,
  onPreviewClick: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDragStart: () -> Unit,
  onDragDelta: (Float) -> Unit,
  onDragEnd: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val itemKey = video.internalVideoId ?: video.uriString
  val positionBadge = "#${RenameNumberingEngine.formatSequenceNumber(positionNumber)}"
  val showTargetDiff = targetNamePreview != null && targetNamePreview != video.name

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .pointerInput(itemKey) {
        detectDragGesturesAfterLongPress(
          onDragStart = { onDragStart() },
          onDrag = { change, dragAmount ->
            change.consume()
            onDragDelta(dragAmount.y)
          },
          onDragEnd = { onDragEnd() },
          onDragCancel = { onDragEnd() },
        )
      }
      .testTag("reorder_row_${video.documentId}"),
    shape = RoundedCornerShape(16.dp),
    color = when {
      isDragging -> NavyCardElevated
      isPreviewing -> ElectricBlueContainer.copy(alpha = 0.45f)
      else -> NavyCard
    },
    border = BorderStroke(
      width = if (isDragging || isPreviewing) 1.5.dp else 1.dp,
      color = when {
        isDragging -> GoldenAmber
        isPreviewing -> ElectricBlueBright
        else -> NavyBorder
      },
    ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Position sequence badge
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDragging) GoldenAmberContainer else EmeraldContainer)
            .padding(horizontal = 8.dp, vertical = 6.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = positionBadge,
            style = MaterialTheme.typography.labelLarge,
            color = if (isDragging) GoldenAmber else EmeraldSuccess,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("reorder_pos_${video.documentId}"),
          )
        }

        // Thumbnail (tappable to open inline quick preview at top)
        VideoThumbnailBox(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlayClick = onPreviewClick,
          showPlayCenterBadge = true,
          modifier = Modifier
            .width(78.dp)
            .height(52.dp)
            .testTag("reorder_thumb_${video.documentId}"),
        )

        // Video metadata & target preview
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = video.name,
            style = MaterialTheme.typography.titleSmall,
            color = TextWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${video.formatLabel} • ${VideoFormatValidator.formatDuration(video.durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          if (showTargetDiff) {
            Text(
              text = "→ $targetNamePreview",
              style = MaterialTheme.typography.labelSmall,
              color = GoldenAmber,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Immediate drag handle on right edge
        Box(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(NavySurface)
            .pointerInput(itemKey) {
              detectDragGestures(
                onDragStart = { onDragStart() },
                onDrag = { change, dragAmount ->
                  change.consume()
                  onDragDelta(dragAmount.y)
                },
                onDragEnd = { onDragEnd() },
                onDragCancel = { onDragEnd() },
              )
            }
            .padding(8.dp)
            .testTag("drag_handle_${video.documentId}"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.DragHandle,
            contentDescription = "Seret ${video.name}",
            tint = if (isDragging) GoldenAmber else TextSecondary,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      // Compact action strip: Pratinjau button + Naik/Turun position buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onPreviewClick)
            .testTag("preview_button_${video.documentId}"),
          shape = RoundedCornerShape(10.dp),
          color = if (isPreviewing) ElectricBlue else NavySurface,
          border = BorderStroke(
            1.dp,
            if (isPreviewing) ElectricBlueBright else NavyBorder,
          ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = "Pratinjau ${video.name}",
              tint = if (isPreviewing) TextWhite else GoldenAmber,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (isPreviewing) "Sedang Pratinjau" else "Pratinjau",
              style = MaterialTheme.typography.labelSmall,
              color = TextWhite,
              fontWeight = if (isPreviewing) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = onMoveUp,
            enabled = positionNumber > 1,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(38.dp)
              .testTag("move_up_${video.documentId}"),
          ) {
            Icon(
              imageVector = Icons.Filled.ArrowUpward,
              contentDescription = "Naikkan posisi ${video.name}",
              tint = if (positionNumber > 1) ElectricBlueBright else TextSecondary.copy(alpha = 0.35f),
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(
            onClick = onMoveDown,
            enabled = positionNumber < totalCount,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(38.dp)
              .testTag("move_down_${video.documentId}"),
          ) {
            Icon(
              imageVector = Icons.Filled.ArrowDownward,
              contentDescription = "Turunkan posisi ${video.name}",
              tint = if (positionNumber < totalCount) ElectricBlueBright else TextSecondary.copy(alpha = 0.35f),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ReorderEmptyStateCard(
  title: String,
  description: String,
  buttonText: String,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 12.dp)
      .testTag("reorder_empty_state"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.FolderOpen,
        contentDescription = null,
        tint = ElectricBlueBright,
        modifier = Modifier.size(36.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
        textAlign = TextAlign.Center,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onClick,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = buttonText)
      }
    }
  }
}

private fun reorderItemPreviewKey(video: VideoItem): String {
  return video.internalVideoId?.takeIf(String::isNotBlank)
    ?: video.documentId.ifBlank { video.uriString }
}

