package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RenameFlowState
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
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun RenamePreparingDialog(
  state: RenameFlowState.PreparingPreview,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = "Menghitung Pratinjau…",
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
      )
    },
    text = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(24.dp),
          color = GoldenAmber,
          strokeWidth = 2.5.dp,
        )
        Text(
          text = "Memeriksa nama file & nomor urut aman untuk tag \"${state.tag.name}\" (${state.totalCount} video).",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
    },
    confirmButton = {},
  )
}

@Composable
fun RenamePreviewDialog(
  state: RenameFlowState.PreviewReady,
  onConfirmRename: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("rename_preview_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.DriveFileRenameOutline,
          contentDescription = null,
          tint = GoldenAmber,
        )
        Text(
          text = stringResource(R.string.rename_preview_title),
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Tag & total summary chips
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = GoldenAmberContainer,
            border = BorderStroke(1.dp, GoldenAmber.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Label,
                contentDescription = null,
                tint = GoldenAmber,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = state.tag.name,
                style = MaterialTheme.typography.labelMedium,
                color = GoldenAmber,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = ElectricBlueContainer,
            border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.45f)),
          ) {
            Text(
              text = "${state.items.size} video diubah",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricBlueBright,
              modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("rename_preview_count"),
            )
          }
        }

        Text(
          text = "File di folder akan diganti namanya langsung melalui SAF tanpa mengubah isi, ekstensi, atau kualitas video.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp)
            .testTag("rename_preview_list"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.items, key = { it.video.uriString }) { item ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = NavyCard,
              border = BorderStroke(1.dp, NavyBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = item.oldName,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "menjadi",
                    tint = GoldenAmber,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = item.newName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextWhite,
                    fontWeight = FontWeight.SemiBold,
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
        onClick = onConfirmRename,
        modifier = Modifier
          .height(48.dp)
          .testTag("confirm_rename_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ElectricBlue,
          contentColor = TextWhite,
        ),
      ) {
        Text(
          text = stringResource(R.string.action_confirm_rename),
          fontWeight = FontWeight.Bold,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("cancel_rename_preview_button"),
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
fun RenameProgressDialog(
  state: RenameFlowState.Running,
) {
  val progress = (state.currentIndex.toFloat() / state.totalCount.coerceAtLeast(1).toFloat())
    .coerceIn(0f, 1f)

  AlertDialog(
    onDismissRequest = {},
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("rename_progress_dialog"),
    title = {
      Text(
        text = stringResource(R.string.rename_progress_title),
        style = MaterialTheme.typography.titleLarge,
        color = TextWhite,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Tag: ${state.tag.name} • ${state.currentIndex} dari ${state.totalCount}",
          style = MaterialTheme.typography.labelLarge,
          color = GoldenAmber,
        )
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp),
          color = ElectricBlueBright,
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
fun RenameResultDialog(
  state: RenameFlowState.Completed,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("rename_result_dialog"),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (state.failedCount == 0) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint = if (state.failedCount == 0) EmeraldSuccess else GoldenAmber,
        )
        Text(
          text = stringResource(R.string.rename_result_title),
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
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "Berhasil",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldSuccess,
              )
              Text(
                text = "${state.successCount} file",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("rename_success_count"),
              )
            }
          }

          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = if (state.failedCount > 0) ErrorContainerDark else NavyCard,
            border = BorderStroke(
              1.dp,
              if (state.failedCount > 0) ErrorCoral.copy(alpha = 0.45f) else NavyBorder,
            ),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "Gagal",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.failedCount > 0) ErrorCoral else TextSecondary,
              )
              Text(
                text = "${state.failedCount} file",
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("rename_failed_count"),
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.results) { result ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = NavyCard,
              border = BorderStroke(
                1.dp,
                if (result.succeeded) EmeraldSuccess.copy(alpha = 0.35f) else ErrorCoral.copy(alpha = 0.45f),
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = if (result.succeeded) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = if (result.succeeded) EmeraldSuccess else ErrorCoral,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = result.oldName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                if (result.succeeded) {
                  Text(
                    text = "→ ${result.actualNewName ?: result.targetNewName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextWhite,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                } else {
                  Text(
                    text = result.errorMessage ?: "Gagal mengganti nama file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCoral,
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
        onClick = onDismiss,
        modifier = Modifier
          .height(48.dp)
          .testTag("close_rename_result_button"),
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
fun WritePermissionRequiredDialog(
  state: RenameFlowState.WritePermissionRequired,
  onChooseFolderAgain: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NavySurface,
    titleContentColor = TextWhite,
    textContentColor = TextSecondary,
    modifier = Modifier.testTag("write_permission_dialog"),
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
          text = "Izin Tulis Folder Diperlukan",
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
        modifier = Modifier
          .height(48.dp)
          .testTag("regrant_folder_write_button"),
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
        Text(
          text = stringResource(R.string.action_cancel),
          color = TextSecondary,
        )
      }
    },
  )
}
