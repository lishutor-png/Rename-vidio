package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DriveFolderUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FolderInfo
import com.example.model.ScanStatus
import com.example.model.VideoSummary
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
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun FolderInfoCard(
  folderInfo: FolderInfo?,
  totalFoundCount: Int,
  scanStatus: ScanStatus,
  onPickFolder: () -> Unit,
  onRefreshFolder: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              ElectricBlueContainer.copy(alpha = 0.55f),
              NavyCard,
            )
          )
        )
        .padding(16.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Box(
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ElectricBlue.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = GoldenAmber,
                modifier = Modifier.size(24.dp),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (folderInfo != null) "Folder Aktif" else "Sumber Video",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
              )
              Text(
                text = folderInfo?.displayName ?: "Belum ada folder dipilih",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (folderInfo != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = GoldenAmberContainer,
              border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.35f)),
            ) {
              Text(
                text = "$totalFoundCount Video",
                style = MaterialTheme.typography.labelSmall,
                color = GoldenAmber,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }

        // Thumb-friendly action row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (folderInfo == null) {
            Button(
              onClick = onPickFolder,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("pick_folder_button"),
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = TextWhite,
              ),
              contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.CreateNewFolder,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.action_choose_folder),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          } else {
            Button(
              onClick = onPickFolder,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("change_folder_button"),
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = TextWhite,
              ),
              contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.DriveFolderUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.action_change_folder),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            OutlinedButton(
              onClick = onRefreshFolder,
              enabled = scanStatus !is ScanStatus.Scanning,
              modifier = Modifier
                .height(48.dp)
                .testTag("refresh_folder_button"),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, NavyBorder),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = NavySurface,
                contentColor = TextWhite,
              ),
              contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.action_refresh_folder),
                tint = ElectricBlueBright,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Pindai",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun VideoSummaryRow(
  summary: VideoSummary,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    SummaryMetricCard(
      label = stringResource(R.string.label_total_videos),
      count = summary.totalCount,
      accentColor = ElectricBlueBright,
      containerColor = ElectricBlueContainer.copy(alpha = 0.45f),
      modifier = Modifier
        .weight(1f)
        .testTag("summary_total_card"),
    )
    SummaryMetricCard(
      label = stringResource(R.string.label_processed),
      count = summary.processedCount,
      accentColor = EmeraldSuccess,
      containerColor = EmeraldContainer.copy(alpha = 0.55f),
      modifier = Modifier
        .weight(1f)
        .testTag("summary_processed_card"),
    )
    SummaryMetricCard(
      label = stringResource(R.string.label_unprocessed),
      count = summary.unprocessedCount,
      accentColor = GoldenAmber,
      containerColor = GoldenAmberContainer.copy(alpha = 0.55f),
      modifier = Modifier
        .weight(1f)
        .testTag("summary_unprocessed_card"),
    )
  }
}

@Composable
private fun SummaryMetricCard(
  label: String,
  count: Int,
  accentColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = NavyCardElevated,
    border = BorderStroke(1.dp, NavyBorder),
  ) {
    Column(
      modifier = Modifier
        .background(containerColor)
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(accentColor)
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = count.toString(),
        style = MaterialTheme.typography.headlineMedium,
        color = TextWhite,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
