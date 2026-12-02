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
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Movie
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
import androidx.compose.runtime.produceState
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
import com.example.data.VideoFormatValidator
import com.example.data.VideoThumbnailLoader
import com.example.model.VideoItem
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

private sealed interface ThumbnailLoadState {
  data object Loading : ThumbnailLoadState
  data class Loaded(val bitmap: ImageBitmap) : ThumbnailLoadState
  data object Unavailable : ThumbnailLoadState
}

@Composable
fun VideoThumbnailBox(
  video: VideoItem,
  thumbnailLoader: VideoThumbnailLoader,
  onPlayClick: () -> Unit,
  modifier: Modifier = Modifier,
  showPlayCenterBadge: Boolean = true,
) {
  val thumbState by produceState<ThumbnailLoadState>(
    initialValue = ThumbnailLoadState.Loading,
    key1 = video.uriString,
    key2 = video.lastModifiedMs,
  ) {
    value = ThumbnailLoadState.Loading
    val bmp = thumbnailLoader.loadThumbnail(
      uriString = video.uriString,
      sizeBytes = video.sizeBytes,
      lastModifiedMs = video.lastModifiedMs,
    )
    value = if (bmp != null) {
      ThumbnailLoadState.Loaded(bmp)
    } else {
      ThumbnailLoadState.Unavailable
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
            tint = ElectricBlueBright.copy(alpha = 0.45f),
            modifier = Modifier.size(32.dp),
          )
        }
      }
    }

    // Format badge top-left
    Surface(
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(8.dp),
      shape = RoundedCornerShape(6.dp),
      color = NavyVoid.copy(alpha = 0.82f),
      border = BorderStroke(0.5.dp, ElectricBlue.copy(alpha = 0.45f)),
    ) {
      Text(
        text = video.formatLabel,
        style = MaterialTheme.typography.labelSmall,
        color = ElectricBlueBright,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }

    // Duration pill bottom-right
    Surface(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(8.dp),
      shape = RoundedCornerShape(6.dp),
      color = NavyVoid.copy(alpha = 0.84f),
    ) {
      Text(
        text = VideoFormatValidator.formatDuration(video.durationMs),
        style = MaterialTheme.typography.labelSmall,
        color = TextWhite,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }

    if (showPlayCenterBadge) {
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .size(40.dp)
          .clip(CircleShape)
          .background(ElectricBlue.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = stringResource(R.string.action_play),
          tint = TextWhite,
          modifier = Modifier.size(24.dp),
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
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("video_grid_card_${video.documentId}"),
    shape = RoundedCornerShape(18.dp),
    color = if (isSelected) ElectricBlueContainer.copy(alpha = 0.55f) else NavyCard,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) GoldenAmber else NavyBorder,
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
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f),
        )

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

      // Assigned Tag Chip or quick "+ Pilih Tag"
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

      Button(
        onClick = onPlayClick,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("play_button_${video.documentId}"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.action_play),
          style = MaterialTheme.typography.labelLarge,
        )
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
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onPlayClick)
      .testTag("video_list_row_${video.documentId}"),
    shape = RoundedCornerShape(18.dp),
    color = if (isSelected) ElectricBlueContainer.copy(alpha = 0.55f) else NavyCard,
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) GoldenAmber else NavyBorder,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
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
        modifier = Modifier
          .width(108.dp)
          .aspectRatio(16f / 10f),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = video.name,
          style = MaterialTheme.typography.titleSmall,
          color = TextWhite,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = VideoFormatValidator.formatFileSize(video.sizeBytes),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Text(
            text = "•",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Text(
            text = video.formatLabel,
            style = MaterialTheme.typography.labelSmall,
            color = GoldenAmber,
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

      IconButton(
        onClick = onPlayClick,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .size(48.dp)
          .clip(CircleShape)
          .background(ElectricBlue)
          .testTag("play_button_${video.documentId}"),
      ) {
        Icon(
          imageVector = Icons.Filled.PlayArrow,
          contentDescription = "${stringResource(R.string.action_play)} ${video.name}",
          tint = TextWhite,
          modifier = Modifier.size(26.dp),
        )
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
