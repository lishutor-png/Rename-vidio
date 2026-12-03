package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RenameNumberingEngine
import com.example.data.ThumbnailLoadOutcome
import com.example.data.VideoFormatValidator
import com.example.data.VideoThumbnailLoader
import com.example.model.VideoItem
import kotlinx.coroutines.CancellationException
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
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

private sealed interface ThumbnailLoadState {
  data object Loading : ThumbnailLoadState
  data class Loaded(val bitmap: ImageBitmap) : ThumbnailLoadState
  data class Unavailable(val reason: String? = null) : ThumbnailLoadState
}

@Composable
fun VideoThumbnailBox(
  video: VideoItem,
  thumbnailLoader: VideoThumbnailLoader,
  onPlayClick: () -> Unit,
  modifier: Modifier = Modifier,
  showPlayCenterBadge: Boolean = true,
  onThumbnailStatusChanged: ((String?) -> Unit)? = null,
) {
  val thumbState by produceState<ThumbnailLoadState>(
    initialValue = ThumbnailLoadState.Loading,
    key1 = video.uriString,
    key2 = video.lastModifiedMs,
    key3 = video.loadErrorMessage,
  ) {
    if (!video.loadErrorMessage.isNullOrBlank()) {
      value = ThumbnailLoadState.Unavailable(video.loadErrorMessage)
      onThumbnailStatusChanged?.invoke(video.loadErrorMessage)
      return@produceState
    }

    value = ThumbnailLoadState.Loading
    val outcome = try {
      thumbnailLoader.loadThumbnailOutcome(
        uriString = video.uriString,
        sizeBytes = video.sizeBytes,
        lastModifiedMs = video.lastModifiedMs,
      )
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      ThumbnailLoadOutcome.Failed("Pratinjau gagal dimuat")
    }

    value = when (outcome) {
      is ThumbnailLoadOutcome.Loaded -> {
        onThumbnailStatusChanged?.invoke(null)
        ThumbnailLoadState.Loaded(outcome.bitmap)
      }
      is ThumbnailLoadOutcome.Failed -> {
        onThumbnailStatusChanged?.invoke(outcome.shortReason)
        ThumbnailLoadState.Unavailable(outcome.shortReason)
      }
    }
  }

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .background(NavySurface)
      .clickable(onClick = onPlayClick),
  ) {
    when (val state = thumbState) {
      is ThumbnailLoadState.Loading -> {
        ThumbnailShimmerPlaceholder(modifier = Modifier.fillMaxSize())
      }
      is ThumbnailLoadState.Loaded -> {
        Image(
          bitmap = state.bitmap,
          contentDescription = "Thumbnail ${video.name}",
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  Color.Black.copy(alpha = 0.25f),
                  Color.Transparent,
                  Color.Black.copy(alpha = 0.55f),
                )
              )
            )
        )
      }
      is ThumbnailLoadState.Unavailable -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(NavyCardElevated),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Movie,
            contentDescription = null,
            tint = if (state.reason != null) ErrorCoral.copy(alpha = 0.55f) else ElectricBlueBright.copy(alpha = 0.45f),
            modifier = Modifier.size(32.dp),
          )
        }
      }
    }

    // Format badge top-left
    Surface(
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(6.dp),
      shape = RoundedCornerShape(6.dp),
      color = NavyVoid.copy(alpha = 0.82f),
      border = BorderStroke(0.5.dp, ElectricBlue.copy(alpha = 0.45f)),
    ) {
      Text(
        text = video.formatLabel,
        style = MaterialTheme.typography.labelSmall,
        color = ElectricBlueBright,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
      )
    }

    // Duration pill bottom-right
    Surface(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(6.dp),
      shape = RoundedCornerShape(6.dp),
      color = NavyVoid.copy(alpha = 0.84f),
    ) {
      Text(
        text = VideoFormatValidator.formatDuration(video.durationMs),
        style = MaterialTheme.typography.labelSmall,
        color = TextWhite,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
      )
    }

    if (showPlayCenterBadge) {
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .size(38.dp)
          .clip(CircleShape)
          .background(ElectricBlue.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = stringResource(R.string.action_play),
          tint = TextWhite,
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}

@Composable
private fun ThumbnailShimmerPlaceholder(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "thumb_shimmer")
  val alpha by transition.animateFloat(
    initialValue = 0.25f,
    targetValue = 0.65f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 850),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "thumb_shimmer_alpha",
  )

  Box(
    modifier = modifier.background(
      Brush.linearGradient(
        colors = listOf(
          NavyCard,
          NavyCardElevated.copy(alpha = alpha),
          NavyCard,
        )
      )
    ),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Filled.Movie,
      contentDescription = null,
      tint = TextSecondary.copy(alpha = 0.35f),
      modifier = Modifier.size(28.dp),
    )
  }
}

