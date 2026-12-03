package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DeleteFlowState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.GoldenAmberContainer
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun DeleteConfirmationDialog(
  state: DeleteFlowState.Confirming,
  onConfirmDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("delete_confirmation_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.DeleteForever,
          contentDescription = null,
          tint = ErrorCoral,
        )
        Text(
          text = "Hapus ${state.videos.size} Video Permanen?",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ErrorContainerDark,
          border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Filled.WarningAmber,
              contentDescription = null,
              tint = ErrorCoral,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Penghapusan ini bersifat permanen melalui penyimpanan perangkat (SAF). File yang dihapus tidak dipindahkan ke sampah dan tidak dapat dikembalikan.",
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
            )
          }
        }

        if (state.hasActivePlayback) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = GoldenAmberContainer,
            border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Pemutaran/pratinjau aktif untuk video terpilih akan dihentikan otomatis sebelum file dihapus.",
              style = MaterialTheme.typography.labelSmall,
              color = GoldenAmber,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
          }
        }

        Text(
          text = "Daftar video yang akan dihapus (${state.videos.size}):",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
            .testTag("delete_target_list"),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(state.videos, key = { it.uriString }) { video ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = NavyCard,
              border = BorderStroke(1.dp, NavyBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = video.name,
                  style = MaterialTheme.typography.labelLarge,
                  color = TextWhite,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (video.relativeFolder.isNotBlank()) {
                  Text(
                    text = video.relativeFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmDelete,
        modifier = Modifier
          .height(48.dp)
          .testTag("confirm_delete_videos_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ErrorCoral,
          contentColor = TextWhite,
        ),
      ) {
        Icon(
          imageVector = Icons.Filled.DeleteForever,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Hapus Permanen",
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("cancel_delete_videos_button"),
      ) {
        Text(
          text = stringResource(R.string.action_cancel),
          color = TextSecondary,
        )
      }
    },
  )
}

@Composable
fun DeleteProgressDialog(
  state: DeleteFlowState.Running,
) {
  val progress = (state.currentIndex.toFloat() / state.totalCount.coerceAtLeast(1).toFloat())
    .coerceIn(0f, 1f)

  AlertDialog(
    onDismissRequest = {},
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("delete_progress_dialog"),
    title = {
      Text(
        text = stringResource(R.string.delete_progress_title),
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Menghapus file ${state.currentIndex} dari ${state.totalCount}",
          style = MaterialTheme.typography.labelLarge,
          color = GoldenAmber,
        )
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp),
          color = ErrorCoral,
          trackColor = NavyBorder,
        )
        Text(
          text = state.currentFileName,
          style = MaterialTheme.typography.bodySmall,
          color = TextWhite,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    confirmButton = {},
  )
}

@Composable
fun DeleteResultDialog(
  state: DeleteFlowState.Completed,
  onDismiss: () -> Unit,
) {
  val hasFailures = state.failedCount > 0

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("delete_result_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (hasFailures) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = if (hasFailures) GoldenAmber else EmeraldSuccess,
        )
        Text(
          text = stringResource(R.string.delete_result_title),
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = EmeraldContainer,
            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Terhapus", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
              Text(
                text = "${state.successCount} file",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("delete_success_count"),
              )
            }
          }

          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = if (hasFailures) ErrorContainerDark else NavyCard,
            border = BorderStroke(
              1.dp,
              if (hasFailures) ErrorCoral.copy(alpha = 0.45f) else NavyBorder,
            ),
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                text = "Gagal (Dipertahankan)",
                style = MaterialTheme.typography.labelSmall,
                color = if (hasFailures) ErrorCoral else TextSecondary,
              )
              Text(
                text = "${state.failedCount} file",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("delete_failed_count"),
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(state.results, key = { it.uriString }) { item ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = NavyCard,
              border = BorderStroke(
                1.dp,
                if (item.succeeded) EmeraldSuccess.copy(alpha = 0.35f) else ErrorCoral.copy(alpha = 0.5f),
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = item.videoName,
                  style = MaterialTheme.typography.labelLarge,
                  color = TextWhite,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (item.succeeded) {
                    "Berhasil dihapus dari penyimpanan."
                  } else {
                    item.errorMessage ?: "Gagal menghapus file. Data tetap dipertahankan."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (item.succeeded) EmeraldSuccess else ErrorCoral,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("close_delete_result_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = stringResource(R.string.action_close))
      }
    },
  )
}

@Composable
fun DeleteWritePermissionDialog(
  state: DeleteFlowState.WritePermissionRequired,
  onChooseFolderAgain: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("delete_write_permission_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = "Izin Hapus Folder Diperlukan",
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Text(
        text = state.reason,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = {
          onDismiss()
          onChooseFolderAgain()
        },
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(text = stringResource(R.string.action_choose_folder_again))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.height(48.dp),
      ) {
        Text(text = stringResource(R.string.action_cancel), color = TextSecondary)
      }
    },
  )
}