@Composable
fun VideoGridCard(
  video: VideoItem,
  isSelected: Boolean,
  thumbnailLoader: VideoThumbnailLoader,
  onToggleSelection: () -> Unit,
  onQuickPickTag: () -> Unit,
  onPlayClick: () -> Unit,
  onToggleLocalStatus: () -> Unit,
  modifier: Modifier = Modifier,
  isPreviewing: Boolean = false,
  onRenameClick: () -> Unit = {},
  onDeleteClick: () -> Unit = {},
) {
  val detectedNumber = remember(video.name) { RenameNumberingEngine.extractEpisodeNumber(video.name) }
  var thumbErrorMessage by remember(video.uriString, video.lastModifiedMs) { mutableStateOf<String?>(null) }
  val displayError = video.loadErrorMessage ?: thumbErrorMessage

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("video_grid_card_${video.documentId}"),
    shape = RoundedCornerShape(18.dp),
    color = when {
      isSelected -> ElectricBlueContainer.copy(alpha = 0.55f)
      isPreviewing -> ElectricBlueContainer.copy(alpha = 0.35f)
      else -> NavyCard
    },
    border = BorderStroke(
      width = if (isSelected || isPreviewing) 1.5.dp else 1.dp,
      color = when {
        isSelected -> GoldenAmber
        isPreviewing -> ElectricBlueBright
        !displayError.isNullOrBlank() -> ErrorCoral.copy(alpha = 0.6f)
        else -> NavyBorder
      },
    ),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box {
        VideoThumbnailBox(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlayClick = onPlayClick,
          onThumbnailStatusChanged = { reason -> thumbErrorMessage = reason },
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f),
        )

        if (detectedNumber != null) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(6.dp),
            shape = RoundedCornerShape(6.dp),
            color = GoldenAmberContainer.copy(alpha = 0.92f),
            border = BorderStroke(0.5.dp, GoldenAmber.copy(alpha = 0.6f)),
          ) {
            Text(
              text = "#${RenameNumberingEngine.formatSequenceNumber(detectedNumber)}",
              style = MaterialTheme.typography.labelSmall,
              color = GoldenAmber,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }

        Surface(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(4.dp),
          shape = RoundedCornerShape(10.dp),
          color = NavyVoid.copy(alpha = 0.78f),
        ) {
          Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggleSelection() },
            modifier = Modifier
              .size(36.dp)
              .testTag("video_checkbox_${video.documentId}"),
            colors = CheckboxDefaults.colors(
              checkedColor = GoldenAmber,
              uncheckedColor = TextWhite,
              checkmarkColor = NavyVoid,
            ),
          )
        }
      }

      Text(
        text = video.name,
        style = MaterialTheme.typography.titleSmall,
        color = TextWhite,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.height(40.dp),
      )

      if (!displayError.isNullOrBlank()) {
        Text(
          text = displayError,
          style = MaterialTheme.typography.labelSmall,
          color = ErrorCoral,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("video_error_${video.documentId}"),
        )
      }

      VideoTagBadge(
        video = video,
        onClick = onQuickPickTag,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = VideoFormatValidator.formatFileSize(video.sizeBytes),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )

        LocalStatusChip(
          isProcessed = video.isProcessedLocal,
          onClick = onToggleLocalStatus,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onPlayClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("play_button_${video.documentId}"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (isPreviewing) GoldenAmber else ElectricBlue,
            contentColor = if (isPreviewing) NavyVoid else TextWhite,
          ),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(
            imageVector = if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.action_preview),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        IconButton(
          onClick = onRenameClick,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NavySurface)
            .testTag("rename_video_${video.documentId}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DriveFileRenameOutline,
            contentDescription = "Ubah nama ${video.name}",
            tint = ElectricBlueBright,
            modifier = Modifier.size(20.dp),
          )
        }

        IconButton(
          onClick = onDeleteClick,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ErrorContainerDark.copy(alpha = 0.7f))
            .testTag("delete_video_${video.documentId}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Hapus ${video.name}",
            tint = ErrorCoral,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
fun VideoListRow(
  video: VideoItem,
  isSelected: Boolean,
  thumbnailLoader: VideoThumbnailLoader,
  onToggleSelection: () -> Unit,
  onQuickPickTag: () -> Unit,
  onPlayClick: () -> Unit,
  onToggleLocalStatus: () -> Unit,
  modifier: Modifier = Modifier,
  isPreviewing: Boolean = false,
  onRenameClick: () -> Unit = {},
  onDeleteClick: () -> Unit = {},
) {
  val detectedNumber = remember(video.name) { RenameNumberingEngine.extractEpisodeNumber(video.name) }
  var thumbErrorMessage by remember(video.uriString, video.lastModifiedMs) { mutableStateOf<String?>(null) }
  val displayError = video.loadErrorMessage ?: thumbErrorMessage

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onPlayClick)
      .testTag("video_list_row_${video.documentId}"),
    shape = RoundedCornerShape(16.dp),
    color = when {
      isSelected -> ElectricBlueContainer.copy(alpha = 0.55f)
      isPreviewing -> ElectricBlueContainer.copy(alpha = 0.35f)
      else -> NavyCard
    },
    border = BorderStroke(
      width = if (isSelected || isPreviewing) 1.5.dp else 1.dp,
      color = when {
        isSelected -> GoldenAmber
        isPreviewing -> ElectricBlueBright
        !displayError.isNullOrBlank() -> ErrorCoral.copy(alpha = 0.6f)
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Checkbox(
          checked = isSelected,
          onCheckedChange = { onToggleSelection() },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("video_checkbox_${video.documentId}"),
          colors = CheckboxDefaults.colors(
            checkedColor = GoldenAmber,
            uncheckedColor = TextSecondary,
            checkmarkColor = NavyVoid,
          ),
        )

        VideoThumbnailBox(
          video = video,
          thumbnailLoader = thumbnailLoader,
          onPlayClick = onPlayClick,
          showPlayCenterBadge = false,
          onThumbnailStatusChanged = { reason -> thumbErrorMessage = reason },
          modifier = Modifier
            .width(92.dp)
            .aspectRatio(16f / 10f),
        )

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = video.name,
            style = MaterialTheme.typography.titleSmall,
            color = TextWhite,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          if (!displayError.isNullOrBlank()) {
            Text(
              text = displayError,
              style = MaterialTheme.typography.labelSmall,
              color = ErrorCoral,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("video_error_${video.documentId}"),
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (detectedNumber != null) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = GoldenAmberContainer,
                border = BorderStroke(0.5.dp, GoldenAmber.copy(alpha = 0.5f)),
              ) {
                Text(
                  text = "#${RenameNumberingEngine.formatSequenceNumber(detectedNumber)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = GoldenAmber,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
            Text(
              text = VideoFormatValidator.formatDuration(video.durationMs),
              style = MaterialTheme.typography.labelSmall,
              color = ElectricBlueBright,
            )
            Text(
              text = "•",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            Text(
              text = VideoFormatValidator.formatFileSize(video.sizeBytes),
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            VideoTagBadge(
              video = video,
              onClick = onQuickPickTag,
              modifier = Modifier.weight(1f, fill = false),
            )
            LocalStatusChip(
              isProcessed = video.isProcessedLocal,
              onClick = onToggleLocalStatus,
            )
          }
        }
      }

      // Compact touch-friendly quick action strip: Pratinjau, Rename, Hapus
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onPlayClick)
            .testTag("play_button_${video.documentId}"),
          shape = RoundedCornerShape(10.dp),
          color = if (isPreviewing) ElectricBlue else NavySurface,
          border = BorderStroke(
            1.dp,
            if (isPreviewing) ElectricBlueBright else NavyBorder,
          ),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = "${stringResource(R.string.action_preview)} ${video.name}",
              tint = if (isPreviewing) TextWhite else GoldenAmber,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (isPreviewing) "Dipratinjau" else stringResource(R.string.action_preview),
              style = MaterialTheme.typography.labelSmall,
              color = TextWhite,
              fontWeight = if (isPreviewing) FontWeight.Bold else FontWeight.Medium,
            )
          }
        }

        Surface(
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onRenameClick)
            .testTag("rename_video_${video.documentId}"),
          shape = RoundedCornerShape(10.dp),
          color = NavySurface,
          border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.DriveFileRenameOutline,
              contentDescription = "Ubah nama ${video.name}",
              tint = ElectricBlueBright,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.action_rename),
              style = MaterialTheme.typography.labelSmall,
              color = TextWhite,
              fontWeight = FontWeight.Medium,
            )
          }
        }

        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onDeleteClick)
            .testTag("delete_video_${video.documentId}"),
          shape = RoundedCornerShape(10.dp),
          color = ErrorContainerDark.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Hapus ${video.name}",
              tint = ErrorCoral,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.action_delete),
              style = MaterialTheme.typography.labelSmall,
              color = ErrorCoral,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VideoTagBadge(
  video: VideoItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasTag = !video.assignedTagName.isNullOrBlank()
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick)
      .testTag(
        if (hasTag) "video_tag_badge_${video.documentId}" else "quick_tag_button_${video.documentId}"
      ),
    shape = RoundedCornerShape(999.dp),
    color = if (hasTag) ElectricBlueContainer else NavySurface,
    border = BorderStroke(
      1.dp,
      if (hasTag) ElectricBlueBright.copy(alpha = 0.65f) else NavyBorder,
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (hasTag) Icons.Filled.Label else Icons.Filled.Add,
        contentDescription = null,
        tint = if (hasTag) GoldenAmber else TextSecondary,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = video.assignedTagName ?: "Pilih Tag",
        style = MaterialTheme.typography.labelSmall,
        color = if (hasTag) TextWhite else TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun LocalStatusChip(
  isProcessed: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier
      .clip(RoundedCornerShape(999.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(999.dp),
    color = if (isProcessed) EmeraldContainer else GoldenAmberContainer,
    border = BorderStroke(
      1.dp,
      if (isProcessed) EmeraldSuccess.copy(alpha = 0.45f) else GoldenAmber.copy(alpha = 0.4f),
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (isProcessed) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (isProcessed) EmeraldSuccess else GoldenAmber,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = if (isProcessed) "Diproses" else "Belum",
        style = MaterialTheme.typography.labelSmall,
        color = if (isProcessed) EmeraldSuccess else GoldenAmber,
      )
    }
  }
}
